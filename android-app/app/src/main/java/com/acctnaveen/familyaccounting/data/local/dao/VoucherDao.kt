package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Dao
interface VoucherDao {

    @Insert
    suspend fun insert(
        voucher: VoucherEntity
    )

    @Query("SELECT * FROM vouchers ORDER BY voucherDate DESC")
    suspend fun getAll(): List<VoucherEntity>

    @Query("SELECT * FROM vouchers WHERE voucherId IN (:voucherIds)")
    suspend fun getByIds(
        voucherIds: List<String>
    ): List<VoucherEntity>

    @Query(
        "SELECT * FROM vouchers " +
            "WHERE voucherNumber LIKE :numberStem || '%' COLLATE NOCASE"
    )
    suspend fun getByVoucherNumberPrefix(
        numberStem: String
    ): List<VoucherEntity>

    // Voucher numbers are identifiers, so PV-2026-00001 and
    // pv-2026-00001 must be treated as the same number.
    @Query(
        "SELECT * FROM vouchers " +
            "WHERE voucherNumber = :voucherNumber COLLATE NOCASE " +
            "LIMIT 1"
    )
    suspend fun getByVoucherNumber(
        voucherNumber: String
    ): VoucherEntity?
}
