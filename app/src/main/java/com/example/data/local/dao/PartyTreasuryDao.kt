package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.FinancialVoucherEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.TreasuryAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PartyTreasuryDao {
    // Parties (Customers & Suppliers)
    @Query("SELECT * FROM parties WHERE companyId = :companyId ORDER BY code ASC")
    fun observeParties(companyId: Long): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties ORDER BY id ASC")
    suspend fun getAllParties(): List<PartyEntity>

    @Query("SELECT * FROM parties WHERE companyId = :companyId ORDER BY code ASC")
    suspend fun getPartiesForCompany(companyId: Long): List<PartyEntity>

    @Query("SELECT * FROM parties WHERE id = :id LIMIT 1")
    suspend fun getPartyById(id: Long): PartyEntity?

    @Query("SELECT * FROM parties WHERE companyId = :companyId AND UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getPartyByCode(companyId: Long, code: String): PartyEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertParty(party: PartyEntity): Long

    @Update
    suspend fun updateParty(party: PartyEntity)

    // Treasury (Cashboxes & Banks)
    @Query("SELECT * FROM treasury_accounts WHERE companyId = :companyId ORDER BY treasuryType ASC, code ASC")
    fun observeTreasuryAccounts(companyId: Long): Flow<List<TreasuryAccountEntity>>

    @Query("SELECT * FROM treasury_accounts ORDER BY id ASC")
    suspend fun getAllTreasuryAccounts(): List<TreasuryAccountEntity>

    @Query("SELECT * FROM treasury_accounts WHERE companyId = :companyId ORDER BY code ASC")
    suspend fun getTreasuryForCompany(companyId: Long): List<TreasuryAccountEntity>

    @Query("SELECT * FROM treasury_accounts WHERE id = :id LIMIT 1")
    suspend fun getTreasuryById(id: Long): TreasuryAccountEntity?

    @Query("SELECT * FROM treasury_accounts WHERE companyId = :companyId AND UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getTreasuryByCode(companyId: Long, code: String): TreasuryAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTreasuryAccount(account: TreasuryAccountEntity): Long

    @Update
    suspend fun updateTreasuryAccount(account: TreasuryAccountEntity)

    // Vouchers (Receipt / Payment / Transfer)
    @Query("SELECT * FROM financial_vouchers WHERE companyId = :companyId ORDER BY voucherDate DESC, id DESC")
    fun observeVouchers(companyId: Long): Flow<List<FinancialVoucherEntity>>

    @Query("SELECT * FROM financial_vouchers ORDER BY id ASC")
    suspend fun getAllVouchers(): List<FinancialVoucherEntity>

    @Query("SELECT * FROM financial_vouchers WHERE companyId = :companyId ORDER BY voucherDate DESC, id DESC")
    suspend fun getVouchersForCompany(companyId: Long): List<FinancialVoucherEntity>

    @Query("SELECT * FROM financial_vouchers WHERE id = :id LIMIT 1")
    suspend fun getVoucherById(id: Long): FinancialVoucherEntity?

    @Query("SELECT * FROM financial_vouchers WHERE companyId = :companyId AND syncUuid = :syncUuid LIMIT 1")
    suspend fun getVoucherBySyncUuid(companyId: Long, syncUuid: String): FinancialVoucherEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVoucher(voucher: FinancialVoucherEntity): Long

    @Update
    suspend fun updateVoucher(voucher: FinancialVoucherEntity)

    @Query(
        """
        UPDATE financial_vouchers
        SET status = 'POSTED',
            voucherNumber = :voucherNumber,
            journalEntryId = :journalEntryId,
            updatedAt = :updatedAt
        WHERE id = :voucherId AND status = 'DRAFT'
        """
    )
    suspend fun markVoucherPostedIfDraft(
        voucherId: Long,
        voucherNumber: String,
        journalEntryId: Long,
        updatedAt: Long
    ): Int

    @Query("DELETE FROM financial_vouchers WHERE id = :voucherId AND status = 'DRAFT'")
    suspend fun deleteVoucherIfDraft(voucherId: Long): Int
}
