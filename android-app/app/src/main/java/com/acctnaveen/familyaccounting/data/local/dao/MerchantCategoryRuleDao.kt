package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MerchantCategoryRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: MerchantCategoryRuleEntity)

    @Update
    suspend fun update(rule: MerchantCategoryRuleEntity)

    @Query("SELECT * FROM merchant_category_rules WHERE isEnabled = 1 ORDER BY merchantDisplayName COLLATE NOCASE")
    fun getEnabledRules(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_category_rules ORDER BY merchantDisplayName COLLATE NOCASE, direction, purpose")
    fun getAllRules(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_category_rules WHERE isEnabled = 1")
    suspend fun getEnabledRulesOnce(): List<MerchantCategoryRuleEntity>

    @Query("""
        SELECT * FROM merchant_category_rules
        WHERE merchantKey = :merchantKey AND direction = :direction
        ORDER BY purpose COLLATE NOCASE, updatedAt DESC
    """)
    suspend fun getRulesForMerchantDirection(
        merchantKey: String,
        direction: String
    ): List<MerchantCategoryRuleEntity>

    @Query("""
        SELECT * FROM merchant_category_rules
        WHERE merchantKey = :merchantKey
          AND direction = :direction
          AND purpose = :purpose
        LIMIT 1
    """)
    suspend fun findRule(
        merchantKey: String,
        direction: String,
        purpose: String
    ): MerchantCategoryRuleEntity?

    @Query("DELETE FROM merchant_category_rules WHERE ruleId = :ruleId")
    suspend fun deleteById(ruleId: String)

    @Query("DELETE FROM merchant_category_rules")
    suspend fun deleteAll()
}
