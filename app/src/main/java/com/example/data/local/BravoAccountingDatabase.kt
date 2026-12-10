package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.converter.AccountingConverters
import com.example.data.local.dao.AccountDao
import com.example.data.local.dao.CurrencyDao
import com.example.data.local.dao.FiscalDao
import com.example.data.local.dao.JournalDao
import com.example.data.local.dao.OrganizationDao
import com.example.data.local.dao.SecurityDao
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.DocumentSequenceEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.JournalEntryEntity
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.entity.UserEntity

@Database(
    entities = [
        CompanyEntity::class,
        BranchEntity::class,
        CostCenterEntity::class,
        CurrencyEntity::class,
        ExchangeRateEntity::class,
        FiscalYearEntity::class,
        FiscalPeriodEntity::class,
        AccountEntity::class,
        DocumentSequenceEntity::class,
        AccountingDocumentEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        UserEntity::class,
        AuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(AccountingConverters::class)
abstract class BravoAccountingDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun currencyDao(): CurrencyDao
    abstract fun fiscalDao(): FiscalDao
    abstract fun accountDao(): AccountDao
    abstract fun journalDao(): JournalDao
    abstract fun securityDao(): SecurityDao

    companion object {
        const val DATABASE_NAME = "bravo_accounting.db"

        @Volatile
        private var INSTANCE: BravoAccountingDatabase? = null

        fun getInstance(context: Context): BravoAccountingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): BravoAccountingDatabase {
            return Room.databaseBuilder(
                appContext,
                BravoAccountingDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON;")
                        db.execSQL("PRAGMA synchronous = FULL;")
                    }
                })
                .build()
        }
    }
}
