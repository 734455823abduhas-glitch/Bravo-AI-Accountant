package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.NormalBalance
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.math.BigDecimal
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class CoaExcelRow(
    val code: String,
    val parentCode: String?,
    val nameAr: String,
    val nameEn: String,
    val accountType: AccountType,
    val normalBalance: NormalBalance,
    val classification: AccountClassification,
    val isPostable: Boolean,
    val currencyCode: String?,
    val requireCostCenter: Boolean,
    val isActive: Boolean,
    val notes: String?,
    val hasExplicitAccountType: Boolean = true,
    val hasExplicitNormalBalance: Boolean = true
)

data class CoaExcelParseReport(
    val rows: List<CoaExcelRow>,
    val skippedEmptyRows: Int = 0,
    val rowErrors: List<String> = emptyList()
)

private enum class CoaColumn {
    CODE,
    PARENT_CODE,
    NAME_AR,
    NAME_EN,
    ACCOUNT_TYPE,
    NORMAL_BALANCE,
    CLASSIFICATION,
    IS_POSTABLE,
    CURRENCY_CODE,
    REQUIRE_COST_CENTER,
    IS_ACTIVE,
    NOTES
}

/**
 * Pure Kotlin OOXML (.xlsx) Excel generator & parser for Chart of Accounts,
 * with UTF-8 / UTF-16 CSV & TSV fallback support on import. Zero heavy external dependencies.
 */
object CoaExcelCodec {

    private val HEADERS_AR = listOf(
        "رقم الحساب",
        "الحساب الأب",
        "الاسم العربي",
        "الاسم الإنجليزي",
        "نوع الحساب",
        "طبيعة الحساب",
        "التصنيف",
        "حساب حركة",
        "العملة",
        "إلزام مركز تكلفة",
        "نشط",
        "ملاحظات"
    )

    private val HEADER_ALIASES: Map<String, CoaColumn> = buildMap {
        fun addAll(col: CoaColumn, vararg names: String) {
            names.forEach { put(normalizeHeader(it), col) }
        }
        addAll(
            CoaColumn.CODE,
            "رقم الحساب", "رمز الحساب", "كود الحساب", "الرمز", "الكود", "رقم",
            "code", "account code", "account_code", "account no", "account number", "acct code", "acc code", "id"
        )
        addAll(
            CoaColumn.PARENT_CODE,
            "الحساب الأب", "الحساب الاب", "رقم الحساب الأب", "رقم الحساب الاب", "رمز الأب", "رمز الاب",
            "الأب", "الاب", "الحساب الرئيسي",
            "parent", "parent code", "parent_code", "parent account", "parent_account", "parent acct"
        )
        addAll(
            CoaColumn.NAME_AR,
            "الاسم العربي", "اسم الحساب", "اسم الحساب العربي", "اسم الحساب عربي", "الاسم", "الحساب",
            "name", "account name", "account_name", "name ar", "name_ar", "arabic name", "description"
        )
        addAll(
            CoaColumn.NAME_EN,
            "الاسم الإنجليزي", "الاسم الانجليزي", "اسم الحساب الإنجليزي", "اسم الحساب الانجليزي",
            "name en", "name_en", "english name", "account name en"
        )
        addAll(
            CoaColumn.ACCOUNT_TYPE,
            "نوع الحساب", "النوع", "تصنيف رئيسي", "الفئة الرئيسية",
            "account type", "account_type", "type", "category"
        )
        addAll(
            CoaColumn.NORMAL_BALANCE,
            "طبيعة الحساب", "الطبيعة", "الرصيد الافتراضي", "اتجاه الرصيد",
            "normal balance", "normal_balance", "balance type", "nature", "dr cr", "debit credit"
        )
        addAll(
            CoaColumn.CLASSIFICATION,
            "التصنيف", "التصنيف المحاسبي", "النوع الفرعي",
            "classification", "sub type", "subtype", "class"
        )
        addAll(
            CoaColumn.IS_POSTABLE,
            "حساب حركة", "يقبل الترحيل", "قابل للترحيل", "حساب فرعي", "نوع المستوى",
            "postable", "is postable", "is_postable", "allow posting", "leaf"
        )
        addAll(
            CoaColumn.CURRENCY_CODE,
            "العملة", "رمز العملة", "currency", "currency code", "currency_code", "curr"
        )
        addAll(
            CoaColumn.REQUIRE_COST_CENTER,
            "إلزام مركز تكلفة", "الزام مركز تكلفة", "مركز تكلفة", "يتطلب مركز تكلفة",
            "require cost center", "require_cost_center", "cost center", "cost_center"
        )
        addAll(
            CoaColumn.IS_ACTIVE,
            "نشط", "الحالة", "مفعل", "active", "is active", "is_active", "status"
        )
        addAll(
            CoaColumn.NOTES,
            "ملاحظات", "بيان", "ملاحظة", "notes", "note", "remarks", "comment"
        )
    }

    fun exportToXlsx(accounts: List<AccountEntity>): ByteArray {
        val byId = accounts.associateBy { it.id }
        val ordered = sortHierarchy(accounts)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypesXml(includeGuideSheet = false))
            writeZipEntry(zos, "_rels/.rels", rootRelsXml())
            writeZipEntry(zos, "xl/workbook.xml", workbookXml(includeGuideSheet = false))
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml(includeGuideSheet = false))
            writeZipEntry(zos, "xl/styles.xml", stylesXml())
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml(ordered, byId))
        }
        return baos.toByteArray()
    }

    fun exportTemplateXlsx(): ByteArray {
        val sampleRows = listOf(
            listOf("1", "", "الأصول", "Assets", "الأصول", "مدين", "تصنيف عام", "لا", "", "لا", "نعم", "حساب رئيسي تجميعي"),
            listOf("11", "1", "الأصول المتداولة", "Current Assets", "الأصول", "مدين", "أصل متداول", "لا", "", "لا", "نعم", "مجموعة فرعية"),
            listOf("1101", "11", "النقدية والصناديق", "Cash & Cashboxes", "الأصول", "مدين", "نقدية وصناديق", "لا", "", "لا", "نعم", ""),
            listOf("110101", "1101", "الصندوق الرئيسي", "Main Cashbox", "الأصول", "مدين", "نقدية وصناديق", "نعم", "SAR", "لا", "نعم", "حساب حركة قابل للترحيل"),
            listOf("2", "", "الخصوم", "Liabilities", "الخصوم", "دائن", "تصنيف عام", "لا", "", "لا", "نعم", ""),
            listOf("21", "2", "الخصوم المتداولة", "Current Liabilities", "الخصوم", "دائن", "خصم متداول", "لا", "", "لا", "نعم", ""),
            listOf("2101", "21", "الموردون", "Suppliers", "الخصوم", "دائن", "الموردون والذمم الدائنة", "لا", "", "لا", "نعم", ""),
            listOf("210101", "2101", "ذمم الموردين التجاريين", "Trade Payables", "الخصوم", "دائن", "الموردون والذمم الدائنة", "نعم", "SAR", "لا", "نعم", ""),
            listOf("3", "", "حقوق الملكية", "Equity", "حقوق الملكية", "دائن", "تصنيف عام", "لا", "", "لا", "نعم", ""),
            listOf("31", "3", "رأس المال", "Capital", "حقوق الملكية", "دائن", "رأس المال", "لا", "", "لا", "نعم", ""),
            listOf("3101", "31", "رأس المال المدفوع", "Paid-in Capital", "حقوق الملكية", "دائن", "رأس المال", "نعم", "SAR", "لا", "نعم", ""),
            listOf("4", "", "الإيرادات", "Revenues", "الإيرادات", "دائن", "تصنيف عام", "لا", "", "لا", "نعم", ""),
            listOf("41", "4", "المبيعات", "Sales", "الإيرادات", "دائن", "إيرادات المبيعات", "لا", "", "لا", "نعم", ""),
            listOf("4101", "41", "إيرادات المبيعات", "Sales Revenue", "الإيرادات", "دائن", "إيرادات المبيعات", "نعم", "SAR", "لا", "نعم", ""),
            listOf("5", "", "المصروفات", "Expenses", "المصروفات", "مدين", "تصنيف عام", "لا", "", "لا", "نعم", ""),
            listOf("51", "5", "المصروفات الإدارية", "Administrative Expenses", "المصروفات", "مدين", "المصروفات الإدارية", "لا", "", "لا", "نعم", ""),
            listOf("5101", "51", "مصروفات إدارية وعمومية", "General & Admin Expenses", "المصروفات", "مدين", "المصروفات الإدارية", "نعم", "SAR", "لا", "نعم", ""),
            listOf("6", "", "تكلفة المبيعات والإنتاج", "Cost of Sales", "تكلفة المبيعات والإنتاج", "مدين", "تصنيف عام", "لا", "", "لا", "نعم", ""),
            listOf("61", "6", "تكلفة المبيعات", "Cost of Goods Sold", "تكلفة المبيعات والإنتاج", "مدين", "تكلفة المبيعات", "لا", "", "لا", "نعم", ""),
            listOf("6101", "61", "تكلفة البضاعة المباعة", "Cost of Goods Sold", "تكلفة المبيعات والإنتاج", "مدين", "تكلفة المبيعات", "نعم", "SAR", "لا", "نعم", "")
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypesXml(includeGuideSheet = true))
            writeZipEntry(zos, "_rels/.rels", rootRelsXml())
            writeZipEntry(zos, "xl/workbook.xml", workbookXml(includeGuideSheet = true))
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml(includeGuideSheet = true))
            writeZipEntry(zos, "xl/styles.xml", stylesXml())
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", rawRowsSheetXml(HEADERS_AR, sampleRows))
            writeZipEntry(zos, "xl/worksheets/sheet2.xml", templateGuideSheetXml())
        }
        return baos.toByteArray()
    }

    fun parseImportBytes(bytes: ByteArray): List<CoaExcelRow> = parseImportWithReport(bytes).rows

    fun parseImportWithReport(bytes: ByteArray): CoaExcelParseReport {
        if (bytes.isEmpty()) return CoaExcelParseReport(emptyList())
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val rawRows: List<List<String>> = if (isZip) {
            parseXlsxRows(bytes)
        } else {
            parseCsvRows(decodeTextBytes(bytes))
        }
        if (rawRows.isEmpty()) return CoaExcelParseReport(emptyList())

        val detectedHeader = detectHeaderMapping(rawRows)
        val headerRowIndex = detectedHeader?.first
        val columnMap: Map<CoaColumn, Int> = detectedHeader?.second ?: defaultPositionalColumnMap()
        val dataStartIndex = when {
            headerRowIndex != null -> headerRowIndex + 1
            rawRows.size > 1 && looksLikeHeaderRow(rawRows.first()) -> 1
            else -> 0
        }

        if (dataStartIndex >= rawRows.size) {
            return CoaExcelParseReport(emptyList())
        }

        val parsedRows = ArrayList<CoaExcelRow>()
        val rowErrors = ArrayList<String>()
        var skippedEmpty = 0

        for (idx in dataStartIndex until rawRows.size) {
            val cols = rawRows[idx]
            val excelRowNumber = idx + 1
            if (cols.all { it.isBlank() }) {
                skippedEmpty++
                continue
            }
            if (looksLikeHeaderRow(cols)) {
                continue
            }

            fun colVal(column: CoaColumn): String {
                val colIdx = columnMap[column] ?: return ""
                return cols.getOrNull(colIdx)?.trim().orEmpty()
            }

            val code = normalizeCodeCell(colVal(CoaColumn.CODE))
            val parentCode = normalizeCodeCell(colVal(CoaColumn.PARENT_CODE)).takeIf { it.isNotEmpty() }
            val rawNameAr = colVal(CoaColumn.NAME_AR)
            val rawNameEn = colVal(CoaColumn.NAME_EN)
            val nameAr = rawNameAr.ifBlank { rawNameEn }
            val nameEn = rawNameEn.ifBlank { nameAr }

            if (code.isBlank() && nameAr.isBlank()) {
                skippedEmpty++
                continue
            }
            if (code.isBlank()) {
                rowErrors.add("الصف $excelRowNumber: رقم الحساب مفقود ($nameAr)")
                continue
            }
            if (nameAr.isBlank()) {
                rowErrors.add("الصف $excelRowNumber ($code): اسم الحساب مفقود")
                continue
            }
            if (parentCode != null && parentCode == code) {
                rowErrors.add("الصف $excelRowNumber ($code): لا يمكن أن يكون الحساب أباً لنفسه")
                continue
            }

            val rawType = colVal(CoaColumn.ACCOUNT_TYPE)
            val parsedType = if (rawType.isBlank()) null else parseAccountTypeStrict(rawType)
            if (rawType.isNotBlank() && parsedType == null) {
                rowErrors.add("الصف $excelRowNumber ($code): نوع الحساب غير معروف ($rawType)")
                continue
            }

            val resolvedType = parsedType ?: inferAccountTypeFromCode(code) ?: AccountType.EXPENSE
            val rawBalance = colVal(CoaColumn.NORMAL_BALANCE)
            val parsedBalance = if (rawBalance.isBlank()) null else parseNormalBalanceStrict(rawBalance)
            if (rawBalance.isNotBlank() && parsedBalance == null) {
                rowErrors.add("الصف $excelRowNumber ($code): طبيعة الحساب غير صالحة ($rawBalance)")
                continue
            }
            val resolvedBalance = parsedBalance ?: resolvedType.defaultNormalBalance

            val classification = parseClassification(colVal(CoaColumn.CLASSIFICATION), resolvedType)
            val isPostable = parseBoolean(colVal(CoaColumn.IS_POSTABLE), defaultValue = true)
            val currencyCode = colVal(CoaColumn.CURRENCY_CODE).uppercase().takeIf { it.isNotEmpty() }
            val requireCc = parseBoolean(colVal(CoaColumn.REQUIRE_COST_CENTER), defaultValue = false)
            val isActive = parseBoolean(colVal(CoaColumn.IS_ACTIVE), defaultValue = true)
            val notes = colVal(CoaColumn.NOTES).takeIf { it.isNotEmpty() }

            parsedRows.add(
                CoaExcelRow(
                    code = code,
                    parentCode = parentCode,
                    nameAr = nameAr,
                    nameEn = nameEn,
                    accountType = resolvedType,
                    normalBalance = resolvedBalance,
                    classification = classification,
                    isPostable = isPostable,
                    currencyCode = currencyCode,
                    requireCostCenter = requireCc,
                    isActive = isActive,
                    notes = notes,
                    hasExplicitAccountType = parsedType != null,
                    hasExplicitNormalBalance = parsedBalance != null
                )
            )
        }

        return CoaExcelParseReport(
            rows = parsedRows,
            skippedEmptyRows = skippedEmpty,
            rowErrors = rowErrors
        )
    }

    private fun defaultPositionalColumnMap(): Map<CoaColumn, Int> = mapOf(
        CoaColumn.CODE to 0,
        CoaColumn.PARENT_CODE to 1,
        CoaColumn.NAME_AR to 2,
        CoaColumn.NAME_EN to 3,
        CoaColumn.ACCOUNT_TYPE to 4,
        CoaColumn.NORMAL_BALANCE to 5,
        CoaColumn.CLASSIFICATION to 6,
        CoaColumn.IS_POSTABLE to 7,
        CoaColumn.CURRENCY_CODE to 8,
        CoaColumn.REQUIRE_COST_CENTER to 9,
        CoaColumn.IS_ACTIVE to 10,
        CoaColumn.NOTES to 11
    )

    private fun detectHeaderMapping(rawRows: List<List<String>>): Pair<Int, Map<CoaColumn, Int>>? {
        val scanLimit = minOf(rawRows.size, 10)
        var bestRowIdx: Int? = null
        var bestMap: Map<CoaColumn, Int>? = null
        var bestScore = 0

        for (rIdx in 0 until scanLimit) {
            val row = rawRows[rIdx]
            if (row.all { it.isBlank() }) continue
            val mapped = LinkedHashMap<CoaColumn, Int>()
            row.forEachIndexed { cIdx, cell ->
                val col = matchHeaderColumn(cell)
                if (col != null && col !in mapped) {
                    mapped[col] = cIdx
                }
            }
            val hasCodeAndName = (CoaColumn.CODE in mapped) &&
                (CoaColumn.NAME_AR in mapped || CoaColumn.NAME_EN in mapped)
            val score = mapped.size + if (hasCodeAndName) 5 else 0
            if (mapped.size >= 2 && hasCodeAndName && score > bestScore) {
                bestScore = score
                bestRowIdx = rIdx
                bestMap = mapped
            }
        }
        return if (bestRowIdx != null && bestMap != null) bestRowIdx to bestMap else null
    }

    private fun looksLikeHeaderRow(row: List<String>): Boolean {
        val matches = row.mapNotNull { matchHeaderColumn(it) }.toSet()
        return CoaColumn.CODE in matches && (CoaColumn.NAME_AR in matches || CoaColumn.NAME_EN in matches)
    }

    private fun matchHeaderColumn(raw: String): CoaColumn? {
        val norm = normalizeHeader(raw)
        if (norm.isEmpty()) return null
        HEADER_ALIASES[norm]?.let { return it }
        return null
    }

    private fun normalizeHeader(raw: String): String {
        val cleaned = raw
            .removePrefix("\uFEFF")
            .trim()
            .lowercase()
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace('*', ' ')
            .replace(Regex("[():/]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned
    }

    private fun normalizeCodeCell(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Handle Excel numeric formatting such as "1101.0" or "1.10101E+5"
        if (trimmed.matches(Regex("^-?\\d+\\.0+$"))) {
            return trimmed.substringBefore('.')
        }
        if (trimmed.matches(Regex("^-?\\d+(?:\\.\\d+)?[eE][+-]?\\d+$"))) {
            return runCatching {
                BigDecimal(trimmed).stripTrailingZeros().toPlainString()
            }.getOrDefault(trimmed)
        }
        return trimmed
    }

    private fun inferAccountTypeFromCode(code: String): AccountType? {
        return when (code.firstOrNull()) {
            '1' -> AccountType.ASSET
            '2' -> AccountType.LIABILITY
            '3' -> AccountType.EQUITY
            '4' -> AccountType.REVENUE
            '5' -> AccountType.EXPENSE
            '6' -> AccountType.COST_OF_SALES
            else -> null
        }
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, Charset.forName("UTF-16LE"))
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, Charset.forName("UTF-16BE"))
            }
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun sortHierarchy(accounts: List<AccountEntity>): List<AccountEntity> {
        val childrenMap = accounts.groupBy { it.parentId }
        val result = ArrayList<AccountEntity>(accounts.size)
        fun walk(parentId: Long?) {
            childrenMap[parentId].orEmpty().sortedBy { it.code }.forEach { acc ->
                result.add(acc)
                walk(acc.id)
            }
        }
        walk(null)
        return result
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun contentTypesXml(includeGuideSheet: Boolean): String = buildString {
        appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        appendLine("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        appendLine("    <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        appendLine("    <Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        appendLine("    <Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        appendLine("    <Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        if (includeGuideSheet) {
            appendLine("    <Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        }
        appendLine("    <Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        append("</Types>")
    }

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(includeGuideSheet: Boolean): String = buildString {
        appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        appendLine("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
        appendLine("    <sheets>")
        appendLine("        <sheet name=\"شجرة الحسابات\" sheetId=\"1\" r:id=\"rId1\"/>")
        if (includeGuideSheet) {
            appendLine("        <sheet name=\"تعليمات الاستيراد\" sheetId=\"2\" r:id=\"rId2\"/>")
        }
        appendLine("    </sheets>")
        append("</workbook>")
    }

    private fun workbookRelsXml(includeGuideSheet: Boolean): String = buildString {
        val styleRelId = if (includeGuideSheet) "rId3" else "rId2"
        appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        appendLine("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        appendLine("    <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>")
        if (includeGuideSheet) {
            appendLine("    <Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>")
        }
        appendLine("    <Relationship Id=\"$styleRelId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
        append("</Relationships>")
    }

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <fonts count="2">
                <font><sz val="11"/><name val="Arial"/></font>
                <font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Arial"/></font>
            </fonts>
            <fills count="3">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FF0D1B2A"/></patternFill></fill>
            </fills>
            <borders count="1">
                <border><left/><right/><top/><bottom/><diagonal/></border>
            </borders>
            <cellStyleXfs count="1">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
            </cellStyleXfs>
            <cellXfs count="2">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
            </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun sheetXml(
        accounts: List<AccountEntity>,
        byId: Map<Long, AccountEntity>
    ): String {
        val dataRows = accounts.map { acc ->
            val parentCode = acc.parentId?.let { byId[it]?.code }.orEmpty()
            listOf(
                acc.code,
                parentCode,
                acc.nameAr,
                acc.nameEn,
                acc.accountType.name,
                acc.normalBalance.name,
                acc.classification.name,
                if (acc.isPostable) "نعم" else "لا",
                acc.currencyCode.orEmpty(),
                if (acc.requireCostCenter) "نعم" else "لا",
                if (acc.isActive) "نعم" else "لا",
                acc.notes.orEmpty()
            )
        }
        return rawRowsSheetXml(HEADERS_AR, dataRows)
    }

    private fun templateGuideSheetXml(): String {
        val guideHeaders = listOf("العمود", "إلزامي؟", "القيم المقبولة (عربي / إنجليزي)", "ملاحظات")
        val guideRows = listOf(
            listOf("رقم الحساب (Code)", "نعم", "نص أو أرقام مثل 110103", "يجب أن يكون فريداً على مستوى الشركة"),
            listOf("الحساب الأب (Parent Code)", "اختياري", "رمز الحساب الأب مثل 1101", "اتركه فارغاً للحسابات الرئيسية الجذرية"),
            listOf("الاسم العربي (Name Ar)", "نعم", "اسم الحساب بالعربية", "أو الاسم العام عند الاستيراد من ملف إنجليزي"),
            listOf("الاسم الإنجليزي (Name En)", "اختياري", "اسم الحساب بالإنجليزية", "يؤخذ من الاسم العربي إذا تُرك فارغاً"),
            listOf("نوع الحساب (Account Type)", "اختياري للحساب الفرعي", "الأصول/ASSET، الخصوم/LIABILITY، حقوق الملكية/EQUITY، الإيرادات/REVENUE، المصروفات/EXPENSE، تكلفة المبيعات/COST_OF_SALES", "يرثه الحساب الفرعي تلقائياً من الحساب الأب"),
            listOf("طبيعة الحساب (Normal Balance)", "اختياري", "مدين / DEBIT، دائن / CREDIT", "تُحدد افتراضياً حسب نوع الحساب إذا تُركت فارغة"),
            listOf("حساب حركة (Is Postable)", "اختياري", "نعم / لا / true / false", "الافتراضي نعم للحسابات الطرفية"),
            listOf("العملة / مركز التكلفة / نشط", "اختياري", "SAR أو USD / نعم أو لا", "تُقبل القيم العربية والإنجليزية")
        )
        return rawRowsSheetXml(guideHeaders, guideRows)
    }

    private fun rawRowsSheetXml(headers: List<String>, dataRows: List<List<String>>): String {
        val sb = StringBuilder(4096)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews>")
        sb.append("<sheetData>")

        appendRow(sb, 1, headers, styleId = 1)
        dataRows.forEachIndexed { idx, row ->
            appendRow(sb, idx + 2, row, styleId = 0)
        }

        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun appendRow(sb: StringBuilder, rowIndex: Int, values: List<String>, styleId: Int) {
        sb.append("<row r=\"").append(rowIndex).append("\">")
        values.forEachIndexed { colIndex, value ->
            val colRef = colLetter(colIndex) + rowIndex
            sb.append("<c r=\"").append(colRef).append("\" s=\"").append(styleId)
                .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                .append(escapeXml(value))
                .append("</t></is></c>")
        }
        sb.append("</row>")
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun parseXlsxRows(bytes: ByteArray): List<List<String>> {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedKey = entry.name.trimStart('/').lowercase()
                    entries[normalizedKey] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedstrings.xml"]?.let {
            parseSharedStrings(String(it, StandardCharsets.UTF_8))
        } ?: emptyList()

        val firstSheetFromWorkbook = resolveFirstSheetPath(entries)
        val sheetEntryName = firstSheetFromWorkbook?.takeIf { it in entries }
            ?: entries.keys
                .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .sortedWith(compareBy({ extractSheetNumber(it) }, { it }))
                .firstOrNull()
            ?: return emptyList()

        val sheetXml = String(entries[sheetEntryName]!!, StandardCharsets.UTF_8)
        return parseSheetXml(sheetXml, sharedStrings)
    }

    private fun extractSheetNumber(path: String): Int {
        val digits = path.substringAfterLast('/').filter { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun resolveFirstSheetPath(entries: Map<String, ByteArray>): String? {
        val workbookBytes = entries["xl/workbook.xml"] ?: return null
        val relsBytes = entries["xl/_rels/workbook.xml.rels"] ?: return null
        val firstSheetRelId = parseFirstSheetRelId(String(workbookBytes, StandardCharsets.UTF_8)) ?: return null
        val target = parseRelTarget(String(relsBytes, StandardCharsets.UTF_8), firstSheetRelId) ?: return null
        val cleanedTarget = target.trimStart('/').lowercase()
        return if (cleanedTarget.startsWith("xl/")) cleanedTarget else "xl/$cleanedTarget"
    }

    private fun parseFirstSheetRelId(xml: String): String? {
        return runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "sheet") {
                    for (i in 0 until parser.attributeCount) {
                        val attrName = localName(parser.getAttributeName(i))
                        if (attrName == "id") {
                            return@runCatching parser.getAttributeValue(i)
                        }
                    }
                }
                event = parser.next()
            }
            null
        }.getOrNull()
    }

    private fun parseRelTarget(xml: String, relId: String): String? {
        return runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    if (id == relId) {
                        return@runCatching parser.getAttributeValue(null, "Target")
                    }
                }
                event = parser.next()
            }
            null
        }.getOrNull()
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val list = ArrayList<String>()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = localName(parser.name)
                    if (tag == "si") {
                        insideSi = true
                        current.setLength(0)
                    } else if (insideSi && tag == "t") {
                        current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localName(parser.name) == "si") {
                        list.add(current.toString())
                        insideSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var currentRow: MutableList<String>? = null
        var currentColIdx = 0
        var cellType = ""
        val cellText = StringBuilder()
        var inCell = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = localName(parser.name)
                    when (tag) {
                        "row" -> {
                            currentRow = ArrayList()
                            currentColIdx = 0
                        }
                        "c" -> {
                            inCell = true
                            cellText.setLength(0)
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIdx = if (!ref.isNullOrBlank()) {
                                refToColIndex(ref)
                            } else {
                                currentRow?.size ?: 0
                            }
                        }
                        "v", "t" -> {
                            if (inCell) {
                                cellText.append(parser.nextText())
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localName(parser.name)
                    when (tag) {
                        "c" -> {
                            val row = currentRow
                            if (row != null) {
                                while (row.size <= currentColIdx) row.add("")
                                val rawVal = cellText.toString()
                                val resolved = when (cellType) {
                                    "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                    "b" -> if (rawVal == "1" || rawVal.equals("true", ignoreCase = true)) "true" else "false"
                                    else -> rawVal
                                }
                                row[currentColIdx] = resolved
                            }
                            inCell = false
                        }
                        "row" -> {
                            currentRow?.let { if (it.any { cell -> cell.isNotBlank() }) rows.add(it) }
                            currentRow = null
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun localName(raw: String): String = raw.substringAfterLast(':')

    private fun refToColIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                idx = idx * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseCsvRows(raw: String): List<List<String>> {
        val cleaned = raw.removePrefix("\uFEFF")
        val nonEmptyLines = cleaned.lines().filter { it.isNotBlank() }
        if (nonEmptyLines.isEmpty()) return emptyList()

        val delimiter = detectCsvDelimiter(nonEmptyLines)
        return nonEmptyLines.map { line ->
            val result = ArrayList<String>()
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                if (ch == '"') {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                } else if (ch == delimiter && !inQuotes) {
                    result.add(sb.toString())
                    sb.setLength(0)
                } else {
                    sb.append(ch)
                }
                i++
            }
            result.add(sb.toString())
            result
        }
    }

    private fun detectCsvDelimiter(nonEmptyLines: List<String>): Char {
        val sampleLines = nonEmptyLines.take(10)
        val candidates = listOf(',', ';', '\t')
        return candidates.maxByOrNull { delim -> sampleLines.sumOf { line -> countUnquoted(line, delim) } }
            ?.takeIf { delim -> sampleLines.any { line -> countUnquoted(line, delim) > 0 } }
            ?: ','
    }

    private fun countUnquoted(line: String, target: Char): Int {
        var inQuotes = false
        var count = 0
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == target && !inQuotes) count++
        }
        return count
    }

    private fun parseAccountTypeStrict(raw: String?): AccountType? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        val exact = AccountType.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) || it.labelAr == v
        }
        if (exact != null) return exact

        val norm = normalizeHeader(v)
        return when {
            norm in setOf("asset", "assets", "اصل", "اصول", "الاصول", "أصول") -> AccountType.ASSET
            norm in setOf("liability", "liabilities", "خصم", "خصوم", "الخصوم", "التزام", "التزامات", "الالتزامات") -> AccountType.LIABILITY
            norm in setOf("equity", "capital", "حقوق الملكيه", "حقوق ملكيه", "ملكيه", "الملكيه", "راس المال") -> AccountType.EQUITY
            norm in setOf("revenue", "revenues", "income", "sales", "ايراد", "ايرادات", "الايرادات", "مبيعات") -> AccountType.REVENUE
            norm in setOf("cost of sales", "cost_of_sales", "cogs", "تكلفه", "تكلفه المبيعات", "تكلفه الانتاج", "تكلفه المبيعات والانتاج") -> AccountType.COST_OF_SALES
            norm in setOf("expense", "expenses", "cost", "مصروف", "مصروفات", "المصروفات", "نفقات") -> AccountType.EXPENSE
            norm.contains("اصل") || norm.contains("اصول") -> AccountType.ASSET
            norm.contains("خصوم") || norm.contains("التزام") -> AccountType.LIABILITY
            norm.contains("ملكيه") -> AccountType.EQUITY
            norm.contains("تكلفه") -> AccountType.COST_OF_SALES
            norm.contains("ايراد") -> AccountType.REVENUE
            norm.contains("مصروف") -> AccountType.EXPENSE
            else -> null
        }
    }

    private fun parseNormalBalanceStrict(raw: String?): NormalBalance? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        NormalBalance.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) || it.labelAr == v
        }?.let { return it }

        return when (normalizeHeader(v)) {
            "مدين", "debit", "dr", "d" -> NormalBalance.DEBIT
            "دائن", "credit", "cr", "c" -> NormalBalance.CREDIT
            else -> null
        }
    }

    private fun parseClassification(raw: String?, type: AccountType): AccountClassification {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return AccountClassification.GENERAL
        val norm = normalizeHeader(v)
        return AccountClassification.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) ||
                it.labelAr == v ||
                normalizeHeader(it.labelAr) == norm
        } ?: AccountClassification.entries.firstOrNull { it.recommendedType == type }
            ?: AccountClassification.GENERAL
    }

    private fun parseBoolean(raw: String?, defaultValue: Boolean): Boolean {
        val v = raw?.trim()?.lowercase().orEmpty()
        if (v.isEmpty()) return defaultValue
        return when (v) {
            "1", "true", "yes", "y", "نعم", "صح", "نشط", "حركة", "مفعل", "فرعي", "قابل للترحيل" -> true
            "0", "false", "no", "n", "لا", "خطأ", "موقوف", "تجميعي", "غير نشط", "رئيسي" -> false
            else -> defaultValue
        }
    }
}
