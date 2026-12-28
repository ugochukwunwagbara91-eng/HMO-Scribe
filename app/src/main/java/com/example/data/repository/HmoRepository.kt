package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.ClaimEntity
import com.example.data.local.CorrectionEntity
import com.example.data.local.EncounterEntity
import com.example.data.local.FormularyDrugEntity
import com.example.data.local.HmoEntity
import com.example.data.local.Icd10Entity
import com.example.data.local.TariffItemEntity
import com.example.data.model.EncounterJsonCodec
import com.example.data.model.ExtractedField
import com.example.data.model.InterpretationResult
import com.example.data.model.ReportFieldKeys
import com.example.data.model.ReportLineItem
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ClaimsSummary(
    val totalClaimed: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalOutstanding: Double = 0.0,
    val overdueCount: Int = 0,
    val missingPaCount: Int = 0,
    val byHmo: List<HmoClaimBreakdown> = emptyList(),
    val byMonth: List<MonthClaimBreakdown> = emptyList(),
    val oldestUnpaid: ClaimEntity? = null
)

data class HmoClaimBreakdown(
    val hmoName: String,
    val claimed: Double,
    val paid: Double,
    val outstanding: Double,
    val count: Int
)

data class MonthClaimBreakdown(
    val monthKey: String,
    val claimed: Double,
    val paid: Double,
    val outstanding: Double
)

class HmoRepository(private val db: AppDatabase) {

    val hmos: Flow<List<HmoEntity>> = db.hmoDao().observeAll()
    val tariffs: Flow<List<TariffItemEntity>> = db.tariffDao().observeAll()
    val icd10Codes: Flow<List<Icd10Entity>> = db.referenceDao().observeIcd10()
    val formulary: Flow<List<FormularyDrugEntity>> = db.referenceDao().observeFormulary()
    val corrections: Flow<List<CorrectionEntity>> = db.correctionDao().observeAll()
    val profiles: Flow<List<String>> = db.correctionDao().observeProfiles()
    val encounters: Flow<List<EncounterEntity>> = db.encounterDao().observeAll()
    val claims: Flow<List<ClaimEntity>> = db.claimDao().observeAllOldestUnpaidFirst()

    suspend fun ensureSeeded() = db.ensureSeeded()

    suspend fun getAllIcd10(): List<Icd10Entity> = db.referenceDao().getAllIcd10()
    suspend fun getAllFormulary(): List<FormularyDrugEntity> = db.referenceDao().getAllFormulary()

    suspend fun getTariffsForHmoWithFallback(hmoName: String): List<TariffItemEntity> {
        val specific = if (hmoName.isNotBlank()) db.tariffDao().getByHmo(hmoName) else emptyList()
        return if (specific.isNotEmpty()) specific else db.tariffDao().getByHmo("Default Sample")
    }

    suspend fun saveHmo(hmo: HmoEntity): Long = db.hmoDao().insert(hmo)
    suspend fun deleteHmo(hmo: HmoEntity) = db.hmoDao().delete(hmo)

    suspend fun saveTariffItem(item: TariffItemEntity): Long = db.tariffDao().insert(item)
    suspend fun saveTariffBatch(items: List<TariffItemEntity>) = db.tariffDao().insertAll(items)
    suspend fun deleteTariffItem(item: TariffItemEntity) = db.tariffDao().delete(item)
    suspend fun clearTariffsForHmo(hmoName: String) = db.tariffDao().deleteByHmo(hmoName)

    suspend fun getCorrectionsForProfile(profileName: String): List<CorrectionEntity> =
        db.correctionDao().getByProfile(profileName.ifBlank { "Default" })

    suspend fun learnCorrection(profileName: String, originalWord: String, correctedWord: String, fieldType: String) {
        val cleanOrig = originalWord.trim()
        val cleanCorr = correctedWord.trim()
        if (cleanOrig.isBlank() || cleanCorr.isBlank() || cleanOrig.equals(cleanCorr, ignoreCase = true)) return
        val prof = profileName.trim().ifBlank { "Default" }
        val existing = db.correctionDao().find(prof, cleanOrig)
        if (existing != null) {
            db.correctionDao().insert(
                existing.copy(correctedWord = cleanCorr, usageCount = existing.usageCount + 1, updatedAt = System.currentTimeMillis())
            )
        } else {
            db.correctionDao().insert(
                CorrectionEntity(
                    profileName = prof,
                    originalWord = cleanOrig,
                    correctedWord = cleanCorr,
                    fieldType = fieldType
                )
            )
        }
    }

    suspend fun deleteCorrection(correction: CorrectionEntity) = db.correctionDao().delete(correction)

    suspend fun createEncounterFromResult(
        imagePaths: List<String>,
        handwritingProfile: String,
        result: InterpretationResult,
        signOffName: String,
        signOffDesignation: String,
        hospitalName: String,
        providerCode: String
    ): Long {
        val now = Date()
        val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US).format(now)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val total = result.matchedItems.sumOf { it.totalNaira }

        fun getVal(key: String) = result.pass3Fields.find { it.key == key }?.value.orEmpty()
        val hmoName = getVal(ReportFieldKeys.HMO_NAME)
        val entity = EncounterEntity(
            timestampMillis = now.time,
            visitDateText = dateFmt,
            visitTimeText = timeFmt,
            hospitalName = getVal(ReportFieldKeys.HOSPITAL_NAME).ifBlank { hospitalName },
            providerCode = getVal(ReportFieldKeys.PROVIDER_CODE).ifBlank { providerCode },
            hmoName = hmoName,
            enrolleeName = getVal(ReportFieldKeys.ENROLLEE_NAME),
            enrolleeId = getVal(ReportFieldKeys.ENROLLEE_ID),
            plan = getVal(ReportFieldKeys.PLAN),
            diagnosisSummary = getVal(ReportFieldKeys.DIAGNOSIS_ICD10),
            handwritingProfile = handwritingProfile.ifBlank { "Default" },
            imagePathsJson = EncounterJsonCodec.encodeStrings(imagePaths),
            rawTranscription = result.pass1RawTranscription,
            expandedText = result.pass2ExpandedText,
            validationNotesJson = EncounterJsonCodec.encodeStrings(result.pass4ValidationWarnings),
            fieldsJson = EncounterJsonCodec.encodeFields(result.pass3Fields),
            reportItemsJson = EncounterJsonCodec.encodeItems(result.matchedItems),
            totalClaimNaira = total,
            signOffName = signOffName,
            signOffDesignation = signOffDesignation,
            status = "DRAFT",
            usedOnlineGrounding = result.usedOnlineGrounding,
            groundingNote = result.groundingNote
        )
        return db.encounterDao().insert(entity)
    }

    suspend fun getEncounterById(id: Long): EncounterEntity? = db.encounterDao().getById(id)
    fun observeEncounter(id: Long): Flow<EncounterEntity?> = db.encounterDao().observeById(id)

    suspend fun updateEncounterFields(
        encounterId: Long,
        fields: List<ExtractedField>,
        status: String? = null
    ) {
        val current = db.encounterDao().getById(encounterId) ?: return
        fun getVal(key: String) = fields.find { it.key == key }?.value.orEmpty()
        db.encounterDao().update(
            current.copy(
                hospitalName = getVal(ReportFieldKeys.HOSPITAL_NAME).ifBlank { current.hospitalName },
                providerCode = getVal(ReportFieldKeys.PROVIDER_CODE).ifBlank { current.providerCode },
                hmoName = getVal(ReportFieldKeys.HMO_NAME).ifBlank { current.hmoName },
                enrolleeName = getVal(ReportFieldKeys.ENROLLEE_NAME),
                enrolleeId = getVal(ReportFieldKeys.ENROLLEE_ID),
                plan = getVal(ReportFieldKeys.PLAN),
                diagnosisSummary = getVal(ReportFieldKeys.DIAGNOSIS_ICD10),
                fieldsJson = EncounterJsonCodec.encodeFields(fields),
                status = status ?: current.status
            )
        )
    }

    suspend fun updateEncounterReport(
        encounterId: Long,
        items: List<ReportLineItem>,
        signOffName: String,
        signOffDesignation: String,
        paCode: String,
        pdfPath: String? = null
    ) {
        val current = db.encounterDao().getById(encounterId) ?: return
        val total = items.sumOf { it.totalNaira }
        db.encounterDao().update(
            current.copy(
                reportItemsJson = EncounterJsonCodec.encodeItems(items),
                totalClaimNaira = total,
                signOffName = signOffName,
                signOffDesignation = signOffDesignation,
                paCode = paCode,
                status = "REPORTED",
                pdfPath = pdfPath ?: current.pdfPath
            )
        )
    }

    suspend fun deleteEncounter(encounter: EncounterEntity) = db.encounterDao().delete(encounter)

    suspend fun upsertClaimFromEncounter(encounter: EncounterEntity, paCode: String, totalAmount: Double): Long {
        val existing = db.claimDao().findByEncounterId(encounter.id)
        val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(encounter.timestampMillis))
        val visitIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(encounter.timestampMillis))
        val hmo = db.hmoDao().findByName(encounter.hmoName)
        val payDays = hmo?.defaultPaymentDays ?: 30
        val expectedDate = Calendar.getInstance().apply {
            timeInMillis = encounter.timestampMillis
            add(Calendar.DAY_OF_YEAR, payDays)
        }.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it.time) }

        return if (existing != null) {
            val updated = existing.copy(
                hmoName = encounter.hmoName.ifBlank { existing.hmoName },
                enrolleeName = encounter.enrolleeName.ifBlank { existing.enrolleeName },
                enrolleeId = encounter.enrolleeId.ifBlank { existing.enrolleeId },
                diagnosis = encounter.diagnosisSummary.ifBlank { existing.diagnosis },
                paCode = paCode.ifBlank { existing.paCode },
                amountClaimed = totalAmount,
                updatedAt = System.currentTimeMillis()
            )
            db.claimDao().update(updated)
            updated.id
        } else {
            db.claimDao().insert(
                ClaimEntity(
                    encounterId = encounter.id,
                    monthKey = monthKey,
                    hmoName = encounter.hmoName.ifBlank { "Unspecified HMO" },
                    enrolleeName = encounter.enrolleeName.ifBlank { "Enrollee" },
                    enrolleeId = encounter.enrolleeId,
                    visitDate = visitIso,
                    diagnosis = encounter.diagnosisSummary,
                    paCode = paCode,
                    amountClaimed = totalAmount,
                    expectedPaymentDate = expectedDate,
                    status = "Draft"
                )
            )
        }
    }

    suspend fun saveClaim(claim: ClaimEntity): Long = db.claimDao().insert(claim)
    suspend fun updateClaim(claim: ClaimEntity) = db.claimDao().update(claim.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteClaim(claim: ClaimEntity) = db.claimDao().delete(claim)

    suspend fun searchAll(query: String): Triple<List<EncounterEntity>, List<ClaimEntity>, List<TariffItemEntity>> {
        val q = query.trim()
        if (q.isBlank()) return Triple(emptyList(), emptyList(), emptyList())
        return Triple(
            db.encounterDao().search(q),
            db.claimDao().search(q),
            db.tariffDao().search(q)
        )
    }

    suspend fun searchIcd10(query: String): List<Icd10Entity> = db.referenceDao().searchIcd10(query)
    suspend fun searchTariffs(query: String, hmoName: String = ""): List<TariffItemEntity> =
        db.tariffDao().search(query, hmoName)

    fun computeClaimsSummary(claims: List<ClaimEntity>): ClaimsSummary {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val totalClaimed = claims.sumOf { it.amountClaimed }
        val totalPaid = claims.sumOf { it.amountPaid }
        val totalOutstanding = claims.sumOf { (it.amountClaimed - it.amountPaid).coerceAtLeast(0.0) }
        val unpaid = claims.filter { it.status != "Paid" && (it.amountClaimed - it.amountPaid) > 0.0 }
        val overdueCount = claims.count {
            it.status == "Overdue" || (it.status != "Paid" && it.expectedPaymentDate.isNotBlank() && it.expectedPaymentDate < todayStr)
        }
        val missingPaCount = claims.count { it.paCode.isBlank() || it.amountClaimed <= 0.0 }

        val byHmo = claims.groupBy { it.hmoName.ifBlank { "Unspecified" } }
            .map { (name, list) ->
                val cl = list.sumOf { it.amountClaimed }
                val pd = list.sumOf { it.amountPaid }
                HmoClaimBreakdown(name, cl, pd, (cl - pd).coerceAtLeast(0.0), list.size)
            }
            .sortedByDescending { it.outstanding }

        val byMonth = claims.groupBy { it.monthKey }
            .map { (m, list) ->
                val cl = list.sumOf { it.amountClaimed }
                val pd = list.sumOf { it.amountPaid }
                MonthClaimBreakdown(m, cl, pd, (cl - pd).coerceAtLeast(0.0))
            }
            .sortedByDescending { it.monthKey }

        val oldest = unpaid.minByOrNull { it.expectedPaymentDate.ifBlank { "9999-99-99" } }

        return ClaimsSummary(
            totalClaimed = totalClaimed,
            totalPaid = totalPaid,
            totalOutstanding = totalOutstanding,
            overdueCount = overdueCount,
            missingPaCount = missingPaCount,
            byHmo = byHmo,
            byMonth = byMonth,
            oldestUnpaid = oldest
        )
    }
}
