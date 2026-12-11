package com.example.domain.engine

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.core.date.DateUtils
import com.example.data.local.entity.CompanyEntity
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportTableData(
    val titleAr: String,
    val subtitleAr: String,
    val company: CompanyEntity,
    val fiscalPeriodLabel: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val footerTotals: List<String> = emptyList()
)

/**
 * Generates real RTL Arabic multi-page PDF documents using android.graphics.pdf.PdfDocument,
 * styled OOXML .xlsx spreadsheets, and system Android PrintManager jobs.
 */
object ReportExportManager {

    fun generatePdfBytes(data: ReportTableData): ByteArray {
        val doc = try {
            PdfDocument()
        } catch (_: Throwable) {
            return buildFallbackPdf14Bytes(data)
        }
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 28f
            val contentWidth = pageWidth - margin * 2f

            val headerBgPaint = Paint().apply { color = Color.rgb(13, 27, 42); style = Paint.Style.FILL }
            val tableHeaderBgPaint = Paint().apply { color = Color.rgb(22, 66, 91); style = Paint.Style.FILL }
            val zebraPaint = Paint().apply { color = Color.rgb(245, 248, 250); style = Paint.Style.FILL }
            val footerBgPaint = Paint().apply { color = Color.rgb(230, 240, 236); style = Paint.Style.FILL }
            val borderPaint = Paint().apply { color = Color.rgb(210, 218, 226); strokeWidth = 0.8f; style = Paint.Style.STROKE }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 230, 238)
                textSize = 9.5f
                textAlign = Paint.Align.RIGHT
            }
            val metaLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 230, 238)
                textSize = 9.5f
                textAlign = Paint.Align.LEFT
            }
            val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(25, 35, 45)
                textSize = 8.5f
                textAlign = Paint.Align.RIGHT
            }
            val totalCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 59, 46)
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }

            val colCount = data.headers.size.coerceAtLeast(1)
            val colWidth = contentWidth / colCount
            val rowHeight = 20f
            val topBannerHeight = 76f
            val tableHeaderHeight = 24f
            val bottomMargin = 36f

            val allRows = data.rows
            val rowsPerPage = ((pageHeight - margin - topBannerHeight - tableHeaderHeight - bottomMargin) / rowHeight).toInt().coerceAtLeast(10)
            val totalPages = ((allRows.size + (if (data.footerTotals.isNotEmpty()) 1 else 0)).coerceAtLeast(1) + rowsPerPage - 1) / rowsPerPage

            var rowIndex = 0
            for (pageIdx in 1..totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                // Top Official Company Header
                canvas.drawRect(margin, margin, pageWidth - margin, margin + topBannerHeight, headerBgPaint)
                canvas.drawText(data.company.nameAr, pageWidth - margin - 12f, margin + 22f, titlePaint)
                canvas.drawText(data.titleAr, pageWidth - margin - 12f, margin + 41f, titlePaint)
                canvas.drawText("${data.subtitleAr} | الفترة: ${data.fiscalPeriodLabel}", pageWidth - margin - 12f, margin + 60f, metaPaint)

                val taxStr = data.company.taxNumber?.let { "الرقم الضريبي: $it" } ?: "العملة: ${data.company.baseCurrencyCode}"
                canvas.drawText(taxStr, margin + 12f, margin + 22f, metaLeftPaint)
                canvas.drawText("التاريخ: ${DateUtils.formatDate(System.currentTimeMillis())}", margin + 12f, margin + 41f, metaLeftPaint)

                var y = margin + topBannerHeight + 6f
                // Table Headers (RTL right-to-left)
                canvas.drawRect(margin, y, pageWidth - margin, y + tableHeaderHeight, tableHeaderBgPaint)
                for (c in 0 until colCount) {
                    val cellRight = pageWidth - margin - (c * colWidth) - 5f
                    val hText = truncateText(data.headers[c], thPaint, colWidth - 8f)
                    canvas.drawText(hText, cellRight, y + 15f, thPaint)
                }
                y += tableHeaderHeight

                var printedOnPage = 0
                while (rowIndex < allRows.size && printedOnPage < rowsPerPage) {
                    if (printedOnPage % 2 == 1) {
                        canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, zebraPaint)
                    }
                    canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, borderPaint)
                    val row = allRows[rowIndex]
                    for (c in 0 until colCount) {
                        val cellRight = pageWidth - margin - (c * colWidth) - 5f
                        val txt = truncateText(row.getOrNull(c).orEmpty(), cellPaint, colWidth - 8f)
                        canvas.drawText(txt, cellRight, y + 14f, cellPaint)
                    }
                    y += rowHeight
                    rowIndex++
                    printedOnPage++
                }

                if (rowIndex == allRows.size && data.footerTotals.isNotEmpty() && y + rowHeight <= pageHeight - bottomMargin) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight + 2f, footerBgPaint)
                    for (c in 0 until colCount) {
                        val cellRight = pageWidth - margin - (c * colWidth) - 5f
                        val txt = truncateText(data.footerTotals.getOrNull(c).orEmpty(), totalCellPaint, colWidth - 8f)
                        canvas.drawText(txt, cellRight, y + 15f, totalCellPaint)
                    }
                }

                canvas.drawText(
                    "Bravo AI Accountant  |  صفحة $pageIdx من $totalPages",
                    pageWidth / 2f,
                    pageHeight - 16f,
                    pageNumPaint
                )
                doc.finishPage(page)
            }

            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            baos.toByteArray()
        } catch (err: Throwable) {
            if (err is IllegalStateException || err is UnsatisfiedLinkError) {
                buildFallbackPdf14Bytes(data)
            } else {
                throw err
            }
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun buildFallbackPdf14Bytes(data: ReportTableData): ByteArray {
        val streamLines = buildList {
            add("Bravo AI Accountant - ${data.company.code}")
            add("Period: ${data.fiscalPeriodLabel}")
            add(data.headers.joinToString(" | "))
            data.rows.take(120).forEach { row ->
                add(row.joinToString(" | "))
            }
            if (data.footerTotals.isNotEmpty()) {
                add(data.footerTotals.joinToString(" | "))
            }
        }
        val contentBuilder = StringBuilder("BT\n/F1 10 Tf\n36 800 Td\n14 TL\n")
        streamLines.forEachIndexed { idx, line ->
            val ascii = line.map { ch -> if (ch.code in 32..126) ch else '?' }.joinToString("")
                .replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)")
            if (idx == 0) {
                contentBuilder.append("(").append(ascii).append(") Tj\n")
            } else {
                contentBuilder.append("T* (").append(ascii).append(") Tj\n")
            }
        }
        contentBuilder.append("ET\n")
        val contentBytes = contentBuilder.toString().toByteArray(StandardCharsets.US_ASCII)

        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) = out.write(s.toByteArray(StandardCharsets.US_ASCII))
        writeAscii("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        fun beginObj(num: Int) {
            offsets.add(out.size())
            writeAscii("$num 0 obj\n")
        }
        beginObj(1)
        writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        beginObj(2)
        writeAscii("<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
        beginObj(3)
        writeAscii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n")
        beginObj(4)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")
        beginObj(5)
        writeAscii("<< /Length ${contentBytes.size} >>\nstream\n")
        out.write(contentBytes)
        writeAscii("endstream\nendobj\n")

        val xrefOffset = out.size()
        writeAscii("xref\n0 6\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1..5) {
            writeAscii(String.format("%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }

    fun generateXlsxBytes(data: ReportTableData): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            writeZip(zos, "[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
            """.trimIndent())
            writeZip(zos, "_rels/.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
            """.trimIndent())
            writeZip(zos, "xl/workbook.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                    <sheets><sheet name="Report" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
            """.trimIndent())
            writeZip(zos, "xl/_rels/workbook.xml.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
            """.trimIndent())
            writeZip(zos, "xl/styles.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                    <fonts count="2"><font><sz val="11"/><name val="Arial"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Arial"/></font></fonts>
                    <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF0D1B2A"/></patternFill></fill></fills>
                    <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
                    <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                    <cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>
                </styleSheet>
            """.trimIndent())

            val sb = StringBuilder()
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
            sb.append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews><sheetData>")
            var rowNum = 1
            appendXlsxRow(sb, rowNum++, listOf(data.company.nameAr, data.titleAr, data.fiscalPeriodLabel), 1)
            appendXlsxRow(sb, rowNum++, data.headers, 1)
            for (r in data.rows) appendXlsxRow(sb, rowNum++, r, 0)
            if (data.footerTotals.isNotEmpty()) appendXlsxRow(sb, rowNum, data.footerTotals, 1)
            sb.append("</sheetData></worksheet>")
            writeZip(zos, "xl/worksheets/sheet1.xml", sb.toString())
        }
        return baos.toByteArray()
    }

    fun printReport(context: Context, data: ReportTableData) {
        val pdfBytes = generatePdfBytes(data)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${data.titleAr}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        out.write(pdfBytes)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print("Bravo_${data.titleAr}", adapter, PrintAttributes.Builder().build())
    }

    private fun truncateText(raw: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(raw) <= maxWidth) return raw
        var s = raw
        while (s.length > 3 && paint.measureText("$s...") > maxWidth) {
            s = s.dropLast(1)
        }
        return if (s.length < raw.length) "$s..." else s
    }

    private fun writeZip(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun appendXlsxRow(sb: StringBuilder, rowIndex: Int, values: List<String>, styleId: Int) {
        sb.append("<row r=\"").append(rowIndex).append("\">")
        values.forEachIndexed { colIndex, v ->
            val colRef = colLetter(colIndex) + rowIndex
            sb.append("<c r=\"").append(colRef).append("\" s=\"").append(styleId)
                .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                .append(escapeXml(v)).append("</t></is></c>")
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

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
