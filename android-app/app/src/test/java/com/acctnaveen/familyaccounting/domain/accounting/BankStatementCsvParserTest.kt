
package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BankStatementCsvParserTest {

    private val parser = BankStatementCsvParser()

    @Test
    fun parsesNormalBankCsv() {

        val csv = """
            Date,Description,Debit,Credit,Balance
            01-04-2026,Salary,,50000,75000
            02-04-2026,Shopping,2500,,72500
        """.trimIndent()

        val result = parser.parse(csv)

        assertEquals(
            listOf("Date", "Description", "Debit", "Credit", "Balance"),
            result.headers
        )

        assertEquals(2, result.rows.size)
        assertEquals("Salary", result.rows[0][1])
        assertEquals("2500", result.rows[1][2])
        assertEquals(',', result.delimiter)
    }

    @Test
    fun parsesQuotedNarrationContainingComma() {

        val csv = """
            Date,Description,Amount
            01-04-2026,"UPI payment, grocery store",500
        """.trimIndent()

        val result = parser.parse(csv)

        assertEquals(
            "UPI payment, grocery store",
            result.rows[0][1]
        )
    }

    @Test
    fun parsesEscapedQuotationMarks() {

        val csv =
            "Date,Description,Amount\n" +
            "01-04-2026,\"Payment to \"\"ABC Store\"\"\",500"

        val result = parser.parse(csv)

        assertEquals(
            "Payment to \"ABC Store\"",
            result.rows[0][1]
        )
    }

    @Test
    fun parsesSemicolonSeparatedFile() {

        val csv =
            "Date;Description;Amount\n" +
            "01-04-2026;Salary;50000"

        val result = parser.parse(csv)

        assertEquals(';', result.delimiter)
        assertEquals("Salary", result.rows[0][1])
    }

    @Test
    fun parsesTabSeparatedFile() {

        val csv =
            "Date\tDescription\tAmount\n" +
            "01-04-2026\tSalary\t50000"

        val result = parser.parse(csv)

        assertEquals('\t', result.delimiter)
        assertEquals("50000", result.rows[0][2])
    }

    @Test
    fun handlesMissingOptionalColumns() {

        val csv =
            "Date,Description,Debit,Credit\n" +
            "01-04-2026,Salary,"

        val result = parser.parse(csv)

        assertEquals(4, result.rows[0].size)
        assertEquals("", result.rows[0][3])
    }

    @Test
    fun rejectsEmptyCsv() {

        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("")
        }
    }

    @Test
    fun rejectsUnclosedQuotation() {

        val csv =
            "Date,Description\n" +
            "01-04-2026,\"Unfinished narration"

        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(csv)
        }
    }

    @Test
    fun rejectsDuplicateHeaders() {

        val csv =
            "Date,Amount,Amount\n" +
            "01-04-2026,500,500"

        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(csv)
        }
    }

    @Test
    fun handlesWindowsLineEndings() {

        val csv =
            "Date,Description\r\n" +
            "01-04-2026,Salary\r\n" +
            "02-04-2026,Shopping"

        val result = parser.parse(csv)

        assertEquals(2, result.rows.size)
        assertEquals("Shopping", result.rows[1][1])
    }
}
