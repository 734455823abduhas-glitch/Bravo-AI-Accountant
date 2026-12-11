package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.DocumentSequenceEntity
import com.example.data.local.entity.JournalEntryEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {
    // Sequences
    @Query(
        """
        SELECT * FROM document_sequences
        WHERE companyId = :companyId AND documentType = :docType AND yearCode = :yearCode
        LIMIT 1
        """
    )
    suspend fun getSequence(
        companyId: Long,
        docType: DocumentType,
        yearCode: String
    ): DocumentSequenceEntity?

    @Query("SELECT * FROM document_sequences ORDER BY id ASC")
    suspend fun getAllSequences(): List<DocumentSequenceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSequence(sequence: DocumentSequenceEntity): Long

    @Update
    suspend fun updateSequence(sequence: DocumentSequenceEntity)

    // Unified Documents
    @Query("SELECT * FROM accounting_documents WHERE companyId = :companyId ORDER BY documentDate DESC, id DESC")
    fun observeDocuments(companyId: Long): Flow<List<AccountingDocumentEntity>>

    @Query("SELECT * FROM accounting_documents ORDER BY id ASC")
    suspend fun getAllDocuments(): List<AccountingDocumentEntity>

    @Query("SELECT * FROM accounting_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): AccountingDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(doc: AccountingDocumentEntity): Long

    @Update
    suspend fun updateDocument(doc: AccountingDocumentEntity)

    // Journal Entries & Lines
    @Transaction
    @Query("SELECT * FROM journal_entries WHERE companyId = :companyId ORDER BY entryDate DESC, id DESC")
    fun observeEntriesWithLines(companyId: Long): Flow<List<JournalEntryWithLines>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE companyId = :companyId ORDER BY entryDate ASC, id ASC")
    suspend fun getEntriesWithLinesForCompany(companyId: Long): List<JournalEntryWithLines>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :entryId LIMIT 1")
    suspend fun getEntryWithLines(entryId: Long): JournalEntryWithLines?

    @Query("SELECT * FROM journal_entries ORDER BY id ASC")
    suspend fun getAllEntries(): List<JournalEntryEntity>

    @Query("SELECT * FROM journal_lines ORDER BY id ASC")
    suspend fun getAllLines(): List<JournalLineEntity>

    @Query("SELECT * FROM journal_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: Long): JournalEntryEntity?

    @Query("SELECT * FROM journal_lines WHERE journalEntryId = :entryId ORDER BY lineOrder ASC")
    suspend fun getLinesForEntry(entryId: Long): List<JournalLineEntity>

    @Query(
        """
        SELECT COUNT(*) FROM journal_entries
        WHERE fiscalPeriodId = :periodId AND status = :status
        """
    )
    suspend fun countEntriesInPeriodWithStatus(periodId: Long, status: EntryStatus): Int

    @Query(
        """
        SELECT COUNT(*) FROM journal_entries
        WHERE fiscalYearId = :fiscalYearId AND status = :status
        """
    )
    suspend fun countEntriesInYearWithStatus(fiscalYearId: Long, status: EntryStatus): Int

    @Query(
        """
        SELECT jl.* FROM journal_lines jl
        INNER JOIN journal_entries je ON jl.journalEntryId = je.id
        WHERE je.companyId = :companyId
          AND je.fiscalYearId = :fiscalYearId
          AND je.status IN ('POSTED', 'REVERSED')
        ORDER BY je.entryDate ASC, je.id ASC, jl.lineOrder ASC
        """
    )
    suspend fun getPostedLinesInYear(companyId: Long, fiscalYearId: Long): List<JournalLineEntity>

    @Query(
        """
        SELECT jl.* FROM journal_lines jl
        INNER JOIN journal_entries je ON jl.journalEntryId = je.id
        WHERE je.companyId = :companyId
          AND je.status IN ('POSTED', 'REVERSED')
        ORDER BY je.entryDate ASC, je.id ASC, jl.lineOrder ASC
        """
    )
    fun observePostedLines(companyId: Long): Flow<List<JournalLineEntity>>

    @Query(
        """
        SELECT jl.* FROM journal_lines jl
        INNER JOIN journal_entries je ON jl.journalEntryId = je.id
        WHERE je.companyId = :companyId
          AND je.status IN ('POSTED', 'REVERSED')
          AND je.entryDate >= :fromDate
          AND je.entryDate <= :toDate
        ORDER BY je.entryDate ASC, je.id ASC, jl.lineOrder ASC
        """
    )
    suspend fun getPostedLinesInDateRange(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): List<JournalLineEntity>

    @Query(
        """
        SELECT jl.* FROM journal_lines jl
        INNER JOIN journal_entries je ON jl.journalEntryId = je.id
        WHERE je.companyId = :companyId
          AND je.status IN ('POSTED', 'REVERSED')
          AND je.entryDate < :beforeDate
        """
    )
    suspend fun getPostedLinesBeforeDate(
        companyId: Long,
        beforeDate: Long
    ): List<JournalLineEntity>

    @Query(
        """
        SELECT jl.* FROM journal_lines jl
        INNER JOIN journal_entries je ON jl.journalEntryId = je.id
        WHERE je.companyId = :companyId
          AND jl.accountId = :accountId
          AND je.status IN ('POSTED', 'REVERSED')
        ORDER BY je.entryDate ASC, je.id ASC, jl.lineOrder ASC
        """
    )
    suspend fun getPostedLinesForAccount(
        companyId: Long,
        accountId: Long
    ): List<JournalLineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: JournalEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: JournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLines(lines: List<JournalLineEntity>)

    @Query("DELETE FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun deleteLinesForEntry(entryId: Long)

    @Query("DELETE FROM journal_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: Long)
}
