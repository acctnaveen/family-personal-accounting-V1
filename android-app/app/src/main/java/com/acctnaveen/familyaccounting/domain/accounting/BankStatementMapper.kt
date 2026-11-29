
package com.acctnaveen.familyaccounting.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

enum class BankTransactionDirection {
    DEBIT,
    CREDIT
}

data class BankStatementColumnMapping(
    val dateColumn: Int,
    val narrationColumn: Int,
    val debitColumn: Int? = null,
    val creditColumn: Int? = null,
    val amountColumn: Int? = null,
    val directionColumn: Int? = null,
    val referenceColumn: Int? = null,
    val balanceColumn: Int? = null
)

data class BankStatementPreviewRow(
    val sourceRowNumber: Int,
    val transactionDate: Long?,
    val narration: String,
    val direction: BankTransactionDirection?,
    val amountPaise: Long?,
    val reference: String?,
    val balancePaise: Long?,
    val error: String?
) {
    val isValid: Boolean
        get() = error == null
}

data class BankStatementPreview(
    val rows: List<BankStatementPreviewRow>
) {
    val totalRows: Int
        get() = rows.size

    val validRows: Int
        get() = rows.count { it.isValid }

    val invalidRows: Int
        get() = rows.count { !it.isValid }

    val totalDebitPaise: Long
        get() = rows.filter {
            it.isValid && it.direction == BankTransactionDirection.DEBIT
        }.fold(0L) { total, row ->
            Math.addExact(total, row.amountPaise ?: 0L)
        }

    val totalCreditPaise: Long
        get() = rows.filter {
            it.isValid && it.direction == BankTransactionDirection.CREDIT
        }.fold(0L) { total, row ->
            Math.addExact(total, row.amountPaise ?: 0L)
        }
}

class BankStatementMapper {

    private val dateFormatters = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-M-uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH)
    )

    fun createPreview(
        csv: BankStatementCsv,
        mapping: BankStatementColumnMapping
    ): BankStatementPreview {

        validateMapping(csv, mapping)

        val previewRows = csv.rows.mapIndexed { index, row ->

            try {
                mapRow(
                    row = row,
                    mapping = mapping,
                    sourceRowNumber = index + 2
                )
            } catch (exception: Exception) {

                BankStatementPreviewRow(
                    sourceRowNumber = index + 2,
                    transactionDate = null,
                    narration = safeValue(row, mapping.narrationColumn),
                    direction = null,
                    amountPaise = null,
                    reference = null,
                    balancePaise = null,
                    error = exception.message
                        ?: "Invalid transaction row."
                )
            }
        }

        return BankStatementPreview(previewRows)
    }

    private fun validateMapping(
        csv: BankStatementCsv,
        mapping: BankStatementColumnMapping
    ) {

        val debitCreditMode =
            mapping.debitColumn != null &&
                mapping.creditColumn != null &&
                mapping.amountColumn == null &&
                mapping.directionColumn == null

        val amountDirectionMode =
            mapping.debitColumn == null &&
                mapping.creditColumn == null &&
                mapping.amountColumn != null &&
                mapping.directionColumn != null

        require(debitCreditMode || amountDirectionMode) {
            "Select either Debit and Credit columns, or Amount and Direction columns."
        }

        val indexes = mutableListOf(
            mapping.dateColumn,
            mapping.narrationColumn
        )

        listOfNotNull(
            mapping.debitColumn,
            mapping.creditColumn,
            mapping.amountColumn,
            mapping.directionColumn,
            mapping.referenceColumn,
            mapping.balanceColumn
        ).forEach {
            indexes.add(it)
        }

        require(indexes.all {
            it >= 0 && it < csv.headers.size
        }) {
            "A selected column is outside the CSV header range."
        }

        require(indexes.distinct().size == indexes.size) {
            "The same CSV column cannot be assigned to multiple fields."
        }
    }

    private fun mapRow(
        row: List<String>,
        mapping: BankStatementColumnMapping,
        sourceRowNumber: Int
    ): BankStatementPreviewRow {

        val date = parseDate(
            value = row[mapping.dateColumn]
        )

        val narration = row[mapping.narrationColumn].trim()

        require(narration.isNotBlank()) {
            "Transaction narration is missing."
        }

        val direction: BankTransactionDirection
        val amount: Long

        if (mapping.debitColumn != null) {

            val debit = parseOptionalAmount(
                row[mapping.debitColumn]
            )

            val credit = parseOptionalAmount(
                row[mapping.creditColumn!!]
            )

            require(
                (debit > 0L) != (credit > 0L)
            ) {
                "Enter an amount in either Debit or Credit, not both or neither."
            }

            if (debit > 0L) {
                direction = BankTransactionDirection.DEBIT
                amount = debit
            } else {
                direction = BankTransactionDirection.CREDIT
                amount = credit
            }

        } else {

            amount = parseMoney(
                row[mapping.amountColumn!!]
            )

            require(amount > 0L) {
                "Transaction amount must be greater than zero."
            }

            direction = parseDirection(
                row[mapping.directionColumn!!]
            )
        }

        val reference = mapping.referenceColumn?.let {
            row[it].trim().ifBlank { null }
        }

        val balance = mapping.balanceColumn?.let {
            row[it].trim().takeIf { value -> value.isNotBlank() }
                ?.let { value -> parseSignedMoney(value) }
        }

        return BankStatementPreviewRow(
            sourceRowNumber = sourceRowNumber,
            transactionDate = date,
            narration = narration,
            direction = direction,
            amountPaise = amount,
            reference = reference,
            balancePaise = balance,
            error = null
        )
    }

    private fun parseDate(value: String): Long {

        val cleaned = value.trim()

        require(cleaned.isNotBlank()) {
            "Transaction date is missing."
        }

        val date = dateFormatters.firstNotNullOfOrNull { formatter ->
            try {
                LocalDate.parse(cleaned, formatter)
            } catch (_: Exception) {
                null
            }
        } ?: throw IllegalArgumentException(
            "Unsupported transaction date: $cleaned"
        )

        return date.atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }

    private fun parseDirection(
        value: String
    ): BankTransactionDirection {

        return when (value.trim().uppercase(Locale.ENGLISH)) {

            "DR", "DEBIT", "WITHDRAWAL", "WITHDRAW", "PAYMENT" ->
                BankTransactionDirection.DEBIT

            "CR", "CREDIT", "DEPOSIT", "RECEIPT" ->
                BankTransactionDirection.CREDIT

            else -> throw IllegalArgumentException(
                "Unknown transaction direction: $value"
            )
        }
    }

    private fun parseOptionalAmount(value: String): Long {
        return if (value.isBlank()) {
            0L
        } else {
            parseMoney(value)
        }
    }

    private fun parseMoney(value: String): Long {

        val amount = parseSignedMoney(value)

        require(amount >= 0L) {
            "Negative transaction amounts are not supported."
        }

        return amount
    }

    private fun parseSignedMoney(value: String): Long {

        var cleaned = value.trim()
            .replace(",", "")
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace(" ", "")

        require(cleaned.isNotBlank()) {
            "Amount is missing."
        }

        val isParenthesized =
            cleaned.startsWith("(") && cleaned.endsWith(")")

        if (isParenthesized) {
            cleaned = cleaned.substring(1, cleaned.length - 1)
        }

        val amount = BigDecimal(cleaned)
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()

        return if (isParenthesized) {
            Math.negateExact(amount)
        } else {
            amount
        }
    }

    private fun safeValue(
        row: List<String>,
        index: Int
    ): String {
        return row.getOrNull(index).orEmpty().trim()
    }
}
