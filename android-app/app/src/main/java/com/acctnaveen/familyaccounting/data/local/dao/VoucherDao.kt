package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Dao
interface VoucherDao {

    @Insert
    suspend fun insert(voucher: VoucherEntity)

    @Query("SELECT * FROM vouchers ORDER BY voucherDate DESC")
    suspend fun getAll(): List<VoucherEntity>

    @Query("UPDATE vouchers SET externalReference = NULL WHERE voucherId = :voucherId")
    suspend fun clearExternalReference(voucherId: String)

    @Query("SELECT * FROM vouchers WHERE voucherId = :voucherId LIMIT 1")
    suspend fun getById(voucherId: String): VoucherEntity?

    @Query("SELECT * FROM vouchers WHERE voucherId IN (:voucherIds)")
    suspend fun getByIds(voucherIds: List<String>): List<VoucherEntity>

    @Query("SELECT * FROM vouchers WHERE voucherNumber LIKE :numberStem || '%' COLLATE NOCASE")
    suspend fun getByVoucherNumberPrefix(numberStem: String): List<VoucherEntity>

    @Query("SELECT * FROM vouchers WHERE voucherNumber = :voucherNumber COLLATE NOCASE LIMIT 1")
    suspend fun getByVoucherNumber(voucherNumber: String): VoucherEntity?

    @Query("""
        SELECT * FROM vouchers
        WHERE externalReference = :normalizedReference
        LIMIT 1
    """)
    suspend fun getByNormalizedExternalReference(normalizedReference: String): VoucherEntity?

    @Query("""
        SELECT * FROM vouchers
        WHERE externalReference IN (:normalizedReferences)
    """)
    suspend fun getByNormalizedExternalReferences(normalizedReferences: List<String>): List<VoucherEntity>


    @Query("""
        SELECT v.* FROM vouchers AS v
        INNER JOIN journal_entries AS je ON je.voucherId = v.voucherId
        WHERE v.voucherType = 'REVERSAL' AND je.reversalOfVoucherId = :originalVoucherId
        LIMIT 1
    """)
    suspend fun getReversalForOriginalVoucherId(originalVoucherId: String): VoucherEntity?

    @Query("""
        SELECT * FROM vouchers
        WHERE voucherType = 'REVERSAL'
          AND narration LIKE :reversalNarrationPrefix || '%'
        LIMIT 1
    """)
    suspend fun getReversalForOriginalVoucher(
        reversalNarrationPrefix: String
    ): VoucherEntity?
}
