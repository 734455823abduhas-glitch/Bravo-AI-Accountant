package com.example.data.local.converter

import androidx.room.TypeConverter
import com.example.core.decimal.DecimalMath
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
import com.example.data.local.enums.SyncStatus
import com.example.data.local.enums.UserRole
import java.math.BigDecimal

class AccountingConverters {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? =
        value?.let { BigDecimal(it) }

    @TypeConverter fun fromActivityType(v: ActivityType): String = v.name
    @TypeConverter fun toActivityType(v: String): ActivityType = ActivityType.valueOf(v)

    @TypeConverter fun fromFiscalStatus(v: FiscalStatus): String = v.name
    @TypeConverter fun toFiscalStatus(v: String): FiscalStatus = FiscalStatus.valueOf(v)

    @TypeConverter fun fromAccountType(v: AccountType): String = v.name
    @TypeConverter fun toAccountType(v: String): AccountType = AccountType.valueOf(v)

    @TypeConverter fun fromAccountClassification(v: AccountClassification): String = v.name
    @TypeConverter fun toAccountClassification(v: String): AccountClassification = AccountClassification.valueOf(v)

    @TypeConverter fun fromOpeningBalanceStatus(v: OpeningBalanceStatus): String = v.name
    @TypeConverter fun toOpeningBalanceStatus(v: String): OpeningBalanceStatus = OpeningBalanceStatus.valueOf(v)

    @TypeConverter fun fromLinkEntityType(v: LinkEntityType): String = v.name
    @TypeConverter fun toLinkEntityType(v: String): LinkEntityType = LinkEntityType.valueOf(v)

    @TypeConverter fun fromLinkRole(v: LinkRole): String = v.name
    @TypeConverter fun toLinkRole(v: String): LinkRole = LinkRole.valueOf(v)

    @TypeConverter fun fromNormalBalance(v: NormalBalance): String = v.name
    @TypeConverter fun toNormalBalance(v: String): NormalBalance = NormalBalance.valueOf(v)

    @TypeConverter fun fromDocumentType(v: DocumentType): String = v.name
    @TypeConverter fun toDocumentType(v: String): DocumentType = DocumentType.valueOf(v)

    @TypeConverter fun fromDocumentStatus(v: DocumentStatus): String = v.name
    @TypeConverter fun toDocumentStatus(v: String): DocumentStatus = DocumentStatus.valueOf(v)

    @TypeConverter fun fromEntryType(v: EntryType): String = v.name
    @TypeConverter fun toEntryType(v: String): EntryType = EntryType.valueOf(v)

    @TypeConverter fun fromEntryStatus(v: EntryStatus): String = v.name
    @TypeConverter fun toEntryStatus(v: String): EntryStatus = EntryStatus.valueOf(v)

    @TypeConverter fun fromSyncStatus(v: SyncStatus): String = v.name
    @TypeConverter fun toSyncStatus(v: String): SyncStatus = SyncStatus.valueOf(v)

    @TypeConverter fun fromUserRole(v: UserRole): String = v.name
    @TypeConverter fun toUserRole(v: String): UserRole = UserRole.valueOf(v)

    @TypeConverter fun fromAuditAction(v: AuditAction): String = v.name
    @TypeConverter fun toAuditAction(v: String): AuditAction = AuditAction.valueOf(v)
}
