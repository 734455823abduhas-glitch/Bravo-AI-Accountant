package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal

@Entity(
    tableName = "document_sequences",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "documentType", "yearCode"], unique = true)
    ]
)
data class DocumentSequenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val documentType: DocumentType,
    val yearCode: String,
    val lastNumber: Long = 0
)

@Entity(
    tableName = "accounting_documents",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BranchEntity::class,
            parentColumns = ["id"],
            childColumns = ["branchId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "documentType", "documentNumber"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["journalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class AccountingDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val documentType: DocumentType,
    val documentNumber: String,
    val documentDate: Long,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val totalAmount: BigDecimal,
    val status: DocumentStatus = DocumentStatus.DRAFT,
    val journalEntryId: Long? = null,
    val referenceNo: String? = null,
    val description: String,
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val postedByUserId: Long? = null,
    val postedAt: Long? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "journal_entries",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BranchEntity::class,
            parentColumns = ["id"],
            childColumns = ["branchId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FiscalYearEntity::class,
            parentColumns = ["id"],
            childColumns = ["fiscalYearId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FiscalPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["fiscalPeriodId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountingDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "entryNumber"], unique = true),
        Index(value = ["documentId"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["fiscalYearId"]),
        Index(value = ["fiscalPeriodId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["entryDate"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val fiscalYearId: Long,
    val fiscalPeriodId: Long,
    val documentId: Long? = null,
    val entryNumber: String,
    val entryDate: Long,
    val entryType: EntryType = EntryType.STANDARD,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val description: String,
    val status: EntryStatus = EntryStatus.DRAFT,
    val reversedEntryId: Long? = null,
    val reversedByEntryId: Long? = null,
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val postedByUserId: Long? = null,
    val postedAt: Long? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "journal_lines",
    foreignKeys = [
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["journalEntryId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CostCenterEntity::class,
            parentColumns = ["id"],
            childColumns = ["costCenterId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["journalEntryId", "lineOrder"]),
        Index(value = ["accountId"]),
        Index(value = ["costCenterId"]),
        Index(value = ["currencyCode"])
    ]
)
data class JournalLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val journalEntryId: Long,
    val lineOrder: Int,
    val accountId: Long,
    val costCenterId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val description: String
)

data class JournalEntryWithLines(
    @Embedded val entry: JournalEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "journalEntryId"
    )
    val lines: List<JournalLineEntity>
)
