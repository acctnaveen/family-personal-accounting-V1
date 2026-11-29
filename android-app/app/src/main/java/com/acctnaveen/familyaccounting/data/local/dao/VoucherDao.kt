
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

    @Query(
        "SELECT * FROM vouchers " +
            "WHERE voucherNumber = :voucherNumber " +
            "LIMIT 1"
    )
    suspend fun getByVoucherNumber(
        voucherNumber: String
    ): VoucherEntity?
}
