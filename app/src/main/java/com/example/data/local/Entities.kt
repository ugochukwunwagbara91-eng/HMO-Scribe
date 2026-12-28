package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "hmos", indices = [Index(value = ["name"], unique = true)])
data class HmoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val providerCode: String = "",
    val plansCsv: String = "Classic, Standard, Enhanced, Corporate",
    val defaultPaymentDays: Int = 30,
    val contactEmail: String = "",
    val contactPhone: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tariff_items",
    indices = [Index(value = ["hmoName"]), Index(value = ["name"])]
)
data class TariffItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hmoName: String,
    val itemType: String, // DRUG, LAB, CONSUMABLE, SERVICE
    val name: String,
    val code: String = "",
    val priceNaira: Double = 0.0,
    val equivalentsCsv: String = ""
)

@Entity(tableName = "icd10_codes")
data class Icd10Entity(
    @PrimaryKey val code: String,
    val description: String,
    val category: String = "General"
)

@Entity(tableName = "formulary_drugs")
data class FormularyDrugEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val genericName: String,
    val brandEquivalentsCsv: String,
    val commonDoses: String,
    val route: String,
    val notes: String = ""
)

@Entity(
    tableName = "corrections",
    indices = [Index(value = ["profileName", "originalWord"], unique = true)]
)
data class CorrectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileName: String,
    val originalWord: String,
    val correctedWord: String,
    val fieldType: String = "GENERAL",
    val usageCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "encounters",
    indices = [Index(value = ["hmoName"]), Index(value = ["enrolleeId"]), Index(value = ["paCode"])]
)
data class EncounterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val visitDateText: String,
    val visitTimeText: String,
    val hospitalName: String = "",
    val providerCode: String = "",
    val hmoName: String = "",
    val enrolleeName: String = "",
    val enrolleeId: String = "",
    val plan: String = "",
    val diagnosisSummary: String = "",
    val paCode: String = "",
    val handwritingProfile: String = "Default",
    val imagePathsJson: String = "[]",
    val rawTranscription: String = "",
    val expandedText: String = "",
    val validationNotesJson: String = "[]",
    val fieldsJson: String = "[]",
    val reportItemsJson: String = "[]",
    val totalClaimNaira: Double = 0.0,
    val signOffName: String = "",
    val signOffDesignation: String = "",
    val status: String = "DRAFT", // DRAFT, CONFIRMED, REPORTED
    val pdfPath: String = "",
    val usedOnlineGrounding: Boolean = false,
    val groundingNote: String = ""
)

@Entity(
    tableName = "claims",
    indices = [Index(value = ["monthKey"]), Index(value = ["hmoName"]), Index(value = ["status"]), Index(value = ["paCode"])]
)
data class ClaimEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encounterId: Long? = null,
    val monthKey: String, // YYYY-MM
    val hmoName: String,
    val enrolleeName: String,
    val enrolleeId: String = "",
    val visitDate: String = "",
    val diagnosis: String = "",
    val paCode: String = "",
    val amountClaimed: Double = 0.0,
    val expectedPaymentDate: String = "", // YYYY-MM-DD
    val amountPaid: Double = 0.0,
    val datePaid: String = "",
    val status: String = "Draft", // Draft, Submitted, Queried, Approved, Part-Paid, Paid, Overdue
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
