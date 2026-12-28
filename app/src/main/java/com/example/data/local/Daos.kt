package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HmoDao {
    @Query("SELECT * FROM hmos ORDER BY name ASC")
    fun observeAll(): Flow<List<HmoEntity>>

    @Query("SELECT * FROM hmos ORDER BY name ASC")
    suspend fun getAll(): List<HmoEntity>

    @Query("SELECT * FROM hmos WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(name: String): HmoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(hmo: HmoEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(hmos: List<HmoEntity>)

    @Update
    suspend fun update(hmo: HmoEntity)

    @Delete
    suspend fun delete(hmo: HmoEntity)
}

@Dao
interface TariffDao {
    @Query("SELECT * FROM tariff_items ORDER BY hmoName ASC, itemType ASC, name ASC")
    fun observeAll(): Flow<List<TariffItemEntity>>

    @Query("SELECT * FROM tariff_items WHERE hmoName = :hmoName ORDER BY itemType ASC, name ASC")
    fun observeByHmo(hmoName: String): Flow<List<TariffItemEntity>>

    @Query("SELECT * FROM tariff_items WHERE LOWER(hmoName) = LOWER(:hmoName)")
    suspend fun getByHmo(hmoName: String): List<TariffItemEntity>

    @Query("SELECT * FROM tariff_items")
    suspend fun getAll(): List<TariffItemEntity>

    @Query(
        """
        SELECT * FROM tariff_items 
        WHERE (:hmoName = '' OR LOWER(hmoName) = LOWER(:hmoName))
        AND (LOWER(name) LIKE '%' || LOWER(:query) || '%' 
             OR LOWER(equivalentsCsv) LIKE '%' || LOWER(:query) || '%'
             OR LOWER(code) LIKE '%' || LOWER(:query) || '%')
        ORDER BY name ASC
        """
    )
    suspend fun search(query: String, hmoName: String = ""): List<TariffItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TariffItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TariffItemEntity>)

    @Update
    suspend fun update(item: TariffItemEntity)

    @Delete
    suspend fun delete(item: TariffItemEntity)

    @Query("DELETE FROM tariff_items WHERE hmoName = :hmoName")
    suspend fun deleteByHmo(hmoName: String)

    @Query("SELECT COUNT(*) FROM tariff_items")
    suspend fun count(): Int
}

@Dao
interface ReferenceDao {
    @Query("SELECT * FROM icd10_codes ORDER BY code ASC")
    fun observeIcd10(): Flow<List<Icd10Entity>>

    @Query("SELECT * FROM icd10_codes WHERE LOWER(code) LIKE '%' || LOWER(:query) || '%' OR LOWER(description) LIKE '%' || LOWER(:query) || '%' ORDER BY code ASC LIMIT 30")
    suspend fun searchIcd10(query: String): List<Icd10Entity>

    @Query("SELECT * FROM icd10_codes")
    suspend fun getAllIcd10(): List<Icd10Entity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIcd10All(items: List<Icd10Entity>)

    @Query("SELECT * FROM formulary_drugs ORDER BY genericName ASC")
    fun observeFormulary(): Flow<List<FormularyDrugEntity>>

    @Query("SELECT * FROM formulary_drugs")
    suspend fun getAllFormulary(): List<FormularyDrugEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFormularyAll(items: List<FormularyDrugEntity>)

    @Query("SELECT COUNT(*) FROM icd10_codes")
    suspend fun countIcd10(): Int
}

@Dao
interface CorrectionDao {
    @Query("SELECT * FROM corrections ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CorrectionEntity>>

    @Query("SELECT DISTINCT profileName FROM corrections ORDER BY profileName ASC")
    fun observeProfiles(): Flow<List<String>>

    @Query("SELECT * FROM corrections WHERE LOWER(profileName) = LOWER(:profileName) ORDER BY usageCount DESC")
    suspend fun getByProfile(profileName: String): List<CorrectionEntity>

    @Query("SELECT * FROM corrections WHERE LOWER(profileName) = LOWER(:profileName) AND LOWER(originalWord) = LOWER(:orig) LIMIT 1")
    suspend fun find(profileName: String, orig: String): CorrectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(correction: CorrectionEntity): Long

    @Delete
    suspend fun delete(correction: CorrectionEntity)
}

@Dao
interface EncounterDao {
    @Query("SELECT * FROM encounters ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<EncounterEntity>>

    @Query("SELECT * FROM encounters WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<EncounterEntity?>

    @Query("SELECT * FROM encounters WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): EncounterEntity?

    @Query(
        """
        SELECT * FROM encounters 
        WHERE LOWER(enrolleeName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(enrolleeId) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(paCode) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(hmoName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(diagnosisSummary) LIKE '%' || LOWER(:query) || '%'
        ORDER BY timestampMillis DESC
        """
    )
    suspend fun search(query: String): List<EncounterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(encounter: EncounterEntity): Long

    @Update
    suspend fun update(encounter: EncounterEntity)

    @Delete
    suspend fun delete(encounter: EncounterEntity)
}

@Dao
interface ClaimDao {
    @Query("SELECT * FROM claims ORDER BY CASE WHEN status IN ('Overdue','Queried','Part-Paid','Submitted','Approved','Draft') THEN 0 ELSE 1 END ASC, expectedPaymentDate ASC, createdAt ASC")
    fun observeAllOldestUnpaidFirst(): Flow<List<ClaimEntity>>

    @Query("SELECT * FROM claims ORDER BY createdAt ASC")
    suspend fun getAll(): List<ClaimEntity>

    @Query("SELECT * FROM claims WHERE monthKey = :monthKey ORDER BY hmoName ASC, enrolleeName ASC")
    suspend fun getByMonth(monthKey: String): List<ClaimEntity>

    @Query("SELECT * FROM claims WHERE encounterId = :encounterId LIMIT 1")
    suspend fun findByEncounterId(encounterId: Long): ClaimEntity?

    @Query(
        """
        SELECT * FROM claims 
        WHERE LOWER(enrolleeName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(enrolleeId) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(paCode) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(hmoName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(diagnosis) LIKE '%' || LOWER(:query) || '%'
        ORDER BY expectedPaymentDate ASC
        """
    )
    suspend fun search(query: String): List<ClaimEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(claim: ClaimEntity): Long

    @Update
    suspend fun update(claim: ClaimEntity)

    @Delete
    suspend fun delete(claim: ClaimEntity)
}
