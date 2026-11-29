package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity

@Dao
interface FamilyMemberDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(member: FamilyMemberEntity)

    @Update
    suspend fun update(member: FamilyMemberEntity)

    @Query("SELECT * FROM family_members ORDER BY isHousehold DESC, displayName COLLATE NOCASE")
    suspend fun getAll(): List<FamilyMemberEntity>

    @Query("SELECT * FROM family_members WHERE isActive = 1 ORDER BY isHousehold DESC, displayName COLLATE NOCASE")
    suspend fun getActive(): List<FamilyMemberEntity>

    @Query("SELECT * FROM family_members WHERE memberId = :memberId LIMIT 1")
    suspend fun getById(memberId: String): FamilyMemberEntity?
}
