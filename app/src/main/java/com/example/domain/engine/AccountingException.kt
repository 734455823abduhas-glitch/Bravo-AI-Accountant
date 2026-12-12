package com.example.domain.engine

import java.math.BigDecimal

sealed class AccountingException(override val message: String) : Exception(message) {
    class PermissionDenied(username: String, permissionLabel: String) :
        AccountingException("ليس لدى المستخدم ($username) صلاحية: $permissionLabel")

    class UnbalancedEntry(debit: BigDecimal, credit: BigDecimal) :
        AccountingException("القيد غير متوازن: مجموع المدين ($debit) لا يساوي مجموع الدائن ($credit)")

    class MinimumLinesRequired :
        AccountingException("يجب أن يحتوي القيد المحاسبي على سطرين على الأقل")

    class InvalidLineAmount(lineIndex: Int) :
        AccountingException("مبلغ غير صالح في السطر رقم $lineIndex: يجب إدخال قيمة موجبة في المدين أو الدائن فقط")

    class NonPostableAccount(code: String, nameAr: String) :
        AccountingException("الحساب ($code - $nameAr) حساب تجميعي رئيسي ولا يقبل الترحيل المباشر")

    class InactiveAccount(code: String) :
        AccountingException("الحساب ($code) موقوف ولا يمكن استخدامه في القيود")

    class CostCenterRequired(code: String) :
        AccountingException("الحساب ($code) يتطلب تحديد مركز تكلفة")

    class CurrencyMismatch(code: String, expected: String, actual: String) :
        AccountingException("عملة السطر ($actual) لا تطابق عملة الحساب المقيدة ($code: $expected)")

    class EntryAlreadyPosted(entryNumber: String) :
        AccountingException("لا يمكن تعديل أو حذف القيد المرحل ($entryNumber)؛ استخدم القيد العكسي للتصحيح")

    class CannotReverseEntry(entryNumber: String, reason: String) :
        AccountingException("لا يمكن عكس القيد ($entryNumber): $reason")

    class DocumentAlreadyPosted(docNumber: String) :
        AccountingException("تم ترحيل المستند ($docNumber) مسبقاً ولا يمكن تكرار ترحيله")

    class PeriodClosed(periodName: String) :
        AccountingException("الفترة المالية ($periodName) مغلقة ولا يُسمح بالترحيل إليها")

    class FiscalYearClosed(yearCode: String) :
        AccountingException("السنة المالية ($yearCode) مغلقة بالكامل")

    class NoMatchingFiscalPeriod :
        AccountingException("لا توجد فترة مالية مطابقة لتاريخ القيد المحدد")

    class CannotClosePeriodWithDrafts(periodName: String, draftCount: Int) :
        AccountingException("لا يمكن إقفال الفترة ($periodName) لوجود $draftCount قيود غير مرحلة (مسودات)")

    class CannotCloseYearWithDrafts(yearCode: String, draftCount: Int) :
        AccountingException("لا يمكن إقفال السنة المالية ($yearCode) لوجود $draftCount قيود مسودة غير مرحلة")

    class DuplicateAccountCode(code: String) :
        AccountingException("رمز الحساب ($code) مسجل مسبقاً في هذه الشركة")

    class AccountHasMovementsCannotBeParent(code: String) :
        AccountingException("الحساب ($code) يحتوي على حركات مالية ولا يمكن تحويله إلى حساب تجميعي")

    class AccountHasChildrenCannotBePostable(code: String) :
        AccountingException("الحساب ($code) يحتوي على حسابات فرعية ولا يمكن تحويله إلى حساب حركة")

    class AccountCycleNotAllowed(code: String) :
        AccountingException("لا يمكن جعل الحساب ($code) أباً لنفسه أو لأحد حساباته الفرعية")

    class AccountCannotBeDeleted(reason: String) :
        AccountingException("لا يمكن حذف الحساب: $reason")

    class UnbalancedOpeningBalance(debit: BigDecimal, credit: BigDecimal) :
        AccountingException("الأرصدة الافتتاحية غير متوازنة: إجمالي المدين ($debit) لا يساوي إجمالي الدائن ($credit)")

    class OpeningBalanceAlreadyApproved(batchNumber: String) :
        AccountingException("تم اعتماد دفعة الأرصدة الافتتاحية ($batchNumber) مسبقاً ولا يمكن تعديلها أو حذفها")

    class OpeningBalanceMinimumLinesRequired :
        AccountingException("يجب إدخال سطرين متوازنين على الأقل لاعتماد الأرصدة الافتتاحية")

    class DuplicateAccountMapping(entityLabel: String, refCode: String) :
        AccountingException("يوجد ربط محاسبي مسجل مسبقاً لـ ($entityLabel) بالرمز ($refCode) لنفس الدور المحاسبي")

    class MappingAccountMustBePostable(code: String) :
        AccountingException("يجب ربط الكيان بحساب حركة نشط وقابل للترحيل؛ الحساب ($code) غير مؤهل")

    class MissingExchangeRate(fromCode: String, toCode: String) :
        AccountingException("لا يوجد سعر صرف تاريخي معتمد من $fromCode إلى $toCode في تاريخ العملية")

    class InsufficientStock(itemName: String, warehouseName: String, available: BigDecimal, requested: BigDecimal) :
        AccountingException("رصيد المخزون غير كافٍ للصنف ($itemName) في ($warehouseName): المتاح $available والمطلوب $requested")

    class CreditLimitExceeded(partyName: String, limit: BigDecimal, projectedBalance: BigDecimal) :
        AccountingException("تجاوز حد الائتمان للعميل ($partyName): الحد المعتمد $limit والرصيد المتوقع $projectedBalance")

    class DuplicateDepreciationRun(assetCode: String, periodKey: String) :
        AccountingException("تم تشغيل إهلاك الأصل ($assetCode) للفترة ($periodKey) مسبقاً")

    class InvalidPinCredentials :
        AccountingException("اسم المستخدم أو رمز الدخول (PIN) غير صحيح")

    class AccountLockedOut(remainingSeconds: Long) :
        AccountingException("تم إيقاف المحاولات مؤقتاً بعد تكرار الرمز الخاطئ؛ حاول بعد $remainingSeconds ثانية")

    class SessionLocked :
        AccountingException("الجلسة مقفلة أو غير مصادق عليها؛ يرجى تسجيل الدخول برمز PIN أولاً")

    class EntityNotFound(entityName: String) :
        AccountingException("العنصر المطلوب غير موجود: $entityName")

    class ValidationError(reason: String) :
        AccountingException(reason)
}
