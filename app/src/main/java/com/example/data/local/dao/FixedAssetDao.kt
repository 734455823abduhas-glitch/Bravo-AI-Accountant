package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AssetDepreciationRunEntity
import com.example.data.local.entity.FixedAssetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FixedAssetDao {
    @Query("SELECT * FROM fixed_assets WHERE companyId = :companyId ORDER BY assetCode ASC")
    fun observeFixedAssets(companyId: Long): Flow<List<FixedAssetEntity>>

    @Query("SELECT * FROM fixed_assets ORDER BY id ASC")
    suspend fun getAllFixedAssets(): List<FixedAssetEntity>

    @Query("SELECT * FROM fixed_assets WHERE companyId = :companyId ORDER BY assetCode ASC")
    suspend fun getFixedAssetsForCompany(companyId: Long): List<FixedAssetEntity>

    @Query("SELECT * FROM fixed_assets WHERE id = :id LIMIT 1")
    suspend fun getAssetById(id: Long): FixedAssetEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAsset(asset: FixedAssetEntity): Long

    @Update
    suspend fun updateAsset(asset: FixedAssetEntity)

    // Depreciation Runs
    @Query("SELECT * FROM asset_depreciation_runs WHERE companyId = :companyId ORDER BY runDate DESC, id DESC")
    fun observeDepreciationRuns(companyId: Long): Flow<List<AssetDepreciationRunEntity>>

    @Query("SELECT * FROM asset_depreciation_runs ORDER BY id ASC")
    suspend fun getAllDepreciationRuns(): List<AssetDepreciationRunEntity>

    @Query("SELECT * FROM asset_depreciation_runs WHERE assetId = :assetId AND periodKey = :periodKey LIMIT 1")
    suspend fun getRunForPeriod(assetId: Long, periodKey: String): AssetDepreciationRunEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDepreciationRun(run: AssetDepreciationRunEntity): Long
}
