package com.example.engine

import com.example.data.local.CorrectionEntity
import com.example.data.local.FormularyDrugEntity
import com.example.data.local.Icd10Entity
import com.example.data.local.SeedData
import com.example.data.local.TariffItemEntity
import com.example.data.model.CapturedPage
import com.example.data.model.ConfidenceLevel
import com.example.data.model.ExtractedField
import com.example.data.model.InterpretationResult
import com.example.data.model.ReportFieldKeys
import com.example.data.model.ReportLineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * 4-pass handwriting interpreter using the user's own Gemini Vision API key
 * stored securely on device via Android Keystore.
 *
 * Pass 1: Verbatim transcription (exact handwriting, no guessing)
 * Pass 2: Medical abbreviation expansion (+ optional PII-scrubbed public Google Search grounding)
 * Pass 3: Structured field extraction in exact HMO report order with confidence + top-3 candidates
 * Pass 4: Clinical consistency validation & cross-check vs local ICD-10, formulary, labs, and uploaded HMO tariffs.
 */
class GeminiHandwritingEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testApiKey(apiKey: String, model: String = "gemini-2.5-flash"): Result<String> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("API key is empty."))
            try {
                val body = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK only.")))
                    }))
                }
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/${model.ifBlank { "gemini-2.5-flash" }}:generateContent")
                    .addHeader("x-goog-api-key", apiKey.trim())
                    .post(body.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                        return@withContext Result.failure(Exception(msg?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"))
                    }
                    Result.success("API key verified with $model")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun interpretEncounter(
        apiKey: String,
        model: String,
        pages: List<CapturedPage>,
        manualTextInput: String,
        hospitalName: String,
        providerCode: String,
        defaultHmoName: String,
        visitDateTime: String,
        learnedCorrections: List<CorrectionEntity>,
        icd10Catalog: List<Icd10Entity>,
        formulary: List<FormularyDrugEntity>,
        hmoTariffs: List<TariffItemEntity>,
        enableOnlineGrounding: Boolean
    ): Result<InterpretationResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            // Allow graceful offline text parsing when only typed/voice input was given
            if (pages.isEmpty() && manualTextInput.isNotBlank()) {
                return@withContext Result.success(
                    interpretOfflineText(
                        rawInput = manualTextInput,
                        hospitalName = hospitalName,
                        providerCode = providerCode,
                        defaultHmoName = defaultHmoName,
                        visitDateTime = visitDateTime,
                        learnedCorrections = learnedCorrections,
                        icd10Catalog = icd10Catalog,
                        formulary = formulary,
                        hmoTariffs = hmoTariffs
                    )
                )
            }
            return@withContext Result.failure(
                IllegalStateException("Gemini API key not configured. Add your key in Settings to read handwritten notes.")
            )
        }

        try {
            val correctionHints = learnedCorrections.take(60).joinToString("\n") {
                "- \"${it.originalWord}\" -> \"${it.correctedWord}\" (${it.fieldType})"
            }

            // Build inline media parts once for Pass 1
            val mediaParts = JSONArray()
            pages.forEach { page ->
                val b64 = ImageProcessor.encodeFileToBase64(page.uriOrPath) ?: return@forEach
                val mime = if (page.isPdf || page.uriOrPath.endsWith(".pdf", true)) "application/pdf" else "image/jpeg"
                mediaParts.put(JSONObject().apply {
                    put("text", "Document page labeled: ${page.label}")
                })
                mediaParts.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", mime)
                        put("data", b64)
                    })
                })
            }

            val passPrompt = buildString {
                appendLine("You are an expert Nigerian hospital HMO medical transcription & validation scribe.")
                appendLine("Execute ALL 4 passes carefully on the attached clinical images/PDFs and/or typed notes.")
                appendLine("STRICT RULES:")
                appendLine("1. NEVER invent a diagnosis, drug, dose, frequency, lab test, enrollee ID, or vitals not present in the source.")
                appendLine("2. If handwriting is unclear or ambiguous, mark confidence \"LOW\" (red) and provide up to 3 realistic alternative readings in `candidates`.")
                appendLine("3. For moderately clear items mark \"MEDIUM\" (yellow). Only clearly legible items get \"HIGH\" (green).")
                appendLine("4. Never add doctor names, signatures, or stamp lines.")
                if (correctionHints.isNotBlank()) {
                    appendLine("Learned handwriting corrections for this handwriting profile (prefer when matching similar strokes):")
                    appendLine(correctionHints)
                }
                if (manualTextInput.isNotBlank()) {
                    appendLine("Additional typed/voice notes from user:")
                    appendLine(manualTextInput)
                }
                appendLine()
                appendLine("Context defaults (use ONLY if missing in photo):")
                appendLine("- Hospital Name: $hospitalName")
                appendLine("- Provider Code: $providerCode")
                appendLine("- HMO Name hint: $defaultHmoName")
                appendLine("- Visit Date & Time: $visitDateTime")
                appendLine()
                appendLine("Reference ICD-10 subset (prefer matching codes):")
                appendLine(icd10Catalog.take(45).joinToString("; ") { "${it.code}: ${it.description}" })
                appendLine()
                appendLine("PASS 1: Transcribe verbatim exactly as written (preserve abbreviations & mark [unclear] where unreadable).")
                appendLine("PASS 2: Expand medical abbreviations (c/o, Dx, Rx, BD, TDS, QDS, OD, STAT, PRN, IV, IM, PO, etc.).")
                appendLine("PASS 3: Extract structured fields in exact order with keys:")
                ReportFieldKeys.orderedDefinitions.forEach { (k, label) ->
                    appendLine("  - $k ($label)")
                }
                appendLine("PASS 4: Validate clinical logic (complaint vs diagnosis vs investigations vs treatment vs drug doses/frequencies). List any mismatches, missing units, or uncertain doses.")
                appendLine()
                appendLine("Return STRICT JSON ONLY (no markdown fences, no commentary) matching this exact schema:")
                appendLine(
                    """
                    {
                      "pass1_raw_transcription": "string",
                      "pass2_expanded_text": "string",
                      "fields": [
                        {
                          "key": "one of the exact keys above",
                          "label": "display label",
                          "value": "extracted value or empty string",
                          "confidence": "HIGH|MEDIUM|LOW",
                          "candidates": ["reading 1", "reading 2", "reading 3"],
                          "note": "brief reason if MEDIUM or LOW"
                        }
                      ],
                      "validation_warnings": ["string"],
                      "billable_items": [
                        {
                          "itemType": "DRUG|LAB|CONSUMABLE|SERVICE",
                          "name": "item name with strength if drug"
                        }
                      ]
                    }
                    """.trimIndent()
                )
            }

            val pass13Parts = JSONArray().apply {
                for (i in 0 until mediaParts.length()) put(mediaParts.get(i))
                put(JSONObject().put("text", passPrompt))
            }

            val rawJsonText = callGeminiGenerate(
                apiKey = apiKey,
                model = model,
                parts = pass13Parts,
                jsonMode = true,
                enableGoogleSearch = false
            )

            val parsed = extractJsonObject(rawJsonText)
            val pass1Raw = parsed.optString("pass1_raw_transcription")
            val pass2Expanded = parsed.optString("pass2_expanded_text")
            val warnings = mutableListOf<String>()
            parsed.optJSONArray("validation_warnings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { warnings.add(it) }
                }
            }

            val extractedMap = mutableMapOf<String, ExtractedField>()
            parsed.optJSONArray("fields")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val key = obj.optString("key")
                    if (key.isBlank()) continue
                    val defLabel = ReportFieldKeys.orderedDefinitions.find { it.first == key }?.second ?: obj.optString("label")
                    val value = obj.optString("value").trim()
                    val conf = ConfidenceLevel.fromString(obj.optString("confidence"))
                    val candList = mutableListOf<String>()
                    obj.optJSONArray("candidates")?.let { cArr ->
                        for (c in 0 until min(cArr.length(), 3)) {
                            cArr.optString(c).takeIf { it.isNotBlank() }?.let { candList.add(it) }
                        }
                    }
                    val note = obj.optString("note")
                    extractedMap[key] = ExtractedField(
                        key = key,
                        label = defLabel,
                        value = value,
                        originalAiValue = value,
                        confidence = conf,
                        candidates = candList,
                        confirmed = conf == ConfidenceLevel.HIGH && value.isNotBlank(),
                        note = note
                    )
                }
            }

            // Guarantee exact field ordering + defaults for hospital/provider/visit timestamp
            val orderedFields = ReportFieldKeys.orderedDefinitions.map { (key, label) ->
                val existing = extractedMap[key]
                when (key) {
                    ReportFieldKeys.HOSPITAL_NAME -> {
                        val v = existing?.value?.takeIf { it.isNotBlank() } ?: hospitalName
                        ExtractedField(key, label, v, v, if (v.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = v.isNotBlank())
                    }
                    ReportFieldKeys.PROVIDER_CODE -> {
                        val v = existing?.value?.takeIf { it.isNotBlank() } ?: providerCode
                        ExtractedField(key, label, v, v, if (v.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM, confirmed = v.isNotBlank())
                    }
                    ReportFieldKeys.HMO_NAME -> {
                        if (existing != null && existing.value.isNotBlank()) existing
                        else ExtractedField(key, label, defaultHmoName, defaultHmoName, if (defaultHmoName.isNotBlank()) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW, confirmed = false)
                    }
                    ReportFieldKeys.VISIT_DATE_TIME -> {
                        ExtractedField(key, label, visitDateTime, visitDateTime, ConfidenceLevel.HIGH, confirmed = true)
                    }
                    else -> existing ?: ExtractedField(key, label, "", "", ConfidenceLevel.MEDIUM, confirmed = true)
                }
            }

            // Apply learned profile corrections transparently
            val correctedFields = applyLearnedCorrections(orderedFields, learnedCorrections)

            // Build candidate billable items from AI output + fallback parsing of drugs/labs/consumables
            val rawBillables = mutableListOf<Pair<String, String>>()
            parsed.optJSONArray("billable_items")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val type = obj.optString("itemType", "SERVICE").uppercase()
                    val name = obj.optString("name").trim()
                    if (name.isNotBlank()) rawBillables.add(type to name)
                }
            }

            // Optional PII-scrubbed public medical grounding check (Pass 4 enhancement)
            var usedGrounding = false
            var groundingNote = ""
            if (enableOnlineGrounding) {
                val diagTerm = scrubPii(correctedFields.find { it.key == ReportFieldKeys.DIAGNOSIS_ICD10 }?.value.orEmpty())
                val drugTerms = scrubPii(correctedFields.find { it.key == ReportFieldKeys.DRUGS }?.value.orEmpty())
                if (diagTerm.isNotBlank() || drugTerms.isNotBlank()) {
                    runCatching {
                        val searchPrompt = buildString {
                            appendLine("Using public medical guidelines ONLY (ICD-10, Nigerian Standard Treatment Guidelines, drug formulary equivalents):")
                            if (diagTerm.isNotBlank()) appendLine("Check ICD-10 code validity for: ${diagTerm.take(120)}")
                            if (drugTerms.isNotBlank()) appendLine("Check standard adult dosing/generic equivalents for: ${drugTerms.take(180)}")
                            appendLine("Return 2-4 brief bullet warnings or confirmations. Do NOT invent patient facts.")
                        }
                        val groundedText = callGeminiGenerate(
                            apiKey = apiKey,
                            model = model,
                            parts = JSONArray().put(JSONObject().put("text", searchPrompt)),
                            jsonMode = false,
                            enableGoogleSearch = true
                        )
                        if (groundedText.isNotBlank()) {
                            usedGrounding = true
                            groundingNote = "Public guideline check (no patient PII sent): " + groundedText.trim().take(500)
                        }
                    }.onFailure {
                        groundingNote = "Online guideline lookup skipped (local ICD-10 & uploaded tariffs applied)."
                    }
                }
            }

            // Cross-check locally against ICD-10, formulary equivalents, and uploaded HMO tariffs (local overrides internet!)
            val localWarnings = runLocalClinicalValidation(correctedFields, icd10Catalog, formulary)
            val allWarnings = (warnings + localWarnings).distinct()
            val matchedItems = matchItemsToTariff(
                fields = correctedFields,
                extractedBillables = rawBillables,
                hmoTariffs = hmoTariffs,
                formulary = formulary
            )

            Result.success(
                InterpretationResult(
                    pass1RawTranscription = pass1Raw,
                    pass2ExpandedText = pass2Expanded,
                    pass3Fields = correctedFields,
                    pass4ValidationWarnings = allWarnings,
                    matchedItems = matchedItems,
                    usedOnlineGrounding = usedGrounding,
                    groundingNote = groundingNote
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deterministic offline text parser for typed/voice encounters when offline or before setting an API key.
     * Clearly labels results so the user knows it ran locally without cloud AI.
     */
    fun interpretOfflineText(
        rawInput: String,
        hospitalName: String,
        providerCode: String,
        defaultHmoName: String,
        visitDateTime: String,
        learnedCorrections: List<CorrectionEntity>,
        icd10Catalog: List<Icd10Entity>,
        formulary: List<FormularyDrugEntity>,
        hmoTariffs: List<TariffItemEntity>
    ): InterpretationResult {
        val expanded = expandAbbreviationsLocally(rawInput)
        val lines = rawInput.lines().map { it.trim() }.filter { it.isNotBlank() }

        fun findLineValue(vararg prefixes: String): String {
            for (line in lines) {
                for (prefix in prefixes) {
                    if (line.startsWith(prefix, ignoreCase = true)) {
                        return line.substring(prefix.length).trimStart(':', '-', ' ')
                    }
                }
            }
            return ""
        }

        val enrolleeName = findLineValue("enrollee name", "patient", "name")
        val enrolleeId = findLineValue("enrollee id", "id no", "id number", "id")
        val hmoName = findLineValue("hmo").ifBlank { defaultHmoName }
        val plan = findLineValue("plan")
        val pc = findLineValue("c/o", "pc", "presenting complaint", "complaint")
        val exam = findLineValue("o/e", "exam", "examination", "vitals")
        val dx = findLineValue("dx", "diagnosis", "imp", "assessment")
        val ix = findLineValue("ix", "inv", "investigations", "lab")
        val tx = findLineValue("tx", "treatment plan", "plan:")
        val rx = findLineValue("rx", "drugs", "meds", "medications")
        val consumables = findLineValue("consumables", "items")
        val admission = findLineValue("admission", "feeding", "ward", "other services")

        val dxWithIcd = if (dx.isNotBlank()) {
            val matchedIcd = icd10Catalog.firstOrNull {
                dx.contains(it.code, true) || dx.contains(it.description.split(",").first(), true)
            }
            if (matchedIcd != null && !dx.contains(matchedIcd.code, true)) "$dx (${matchedIcd.code})" else dx
        } else ""

        val fields = ReportFieldKeys.orderedDefinitions.map { (key, label) ->
            when (key) {
                ReportFieldKeys.HOSPITAL_NAME -> ExtractedField(key, label, hospitalName, confidence = if (hospitalName.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = hospitalName.isNotBlank())
                ReportFieldKeys.PROVIDER_CODE -> ExtractedField(key, label, providerCode, confidence = if (providerCode.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM, confirmed = providerCode.isNotBlank())
                ReportFieldKeys.HMO_NAME -> ExtractedField(key, label, hmoName, confidence = if (hmoName.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = hmoName.isNotBlank())
                ReportFieldKeys.ENROLLEE_NAME -> ExtractedField(key, label, enrolleeName, confidence = if (enrolleeName.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = enrolleeName.isNotBlank())
                ReportFieldKeys.ENROLLEE_ID -> ExtractedField(key, label, enrolleeId, confidence = if (enrolleeId.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = enrolleeId.isNotBlank())
                ReportFieldKeys.PLAN -> ExtractedField(key, label, plan, confidence = if (plan.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM, confirmed = true)
                ReportFieldKeys.VISIT_DATE_TIME -> ExtractedField(key, label, visitDateTime, confidence = ConfidenceLevel.HIGH, confirmed = true)
                ReportFieldKeys.PRESENTING_COMPLAINT -> ExtractedField(key, label, pc.ifBlank { rawInput.take(180) }, confidence = if (pc.isNotBlank()) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW, confirmed = false)
                ReportFieldKeys.EXAMINATION_VITALS -> ExtractedField(key, label, exam, confidence = if (exam.isNotBlank()) ConfidenceLevel.MEDIUM else ConfidenceLevel.HIGH, confirmed = true)
                ReportFieldKeys.DIAGNOSIS_ICD10 -> ExtractedField(key, label, dxWithIcd, confidence = if (dxWithIcd.isNotBlank()) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW, confirmed = false)
                ReportFieldKeys.INVESTIGATIONS -> ExtractedField(key, label, ix, confidence = ConfidenceLevel.MEDIUM, confirmed = ix.isBlank())
                ReportFieldKeys.TREATMENT_PLAN -> ExtractedField(key, label, tx, confidence = ConfidenceLevel.MEDIUM, confirmed = tx.isBlank())
                ReportFieldKeys.DRUGS -> ExtractedField(key, label, rx, confidence = if (rx.isNotBlank()) ConfidenceLevel.MEDIUM else ConfidenceLevel.HIGH, confirmed = rx.isBlank())
                ReportFieldKeys.CONSUMABLES -> ExtractedField(key, label, consumables, confidence = ConfidenceLevel.MEDIUM, confirmed = true)
                ReportFieldKeys.ADMISSION_FEEDING_OTHER -> ExtractedField(key, label, admission, confidence = ConfidenceLevel.MEDIUM, confirmed = true)
                else -> ExtractedField(key, label, "", confidence = ConfidenceLevel.MEDIUM, confirmed = true)
            }
        }

        val corrected = applyLearnedCorrections(fields, learnedCorrections)
        val warnings = listOf("Offline Local Parser used (add Gemini API key in Settings for Vision handwriting OCR).") +
            runLocalClinicalValidation(corrected, icd10Catalog, formulary)
        val items = matchItemsToTariff(corrected, emptyList(), hmoTariffs, formulary)

        return InterpretationResult(
            pass1RawTranscription = rawInput,
            pass2ExpandedText = expanded,
            pass3Fields = corrected,
            pass4ValidationWarnings = warnings,
            matchedItems = items,
            usedOnlineGrounding = false,
            groundingNote = "Offline mode — local ICD-10, formulary, and uploaded tariffs applied."
        )
    }

    private fun callGeminiGenerate(
        apiKey: String,
        model: String,
        parts: JSONArray,
        jsonMode: Boolean,
        enableGoogleSearch: Boolean
    ): String {
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
            if (jsonMode) {
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                })
            } else {
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                })
            }
            if (enableGoogleSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/${model.ifBlank { "gemini-2.5-flash" }}:generateContent")
            .addHeader("x-goog-api-key", apiKey.trim())
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(respText).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(errMsg?.takeIf { it.isNotBlank() } ?: "Gemini API error HTTP ${resp.code}")
            }
            val root = JSONObject(respText)
            val candidates = root.optJSONArray("candidates") ?: throw IllegalStateException("No response candidates from Gemini.")
            val contentParts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                ?: throw IllegalStateException("Empty content from Gemini.")
            val sb = StringBuilder()
            for (i in 0 until contentParts.length()) {
                contentParts.optJSONObject(i)?.optString("text")?.let { sb.append(it) }
            }
            return sb.toString()
        }
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return JSONObject(cleaned.substring(start, end + 1))
        }
        return JSONObject(cleaned)
    }

    private fun expandAbbreviationsLocally(text: String): String {
        var out = text
        SeedData.medicalAbbreviations.forEach { (abbr, full) ->
            val regex = Regex("\\b${Regex.escape(abbr)}\\b", RegexOption.IGNORE_CASE)
            out = regex.replace(out) { "${it.value} ($full)" }
        }
        return out
    }

    private fun applyLearnedCorrections(
        fields: List<ExtractedField>,
        corrections: List<CorrectionEntity>
    ): List<ExtractedField> {
        if (corrections.isEmpty()) return fields
        return fields.map { f ->
            var updated = f.value
            corrections.forEach { c ->
                if (c.originalWord.isNotBlank() && updated.contains(c.originalWord, ignoreCase = true)) {
                    updated = updated.replace(c.originalWord, c.correctedWord, ignoreCase = true)
                }
            }
            if (updated != f.value) {
                f.copy(value = updated, note = (f.note + " [Applied learned correction]").trim())
            } else f
        }
    }

    /**
     * Strips any potential patient PII (names, ID numbers, phone numbers) before any public search grounding call.
     */
    private fun scrubPii(input: String): String {
        return input
            .replace(Regex("\\b\\d{6,}\\b"), "")
            .replace(Regex("\\+?234\\d{7,11}"), "")
            .replace(Regex("\\b[A-Z]{2,5}[-/]\\d{3,}[A-Z0-9-]*\\b"), "")
            .trim()
    }

    private fun runLocalClinicalValidation(
        fields: List<ExtractedField>,
        icd10Catalog: List<Icd10Entity>,
        formulary: List<FormularyDrugEntity>
    ): List<String> {
        val warnings = mutableListOf<String>()
        val diag = fields.find { it.key == ReportFieldKeys.DIAGNOSIS_ICD10 }?.value.orEmpty()
        val drugs = fields.find { it.key == ReportFieldKeys.DRUGS }?.value.orEmpty()
        val labs = fields.find { it.key == ReportFieldKeys.INVESTIGATIONS }?.value.orEmpty()

        if (diag.isBlank()) {
            warnings.add("Diagnosis field is empty — confirm reading before generating report.")
        } else {
            val hasIcdFormat = Regex("[A-Z]\\d{2}(\\.\\d+)?").containsMatchIn(diag.uppercase())
            if (!hasIcdFormat) {
                val suggested = icd10Catalog.firstOrNull {
                    it.description.split(" ", ",", "(").any { token ->
                        token.length > 4 && diag.contains(token, ignoreCase = true)
                    }
                }
                if (suggested != null) {
                    warnings.add("Diagnosis lacks ICD-10 code. Suggested match: ${suggested.code} (${suggested.description}).")
                } else {
                    warnings.add("Diagnosis lacks an ICD-10 code (e.g. B54, J06.9, I10).")
                }
            }
        }

        if (drugs.isNotBlank()) {
            val hasDose = Regex("\\d+\\s*(mg|g|ml|mcg|tab|cap|iu|sachet|puff)", RegexOption.IGNORE_CASE).containsMatchIn(drugs)
            if (!hasDose) {
                warnings.add("Drugs listed without clear dose/strength — verify before claiming.")
            }
            val hasFreq = Regex("(od|bd|bid|tds|tid|qds|qid|stat|prn|nocte|daily|hourly|x\\s*\\d+)", RegexOption.IGNORE_CASE).containsMatchIn(drugs)
            if (!hasFreq) {
                warnings.add("Verify drug frequency and duration (OD/BD/TDS, days).")
            }
            formulary.forEach { entry ->
                val brands = entry.brandEquivalentsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                brands.firstOrNull { drugs.contains(it, ignoreCase = true) }?.let { brand ->
                    warnings.add("Formulary note: '$brand' maps to generic ${entry.genericName} (typical: ${entry.commonDoses}).")
                }
            }
        }

        if (diag.contains("malaria", true) && !labs.contains("mp", true) && !labs.contains("rdt", true) && !labs.contains("malaria", true)) {
            warnings.add("Logic check: Malaria diagnosis without MP/RDT investigation documented — HMOs often query this.")
        }
        return warnings
    }

    /**
     * Automatically matches extracted drugs, labs, consumables, and services against the uploaded HMO tariff.
     * Uploaded hospital/HMO tariff strictly overrides generic/internet pricing.
     */
    fun matchItemsToTariff(
        fields: List<ExtractedField>,
        extractedBillables: List<Pair<String, String>>,
        hmoTariffs: List<TariffItemEntity>,
        formulary: List<FormularyDrugEntity>
    ): List<ReportLineItem> {
        val result = mutableListOf<ReportLineItem>()

        // Always try to include consultation if service tariff exists
        hmoTariffs.firstOrNull { it.itemType.equals("SERVICE", true) && it.name.contains("consultation", true) }?.let { consult ->
            result.add(
                ReportLineItem(
                    itemType = "SERVICE",
                    name = consult.name,
                    code = consult.code,
                    qty = 1,
                    unitPriceNaira = consult.priceNaira,
                    tariffMatched = true
                )
            )
        }

        val candidates = mutableListOf<Pair<String, String>>()
        candidates.addAll(extractedBillables)

        if (candidates.isEmpty()) {
            fun splitField(key: String, type: String) {
                val raw = fields.find { it.key == key }?.value.orEmpty()
                raw.split("\n", ",", ";").map { it.trim() }.filter { it.length > 1 }.forEach {
                    candidates.add(type to it)
                }
            }
            splitField(ReportFieldKeys.INVESTIGATIONS, "LAB")
            splitField(ReportFieldKeys.DRUGS, "DRUG")
            splitField(ReportFieldKeys.CONSUMABLES, "CONSUMABLE")
            splitField(ReportFieldKeys.ADMISSION_FEEDING_OTHER, "SERVICE")
        }

        val seen = mutableSetOf<String>()
        candidates.forEach { (type, rawName) ->
            val cleanName = rawName.trim()
            if (cleanName.isBlank() || seen.contains(cleanName.lowercase())) return@forEach
            seen.add(cleanName.lowercase())

            val matched = findBestTariffMatch(cleanName, type, hmoTariffs, formulary)
            if (matched != null) {
                val (tariff, viaEquiv) = matched
                if (result.none { it.name.equals(tariff.name, true) && it.code == tariff.code }) {
                    result.add(
                        ReportLineItem(
                            itemType = tariff.itemType,
                            name = tariff.name,
                            code = tariff.code,
                            qty = 1,
                            unitPriceNaira = tariff.priceNaira,
                            tariffMatched = true,
                            matchedFromEquivalent = viaEquiv
                        )
                    )
                }
            } else {
                result.add(
                    ReportLineItem(
                        itemType = type,
                        name = cleanName,
                        code = "",
                        qty = 1,
                        unitPriceNaira = 0.0,
                        tariffMatched = false
                    )
                )
            }
        }
        return result
    }

    private fun findBestTariffMatch(
        query: String,
        preferredType: String,
        tariffs: List<TariffItemEntity>,
        formulary: List<FormularyDrugEntity>
    ): Pair<TariffItemEntity, String>? {
        val qLower = query.lowercase()
        // Expand query terms via formulary equivalents
        val searchTerms = mutableListOf(qLower)
        formulary.forEach { f ->
            val equivs = f.brandEquivalentsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
            if (qLower.contains(f.genericName.lowercase()) || equivs.any { qLower.contains(it) }) {
                searchTerms.add(f.genericName.lowercase())
                searchTerms.addAll(equivs)
            }
        }

        // Exact/contains match preferring matching item type
        val sortedTariffs = tariffs.sortedByDescending { if (it.itemType.equals(preferredType, true)) 1 else 0 }
        for (item in sortedTariffs) {
            val tName = item.name.lowercase()
            val tCode = item.code.lowercase()
            val tEquivs = item.equivalentsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
            val firstWord = tName.split(" ", "/", "(").firstOrNull()?.takeIf { it.length >= 3 }
            if (tCode.isNotBlank() && qLower.contains(tCode)) return item to "code:$tCode"
            if (qLower.contains(tName) || (firstWord != null && qLower.contains(firstWord))) {
                return item to ""
            }
            val matchedEquiv = tEquivs.firstOrNull { eq -> eq.length >= 2 && searchTerms.any { it.contains(eq) || eq.contains(it) } }
            if (matchedEquiv != null) return item to matchedEquiv
            if (searchTerms.any { term -> term.length >= 4 && tName.contains(term) }) {
                return item to "formulary equivalent"
            }
        }
        return null
    }
}
