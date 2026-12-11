package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vouchers",
    indices = [Index(value = ["externalReference"], unique = true), Index(value = ["voucherNumber"])]
)
data class VoucherEntity(
    @PrimaryKey
    val voucherId: String,
    val voucherNumber: String,
    val voucherType: String,
    val voucherDate: Long,
    val narration: String,
    // Stable bank/UPI reference used for cross-source idempotency.
    val externalReference: String? = null,
    val referenceDate: Long? = null,
    val referenceNumber: String? = null,
    @ColumnInfo(defaultValue = "'ACCOUNTING'")
    val voucherMode: String = "ACCOUNTING",
    val bookName: String? = null,
    val preparedBy: String? = null,
    val approvedBy: String? = null
)
