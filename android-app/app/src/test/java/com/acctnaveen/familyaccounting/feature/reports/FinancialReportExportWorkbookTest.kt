package com.acctnaveen.familyaccounting.feature.reports

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FinancialReportExportWorkbookTest {

    private val service by lazy {
        FinancialReportExportService(ApplicationProvider.getApplicationContext<Context>())
    }

    @Test
    fun standardHistoryExportIsValidXlsxWithExactSixColumnsAndNumericMoneyCells() {
        val output = ByteArrayOutputStream()
        service.writeStandardHistoryWorkbook(
            output = output,
            reportTitle = "Ledger History",
            rows = listOf(
                StandardLedgerHistoryRow(
                    id = "line-1",
                    date = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5)),
                    voucherNo = "PV-2026-00001",
                    particulars = "Tea & Coffee <Store>",
                    debitPaise = 12_345L,
                    creditPaise = 10_000L,
                    runningBalancePaise = 2_345L
                )
            )
        )

        val entries = unzip(output.toByteArray())
        assertValidWorkbookPackage(entries)
        val sheet = entries.getValue("xl/worksheets/sheet1.xml")
        val document = parseXml(sheet)
        val cells = document.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "c"
        )
        assertEquals(12, cells.length)
        assertEquals(
            listOf("Date", "Voucher No.", "Particulars", "Dr", "Cr", "Running Balance"),
            (1..6).map { inlineText(document, "${('A'.code + it - 1).toChar()}1") }
        )
        assertEquals("05/12/2026", inlineText(document, "A2"))
        assertEquals("Tea & Coffee <Store>", inlineText(document, "C2"))
        assertNumericCell(document, "D2", "123.45")
        assertNumericCell(document, "E2", "100.00")
        assertNumericCell(document, "F2", "23.45")
    }

    @Test
    fun standardHistoryExportSupportsZeroAndMultipleRows() {
        listOf(0, 2).forEach { rowCount ->
            val output = ByteArrayOutputStream()
            val rows = (1..rowCount).map { index ->
                StandardLedgerHistoryRow(
                    id = "line-$index",
                    date = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5)),
                    voucherNo = "PV-$index",
                    particulars = "Entry $index",
                    debitPaise = index * 100L,
                    creditPaise = 0L,
                    runningBalancePaise = index * 100L
                )
            }

            service.writeStandardHistoryWorkbook(output, "History $rowCount", rows)

            val entries = unzip(output.toByteArray())
            assertValidWorkbookPackage(entries)
            val document = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
            val expectedRows = rowCount + 1 // Header is always exported, even for an empty result.
            assertEquals(expectedRows, document.getElementsByTagNameNS(
                "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "row"
            ).length)
            assertEquals("Date", inlineText(document, "A1"))
            if (rowCount == 2) {
                assertEquals("PV-2", inlineText(document, "B3"))
                assertNumericCell(document, "D3", "2.00")
            }
        }
    }

    @Test
    fun summaryReportExportSupportsZeroAndTwoRows() {
        listOf(0, 2).forEach { rowCount ->
            val output = ByteArrayOutputStream()
            val rows = (1..rowCount).map { index -> listOf("Category $index", (index * 100).toString()) }

            service.writeReportTableWorkbook(
                output = output,
                reportTitle = "Summary",
                headers = listOf("Category", "Amount"),
                rows = rows,
                numericColumns = setOf(1)
            )

            val entries = unzip(output.toByteArray())
            assertValidWorkbookPackage(entries)
            val document = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
            assertEquals(rowCount + 1, document.getElementsByTagNameNS(
                "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "row"
            ).length)
            assertEquals("Category", inlineText(document, "A1"))
            if (rowCount == 2) {
                assertEquals("Category 2", inlineText(document, "A3"))
                assertNumericCell(document, "B3", "200")
            }
        }
    }

    @Test
    fun standardHistoryExportRejectsRowsBeyondExcelLimitBeforeWriting() {
        val output = ByteArrayOutputStream()
        val tooManyRows = object : AbstractList<StandardLedgerHistoryRow>() {
            override val size: Int = 1_048_576
            override fun get(index: Int): StandardLedgerHistoryRow =
                throw AssertionError("Oversized history must be rejected before reading rows")
        }

        val failure = runCatching {
            service.writeStandardHistoryWorkbook(output, "Oversized Ledger", tooManyRows)
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("too many rows"))
        assertEquals(0, output.size())
    }

    @Test
    fun reportTableExportWritesNumericAndCurrencyColumnsAsExcelNumbers() {
        val output = ByteArrayOutputStream()
        service.writeReportTableWorkbook(
            output = output,
            reportTitle = "Monthly Summary",
            headers = listOf("Count", "Amount"),
            rows = listOf(listOf("12", "90,071,992,547,409.93")),
            numericColumns = setOf(0),
            currencyColumns = setOf(1)
        )

        val entries = unzip(output.toByteArray())
        assertValidWorkbookPackage(entries)
        val document = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
        assertNumericCell(document, "A2", "12")
        assertNumericCell(document, "B2", "90071992547409.93")
    }

    @Test
    fun largeHistoryWorkbookStreamsAllRowsWithoutTruncation() {
        val output = ByteArrayOutputStream()
        val rows = (1..5_000).map { index ->
            StandardLedgerHistoryRow(
                id = "line-$index",
                date = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5)),
                voucherNo = "PV-$index",
                particulars = "Ledger entry $index",
                debitPaise = index.toLong() * 100L,
                creditPaise = 0L,
                runningBalancePaise = index.toLong() * 100L
            )
        }

        service.writeStandardHistoryWorkbook(output, "Large Ledger", rows)

        val entries = unzip(output.toByteArray())
        assertValidWorkbookPackage(entries)
        val document = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
        assertEquals("PV-5000", inlineText(document, "B5001"))
        assertNumericCell(document, "D5001", "5000.00")
        assertNumericCell(document, "F5001", "5000.00")
    }

    @Test
    fun standardHistoryExportWritesCompleteXlsxThroughContentResolver() {
        val destination = java.io.File.createTempFile("ledger-history-", ".xlsx", serviceContextCacheDir())
        try {
            service.exportStandardHistoryExcel(
                uri = Uri.fromFile(destination),
                reportTitle = "Ledger History",
                rows = listOf(
                    StandardLedgerHistoryRow(
                        id = "line-1",
                        date = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5)),
                        voucherNo = "PV-2026-00001",
                        particulars = "Bank transfer",
                        debitPaise = 0L,
                        creditPaise = 12_500L,
                        runningBalancePaise = -12_500L
                    )
                )
            )

            assertTrue("Exported XLSX must not be empty", destination.length() > 0L)
            val entries = unzip(destination.readBytes())
            assertValidWorkbookPackage(entries)
            val sheet = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
            assertEquals("PV-2026-00001", inlineText(sheet, "B2"))
            assertEquals("Bank transfer", inlineText(sheet, "C2"))
            assertNumericCell(sheet, "E2", "125.00")
        } finally {
            destination.delete()
        }
    }

    @Test
    fun ledgerStatementExportWritesCompleteXlsxThroughContentResolver() {
        val destination = java.io.File.createTempFile("ledger-statement-", ".xlsx", serviceContextCacheDir())
        try {
            service.exportLedgerStatementExcel(
                uri = Uri.fromFile(destination),
                ledgerName = "Savings Bank",
                periodLabel = "All Dates",
                openingBalancePaise = 50_000L,
                rows = listOf(
                    LedgerStatementExportRow(
                        date = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5)),
                        voucherNumber = "PV-2026-00002",
                        voucherType = "PAYMENT",
                        narration = "ATM withdrawal",
                        ledgerName = "Savings Bank",
                        debitPaise = 20_000L,
                        particulars = "ATM withdrawal",
                        creditPaise = 0L,
                        runningBalancePaise = 30_000L
                    )
                ),
                closingBalancePaise = 30_000L
            )

            assertTrue("Exported XLSX must not be empty", destination.length() > 0L)
            val entries = unzip(destination.readBytes())
            assertValidWorkbookPackage(entries)
            val sheet = parseXml(entries.getValue("xl/worksheets/sheet1.xml"))
            assertEquals("Date", inlineText(sheet, "A1"))
            assertEquals("PV-2026-00002", inlineText(sheet, "B2"))
            assertEquals("ATM withdrawal", inlineText(sheet, "C2"))
            assertNumericCell(sheet, "D2", "200.00")
            assertNumericCell(sheet, "F2", "300.00")
        } finally {
            destination.delete()
        }
    }

    private fun serviceContextCacheDir(): java.io.File =
        ApplicationProvider.getApplicationContext<Context>().cacheDir

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        return result
    }

    private fun assertValidWorkbookPackage(entries: Map<String, String>) {
        assertTrue(entries.keys.containsAll(listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml"
        )))
        entries.forEach { (name, xml) ->
            if (name.endsWith(".xml") || name.endsWith(".rels")) parseXml(xml)
        }
        val workbook = parseXml(entries.getValue("xl/workbook.xml"))
        assertNotNull(workbook.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "sheet"
        ).item(0))
    }

    private fun parseXml(xml: String) =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))

    private fun inlineText(document: org.w3c.dom.Document, reference: String): String {
        val cell = findCell(document, reference)
        assertEquals("inlineStr", cell.getAttribute("t"))
        return cell.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "t"
        ).item(0).textContent
    }

    private fun assertNumericCell(
        document: org.w3c.dom.Document,
        reference: String,
        expected: String
    ) {
        val cell = findCell(document, reference)
        assertFalse("Numeric cell $reference must not be stored as text", cell.hasAttribute("t"))
        assertEquals(expected, cell.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "v"
        ).item(0).textContent)
    }

    private fun findCell(document: org.w3c.dom.Document, reference: String): org.w3c.dom.Element {
        val cells = document.getElementsByTagNameNS(
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main", "c"
        )
        for (index in 0 until cells.length) {
            val cell = cells.item(index) as org.w3c.dom.Element
            if (cell.getAttribute("r") == reference) return cell
        }
        throw AssertionError("Cell $reference not found")
    }
}
