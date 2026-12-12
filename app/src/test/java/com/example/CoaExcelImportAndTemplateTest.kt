package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.DatabaseSeeder
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.UserRole
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountingException
import com.example.domain.engine.ChartOfAccountsEngine
import com.example.domain.engine.CoaExcelCodec
import com.example.domain.engine.PermissionGuard
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoaExcelImportAndTemplateTest {

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private lateinit var repo: BravoRepository
    private lateinit var coaEngine: ChartOfAccountsEngine

    private var companyId: Long = 0L
    private var secondCompanyId: Long = 0L
    private var adminId: Long = 0L

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BravoAccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).ensureInitialized()
        repo = BravoRepository(context, db)
        val guard = PermissionGuard(db.securityDao())
        coaEngine = ChartOfAccountsEngine(db, guard)

        companyId = db.organizationDao().getAllCompanies().first().id
        adminId = db.securityDao().getAllUsers().first { it.role == UserRole.ADMIN }.id
        secondCompanyId = repo.createCompany(
            code = "TPL-02",
            nameAr = "شركة اختبار القالب",
            nameEn = "Template Test Co",
            activityType = ActivityType.COMMERCIAL,
            baseCurrencyCode = "SAR",
            taxNumber = null,
            userId = adminId
        ).id
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `downloadable excel template matches importer and contains guide sheet`() = runTest {
        val templateBytes = repo.exportCoaTemplateExcel()
        assertTrue(templateBytes.size > 500)

        val zipEntries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(templateBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                zipEntries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue(zipEntries.contains("xl/worksheets/sheet1.xml"))
        assertTrue(zipEntries.contains("xl/worksheets/sheet2.xml"))

        val report = CoaExcelCodec.parseImportWithReport(templateBytes)
        assertTrue("Template parse errors: ${report.rowErrors}", report.rowErrors.isEmpty())
        assertEquals(20, report.rows.size)

        // Importing template on existing company safely skips all existing codes without duplicates or corruption
        val beforeCount = db.accountDao().getAccountsForCompany(secondCompanyId).size
        val importRes = coaEngine.importChartOfAccountsExcel(secondCompanyId, templateBytes, updateExisting = false, userId = adminId)
        assertTrue(importRes.errors.isEmpty())
        assertEquals(0, importRes.insertedCount)
        assertEquals(20, importRes.skippedCount)
        assertEquals(beforeCount, db.accountDao().getAccountsForCompany(secondCompanyId).size)
    }

    @Test
    fun `importer handles english headers reordered columns title rows blank rows and numeric codes`() = runTest {
        // Minimal custom XLSX with title row, blank row, reordered English columns, and numeric <v> codes (1101.0 / 110191.0)
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1"><c r="A1" t="inlineStr"><is><t>Sample Chart Export - Bravo ERP</t></is></c></row>
                <row r="2"></row>
                <row r="3">
                  <c r="A3" t="inlineStr"><is><t>Account Name</t></is></c>
                  <c r="B3" t="inlineStr"><is><t>Account Code</t></is></c>
                  <c r="C3" t="inlineStr"><is><t>Parent Code</t></is></c>
                  <c r="D3" t="inlineStr"><is><t>Account Type</t></is></c>
                  <c r="E3" t="inlineStr"><is><t>Normal Balance</t></is></c>
                  <c r="F3" t="inlineStr"><is><t>Postable</t></is></c>
                </row>
                <row r="4">
                  <c r="A4" t="inlineStr"><is><t>عهدة المشتريات</t></is></c>
                  <c r="B4"><v>110191.0</v></c>
                  <c r="C4"><v>1101.0</v></c>
                  <c r="D4" t="inlineStr"><is><t>ASSET</t></is></c>
                  <c r="E4" t="inlineStr"><is><t>DEBIT</t></is></c>
                  <c r="F4" t="inlineStr"><is><t>Yes</t></is></c>
                </row>
                <row r="5"></row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/></Types>""")
            add("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheets><sheet name="COA" sheetId="1" r:id="rId1" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"/></sheets></workbook>""")
            add("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            add("xl/worksheets/sheet1.xml", sheetXml)
        }

        val res = coaEngine.importChartOfAccountsExcel(companyId, baos.toByteArray(), updateExisting = false, userId = adminId)
        assertTrue("Unexpected import errors: ${res.errors}", res.errors.isEmpty())
        assertEquals(1, res.insertedCount)

        val imported = db.accountDao().getAccountByCode(companyId, "110191")
        assertNotNull(imported)
        assertEquals("عهدة المشتريات", imported!!.nameAr)
        assertEquals("/1/11/1101/110191/", imported.path)
        assertEquals(AccountType.ASSET, imported.accountType)
        assertEquals(NormalBalance.DEBIT, imported.normalBalance)
    }

    @Test
    fun `csv semicolon BOM and duplicate prevention work without corrupting tree`() = runTest {
        val csv = "\uFEFF" + """
            تقرير دليل الحسابات التجريبي
            رقم الحساب;اسم الحساب;الحساب الأب;نوع الحساب;طبيعة الحساب;حساب حركة

            5291;مجموعة مصروفات اختبارية;52;المصروفات;مدين;لا
            529101;مصروف ضيافة وفعاليات;5291;المصروفات;مدين;نعم
            529101;صف مكرر لنفس الكود;5291;المصروفات;مدين;نعم
        """.trimIndent()

        val res = coaEngine.importChartOfAccountsExcel(companyId, csv.toByteArray(Charsets.UTF_8), updateExisting = false, userId = adminId)
        assertEquals(2, res.insertedCount)
        assertEquals(1, res.skippedCount)
        assertTrue(res.errors.any { it.contains("529101") })

        val leaf = db.accountDao().getAccountByCode(companyId, "529101")
        assertNotNull(leaf)
        assertEquals("مصروف ضيافة وفعاليات", leaf!!.nameAr)
        assertEquals("/5/52/5291/529101/", leaf.path)

        // Invalid account type returns meaningful validation message instead of fake empty-file error
        val badCsv = """
            code,name_ar,parent_code,type
            5299,حساب بنوع خاطئ,52,INVALID_TYPE
        """.trimIndent()
        var thrown: AccountingException? = null
        try {
            coaEngine.importChartOfAccountsExcel(companyId, badCsv.toByteArray(Charsets.UTF_8), updateExisting = false, userId = adminId)
        } catch (e: AccountingException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertTrue(thrown!!.message.contains("نوع الحساب غير معروف"))
    }
}
