package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vouchers")
data class VoucherEntity(

    @PrimaryKey
    val voucherId: String,

    val voucherNumber: String,

    val voucherType: String,

    val voucherDate: Long,

    val narration: String
)
