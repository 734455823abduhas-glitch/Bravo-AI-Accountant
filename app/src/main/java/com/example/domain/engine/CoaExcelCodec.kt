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
    val notes: String?
)

/**
 * Pure Kotlin OOXML (.xlsx) Excel generator & parser for Chart of Accounts,
 * with UTF-8 CSV fallback support on import. Zero heavy external dependencies.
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

    fun exportToXlsx(accounts: List<AccountEntity>): ByteArray {
        val byId = accounts.associateBy { it.id }
        val ordered = sortHierarchy(accounts)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zos, "_rels/.rels", rootRelsXml())
            writeZipEntry(zos, "xl/workbook.xml", workbookXml())
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml())
            writeZipEntry(zos, "xl/styles.xml", stylesXml())
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml(ordered, byId))
        }
        return baos.toByteArray()
    }

    fun parseImportBytes(bytes: ByteArray): List<CoaExcelRow> {
        if (bytes.isEmpty()) return emptyList()
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val rawRows: List<List<String>> = if (isZip) {
            parseXlsxRows(bytes)
        } else {
            parseCsvRows(String(bytes, StandardCharsets.UTF_8))
        }
        if (rawRows.size <= 1) return emptyList()

        // Skip header row
        return rawRows.drop(1).mapNotNull { cols ->
            val code = cols.getOrNull(0)?.trim().orEmpty()
            val nameAr = cols.getOrNull(2)?.trim().orEmpty()
            if (code.isBlank() || nameAr.isBlank()) return@mapNotNull null

            val parentCode = cols.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val nameEn = cols.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() } ?: nameAr
            val accountType = parseAccountType(cols.getOrNull(4))
            val normalBalance = parseNormalBalance(cols.getOrNull(5), accountType)
            val classification = parseClassification(cols.getOrNull(6), accountType)
            val isPostable = parseBoolean(cols.getOrNull(7), defaultValue = true)
            val currencyCode = cols.getOrNull(8)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val requireCc = parseBoolean(cols.getOrNull(9), defaultValue = false)
            val isActive = parseBoolean(cols.getOrNull(10), defaultValue = true)
            val notes = cols.getOrNull(11)?.trim()?.takeIf { it.isNotEmpty() }

            CoaExcelRow(
                code = code,
                parentCode = parentCode,
                nameAr = nameAr,
                nameEn = nameEn,
                accountType = accountType,
                normalBalance = normalBalance,
                classification = classification,
                isPostable = isPostable,
                currencyCode = currencyCode,
                requireCostCenter = requireCc,
                isActive = isActive,
                notes = notes
            )
        }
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

    private fun contentTypesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets>
                <sheet name="شجرة الحسابات" sheetId="1" r:id="rId1"/>
            </sheets>
        </workbook>
    """.trimIndent()

    private fun workbookRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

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
        val sb = StringBuilder(4096)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews>")
        sb.append("<sheetData>")

        appendRow(sb, 1, HEADERS_AR, styleId = 1)

        accounts.forEachIndexed { idx, acc ->
            val parentCode = acc.parentId?.let { byId[it]?.code }.orEmpty()
            val values = listOf(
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
            appendRow(sb, idx + 2, values, styleId = 0)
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
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(String(it, StandardCharsets.UTF_8)) }
            ?: emptyList()

        val sheetEntryName = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .minOrNull()
            ?: return emptyList()

        val sheetXml = String(entries[sheetEntryName]!!, StandardCharsets.UTF_8)
        return parseSheetXml(sheetXml, sharedStrings)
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
                                val resolved = if (cellType == "s") {
                                    rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                } else {
                                    rawVal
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
        return cleaned.lines()
            .filter { it.isNotBlank() }
            .map { line ->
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
                    } else if (ch == ',' && !inQuotes) {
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

    private fun parseAccountType(raw: String?): AccountType {
        val v = raw?.trim().orEmpty()
        return AccountType.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) || it.labelAr == v
        } ?: when {
            v.contains("أصل") || v.contains("أصول") -> AccountType.ASSET
            v.contains("خصوم") || v.contains("التزام") -> AccountType.LIABILITY
            v.contains("ملكية") -> AccountType.EQUITY
            v.contains("إيراد") -> AccountType.REVENUE
            v.contains("تكلفة") -> AccountType.COST_OF_SALES
            else -> AccountType.EXPENSE
        }
    }

    private fun parseNormalBalance(raw: String?, type: AccountType): NormalBalance {
        val v = raw?.trim().orEmpty()
        return NormalBalance.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) || it.labelAr == v
        } ?: type.defaultNormalBalance
    }

    private fun parseClassification(raw: String?, type: AccountType): AccountClassification {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return AccountClassification.GENERAL
        return AccountClassification.entries.firstOrNull {
            it.name.equals(v, ignoreCase = true) || it.labelAr == v
        } ?: AccountClassification.entries.firstOrNull { it.recommendedType == type }
            ?: AccountClassification.GENERAL
    }

    private fun parseBoolean(raw: String?, defaultValue: Boolean): Boolean {
        val v = raw?.trim()?.lowercase().orEmpty()
        if (v.isEmpty()) return defaultValue
        return when (v) {
            "1", "true", "yes", "y", "نعم", "صح", "نشط", "حركة" -> true
            "0", "false", "no", "n", "لا", "خطأ", "موقوف", "تجميعي" -> false
            else -> defaultValue
        }
    }
}
