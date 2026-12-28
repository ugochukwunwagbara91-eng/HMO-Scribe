package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class ConfidenceLevel(val label: String) {
    HIGH("High"),
    MEDIUM("Check"),
    LOW("Confirm");

    companion object {
        fun fromString(raw: String?): ConfidenceLevel = when (raw?.uppercase()?.trim()) {
            "HIGH", "GREEN" -> HIGH
            "MEDIUM", "YELLOW", "MED" -> MEDIUM
            else -> LOW
        }
    }
}

data class CapturedPage(
    val id: String,
    val uriOrPath: String,
    val label: String = "Doctor Note", // Doctor Note, Prescription, Lab Request, HMO Card, PDF
    val isPdf: Boolean = false
)

/**
 * Exact ordered report fields required by HMO Scribe.
 */
object ReportFieldKeys {
    const val HOSPITAL_NAME = "hospital_name"
    const val PROVIDER_CODE = "provider_code"
    const val HMO_NAME = "hmo_name"
    const val ENROLLEE_NAME = "enrollee_name"
    const val ENROLLEE_ID = "enrollee_id"
    const val PLAN = "plan"
    const val VISIT_DATE_TIME = "visit_date_time"
    const val PRESENTING_COMPLAINT = "presenting_complaint"
    const val EXAMINATION_VITALS = "examination_vitals"
    const val DIAGNOSIS_ICD10 = "diagnosis_icd10"
    const val INVESTIGATIONS = "investigations"
    const val TREATMENT_PLAN = "treatment_plan"
    const val DRUGS = "drugs"
    const val CONSUMABLES = "consumables"
    const val ADMISSION_FEEDING_OTHER = "admission_feeding_other"

    val orderedDefinitions = listOf(
        HOSPITAL_NAME to "Hospital Name",
        PROVIDER_CODE to "Provider Code",
        HMO_NAME to "HMO Name",
        ENROLLEE_NAME to "Enrollee Name",
        ENROLLEE_ID to "Enrollee ID Number",
        PLAN to "Plan",
        VISIT_DATE_TIME to "Visit Date & Time",
        PRESENTING_COMPLAINT to "Presenting Complaint / History",
        EXAMINATION_VITALS to "Examination / Vitals",
        DIAGNOSIS_ICD10 to "Diagnosis with ICD-10 Code",
        INVESTIGATIONS to "Investigations",
        TREATMENT_PLAN to "Treatment Plan",
        DRUGS to "Drugs (Dose / Frequency / Duration)",
        CONSUMABLES to "Consumables",
        ADMISSION_FEEDING_OTHER to "Admission / Feeding / Other Services"
    )
}

data class ExtractedField(
    val key: String,
    val label: String,
    val value: String,
    val originalAiValue: String = value,
    val confidence: ConfidenceLevel = ConfidenceLevel.MEDIUM,
    val candidates: List<String> = emptyList(),
    val confirmed: Boolean = false,
    val note: String = ""
) {
    val requiresConfirmation: Boolean
        get() = confidence == ConfidenceLevel.LOW && !confirmed
}

data class ReportLineItem(
    val itemType: String, // DRUG, LAB, CONSUMABLE, SERVICE
    val name: String,
    val code: String = "",
    val qty: Int = 1,
    val unitPriceNaira: Double = 0.0,
    val tariffMatched: Boolean = false,
    val matchedFromEquivalent: String = ""
) {
    val totalNaira: Double get() = qty * unitPriceNaira
}

data class InterpretationResult(
    val pass1RawTranscription: String,
    val pass2ExpandedText: String,
    val pass3Fields: List<ExtractedField>,
    val pass4ValidationWarnings: List<String>,
    val matchedItems: List<ReportLineItem>,
    val usedOnlineGrounding: Boolean = false,
    val groundingNote: String = ""
)

object EncounterJsonCodec {
    fun encodeFields(fields: List<ExtractedField>): String {
        val arr = JSONArray()
        fields.forEach { f ->
            val obj = JSONObject().apply {
                put("key", f.key)
                put("label", f.label)
                put("value", f.value)
                put("originalAiValue", f.originalAiValue)
                put("confidence", f.confidence.name)
                put("candidates", JSONArray(f.candidates))
                put("confirmed", f.confirmed)
                put("note", f.note)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeFields(json: String): List<ExtractedField> {
        if (json.isBlank()) return defaultEmptyFields("", "", "")
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val candArr = obj.optJSONArray("candidates") ?: JSONArray()
                val candidates = (0 until candArr.length()).mapNotNull { candArr.optString(it).takeIf { s -> s.isNotBlank() } }
                ExtractedField(
                    key = obj.optString("key"),
                    label = obj.optString("label"),
                    value = obj.optString("value"),
                    originalAiValue = obj.optString("originalAiValue", obj.optString("value")),
                    confidence = ConfidenceLevel.fromString(obj.optString("confidence")),
                    candidates = candidates,
                    confirmed = obj.optBoolean("confirmed", false),
                    note = obj.optString("note")
                )
            }
        } catch (_: Exception) {
            defaultEmptyFields("", "", "")
        }
    }

    fun encodeItems(items: List<ReportLineItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("itemType", item.itemType)
                put("name", item.name)
                put("code", item.code)
                put("qty", item.qty)
                put("unitPriceNaira", item.unitPriceNaira)
                put("tariffMatched", item.tariffMatched)
                put("matchedFromEquivalent", item.matchedFromEquivalent)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeItems(json: String): List<ReportLineItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                ReportLineItem(
                    itemType = obj.optString("itemType", "SERVICE"),
                    name = obj.optString("name"),
                    code = obj.optString("code"),
                    qty = obj.optInt("qty", 1).coerceAtLeast(1),
                    unitPriceNaira = obj.optDouble("unitPriceNaira", 0.0),
                    tariffMatched = obj.optBoolean("tariffMatched", false),
                    matchedFromEquivalent = obj.optString("matchedFromEquivalent")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeStrings(list: List<String>): String = JSONArray(list).toString()

    fun decodeStrings(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun defaultEmptyFields(hospitalName: String, providerCode: String, visitDateTime: String): List<ExtractedField> {
        return ReportFieldKeys.orderedDefinitions.map { (key, label) ->
            when (key) {
                ReportFieldKeys.HOSPITAL_NAME -> ExtractedField(key, label, hospitalName, confidence = if (hospitalName.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.LOW, confirmed = hospitalName.isNotBlank())
                ReportFieldKeys.PROVIDER_CODE -> ExtractedField(key, label, providerCode, confidence = if (providerCode.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM, confirmed = providerCode.isNotBlank())
                ReportFieldKeys.VISIT_DATE_TIME -> ExtractedField(key, label, visitDateTime, confidence = ConfidenceLevel.HIGH, confirmed = true)
                else -> ExtractedField(key, label, "", confidence = ConfidenceLevel.MEDIUM, confirmed = false)
            }
        }
    }
}
