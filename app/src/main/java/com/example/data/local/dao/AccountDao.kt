package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE companyId = :companyId ORDER BY code ASC")
    fun observeAccounts(companyId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE companyId = :companyId ORDER BY code ASC")
    suspend fun getAccountsForCompany(companyId: Long): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE companyId = :companyId AND code = :code LIMIT 1")
    suspend fun getAccountByCode(companyId: Long, code: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE parentId = :parentId ORDER BY code ASC")
    suspend fun getChildAccounts(parentId: Long): List<AccountEntity>

    @Query("SELECT COUNT(*) FROM accounts WHERE parentId = :accountId")
    suspend fun countChildren(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM journal_lines WHERE accountId = :accountId")
    suspend fun countJournalLines(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM opening_balance_lines WHERE accountId = :accountId")
    suspend fun countOpeningBalanceLines(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM account_mappings WHERE accountId = :accountId")
    suspend fun countAccountMappings(accountId: Long): Int

    @Query("""
        SELECT (
            (SELECT COUNT(*) FROM treasury_accounts WHERE glAccountId = :accountId) +
            (SELECT COUNT(*) FROM warehouses WHERE inventoryAccountId = :accountId OR cogsAccountId = :accountId) +
            (SELECT COUNT(*) FROM fixed_assets WHERE assetAccountId = :accountId OR accumDepAccountId = :accountId OR depExpenseAccountId = :accountId) +
            (SELECT COUNT(*) FROM taxes WHERE outputAccountId = :accountId OR inputAccountId = :accountId) +
            (SELECT COUNT(*) FROM parties WHERE receivableAccountId = :accountId OR payableAccountId = :accountId)
        )
    """)
    suspend fun countOperationalReferences(accountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteAccountById(id: Long)
}
