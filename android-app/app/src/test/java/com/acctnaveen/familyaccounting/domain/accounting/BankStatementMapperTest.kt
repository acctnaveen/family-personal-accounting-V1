
package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BankStatementMapperTest {

    private val parser = BankStatementCsvParser()
    private val mapper = BankStatementMapper()

    @Test
    fun mapsDebitAndCreditColumns() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            01-04-2026,Shopping,2500,
            02-04-2026,Salary,,50000
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3
            )
        )

        assertEquals(2, result.validRows)
        assertEquals(0, result.invalidRows)

        assertEquals(
            BankTransactionDirection.DEBIT,
            result.rows[0].direction
        )

        assertEquals(
            BankTransactionDirection.CREDIT,
            result.rows[1].direction
        )

        assertEquals(250000L, result.totalDebitPaise)
        assertEquals(5000000L, result.totalCreditPaise)
    }

    @Test
    fun mapsAmountAndDirectionColumns() {

        val csv = parser.parse(
            """
            Date,Narration,Amount,Type
            01-04-2026,UPI payment,500,DR
            02-04-2026,Cash deposit,1000,CR
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                amountColumn = 2,
                directionColumn = 3
            )
        )

        assertEquals(2, result.validRows)

        assertEquals(
            BankTransactionDirection.DEBIT,
            result.rows[0].direction
        )

        assertEquals(
            BankTransactionDirection.CREDIT,
            result.rows[1].direction
        )
    }

    @Test
    fun supportsIndianAmountFormatting() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            01-04-2026,Purchase,"1,25,000.50",
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3
            )
        )

        assertEquals(
            12500050L,
            result.rows[0].amountPaise
        )
    }

    @Test
    fun supportsReferenceAndRunningBalance() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit,Reference,Balance
            01-04-2026,UPI,500,,UPI123,9500
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3,
                referenceColumn = 4,
                balanceColumn = 5
            )
        )

        assertEquals("UPI123", result.rows[0].reference)
        assertEquals(950000L, result.rows[0].balancePaise)
    }

    @Test
    fun rejectsBothDebitAndCreditInSameRow() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            01-04-2026,Invalid,500,300
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3
            )
        )

        assertEquals(0, result.validRows)
        assertEquals(1, result.invalidRows)
        assertFalse(result.rows[0].isValid)
    }

    @Test
    fun marksInvalidDateAsError() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            35-99-2026,Shopping,500,
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3
            )
        )

        assertEquals(1, result.invalidRows)
        assertTrue(
            result.rows[0].error!!.contains("date", ignoreCase = true)
        )
    }

    @Test
    fun rejectsUnknownTransactionDirection() {

        val csv = parser.parse(
            """
            Date,Narration,Amount,Type
            01-04-2026,Payment,500,UNKNOWN
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                amountColumn = 2,
                directionColumn = 3
            )
        )

        assertEquals(1, result.invalidRows)
    }

    @Test
    fun rejectsDuplicateColumnMapping() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            01-04-2026,Shopping,500,
            """.trimIndent()
        )

        assertThrows(IllegalArgumentException::class.java) {
            mapper.createPreview(
                csv,
                BankStatementColumnMapping(
                    dateColumn = 0,
                    narrationColumn = 1,
                    debitColumn = 2,
                    creditColumn = 2
                )
            )
        }
    }

    @Test
    fun rejectsUnsupportedMappingCombination() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit,Amount,Type
            01-04-2026,Shopping,500,,500,DR
            """.trimIndent()
        )

        assertThrows(IllegalArgumentException::class.java) {
            mapper.createPreview(
                csv,
                BankStatementColumnMapping(
                    dateColumn = 0,
                    narrationColumn = 1,
                    debitColumn = 2,
                    creditColumn = 3,
                    amountColumn = 4,
                    directionColumn = 5
                )
            )
        }
    }

    @Test
    fun retainsInvalidRowsInsteadOfSilentlyDroppingThem() {

        val csv = parser.parse(
            """
            Date,Narration,Debit,Credit
            01-04-2026,Valid,500,
            invalid-date,Invalid date,300,
            03-04-2026,Valid credit,,1000
            """.trimIndent()
        )

        val result = mapper.createPreview(
            csv,
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1,
                debitColumn = 2,
                creditColumn = 3
            )
        )

        assertEquals(3, result.totalRows)
        assertEquals(2, result.validRows)
        assertEquals(1, result.invalidRows)
    }
}
