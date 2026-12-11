package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceLineEntity
import com.example.data.local.entity.InvoiceWithLines
import com.example.data.local.entity.TaxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommercialDao {
    // Taxes
    @Query("SELECT * FROM taxes WHERE companyId = :companyId ORDER BY isDefault DESC, code ASC")
    fun observeTaxes(companyId: Long): Flow<List<TaxEntity>>

    @Query("SELECT * FROM taxes ORDER BY id ASC")
    suspend fun getAllTaxes(): List<TaxEntity>

    @Query("SELECT * FROM taxes WHERE companyId = :companyId ORDER BY isDefault DESC, code ASC")
    suspend fun getTaxesForCompany(companyId: Long): List<TaxEntity>

    @Query("SELECT * FROM taxes WHERE id = :id LIMIT 1")
    suspend fun getTaxById(id: Long): TaxEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTax(tax: TaxEntity): Long

    @Update
    suspend fun updateTax(tax: TaxEntity)

    // Invoices
    @Transaction
    @Query("SELECT * FROM invoices WHERE companyId = :companyId ORDER BY invoiceDate DESC, id DESC")
    fun observeInvoicesWithLines(companyId: Long): Flow<List<InvoiceWithLines>>

    @Transaction
    @Query("SELECT * FROM invoices WHERE companyId = :companyId ORDER BY invoiceDate DESC, id DESC")
    suspend fun getInvoicesWithLinesForCompany(companyId: Long): List<InvoiceWithLines>

    @Transaction
    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceWithLines(id: Long): InvoiceWithLines?

    @Query("SELECT * FROM invoices ORDER BY id ASC")
    suspend fun getAllInvoices(): List<InvoiceEntity>

    @Query("SELECT * FROM invoice_lines ORDER BY id ASC")
    suspend fun getAllInvoiceLines(): List<InvoiceLineEntity>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: Long): InvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoiceLines(lines: List<InvoiceLineEntity>)
}
