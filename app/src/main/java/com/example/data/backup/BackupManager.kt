package com.example.data.backup

import androidx.room.withTransaction
import com.example.core.security.SecurityUtils
import com.example.data.local.BravoAccountingDatabase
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
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.Permission
import com.example.data.local.enums.SyncStatus
import com.example.data.local.enums.UserRole
import com.example.domain.engine.AccountingException
import com.example.domain.engine.PermissionGuard
import com.squareup.moshi.Moshi

class BackupManager(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard
) {
    private val moshi: Moshi = Moshi.Builder()
        .add(BigDecimalJsonAdapter())
        .build()

    private val envelopeAdapter = moshi.adapter(BravoBackupEnvelope::class.java).indent("  ")
    private val payloadAdapter = moshi.adapter(BackupPayload::class.java)

    suspend fun exportBackupJson(userId: Long): String {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.BACKUP_RESTORE,
            entityType = "Backup"
        )

        return db.withTransaction {
            val payload = BackupPayload(
                currencies = db.currencyDao().getAllCurrencies().map {
                    CurrencyDto(it.code, it.nameAr, it.nameEn, it.symbol, it.decimalPlaces, it.isBase, it.isActive, it.updatedAt)
                },
                users = db.securityDao().getAllUsers().map {
                    UserDto(it.id, it.username, it.fullNameAr, it.role.name, it.pinHash, it.isActive, it.createdAt)
                },
                companies = db.organizationDao().getAllCompanies().map {
                    CompanyDto(it.id, it.code, it.nameAr, it.nameEn, it.taxNumber, it.commercialReg, it.activityType.name, it.baseCurrencyCode, it.isActive, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                branches = db.organizationDao().getAllBranches().map {
                    BranchDto(it.id, it.companyId, it.code, it.nameAr, it.nameEn, it.address, it.phone, it.isMain, it.isActive, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                costCenters = db.organizationDao().getAllCostCenters().map {
                    CostCenterDto(it.id, it.companyId, it.parentId, it.code, it.nameAr, it.nameEn, it.level, it.isActive, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                exchangeRates = db.currencyDao().getAllExchangeRates().map {
                    ExchangeRateDto(it.id, it.companyId, it.fromCurrencyCode, it.toCurrencyCode, it.rate, it.effectiveDate, it.createdByUserId, it.notes, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                fiscalYears = db.fiscalDao().getAllFiscalYears().map {
                    FiscalYearDto(it.id, it.companyId, it.code, it.nameAr, it.startDate, it.endDate, it.status.name, it.closedAt, it.closedByUserId, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                fiscalPeriods = db.fiscalDao().getAllFiscalPeriods().map {
                    FiscalPeriodDto(it.id, it.fiscalYearId, it.companyId, it.periodNumber, it.nameAr, it.startDate, it.endDate, it.status.name, it.closedAt, it.closedByUserId, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                accounts = db.accountDao().getAllAccounts().map {
                    AccountDto(it.id, it.companyId, it.parentId, it.code, it.path, it.level, it.nameAr, it.nameEn, it.accountType.name, it.classification.name, it.normalBalance.name, it.isPostable, it.currencyCode, it.requireCostCenter, it.isSystemAccount, it.isActive, it.notes, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                documentSequences = db.journalDao().getAllSequences().map {
                    DocumentSequenceDto(it.id, it.companyId, it.documentType.name, it.yearCode, it.lastNumber)
                },
                documents = db.journalDao().getAllDocuments().map {
                    AccountingDocumentDto(it.id, it.companyId, it.branchId, it.documentType.name, it.documentNumber, it.documentDate, it.currencyCode, it.exchangeRate, it.totalAmount, it.status.name, it.journalEntryId, it.referenceNo, it.description, it.createdByUserId, it.createdAt, it.postedByUserId, it.postedAt, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                journalEntries = db.journalDao().getAllEntries().map {
                    JournalEntryDto(it.id, it.companyId, it.branchId, it.fiscalYearId, it.fiscalPeriodId, it.documentId, it.entryNumber, it.entryDate, it.entryType.name, it.currencyCode, it.exchangeRate, it.totalDebitBase, it.totalCreditBase, it.description, it.status.name, it.reversedEntryId, it.reversedByEntryId, it.createdByUserId, it.createdAt, it.postedByUserId, it.postedAt, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                journalLines = db.journalDao().getAllLines().map {
                    JournalLineDto(it.id, it.journalEntryId, it.lineOrder, it.accountId, it.costCenterId, it.currencyCode, it.exchangeRate, it.debitForeign, it.creditForeign, it.debitBase, it.creditBase, it.description)
                },
                auditLogs = db.securityDao().getAllAuditLogs().map {
                    AuditLogDto(it.id, it.companyId, it.userId, it.username, it.action.name, it.entityType, it.entityId, it.summaryAr, it.oldValuesJson, it.newValuesJson, it.createdAt)
                },
                openingBalanceBatches = db.openingBalanceDao().getAllBatches().map {
                    OpeningBalanceBatchDto(it.id, it.companyId, it.branchId, it.fiscalYearId, it.batchNumber, it.asOfDate, it.description, it.totalDebitBase, it.totalCreditBase, it.status.name, it.linkedJournalEntryId, it.linkedEntryNumber, it.createdByUserId, it.createdAt, it.approvedByUserId, it.approvedAt, it.syncUuid, it.updatedAt, it.syncStatus.name)
                },
                openingBalanceLines = db.openingBalanceDao().getAllLines().map {
                    OpeningBalanceLineDto(it.id, it.batchId, it.lineOrder, it.accountId, it.currencyCode, it.exchangeRate, it.debitForeign, it.creditForeign, it.debitBase, it.creditBase, it.notes)
                },
                accountMappings = db.accountMappingDao().getAllMappings().map {
                    AccountMappingDto(it.id, it.companyId, it.branchId, it.entityType.name, it.linkRole.name, it.referenceCode, it.referenceNameAr, it.accountId, it.currencyCode, it.isDefault, it.isActive, it.notes, it.syncUuid, it.updatedAt, it.syncStatus.name)
                }
            )

            val payloadJson = payloadAdapter.toJson(payload)
            val checksum = SecurityUtils.sha256(payloadJson)
            val envelope = BravoBackupEnvelope(
                exportedAt = System.currentTimeMillis(),
                checksumSha256 = checksum,
                payloadJson = payloadJson
            )

            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = payload.companies.firstOrNull()?.id,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.BACKUP,
                    entityType = "Backup",
                    entityId = checksum.take(12),
                    summaryAr = "تصدير نسخة احتياطية كاملة (${payload.journalEntries.size} قيد، ${payload.accounts.size} حساب)"
                )
            )
            envelopeAdapter.toJson(envelope)
        }
    }

    suspend fun restoreBackupJson(rawJson: String, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.BACKUP_RESTORE,
            entityType = "Backup"
        )

        val envelope = try {
            envelopeAdapter.fromJson(rawJson)
        } catch (_: Exception) {
            throw AccountingException.ValidationError("ملف النسخة الاحتياطية تالف أو غير صالح")
        } ?: throw AccountingException.ValidationError("ملف النسخة الاحتياطية فارغ")

        if (envelope.format != "BRAVO_AI_ACCOUNTANT_BACKUP" || envelope.schemaVersion !in 1..2) {
            throw AccountingException.ValidationError("تنسيق أو إصدار النسخة الاحتياطية غير مدعوم")
        }

        val computedChecksum = SecurityUtils.sha256(envelope.payloadJson)
        if (!computedChecksum.equals(envelope.checksumSha256, ignoreCase = true)) {
            throw AccountingException.ValidationError("فشل التحقق من سلامة النسخة الاحتياطية (SHA-256 Checksum Mismatch)")
        }

        val payload = try {
            payloadAdapter.fromJson(envelope.payloadJson)
        } catch (_: Exception) {
            throw AccountingException.ValidationError("تعذر قراءة محتوى البيانات داخل النسخة الاحتياطية")
        } ?: throw AccountingException.ValidationError("بيانات النسخة الاحتياطية غير مكتملة")

        db.withTransaction {
            // Clear child-to-parent respecting foreign keys
            val sqlDb = db.openHelper.writableDatabase
            sqlDb.execSQL("DELETE FROM opening_balance_lines")
            sqlDb.execSQL("DELETE FROM opening_balance_batches")
            sqlDb.execSQL("DELETE FROM account_mappings")
            sqlDb.execSQL("DELETE FROM journal_lines")
            sqlDb.execSQL("DELETE FROM journal_entries")
            sqlDb.execSQL("DELETE FROM accounting_documents")
            sqlDb.execSQL("DELETE FROM document_sequences")
            sqlDb.execSQL("UPDATE accounts SET parentId = NULL")
            sqlDb.execSQL("DELETE FROM accounts")
            sqlDb.execSQL("DELETE FROM fiscal_periods")
            sqlDb.execSQL("DELETE FROM fiscal_years")
            sqlDb.execSQL("DELETE FROM exchange_rates")
            sqlDb.execSQL("UPDATE cost_centers SET parentId = NULL")
            sqlDb.execSQL("DELETE FROM cost_centers")
            sqlDb.execSQL("DELETE FROM branches")
            sqlDb.execSQL("DELETE FROM companies")
            sqlDb.execSQL("DELETE FROM users")
            sqlDb.execSQL("DELETE FROM currencies")
            sqlDb.execSQL("DELETE FROM audit_logs")

            // Restore parent-to-child
            payload.currencies.forEach {
                db.currencyDao().upsertCurrency(
                    CurrencyEntity(it.code, it.nameAr, it.nameEn, it.symbol, it.decimalPlaces, it.isBase, it.isActive, it.updatedAt)
                )
            }
            payload.users.forEach {
                db.securityDao().insertUser(
                    UserEntity(it.id, it.username, it.fullNameAr, UserRole.valueOf(it.role), it.pinHash, it.isActive, it.createdAt)
                )
            }
            payload.companies.forEach {
                db.organizationDao().insertCompany(
                    CompanyEntity(it.id, it.code, it.nameAr, it.nameEn, it.taxNumber, it.commercialReg, ActivityType.valueOf(it.activityType), it.baseCurrencyCode, it.isActive, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.branches.forEach {
                db.organizationDao().insertBranch(
                    BranchEntity(it.id, it.companyId, it.code, it.nameAr, it.nameEn, it.address, it.phone, it.isMain, it.isActive, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            // Insert cost centers sorted by level so parent comes before child
            payload.costCenters.sortedBy { it.level }.forEach {
                db.organizationDao().insertCostCenter(
                    CostCenterEntity(it.id, it.companyId, it.parentId, it.code, it.nameAr, it.nameEn, it.level, it.isActive, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.exchangeRates.forEach {
                db.currencyDao().insertExchangeRate(
                    ExchangeRateEntity(it.id, it.companyId, it.fromCurrencyCode, it.toCurrencyCode, it.rate, it.effectiveDate, it.createdByUserId, it.notes, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.fiscalYears.forEach {
                db.fiscalDao().insertFiscalYear(
                    FiscalYearEntity(it.id, it.companyId, it.code, it.nameAr, it.startDate, it.endDate, FiscalStatus.valueOf(it.status), it.closedAt, it.closedByUserId, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.fiscalPeriods.forEach {
                db.fiscalDao().insertFiscalPeriod(
                    FiscalPeriodEntity(it.id, it.fiscalYearId, it.companyId, it.periodNumber, it.nameAr, it.startDate, it.endDate, FiscalStatus.valueOf(it.status), it.closedAt, it.closedByUserId, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            // Insert accounts sorted by level so parentId FK is always satisfied
            payload.accounts.sortedBy { it.level }.forEach {
                val cls = runCatching { AccountClassification.valueOf(it.classification) }
                    .getOrDefault(AccountClassification.GENERAL)
                db.accountDao().insertAccount(
                    AccountEntity(it.id, it.companyId, it.parentId, it.code, it.path, it.level, it.nameAr, it.nameEn, AccountType.valueOf(it.accountType), cls, NormalBalance.valueOf(it.normalBalance), it.isPostable, it.currencyCode, it.requireCostCenter, it.isSystemAccount, it.isActive, it.notes, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.documentSequences.forEach {
                db.journalDao().insertSequence(
                    DocumentSequenceEntity(it.id, it.companyId, DocumentType.valueOf(it.documentType), it.yearCode, it.lastNumber)
                )
            }
            payload.documents.forEach {
                db.journalDao().insertDocument(
                    AccountingDocumentEntity(it.id, it.companyId, it.branchId, DocumentType.valueOf(it.documentType), it.documentNumber, it.documentDate, it.currencyCode, it.exchangeRate, it.totalAmount, DocumentStatus.valueOf(it.status), it.journalEntryId, it.referenceNo, it.description, it.createdByUserId, it.createdAt, it.postedByUserId, it.postedAt, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.journalEntries.forEach {
                db.journalDao().insertEntry(
                    JournalEntryEntity(it.id, it.companyId, it.branchId, it.fiscalYearId, it.fiscalPeriodId, it.documentId, it.entryNumber, it.entryDate, EntryType.valueOf(it.entryType), it.currencyCode, it.exchangeRate, it.totalDebitBase, it.totalCreditBase, it.description, EntryStatus.valueOf(it.status), it.reversedEntryId, it.reversedByEntryId, it.createdByUserId, it.createdAt, it.postedByUserId, it.postedAt, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            db.journalDao().insertLines(
                payload.journalLines.map {
                    JournalLineEntity(it.id, it.journalEntryId, it.lineOrder, it.accountId, it.costCenterId, it.currencyCode, it.exchangeRate, it.debitForeign, it.creditForeign, it.debitBase, it.creditBase, it.description)
                }
            )
            payload.openingBalanceBatches.forEach {
                db.openingBalanceDao().insertBatch(
                    OpeningBalanceBatchEntity(it.id, it.companyId, it.branchId, it.fiscalYearId, it.batchNumber, it.asOfDate, it.description, it.totalDebitBase, it.totalCreditBase, OpeningBalanceStatus.valueOf(it.status), it.linkedJournalEntryId, it.linkedEntryNumber, it.createdByUserId, it.createdAt, it.approvedByUserId, it.approvedAt, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            if (payload.openingBalanceLines.isNotEmpty()) {
                db.openingBalanceDao().insertLines(
                    payload.openingBalanceLines.map {
                        OpeningBalanceLineEntity(it.id, it.batchId, it.lineOrder, it.accountId, it.currencyCode, it.exchangeRate, it.debitForeign, it.creditForeign, it.debitBase, it.creditBase, it.notes)
                    }
                )
            }
            payload.accountMappings.forEach {
                db.accountMappingDao().insertMapping(
                    AccountMappingEntity(it.id, it.companyId, it.branchId, LinkEntityType.valueOf(it.entityType), LinkRole.valueOf(it.linkRole), it.referenceCode, it.referenceNameAr, it.accountId, it.currencyCode, it.isDefault, it.isActive, it.notes, it.syncUuid, it.updatedAt, SyncStatus.valueOf(it.syncStatus))
                )
            }
            payload.auditLogs.forEach {
                db.securityDao().insertAuditLog(
                    AuditLogEntity(it.id, it.companyId, it.userId, it.username, AuditAction.valueOf(it.action), it.entityType, it.entityId, it.summaryAr, it.oldValuesJson, it.newValuesJson, it.createdAt)
                )
            }

            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = payload.companies.firstOrNull()?.id,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.RESTORE,
                    entityType = "Backup",
                    entityId = computedChecksum.take(12),
                    summaryAr = "استعادة نسخة احتياطية كاملة بنجاح (${payload.journalEntries.size} قيد، ${payload.accounts.size} حساب)"
                )
            )
        }
    }
}
