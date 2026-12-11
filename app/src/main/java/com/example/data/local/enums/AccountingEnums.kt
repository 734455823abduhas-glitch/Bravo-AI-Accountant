package com.example.data.local.enums

enum class ActivityType(val labelAr: String) {
    COMMERCIAL("نشاط تجاري"),
    INDUSTRIAL("نشاط صناعي"),
    SERVICE("نشاط خدمي")
}

enum class FiscalStatus(val labelAr: String) {
    OPEN("مفتوحة"),
    CLOSED("مغلقة")
}

enum class AccountType(val labelAr: String, val defaultNormalBalance: NormalBalance) {
    ASSET("الأصول", NormalBalance.DEBIT),
    LIABILITY("الخصوم", NormalBalance.CREDIT),
    EQUITY("حقوق الملكية", NormalBalance.CREDIT),
    REVENUE("الإيرادات", NormalBalance.CREDIT),
    EXPENSE("المصروفات", NormalBalance.DEBIT),
    COST_OF_SALES("تكلفة المبيعات والإنتاج", NormalBalance.DEBIT)
}

enum class AccountClassification(val labelAr: String, val recommendedType: AccountType?) {
    GENERAL("تصنيف عام", null),
    CURRENT_ASSET("أصل متداول", AccountType.ASSET),
    CASH_ON_HAND("نقدية وصناديق", AccountType.ASSET),
    BANK_ACCOUNT("بنوك وحسابات جارية", AccountType.ASSET),
    ACCOUNTS_RECEIVABLE("العملاء والذمم المدينة", AccountType.ASSET),
    INVENTORY("المخزون", AccountType.ASSET),
    FIXED_ASSET("أصل ثابت", AccountType.ASSET),
    CONTRA_ASSET("مجمع إهلاك / مقابل أصل", AccountType.ASSET),
    CURRENT_LIABILITY("خصم متداول", AccountType.LIABILITY),
    ACCOUNTS_PAYABLE("الموردون والذمم الدائنة", AccountType.LIABILITY),
    SHORT_TERM_LOAN("قروض قصيرة الأجل", AccountType.LIABILITY),
    LONG_TERM_LIABILITY("خصوم طويلة الأجل", AccountType.LIABILITY),
    CAPITAL("رأس المال", AccountType.EQUITY),
    RESERVES("الاحتياطيات", AccountType.EQUITY),
    RETAINED_EARNINGS("الأرباح والخسائر المرحلة", AccountType.EQUITY),
    NET_INCOME("صافي الربح والخسارة", AccountType.EQUITY),
    SALES_REVENUE("إيرادات المبيعات", AccountType.REVENUE),
    SERVICE_REVENUE("إيرادات الخدمات", AccountType.REVENUE),
    OTHER_REVENUE("الإيرادات الأخرى", AccountType.REVENUE),
    ADMIN_EXPENSE("المصروفات الإدارية", AccountType.EXPENSE),
    OPERATING_EXPENSE("المصروفات التشغيلية", AccountType.EXPENSE),
    PAYROLL_EXPENSE("الرواتب والأجور", AccountType.EXPENSE),
    SELLING_EXPENSE("المصروفات البيعية", AccountType.EXPENSE),
    COGS("تكلفة المبيعات", AccountType.COST_OF_SALES),
    PRODUCTION_COST("تكلفة الإنتاج", AccountType.COST_OF_SALES)
}

enum class OpeningBalanceStatus(val labelAr: String) {
    DRAFT("مسودة"),
    APPROVED("معتمد ومربوط بقيد افتتاحي")
}

enum class LinkEntityType(val labelAr: String, val singularAr: String) {
    CUSTOMER("العملاء", "عميل"),
    SUPPLIER("الموردون", "مورد"),
    CASHBOX("الصناديق", "صندوق"),
    BANK("البنوك", "بنك"),
    INVENTORY("المخزون", "مخزون"),
    FIXED_ASSET("الأصول الثابتة", "أصل ثابت")
}

enum class LinkRole(val labelAr: String) {
    PRIMARY_CONTROL("الحساب الأساسي / الرقابي"),
    COST_OR_EXPENSE("حساب التكلفة / المصروف"),
    ACCUMULATED_DEPRECIATION("حساب مجمع الإهلاك"),
    REVENUE_OR_SALES("حساب الإيراد / المبيعات")
}

enum class NormalBalance(val labelAr: String) {
    DEBIT("مدين"),
    CREDIT("دائن")
}

enum class DocumentType(val prefix: String, val labelAr: String) {
    JOURNAL_VOUCHER("JV", "قيد يومية"),
    RECEIPT_VOUCHER("RV", "سند قبض"),
    PAYMENT_VOUCHER("PV", "سند صرف"),
    SALES_INVOICE("SI", "فاتورة مبيعات"),
    PURCHASE_INVOICE("PI", "فاتورة مشتريات"),
    OPENING_BALANCE("OB", "قيد افتتاحي"),
    CLOSING_ENTRY("CE", "قيد إقفال"),
    REVERSAL_ENTRY("REV", "قيد عكسي")
}

enum class DocumentStatus(val labelAr: String) {
    DRAFT("مسودة"),
    POSTED("مرحل"),
    REVERSED("معكوس"),
    CANCELLED("ملغى")
}

enum class EntryType(val labelAr: String) {
    STANDARD("قيد اعتيادي"),
    OPENING("قيد افتتاحي"),
    ADJUSTMENT("قيد تسوية"),
    CLOSING("قيد إقفال"),
    REVERSAL("قيد عكسي")
}

enum class EntryStatus(val labelAr: String) {
    DRAFT("مسودة"),
    POSTED("مرحل"),
    REVERSED("معكوس")
}

enum class SyncStatus {
    LOCAL_ONLY,
    PENDING_SYNC,
    SYNCED,
    CONFLICT
}

enum class UserRole(val labelAr: String, val permissions: Set<Permission>) {
    ADMIN(
        labelAr = "مدير النظام",
        permissions = Permission.entries.toSet()
    ),
    CHIEF_ACCOUNTANT(
        labelAr = "رئيس الحسابات",
        permissions = setOf(
            Permission.MANAGE_CHART_OF_ACCOUNTS,
            Permission.CREATE_JOURNAL,
            Permission.POST_JOURNAL,
            Permission.REVERSE_JOURNAL,
            Permission.MANAGE_FISCAL_PERIODS,
            Permission.MANAGE_EXCHANGE_RATES,
            Permission.VIEW_AUDIT_LOG,
            Permission.BACKUP_RESTORE
        )
    ),
    ACCOUNTANT(
        labelAr = "محاسب",
        permissions = setOf(
            Permission.CREATE_JOURNAL,
            Permission.POST_JOURNAL
        )
    ),
    AUDITOR(
        labelAr = "مراجع داخلي",
        permissions = setOf(
            Permission.VIEW_AUDIT_LOG
        )
    )
}

enum class Permission(val labelAr: String) {
    MANAGE_COMPANY_SETUP("إدارة الشركات والفروع ومراكز التكلفة"),
    MANAGE_CHART_OF_ACCOUNTS("إدارة شجرة الحسابات"),
    CREATE_JOURNAL("إنشاء وتعديل مسودات القيود والمستندات"),
    POST_JOURNAL("ترحيل القيود والمستندات"),
    REVERSE_JOURNAL("إصدار قيود عكسية"),
    MANAGE_FISCAL_PERIODS("إدارة وإقفال الفترات المالية"),
    MANAGE_EXCHANGE_RATES("تحديث أسعار الصرف التاريخية"),
    BACKUP_RESTORE("النسخ الاحتياطي والاستعادة"),
    VIEW_AUDIT_LOG("عرض سجل التدقيق"),
    MANAGE_USERS("إدارة المستخدمين والصلاحيات")
}

enum class AuditAction(val labelAr: String) {
    CREATE("إنشاء"),
    UPDATE("تعديل"),
    DELETE("حذف"),
    POST("ترحيل"),
    APPROVE("اعتماد"),
    REVERSE("قيد عكسي"),
    CLOSE_PERIOD("إقفال فترة"),
    REOPEN_PERIOD("إعادة فتح فترة"),
    BACKUP("نسخ احتياطي"),
    RESTORE("استعادة نسخة"),
    IMPORT("استيراد"),
    EXPORT("تصدير"),
    USER_SWITCH("تبديل مستخدم"),
    PERMISSION_DENIED("رفض صلاحية")
}
