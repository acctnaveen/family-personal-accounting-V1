
package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Converts the complete accounting backup model to and from JSON.
 *
 * Monetary values are preserved as Long values in paise.
 * No floating-point conversion is performed.
 */
object BackupJsonCodec {

    private const val CURRENT_BACKUP_FORMAT_VERSION = 1
    private const val CURRENT_DATABASE_VERSION = 2

    fun toJson(model: BackupFileModel): String {
        validateModel(model)

        val root = JSONObject()

        root.put("backupFormatVersion", model.backupFormatVersion)
        root.put("databaseVersion", model.databaseVersion)
        root.put("exportedAt", model.exportedAt)

        root.put("ledgers", JSONArray().apply {
            model.ledgers.forEach { ledger ->
                put(JSONObject().apply {
                    put("ledgerId", ledger.ledgerId)
                    put("ledgerCode", ledger.ledgerCode)
                    put("ledgerName", ledger.ledgerName)
                    put("accountType", ledger.accountType)
                    putNullable("parentLedgerId", ledger.parentLedgerId)
                    put("isActive", ledger.isActive)
                })
            }
        })

        root.put("vouchers", JSONArray().apply {
            model.vouchers.forEach { voucher ->
                put(JSONObject().apply {
                    put("voucherId", voucher.voucherId)
                    put("voucherNumber", voucher.voucherNumber)
                    put("voucherType", voucher.voucherType)
                    put("voucherDate", voucher.voucherDate)
                    put("narration", voucher.narration)
                })
            }
        })

        root.put("journalEntries", JSONArray().apply {
            model.journalEntries.forEach { entry ->
                put(JSONObject().apply {
                    put("entryId", entry.entryId)
                    put("voucherId", entry.voucherId)
                    put("postingDate", entry.postingDate)
                })
            }
        })

        root.put("journalLines", JSONArray().apply {
            model.journalLines.forEach { line ->
                put(JSONObject().apply {
                    put("lineId", line.lineId)
                    put("entryId", line.entryId)
                    put("ledgerId", line.ledgerId)
                    put("debitAmountPaise", line.debitAmountPaise)
                    put("creditAmountPaise", line.creditAmountPaise)
                })
            }
        })

        root.put("draftTransactions", JSONArray().apply {
            model.draftTransactions.forEach { draft ->
                put(JSONObject().apply {
                    put("draftId", draft.draftId)
                    put("sourceType", draft.sourceType)
                    putNullable("sourceFingerprint", draft.sourceFingerprint)
                    putNullable("originalMessage", draft.originalMessage)
                    putNullable("senderAddress", draft.senderAddress)
                    putNullable("bankName", draft.bankName)
                    putNullable("accountLast4", draft.accountLast4)
                    putNullable("transactionReference", draft.transactionReference)
                    put("transactionDate", draft.transactionDate)
                    put("amountPaise", draft.amountPaise)
                    put("currencyCode", draft.currencyCode)
                    put("direction", draft.direction)
                    putNullable("merchantOrParty", draft.merchantOrParty)
                    put("narration", draft.narration)
                    put("status", draft.status)
                    put("confidenceScore", draft.confidenceScore)
                    putNullable("duplicateOfDraftId", draft.duplicateOfDraftId)
                    put("createdAt", draft.createdAt)
                    put("updatedAt", draft.updatedAt)
                    putNullable("postedVoucherId", draft.postedVoucherId)
                })
            }
        })

        return root.toString(2)
    }

    fun fromJson(json: String): BackupFileModel {
        require(json.isNotBlank()) {
            "The backup file is empty."
        }

        val root = try {
            JSONObject(json)
        } catch (exception: Exception) {
            throw IllegalArgumentException(
                "The backup file is not valid JSON.",
                exception
            )
        }

        val formatVersion = root.getInt("backupFormatVersion")
        val databaseVersion = root.getInt("databaseVersion")
        val exportedAt = root.getLong("exportedAt")

        require(formatVersion == CURRENT_BACKUP_FORMAT_VERSION) {
            "Unsupported backup format version: $formatVersion."
        }

        require(databaseVersion in 1..CURRENT_DATABASE_VERSION) {
            "This backup was created by an unsupported database version."
        }

        val model = BackupFileModel(
            backupFormatVersion = formatVersion,
            databaseVersion = databaseVersion,
            exportedAt = exportedAt,

            ledgers = root.requiredArray("ledgers").toList { item ->
                LedgerEntity(
                    ledgerId = item.requiredString("ledgerId"),
                    ledgerCode = item.requiredString("ledgerCode"),
                    ledgerName = item.requiredString("ledgerName"),
                    accountType = item.requiredString("accountType"),
                    parentLedgerId = item.nullableString("parentLedgerId"),
                    isActive = item.getBoolean("isActive")
                )
            },

            vouchers = root.requiredArray("vouchers").toList { item ->
                VoucherEntity(
                    voucherId = item.requiredString("voucherId"),
                    voucherNumber = item.requiredString("voucherNumber"),
                    voucherType = item.requiredString("voucherType"),
                    voucherDate = item.getLong("voucherDate"),
                    narration = item.requiredString("narration")
                )
            },

            journalEntries = root.requiredArray("journalEntries").toList { item ->
                JournalEntryEntity(
                    entryId = item.requiredString("entryId"),
                    voucherId = item.requiredString("voucherId"),
                    postingDate = item.getLong("postingDate")
                )
            },

            journalLines = root.requiredArray("journalLines").toList { item ->
                JournalLineEntity(
                    lineId = item.requiredString("lineId"),
                    entryId = item.requiredString("entryId"),
                    ledgerId = item.requiredString("ledgerId"),
                    debitAmountPaise = item.getLong("debitAmountPaise"),
                    creditAmountPaise = item.getLong("creditAmountPaise")
                )
            },

            draftTransactions = root.requiredArray("draftTransactions").toList { item ->
                DraftTransactionEntity(
                    draftId = item.requiredString("draftId"),
                    sourceType = item.requiredString("sourceType"),
                    sourceFingerprint = item.nullableString("sourceFingerprint"),
                    originalMessage = item.nullableString("originalMessage"),
                    senderAddress = item.nullableString("senderAddress"),
                    bankName = item.nullableString("bankName"),
                    accountLast4 = item.nullableString("accountLast4"),
                    transactionReference = item.nullableString("transactionReference"),
                    transactionDate = item.getLong("transactionDate"),
                    amountPaise = item.getLong("amountPaise"),
                    currencyCode = item.requiredString("currencyCode"),
                    direction = item.requiredString("direction"),
                    merchantOrParty = item.nullableString("merchantOrParty"),
                    narration = item.requiredString("narration"),
                    status = item.requiredString("status"),
                    confidenceScore = item.getInt("confidenceScore"),
                    duplicateOfDraftId = item.nullableString("duplicateOfDraftId"),
                    createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt"),
                    postedVoucherId = item.nullableString("postedVoucherId")
                )
            )
        )

        validateModel(model)
        return model
    }

    private fun validateModel(model: BackupFileModel) {
        require(model.backupFormatVersion == CURRENT_BACKUP_FORMAT_VERSION) {
            "Unsupported backup format version."
        }

        require(model.databaseVersion in 1..CURRENT_DATABASE_VERSION) {
            "Unsupported database version."
        }

        require(model.exportedAt > 0L) {
            "Invalid backup creation date."
        }

        requireUniqueIds(model.ledgers.map { it.ledgerId }, "ledger")
        requireUniqueIds(model.vouchers.map { it.voucherId }, "voucher")
        requireUniqueIds(model.journalEntries.map { it.entryId }, "journal entry")
        requireUniqueIds(model.journalLines.map { it.lineId }, "journal line")
        requireUniqueIds(model.draftTransactions.map { it.draftId }, "draft transaction")

        val ledgerIds = model.ledgers.map { it.ledgerId }.toSet()
        val voucherIds = model.vouchers.map { it.voucherId }.toSet()
        val entryIds = model.journalEntries.map { it.entryId }.toSet()
        val draftIds = model.draftTransactions.map { it.draftId }.toSet()

        model.ledgers.forEach { ledger ->
            require(ledger.ledgerId.isNotBlank()) {
                "A ledger has an empty ID."
            }

            require(
                ledger.parentLedgerId == null ||
                    ledger.parentLedgerId in ledgerIds
            ) {
                "A ledger refers to a missing parent ledger."
            }

            require(ledger.parentLedgerId != ledger.ledgerId) {
                "A ledger cannot be its own parent."
            }
        }

        model.vouchers.forEach { voucher ->
            require(voucher.voucherId.isNotBlank()) {
                "A voucher has an empty ID."
            }
        }

        model.journalEntries.forEach { entry ->
            require(entry.voucherId in voucherIds) {
                "A journal entry refers to a missing voucher."
            }
        }

        model.journalLines.forEach { line ->
            require(line.entryId in entryIds) {
                "A journal line refers to a missing journal entry."
            }

            require(line.ledgerId in ledgerIds) {
                "A journal line refers to a missing ledger."
            }

            require(line.debitAmountPaise >= 0L) {
                "A journal line contains a negative debit."
            }

            require(line.creditAmountPaise >= 0L) {
                "A journal line contains a negative credit."
            }

            require(
                line.debitAmountPaise == 0L ||
                    line.creditAmountPaise == 0L
            ) {
                "A journal line cannot contain both debit and credit."
            }
        }

        model.draftTransactions.forEach { draft ->
            require(draft.amountPaise >= 0L) {
                "A draft transaction contains a negative amount."
            }

            require(draft.confidenceScore in 0..100) {
                "A draft transaction has an invalid confidence score."
            }

            require(
                draft.duplicateOfDraftId == null ||
                    draft.duplicateOfDraftId in draftIds
            ) {
                "A draft refers to a missing duplicate transaction."
            }

            require(
                draft.postedVoucherId == null ||
                    draft.postedVoucherId in voucherIds
            ) {
                "A draft refers to a missing posted voucher."
            }
        }
    }

    private fun requireUniqueIds(ids: List<String>, recordName: String) {
        require(ids.all { it.isNotBlank() }) {
            "A $recordName has an empty ID."
        }

        require(ids.size == ids.toSet().size) {
            "The backup contains duplicate $recordName IDs."
        }
    }

    private fun JSONObject.putNullable(
        key: String,
        value: String?
    ) {
        put(key, value ?: JSONObject.NULL)
    }

    private fun JSONObject.requiredString(key: String): String {
        require(has(key) && !isNull(key)) {
            "Missing required field: $key."
        }

        return getString(key)
    }

    private fun JSONObject.nullableString(key: String): String? {
        if (!has(key) || isNull(key)) {
            return null
        }

        return getString(key)
    }

    private fun JSONObject.requiredArray(key: String): JSONArray {
        require(has(key) && !isNull(key)) {
            "Missing required backup section: $key."
        }

        return getJSONArray(key)
    }

    private fun <T> JSONArray.toList(
        converter: (JSONObject) -> T
    ): List<T> {
        return (0 until length()).map { index ->
            val item = getJSONObject(index)
            converter(item)
        }
    }
}
