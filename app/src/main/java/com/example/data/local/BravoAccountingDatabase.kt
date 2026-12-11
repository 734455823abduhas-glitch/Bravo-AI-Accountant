package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.converter.AccountingConverters
import com.example.data.local.dao.AccountDao
import com.example.data.local.dao.AccountMappingDao
import com.example.data.local.dao.CurrencyDao
import com.example.data.local.dao.FiscalDao
import com.example.data.local.dao.JournalDao
import com.example.data.local.dao.OpeningBalanceDao
import com.example.data.local.dao.OrganizationDao
import com.example.data.local.dao.SecurityDao
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountMappingEntity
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
import com.example.data.local.entity.OpeningBalanceBatchEntity
import com.example.data.local.entity.OpeningBalanceLineEntity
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
        AuditLogEntity::class,
        OpeningBalanceBatchEntity::class,
        OpeningBalanceLineEntity::class,
        AccountMappingEntity::class
    ],
    version = 2,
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
    abstract fun openingBalanceDao(): OpeningBalanceDao
    abstract fun accountMappingDao(): AccountMappingDao

    companion object {
        const val DATABASE_NAME = "bravo_accounting.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN classification TEXT NOT NULL DEFAULT 'GENERAL'")
                db.execSQL("ALTER TABLE accounts ADD COLUMN notes TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS opening_balance_batches (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        fiscalYearId INTEGER NOT NULL,
                        batchNumber TEXT NOT NULL,
                        asOfDate INTEGER NOT NULL,
                        description TEXT NOT NULL,
                        totalDebitBase TEXT NOT NULL,
                        totalCreditBase TEXT NOT NULL,
                        status TEXT NOT NULL,
                        linkedJournalEntryId INTEGER,
                        linkedEntryNumber TEXT,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        approvedByUserId INTEGER,
                        approvedAt INTEGER,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(fiscalYearId) REFERENCES fiscal_years(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(linkedJournalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_opening_balance_batches_companyId_batchNumber ON opening_balance_batches (companyId, batchNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_branchId ON opening_balance_batches (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_fiscalYearId ON opening_balance_batches (fiscalYearId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_linkedJournalEntryId ON opening_balance_batches (linkedJournalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_opening_balance_batches_syncUuid ON opening_balance_batches (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS opening_balance_lines (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        batchId INTEGER NOT NULL,
                        lineOrder INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        currencyCode TEXT NOT NULL,
                        exchangeRate TEXT NOT NULL,
                        debitForeign TEXT NOT NULL,
                        creditForeign TEXT NOT NULL,
                        debitBase TEXT NOT NULL,
                        creditBase TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        FOREIGN KEY(batchId) REFERENCES opening_balance_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_batchId ON opening_balance_lines (batchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_accountId ON opening_balance_lines (accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_currencyCode ON opening_balance_lines (currencyCode)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS account_mappings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER,
                        entityType TEXT NOT NULL,
                        linkRole TEXT NOT NULL,
                        referenceCode TEXT NOT NULL,
                        referenceNameAr TEXT NOT NULL,
                        accountId INTEGER NOT NULL,
                        currencyCode TEXT,
                        isDefault INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        notes TEXT,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_account_mappings_companyId_entityType_referenceCode_linkRole ON account_mappings (companyId, entityType, referenceCode, linkRole)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_mappings_branchId ON account_mappings (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_mappings_accountId ON account_mappings (accountId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_account_mappings_syncUuid ON account_mappings (syncUuid)")
            }
        }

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
                .addMigrations(MIGRATION_1_2)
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
