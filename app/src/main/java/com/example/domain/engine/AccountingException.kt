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

    class DuplicateAccountCode(code: String) :
        AccountingException("رمز الحساب ($code) مسجل مسبقاً في هذه الشركة")

    class AccountHasMovementsCannotBeParent(code: String) :
        AccountingException("الحساب ($code) يحتوي على حركات مالية ولا يمكن تحويله إلى حساب تجميعي")

    class AccountCannotBeDeleted(reason: String) :
        AccountingException("لا يمكن حذف الحساب: $reason")

    class MissingExchangeRate(fromCode: String, toCode: String) :
        AccountingException("لا يوجد سعر صرف تاريخي معتمد من $fromCode إلى $toCode في تاريخ العملية")

    class EntityNotFound(entityName: String) :
        AccountingException("العنصر المطلوب غير موجود: $entityName")

    class ValidationError(reason: String) :
        AccountingException(reason)
}
