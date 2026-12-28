package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HmoScribeApp
import com.example.data.local.AppSettings
import com.example.data.local.ClaimEntity
import com.example.data.local.CorrectionEntity
import com.example.data.local.EncounterEntity
import com.example.data.local.HmoEntity
import com.example.data.local.Icd10Entity
import com.example.data.local.TariffItemEntity
import com.example.data.model.CapturedPage
import com.example.data.model.ConfidenceLevel
import com.example.data.model.EncounterJsonCodec
import com.example.data.model.ExtractedField
import com.example.data.model.ReportFieldKeys
import com.example.data.model.ReportLineItem
import com.example.data.repository.ClaimsSummary
import com.example.engine.ImageProcessor
import com.example.engine.PdfAndCsvEngine
import com.example.engine.ReminderHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface InterpretationUiState {
    data object Idle : InterpretationUiState
    data class Running(val stepText: String) : InterpretationUiState
    data class Error(val message: String) : InterpretationUiState
    data class Completed(val encounterId: Long) : InterpretationUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HmoScribeApp
    private val repo = app.container.repository
    private val prefs = app.container.preferences
    private val engine = app.container.handwritingEngine

    val settings: StateFlow<AppSettings> = prefs.settingsFlow
    val hmos: StateFlow<List<HmoEntity>> = repo.hmos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tariffs: StateFlow<List<TariffItemEntity>> = repo.tariffs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val icd10Codes: StateFlow<List<Icd10Entity>> = repo.icd10Codes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val corrections: StateFlow<List<CorrectionEntity>> = repo.corrections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val handwritingProfiles: StateFlow<List<String>> = repo.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val encounters: StateFlow<List<EncounterEntity>> = repo.encounters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val claims: StateFlow<List<ClaimEntity>> = repo.claims
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val claimsSummary: StateFlow<ClaimsSummary> = claims
        .map { repo.computeClaimsSummary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ClaimsSummary())

    // PIN Lock state
    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    // Active Capture Queue
    private val _capturedPages = MutableStateFlow<List<CapturedPage>>(emptyList())
    val capturedPages: StateFlow<List<CapturedPage>> = _capturedPages.asStateFlow()

    private val _selectedProfile = MutableStateFlow("Default")
    val selectedProfile: StateFlow<String> = _selectedProfile.asStateFlow()

    private val _selectedHmoHint = MutableStateFlow("")
    val selectedHmoHint: StateFlow<String> = _selectedHmoHint.asStateFlow()

    private val _manualNoteInput = MutableStateFlow("")
    val manualNoteInput: StateFlow<String> = _manualNoteInput.asStateFlow()

    private val _interpretationState = MutableStateFlow<InterpretationUiState>(InterpretationUiState.Idle)
    val interpretationState: StateFlow<InterpretationUiState> = _interpretationState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    // Search results
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _searchEncounters = MutableStateFlow<List<EncounterEntity>>(emptyList())
    val searchEncounters: StateFlow<List<EncounterEntity>> = _searchEncounters.asStateFlow()
    private val _searchClaims = MutableStateFlow<List<ClaimEntity>>(emptyList())
    val searchClaims: StateFlow<List<ClaimEntity>> = _searchClaims.asStateFlow()
    private val _searchTariffs = MutableStateFlow<List<TariffItemEntity>>(emptyList())
    val searchTariffs: StateFlow<List<TariffItemEntity>> = _searchTariffs.asStateFlow()

    // PIN actions
    fun setupPin(pin: String) {
        prefs.setPin(pin)
        _isUnlocked.value = true
    }

    fun verifyPin(pin: String): Boolean {
        val ok = prefs.verifyPin(pin)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun lockApp() {
        _isUnlocked.value = false
    }

    fun changePin(newPin: String) {
        prefs.setPin(newPin)
        postMessage("App PIN updated.")
    }

    // Toast helper
    fun postMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    // Capture queue helpers
    fun setSelectedProfile(profile: String) {
        _selectedProfile.value = profile
    }

    fun setSelectedHmoHint(hmo: String) {
        _selectedHmoHint.value = hmo
    }

    fun setManualNoteInput(text: String) {
        _manualNoteInput.value = text
    }

    fun addCapturedFile(path: String, label: String, isPdf: Boolean = false) {
        val page = CapturedPage(
            id = UUID.randomUUID().toString().take(8),
            uriOrPath = path,
            label = label,
            isPdf = isPdf
        )
        _capturedPages.value = _capturedPages.value + page
    }

    fun importGalleryUri(uri: Uri, label: String) {
        viewModelScope.launch {
            runCatching {
                val file = ImageProcessor.copyUriToAppStorage(app, uri, "jpg")
                addCapturedFile(file.absolutePath, label, isPdf = false)
            }.onFailure {
                postMessage("Failed to import image: ${it.message}")
            }
        }
    }

    fun importPdfUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val file = ImageProcessor.copyUriToAppStorage(app, uri, "pdf")
                addCapturedFile(file.absolutePath, "PDF Document", isPdf = true)
            }.onFailure {
                postMessage("Failed to import PDF: ${it.message}")
            }
        }
    }

    fun updatePageLabel(pageId: String, newLabel: String) {
        _capturedPages.value = _capturedPages.value.map {
            if (it.id == pageId) it.copy(label = newLabel) else it
        }
    }

    fun removePage(pageId: String) {
        _capturedPages.value = _capturedPages.value.filterNot { it.id == pageId }
    }

    fun rotatePage(pageId: String, degrees: Float = 90f, onDone: () -> Unit = {}) {
        val page = _capturedPages.value.find { it.id == pageId } ?: return
        if (page.isPdf) return
        viewModelScope.launch {
            ImageProcessor.rotateImageFile(page.uriOrPath, degrees)
            // Bump id to force Coil reload of edited file
            _capturedPages.value = _capturedPages.value.map {
                if (it.id == pageId) it.copy(id = UUID.randomUUID().toString().take(8)) else it
            }
            onDone()
        }
    }

    fun enhancePage(pageId: String, onDone: () -> Unit = {}) {
        val page = _capturedPages.value.find { it.id == pageId } ?: return
        if (page.isPdf) return
        viewModelScope.launch {
            ImageProcessor.enhanceDocumentContrast(page.uriOrPath)
            _capturedPages.value = _capturedPages.value.map {
                if (it.id == pageId) it.copy(id = UUID.randomUUID().toString().take(8)) else it
            }
            postMessage("Enhanced ink contrast & clarity.")
            onDone()
        }
    }

    fun cropPageMargins(pageId: String, onDone: () -> Unit = {}) {
        val page = _capturedPages.value.find { it.id == pageId } ?: return
        if (page.isPdf) return
        viewModelScope.launch {
            ImageProcessor.cropMargins(page.uriOrPath, 0.08f, 0.08f, 0.08f, 0.08f)
            _capturedPages.value = _capturedPages.value.map {
                if (it.id == pageId) it.copy(id = UUID.randomUUID().toString().take(8)) else it
            }
            postMessage("Cropped page borders.")
            onDone()
        }
    }

    fun clearCaptureQueue() {
        _capturedPages.value = emptyList()
        _manualNoteInput.value = ""
        _interpretationState.value = InterpretationUiState.Idle
    }

    fun resetInterpretationState() {
        _interpretationState.value = InterpretationUiState.Idle
    }

    /**
     * Triggers the 4-pass handwriting interpreter immediately after capture or typed/voice submission.
     */
    fun runInterpretation() {
        val pages = _capturedPages.value
        val note = _manualNoteInput.value.trim()
        if (pages.isEmpty() && note.isBlank()) {
            postMessage("Capture a page or enter typed/voice notes first.")
            return
        }
        viewModelScope.launch {
            val s = prefs.settingsFlow.value
            val apiKey = prefs.getApiKey()
            val profile = _selectedProfile.value.trim().ifBlank { "Default" }
            val hmoHint = _selectedHmoHint.value.trim()
            val nowText = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())

            _interpretationState.value = InterpretationUiState.Running(
                if (apiKey.isNotBlank()) "Pass 1–4: Reading handwriting & validating logic…"
                else "Parsing text locally (add Gemini key for photo OCR)…"
            )

            val learned = repo.getCorrectionsForProfile(profile)
            val icd = repo.getAllIcd10()
            val form = repo.getAllFormulary()
            val hmoTariffs = repo.getTariffsForHmoWithFallback(hmoHint)

            val result = engine.interpretEncounter(
                apiKey = apiKey,
                model = s.geminiModel,
                pages = pages,
                manualTextInput = note,
                hospitalName = s.hospitalName,
                providerCode = s.providerCode,
                defaultHmoName = hmoHint,
                visitDateTime = nowText,
                learnedCorrections = learned,
                icd10Catalog = icd,
                formulary = form,
                hmoTariffs = hmoTariffs,
                enableOnlineGrounding = s.enableOnlineGrounding
            )

            result.onSuccess { res ->
                val encId = repo.createEncounterFromResult(
                    imagePaths = pages.map { it.uriOrPath },
                    handwritingProfile = profile,
                    result = res,
                    signOffName = s.lastSignOffName,
                    signOffDesignation = s.lastSignOffDesignation,
                    hospitalName = s.hospitalName,
                    providerCode = s.providerCode
                )
                _capturedPages.value = emptyList()
                _manualNoteInput.value = ""
                _interpretationState.value = InterpretationUiState.Completed(encId)
            }.onFailure { err ->
                _interpretationState.value = InterpretationUiState.Error(
                    err.message ?: "Unable to interpret note. Check your Gemini API key and network."
                )
            }
        }
    }

    /**
     * Allows starting a blank manual encounter directly into Confirm Reading without camera/AI.
     */
    fun createBlankEncounter(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val s = prefs.settingsFlow.value
            val nowText = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
            val res = com.example.data.model.InterpretationResult(
                pass1RawTranscription = "",
                pass2ExpandedText = "",
                pass3Fields = EncounterJsonCodec.defaultEmptyFields(s.hospitalName, s.providerCode, nowText),
                pass4ValidationWarnings = listOf("Manual encounter — confirm red fields before generating report."),
                matchedItems = emptyList()
            )
            val id = repo.createEncounterFromResult(
                imagePaths = emptyList(),
                handwritingProfile = _selectedProfile.value.ifBlank { "Default" },
                result = res,
                signOffName = s.lastSignOffName,
                signOffDesignation = s.lastSignOffDesignation,
                hospitalName = s.hospitalName,
                providerCode = s.providerCode
            )
            onCreated(id)
        }
    }

    // Confirm Reading actions
    fun observeEncounter(id: Long) = repo.observeEncounter(id)

    fun saveEncounterFieldConfirmation(
        encounter: EncounterEntity,
        updatedFields: List<ExtractedField>,
        learnFromField: ExtractedField? = null,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (learnFromField != null &&
                learnFromField.originalAiValue.isNotBlank() &&
                !learnFromField.originalAiValue.equals(learnFromField.value, ignoreCase = true)
            ) {
                repo.learnCorrection(
                    profileName = encounter.handwritingProfile,
                    originalWord = learnFromField.originalAiValue,
                    correctedWord = learnFromField.value,
                    fieldType = learnFromField.key
                )
            }
            val anyUnconfirmedRed = updatedFields.any { it.confidence == ConfidenceLevel.LOW && !it.confirmed }
            repo.updateEncounterFields(
                encounterId = encounter.id,
                fields = updatedFields,
                status = if (anyUnconfirmedRed) "DRAFT" else "CONFIRMED"
            )
            // Re-match tariffs automatically if HMO or drugs/labs changed
            val hmoName = updatedFields.find { it.key == ReportFieldKeys.HMO_NAME }?.value.orEmpty()
            val tariffs = repo.getTariffsForHmoWithFallback(hmoName)
            val form = repo.getAllFormulary()
            val currentItems = EncounterJsonCodec.decodeItems(encounter.reportItemsJson)
            if (currentItems.isEmpty()) {
                val matched = engine.matchItemsToTariff(updatedFields, emptyList(), tariffs, form)
                repo.updateEncounterReport(
                    encounterId = encounter.id,
                    items = matched,
                    signOffName = encounter.signOffName,
                    signOffDesignation = encounter.signOffDesignation,
                    paCode = encounter.paCode
                )
            }
            onSaved()
        }
    }

    fun deleteEncounter(encounter: EncounterEntity) {
        viewModelScope.launch { repo.deleteEncounter(encounter) }
    }

    // Report Preview & Tariff matching actions
    fun saveReportAndSyncClaim(
        encounter: EncounterEntity,
        items: List<ReportLineItem>,
        signOffName: String,
        signOffDesignation: String,
        paCode: String,
        pdfPath: String? = null,
        syncToClaims: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            prefs.updateLastSignOff(signOffName, signOffDesignation)
            val total = items.sumOf { it.totalNaira }
            repo.updateEncounterReport(
                encounterId = encounter.id,
                items = items,
                signOffName = signOffName,
                signOffDesignation = signOffDesignation,
                paCode = paCode,
                pdfPath = pdfPath
            )
            if (syncToClaims) {
                val refreshed = repo.getEncounterById(encounter.id) ?: encounter
                repo.upsertClaimFromEncounter(refreshed, paCode, total)
                postMessage("Report saved & logged in Claims Ledger.")
            }
            onDone()
        }
    }

    suspend fun getTariffsForHmo(hmoName: String): List<TariffItemEntity> =
        repo.getTariffsForHmoWithFallback(hmoName)

    fun exportReportPdf(
        encounter: EncounterEntity,
        fields: List<ExtractedField>,
        items: List<ReportLineItem>,
        signOffName: String,
        signOffDesignation: String,
        onReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            val s = prefs.settingsFlow.value
            val hosp = fields.find { it.key == ReportFieldKeys.HOSPITAL_NAME }?.value?.ifBlank { s.hospitalName } ?: s.hospitalName
            val prov = fields.find { it.key == ReportFieldKeys.PROVIDER_CODE }?.value?.ifBlank { s.providerCode } ?: s.providerCode
            val total = items.sumOf { it.totalNaira }
            val pdf = PdfAndCsvEngine.generateReportPdf(
                context = app,
                hospitalName = hosp,
                providerCode = prov,
                hospitalAddress = s.hospitalAddress,
                fields = fields,
                items = items,
                totalClaimNaira = total,
                signOffName = signOffName,
                signOffDesignation = signOffDesignation
            )
            repo.updateEncounterReport(
                encounterId = encounter.id,
                items = items,
                signOffName = signOffName,
                signOffDesignation = signOffDesignation,
                paCode = encounter.paCode,
                pdfPath = pdf.absolutePath
            )
            onReady(pdf)
        }
    }

    // Claims actions
    fun saveClaim(claim: ClaimEntity) {
        viewModelScope.launch {
            if (claim.id == 0L) repo.saveClaim(claim) else repo.updateClaim(claim)
            postMessage("Claim saved.")
        }
    }

    fun recordClaimPayment(claim: ClaimEntity, amountPaidTotal: Double, datePaid: String) {
        viewModelScope.launch {
            val status = when {
                amountPaidTotal >= claim.amountClaimed && claim.amountClaimed > 0 -> "Paid"
                amountPaidTotal > 0 -> "Part-Paid"
                else -> claim.status
            }
            repo.updateClaim(claim.copy(amountPaid = amountPaidTotal, datePaid = datePaid, status = status))
            postMessage("Payment recorded — status: $status")
        }
    }

    fun deleteClaim(claim: ClaimEntity) {
        viewModelScope.launch { repo.deleteClaim(claim) }
    }

    // HMO actions
    fun saveHmo(hmo: HmoEntity) {
        viewModelScope.launch {
            repo.saveHmo(hmo)
            postMessage("HMO saved: ${hmo.name}")
        }
    }

    fun deleteHmo(hmo: HmoEntity) {
        viewModelScope.launch { repo.deleteHmo(hmo) }
    }

    // Tariff actions
    fun saveTariffItem(item: TariffItemEntity) {
        viewModelScope.launch {
            repo.saveTariffItem(item)
            postMessage("Tariff item saved.")
        }
    }

    fun deleteTariffItem(item: TariffItemEntity) {
        viewModelScope.launch { repo.deleteTariffItem(item) }
    }

    fun importTariffCsv(uri: Uri, hmoName: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            runCatching {
                val parsed = PdfAndCsvEngine.parseTariffCsv(app, uri, hmoName)
                if (parsed.isEmpty()) {
                    postMessage("No valid tariff rows found in CSV.")
                    return@launch
                }
                if (replaceExisting) repo.clearTariffsForHmo(hmoName)
                repo.saveTariffBatch(parsed)
                postMessage("Imported ${parsed.size} tariff items for $hmoName.")
            }.onFailure {
                postMessage("CSV import error: ${it.message}")
            }
        }
    }

    // Search
    fun performSearch(query: String) {
        _searchQuery.value = query
        viewModelScope.launch {
            val (enc, clm, tar) = repo.searchAll(query)
            _searchEncounters.value = enc
            _searchClaims.value = clm
            _searchTariffs.value = tar
        }
    }

    // Settings actions
    fun saveApiKey(key: String) {
        prefs.saveApiKey(key)
        _apiTestStatus.value = null
        postMessage(if (key.isBlank()) "API key removed." else "Gemini API key encrypted & saved on device.")
    }

    fun getApiKeyMaskedPreview(): String {
        val k = prefs.getApiKey()
        if (k.isBlank()) return ""
        return if (k.length <= 8) "••••••••" else "${k.take(4)}••••••••${k.takeLast(4)}"
    }

    fun testSavedApiKey() {
        viewModelScope.launch {
            val key = prefs.getApiKey()
            val model = prefs.settingsFlow.value.geminiModel
            _apiTestStatus.value = "Testing connection…"
            val res = engine.testApiKey(key, model)
            _apiTestStatus.value = res.fold(
                onSuccess = { "✓ $it" },
                onFailure = { "✗ ${it.message}" }
            )
        }
    }

    fun saveHospitalProfile(name: String, providerCode: String, address: String) {
        prefs.updateHospitalProfile(name, providerCode, address)
        postMessage("Hospital profile updated.")
    }

    fun saveSignOffDefaults(name: String, designation: String) {
        prefs.updateLastSignOff(name, designation)
        postMessage("Default report sign-off saved.")
    }

    fun saveReminderSettings(enabled: Boolean, hour: Int, minute: Int) {
        prefs.updateReminderSettings(enabled, hour, minute)
        if (enabled) ReminderHelper.scheduleDailyReminders(app, hour, minute)
        else ReminderHelper.cancelReminders(app)
        postMessage(if (enabled) "Reminders set for %02d:%02d daily.".format(hour, minute) else "Reminders paused.")
    }

    fun sendTestReminderNotification() {
        ReminderHelper.postNotification(
            app,
            1099,
            "HMO Scribe Reminder Check",
            "Month-end notifications active (25th prepare, 28th submit, 1st check, payment due & weekly follow-up)."
        )
    }

    fun toggleGrounding(enabled: Boolean) = prefs.updateGroundingEnabled(enabled)
    fun updateGeminiModel(model: String) = prefs.updateGeminiModel(model)
    fun toggleDarkMode(enabled: Boolean) = prefs.updateDarkMode(enabled)
    fun deleteCorrection(c: CorrectionEntity) {
        viewModelScope.launch { repo.deleteCorrection(c) }
    }
}
