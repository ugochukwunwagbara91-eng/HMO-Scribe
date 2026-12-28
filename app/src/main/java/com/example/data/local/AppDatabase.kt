package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        HmoEntity::class,
        TariffItemEntity::class,
        Icd10Entity::class,
        FormularyDrugEntity::class,
        CorrectionEntity::class,
        EncounterEntity::class,
        ClaimEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun hmoDao(): HmoDao
    abstract fun tariffDao(): TariffDao
    abstract fun referenceDao(): ReferenceDao
    abstract fun correctionDao(): CorrectionDao
    abstract fun encounterDao(): EncounterDao
    abstract fun claimDao(): ClaimDao

    suspend fun ensureSeeded() {
        if (referenceDao().countIcd10() == 0) {
            referenceDao().insertIcd10All(SeedData.icd10Codes)
            referenceDao().insertFormularyAll(SeedData.formularyDrugs)
        }
        if (hmoDao().getAll().isEmpty()) {
            hmoDao().insertAll(SeedData.sampleHmos)
        }
        if (tariffDao().count() == 0) {
            tariffDao().insertAll(SeedData.sampleTariffItems)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hmo_scribe.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
