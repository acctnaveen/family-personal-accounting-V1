
package com.acctnaveen.familyaccounting.domain.accounting

data class BankStatementCsv(
    val headers: List<String>,
    val rows: List<List<String>>,
    val delimiter: Char
)

class BankStatementCsvParser {

    fun parse(content: String): BankStatementCsv {

        require(content.isNotBlank()) {
            "The CSV file is empty."
        }

        val cleanedContent = content.removePrefix("\uFEFF")

        val delimiter = detectDelimiter(cleanedContent)

        val records = parseRecords(
            content = cleanedContent,
            delimiter = delimiter
        )

        val nonEmptyRecords = records.filter { record ->
            record.any { it.isNotBlank() }
        }

        require(nonEmptyRecords.isNotEmpty()) {
            "No CSV data was found."
        }

        val headers = nonEmptyRecords.first().map {
            it.trim()
        }

        require(headers.isNotEmpty()) {
            "CSV header row is missing."
        }

        require(headers.all { it.isNotBlank() }) {
            "CSV contains an empty column heading."
        }

        require(
            headers.map { it.lowercase() }.distinct().size == headers.size
        ) {
            "CSV contains duplicate column headings."
        }

        val dataRows = nonEmptyRecords.drop(1).mapIndexed {
                index,
                record ->

            require(record.size <= headers.size) {
                "CSV row ${index + 2} contains more columns than the header."
            }

            record + List(headers.size - record.size) {
                ""
            }
        }

        return BankStatementCsv(
            headers = headers,
            rows = dataRows,
            delimiter = delimiter
        )
    }

    private fun detectDelimiter(content: String): Char {

        val candidates = listOf(',', ';', '\t')

        var inQuotes = false
        var counts = candidates.associateWith { 0 }.toMutableMap()

        for (char in content) {

            if (char == '"') {
                inQuotes = !inQuotes
                continue
            }

            if (!inQuotes) {

                if (char == '\n' || char == '\r') {
                    break
                }

                if (char in candidates) {
                    counts[char] = counts.getValue(char) + 1
                }
            }
        }

        return candidates.maxByOrNull {
            counts.getValue(it)
        } ?: ','
    }

    private fun parseRecords(
        content: String,
        delimiter: Char
    ): List<List<String>> {

        val records = mutableListOf<List<String>>()
        val currentRecord = mutableListOf<String>()
        val currentField = StringBuilder()

        var insideQuotes = false
        var quoteClosed = false
        var index = 0

        while (index < content.length) {

            val char = content[index]

            when {

                insideQuotes -> {

                    if (char == '"') {

                        if (
                            index + 1 < content.length &&
                            content[index + 1] == '"'
                        ) {
                            currentField.append('"')
                            index++
                        } else {
                            insideQuotes = false
                            quoteClosed = true
                        }

                    } else {
                        currentField.append(char)
                    }
                }

                quoteClosed -> {

                    when {
                        char == delimiter -> {
                            currentRecord.add(
                                currentField.toString()
                            )
                            currentField.clear()
                            quoteClosed = false
                        }

                        char == '\n' || char == '\r' -> {

                            currentRecord.add(
                                currentField.toString()
                            )
                            currentField.clear()

                            records.add(currentRecord.toList())
                            currentRecord.clear()

                            quoteClosed = false

                            if (
                                char == '\r' &&
                                index + 1 < content.length &&
                                content[index + 1] == '\n'
                            ) {
                                index++
                            }
                        }

                        char.isWhitespace() -> Unit

                        else -> throw IllegalArgumentException(
                            "Unexpected character after closing quote."
                        )
                    }
                }

                char == '"' -> {

                    require(currentField.isEmpty()) {
                        "Unexpected quotation mark inside an unquoted field."
                    }

                    insideQuotes = true
                }

                char == delimiter -> {

                    currentRecord.add(
                        currentField.toString()
                    )

                    currentField.clear()
                }

                char == '\n' || char == '\r' -> {

                    currentRecord.add(
                        currentField.toString()
                    )

                    currentField.clear()

                    records.add(currentRecord.toList())
                    currentRecord.clear()

                    if (
                        char == '\r' &&
                        index + 1 < content.length &&
                        content[index + 1] == '\n'
                    ) {
                        index++
                    }
                }

                else -> currentField.append(char)
            }

            index++
        }

        require(!insideQuotes) {
            "CSV contains an unclosed quotation mark."
        }

        if (
            currentRecord.isNotEmpty() ||
            currentField.isNotEmpty() ||
            quoteClosed
        ) {
            currentRecord.add(currentField.toString())
            records.add(currentRecord.toList())
        }

        return records
    }
}
