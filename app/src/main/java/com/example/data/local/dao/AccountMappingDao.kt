package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountMappingDao {
    @Query("SELECT * FROM account_mappings WHERE companyId = :companyId ORDER BY entityType ASC, referenceCode ASC, linkRole ASC")
    fun observeMappings(companyId: Long): Flow<List<AccountMappingEntity>>

    @Query("SELECT * FROM account_mappings ORDER BY id ASC")
    suspend fun getAllMappings(): List<AccountMappingEntity>

    @Query("SELECT * FROM account_mappings WHERE companyId = :companyId ORDER BY entityType ASC, referenceCode ASC")
    suspend fun getMappingsForCompany(companyId: Long): List<AccountMappingEntity>

    @Query("SELECT * FROM account_mappings WHERE id = :id LIMIT 1")
    suspend fun getMappingById(id: Long): AccountMappingEntity?

    @Query(
        """
        SELECT * FROM account_mappings
        WHERE companyId = :companyId
          AND entityType = :entityType
          AND referenceCode = :referenceCode
          AND linkRole = :linkRole
        LIMIT 1
        """
    )
    suspend fun findDuplicate(
        companyId: Long,
        entityType: LinkEntityType,
        referenceCode: String,
        linkRole: LinkRole
    ): AccountMappingEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMapping(mapping: AccountMappingEntity): Long

    @Update
    suspend fun updateMapping(mapping: AccountMappingEntity)

    @Query("DELETE FROM account_mappings WHERE id = :id")
    suspend fun deleteMappingById(id: Long)
}
