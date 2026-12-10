package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CostCenterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OrganizationDao {
    // Companies
    @Query("SELECT * FROM companies ORDER BY id ASC")
    fun observeCompanies(): Flow<List<CompanyEntity>>

    @Query("SELECT * FROM companies ORDER BY id ASC")
    suspend fun getAllCompanies(): List<CompanyEntity>

    @Query("SELECT * FROM companies WHERE id = :id LIMIT 1")
    suspend fun getCompanyById(id: Long): CompanyEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompany(company: CompanyEntity): Long

    @Update
    suspend fun updateCompany(company: CompanyEntity)

    // Branches
    @Query("SELECT * FROM branches WHERE companyId = :companyId ORDER BY isMain DESC, code ASC")
    fun observeBranches(companyId: Long): Flow<List<BranchEntity>>

    @Query("SELECT * FROM branches ORDER BY id ASC")
    suspend fun getAllBranches(): List<BranchEntity>

    @Query("SELECT * FROM branches WHERE id = :id LIMIT 1")
    suspend fun getBranchById(id: Long): BranchEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBranch(branch: BranchEntity): Long

    @Update
    suspend fun updateBranch(branch: BranchEntity)

    // Cost Centers
    @Query("SELECT * FROM cost_centers WHERE companyId = :companyId ORDER BY code ASC")
    fun observeCostCenters(companyId: Long): Flow<List<CostCenterEntity>>

    @Query("SELECT * FROM cost_centers ORDER BY id ASC")
    suspend fun getAllCostCenters(): List<CostCenterEntity>

    @Query("SELECT * FROM cost_centers WHERE id = :id LIMIT 1")
    suspend fun getCostCenterById(id: Long): CostCenterEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCostCenter(costCenter: CostCenterEntity): Long

    @Update
    suspend fun updateCostCenter(costCenter: CostCenterEntity)
}
