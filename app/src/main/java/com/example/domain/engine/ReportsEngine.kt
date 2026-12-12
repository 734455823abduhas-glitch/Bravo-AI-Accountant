package com.example.domain.engine

import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.FixedAssetEntity
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.ProductionOrderEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.entity.WarehouseStockEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.NormalBalance
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone

data class AccountStatementLine(
    val date: Long,
    val entryNumber: String,
    val description: String,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val runningBalanceBase: BigDecimal
)

data class AccountStatementReport(
    val account: AccountEntity,
    val fromDate: Long,
    val toDate: Long,
    val openingBalanceBase: BigDecimal,
    val lines: List<AccountStatementLine>,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val closingBalanceBase: BigDecimal
)

data class IncomeStatementRow(
    val account: AccountEntity,
    val amountBase: BigDecimal
)

data class IncomeStatementReport(
    val companyId: Long,
    val baseCurrencyCode: String,
    val fromDate: Long,
    val toDate: Long,
    val revenueRows: List<IncomeStatementRow>,
    val cogsRows: List<IncomeStatementRow>,
    val expenseRows: List<IncomeStatementRow>,
    val totalRevenue: BigDecimal,
    val totalCogs: BigDecimal,
    val grossProfit: BigDecimal,
    val totalExpense: BigDecimal,
    val netIncome: BigDecimal
)

data class BalanceSheetRow(
    val account: AccountEntity,
    val balanceBase: BigDecimal
)

data class BalanceSheetReport(
    val companyId: Long,
    val baseCurrencyCode: String,
    val asOfDate: Long,
    val assetRows: List<BalanceSheetRow>,
    val liabilityRows: List<BalanceSheetRow>,
    val equityRows: List<BalanceSheetRow>,
    val currentNetIncome: BigDecimal,
    val totalAssets: BigDecimal,
    val totalLiabilities: BigDecimal,
    val totalEquity: BigDecimal,
    val totalLiabilitiesAndEquity: BigDecimal,
    val isBalanced: Boolean
)

data class CashFlowReport(
    val companyId: Long,
    val fromDate: Long,
    val toDate: Long,
    val beginningCashBalance: BigDecimal,
    val operatingCashFlow: BigDecimal,
    val investingCashFlow: BigDecimal,
    val financingCashFlow: BigDecimal,
    val netCashChange: BigDecimal,
    val endingCashBalance: BigDecimal
)

data class EquityChangesReport(
    val beginningEquity: BigDecimal,
    val capitalAndReserveChanges: BigDecimal,
    val periodNetIncome: BigDecimal,
    val endingEquity: BigDecimal
)

data class MonthlyPnlRow(
    val monthNumber: Int,
    val monthNameAr: String,
    val revenue: BigDecimal,
    val cogs: BigDecimal,
    val expense: BigDecimal,
    val netIncome: BigDecimal
)

data class SalesAndPurchasesSummary(
    val salesCount: Int,
    val totalSalesBase: BigDecimal,
    val totalSalesReturnsBase: BigDecimal,
    val netSalesBase: BigDecimal,
    val salesTaxBase: BigDecimal,
    val cogsBase: BigDecimal,
    val purchasesCount: Int,
    val totalPurchasesBase: BigDecimal,
    val totalPurchaseReturnsBase: BigDecimal,
    val netPurchasesBase: BigDecimal,
    val purchasesTaxBase: BigDecimal
)

data class InventoryValuationRow(
    val warehouse: WarehouseEntity,
    val item: InventoryItemEntity,
    val stock: WarehouseStockEntity
)

data class InventoryValuationReport(
    val rows: List<InventoryValuationRow>,
    val totalSubledgerValueBase: BigDecimal,
    val glInventoryBalanceBase: BigDecimal,
    val movements: List<StockMovementEntity>
)

data class TreasuryStatusRow(
    val treasury: TreasuryAccountEntity,
    val glBalanceBase: BigDecimal,
    val totalVouchersCount: Int,
    val reconciledCount: Int,
    val unreconciledCount: Int
)

data class BranchOrCostCenterPnlRow(
    val id: Long,
    val code: String,
    val nameAr: String,
    val revenueBase: BigDecimal,
    val cogsAndExpenseBase: BigDecimal,
    val netProfitBase: BigDecimal
)

data class ManufacturingCostSummary(
    val orders: List<ProductionOrderEntity>,
    val totalPlannedQty: BigDecimal,
    val totalGoodQty: BigDecimal,
    val totalScrapQty: BigDecimal,
    val totalMaterialCostBase: BigDecimal,
    val totalOverheadCostBase: BigDecimal,
    val totalProductionCostBase: BigDecimal
)

data class FixedAssetsSummaryReport(
    val assets: List<FixedAssetEntity>,
    val totalOriginalCost: BigDecimal,
    val totalAccumulatedDep: BigDecimal,
    val totalNetBookValue: BigDecimal,
    val totalDisposalProceeds: BigDecimal
)

class ReportsEngine(
    private val db: BravoAccountingDatabase,
    private val accountingEngine: AccountingEngine,
    private val treasuryEngine: TreasuryAndPartnersEngine
) {
    private val accountDao = db.accountDao()
    private val journalDao = db.journalDao()
    private val orgDao = db.organizationDao()
    private val commercialDao = db.commercialDao()
    private val inventoryDao = db.inventoryDao()
    private val partyTreasuryDao = db.partyTreasuryDao()
    private val mfgDao = db.manufacturingDao()
    private val assetDao = db.fixedAssetDao()

    private fun postedEntries(entries: List<JournalEntryWithLines>): List<JournalEntryWithLines> =
        entries.filter { it.entry.status == EntryStatus.POSTED || it.entry.status == EntryStatus.REVERSED }

    private fun signedAccountBalance(acc: AccountEntity, debit: BigDecimal, credit: BigDecimal): BigDecimal {
        val delta = when (acc.normalBalance) {
            NormalBalance.DEBIT -> debit.subtract(credit)
            NormalBalance.CREDIT -> credit.subtract(debit)
        }
        return if (acc.normalBalance == acc.accountType.defaultNormalBalance) delta else delta.negate()
    }

    suspend fun generateAccountStatement(
        companyId: Long,
        accountId: Long,
        fromDate: Long,
        toDate: Long
    ): AccountStatementReport {
        val acc = accountDao.getAccountById(accountId)
            ?: throw AccountingException.EntityNotFound("الحساب #$accountId")
        val allEntries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val (openingEntries, periodEntries) = AccountingEngine.partitionEntriesForRange(
            postedEntries = allEntries,
            carryForwardEntryIds = carryForwardIds,
            fromDate = fromDate,
            toDate = toDate
        )

        var openingNet = DecimalMath.ZERO
        for (je in openingEntries) {
            for (l in je.lines) {
                if (l.accountId != accountId) continue
                val delta = when (acc.normalBalance) {
                    NormalBalance.DEBIT -> l.debitBase.subtract(l.creditBase)
                    NormalBalance.CREDIT -> l.creditBase.subtract(l.debitBase)
                }
                openingNet = openingNet.add(delta)
            }
        }

        val lines = ArrayList<AccountStatementLine>()
        var totD = DecimalMath.ZERO
        var totC = DecimalMath.ZERO
        for (je in periodEntries.sortedWith(compareBy({ it.entry.entryDate }, { it.entry.id }))) {
            for (l in je.lines) {
                if (l.accountId != accountId) continue
                val delta = when (acc.normalBalance) {
                    NormalBalance.DEBIT -> l.debitBase.subtract(l.creditBase)
                    NormalBalance.CREDIT -> l.creditBase.subtract(l.debitBase)
                }
                totD = totD.add(l.debitBase)
                totC = totC.add(l.creditBase)
                val prev = lines.lastOrNull()?.runningBalanceBase ?: openingNet
                lines.add(
                    AccountStatementLine(
                        date = je.entry.entryDate,
                        entryNumber = je.entry.entryNumber,
                        description = l.description.ifBlank { je.entry.description },
                        debitBase = l.debitBase,
                        creditBase = l.creditBase,
                        runningBalanceBase = prev.add(delta)
                    )
                )
            }
        }
        val closing = lines.lastOrNull()?.runningBalanceBase ?: openingNet
        return AccountStatementReport(
            account = acc,
            fromDate = fromDate,
            toDate = toDate,
            openingBalanceBase = openingNet,
            lines = lines,
            totalDebitBase = totD,
            totalCreditBase = totC,
            closingBalanceBase = closing
        )
    }

    suspend fun generateGeneralLedger(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): List<AccountStatementReport> {
        val postableAccounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        return postableAccounts.mapNotNull { acc ->
            val stmt = generateAccountStatement(companyId, acc.id, fromDate, toDate)
            if (stmt.lines.isEmpty() && DecimalMath.isZero(stmt.openingBalanceBase)) null else stmt
        }
    }

    suspend fun generateIncomeStatement(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): IncomeStatementReport {
        val company = orgDao.getCompanyById(companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
        val accounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()

        // Exclude EntryType.CLOSING and CARRY_FORWARD entries so operational P&L remains accurate for all years
        val entries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
            .filter {
                it.entry.entryType != EntryType.CLOSING &&
                    it.entry.id !in carryForwardIds &&
                    it.entry.entryDate in fromDate..toDate
            }

        val sums = HashMap<Long, Pair<BigDecimal, BigDecimal>>()
        for (je in entries) {
            for (l in je.lines) {
                val (d, c) = sums[l.accountId] ?: (DecimalMath.ZERO to DecimalMath.ZERO)
                sums[l.accountId] = d.add(l.debitBase) to c.add(l.creditBase)
            }
        }

        val revRows = ArrayList<IncomeStatementRow>()
        val cogsRows = ArrayList<IncomeStatementRow>()
        val expRows = ArrayList<IncomeStatementRow>()

        for (acc in accounts.sortedBy { it.code }) {
            val (d, c) = sums[acc.id] ?: continue
            val valBase = signedAccountBalance(acc, d, c)
            if (DecimalMath.isZero(valBase)) continue
            when (acc.accountType) {
                AccountType.REVENUE -> revRows.add(IncomeStatementRow(acc, valBase))
                AccountType.COST_OF_SALES -> cogsRows.add(IncomeStatementRow(acc, valBase))
                AccountType.EXPENSE -> expRows.add(IncomeStatementRow(acc, valBase))
                else -> Unit
            }
        }

        val totRev = DecimalMath.sum(revRows.map { it.amountBase })
        val totCogs = DecimalMath.sum(cogsRows.map { it.amountBase })
        val gross = totRev.subtract(totCogs)
        val totExp = DecimalMath.sum(expRows.map { it.amountBase })
        val net = gross.subtract(totExp)

        return IncomeStatementReport(
            companyId = companyId,
            baseCurrencyCode = company.baseCurrencyCode,
            fromDate = fromDate,
            toDate = toDate,
            revenueRows = revRows,
            cogsRows = cogsRows,
            expenseRows = expRows,
            totalRevenue = totRev,
            totalCogs = totCogs,
            grossProfit = gross,
            totalExpense = totExp,
            netIncome = net
        )
    }

    suspend fun generateBalanceSheet(
        companyId: Long,
        asOfDate: Long
    ): BalanceSheetReport {
        val company = orgDao.getCompanyById(companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
        val accounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val entries = AccountingEngine.filterSnapshotEntries(
            postedEntries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId)),
            carryForwardEntryIds = carryForwardIds,
            asOfDate = asOfDate
        )

        val sums = HashMap<Long, Pair<BigDecimal, BigDecimal>>()
        for (je in entries) {
            for (l in je.lines) {
                val (d, c) = sums[l.accountId] ?: (DecimalMath.ZERO to DecimalMath.ZERO)
                sums[l.accountId] = d.add(l.debitBase) to c.add(l.creditBase)
            }
        }

        val assetRows = ArrayList<BalanceSheetRow>()
        val liabRows = ArrayList<BalanceSheetRow>()
        val eqRows = ArrayList<BalanceSheetRow>()
        var unclosedRevenue = DecimalMath.ZERO
        var unclosedExpense = DecimalMath.ZERO

        for (acc in accounts.sortedBy { it.code }) {
            val (d, c) = sums[acc.id] ?: continue
            val bal = signedAccountBalance(acc, d, c)
            if (DecimalMath.isZero(bal)) continue
            when (acc.accountType) {
                AccountType.ASSET -> assetRows.add(BalanceSheetRow(acc, bal))
                AccountType.LIABILITY -> liabRows.add(BalanceSheetRow(acc, bal))
                AccountType.EQUITY -> eqRows.add(BalanceSheetRow(acc, bal))
                AccountType.REVENUE -> unclosedRevenue = unclosedRevenue.add(bal)
                AccountType.EXPENSE, AccountType.COST_OF_SALES -> unclosedExpense = unclosedExpense.add(bal)
            }
        }

        val netIncome = unclosedRevenue.subtract(unclosedExpense)
        val totAssets = DecimalMath.sum(assetRows.map { it.balanceBase })
        val totLiab = DecimalMath.sum(liabRows.map { it.balanceBase })
        val totEq = DecimalMath.sum(eqRows.map { it.balanceBase })
        val totLiabEq = totLiab.add(totEq).add(netIncome)

        return BalanceSheetReport(
            companyId = companyId,
            baseCurrencyCode = company.baseCurrencyCode,
            asOfDate = asOfDate,
            assetRows = assetRows,
            liabilityRows = liabRows,
            equityRows = eqRows,
            currentNetIncome = netIncome,
            totalAssets = totAssets,
            totalLiabilities = totLiab,
            totalEquity = totEq,
            totalLiabilitiesAndEquity = totLiabEq,
            isBalanced = totAssets.compareTo(totLiabEq) == 0
        )
    }

    /**
     * Cash Flow Statement reconciled directly against Cash & Bank accounts (CASH_ON_HAND + BANK_ACCOUNT),
     * categorizing counter-accounts in cash/bank entries into Operating, Investing (Fixed Assets), and Financing (Loans & Equity).
     */
    suspend fun generateCashFlowStatement(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): CashFlowReport {
        val accounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        val accMap = accounts.associateBy { it.id }
        val cashAccountIds = accounts.filter {
            it.classification == AccountClassification.CASH_ON_HAND ||
                it.classification == AccountClassification.BANK_ACCOUNT
        }.map { it.id }.toSet()

        val entries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val (openingEntries, periodEntries) = AccountingEngine.partitionEntriesForRange(
            postedEntries = entries,
            carryForwardEntryIds = carryForwardIds,
            fromDate = fromDate,
            toDate = toDate
        )

        var beginCash = DecimalMath.ZERO
        for (je in openingEntries) {
            val cashNetInEntry = DecimalMath.sum(
                je.lines.filter { it.accountId in cashAccountIds }
                    .map { it.debitBase.subtract(it.creditBase) }
            )
            beginCash = beginCash.add(cashNetInEntry)
        }

        var opFlow = DecimalMath.ZERO
        var invFlow = DecimalMath.ZERO
        var finFlow = DecimalMath.ZERO

        for (je in periodEntries) {
            val cashNetInEntry = DecimalMath.sum(
                je.lines.filter { it.accountId in cashAccountIds }
                    .map { it.debitBase.subtract(it.creditBase) }
            )
            if (DecimalMath.isZero(cashNetInEntry)) continue
            val nonCashLines = je.lines.filter { it.accountId !in cashAccountIds }
            if (nonCashLines.isEmpty()) {
                // Pure transfer between cash & bank -> net zero effect
                continue
            }
            val dominantCounterAcc = nonCashLines.maxByOrNull { it.debitBase.max(it.creditBase) }?.let { accMap[it.accountId] }
            when (dominantCounterAcc?.classification) {
                AccountClassification.FIXED_ASSET, AccountClassification.CONTRA_ASSET ->
                    invFlow = invFlow.add(cashNetInEntry)
                AccountClassification.SHORT_TERM_LOAN,
                AccountClassification.LONG_TERM_LIABILITY,
                AccountClassification.CAPITAL,
                AccountClassification.RESERVES,
                AccountClassification.RETAINED_EARNINGS ->
                    finFlow = finFlow.add(cashNetInEntry)
                else ->
                    opFlow = opFlow.add(cashNetInEntry)
            }
        }

        val netChange = opFlow.add(invFlow).add(finFlow)
        return CashFlowReport(
            companyId = companyId,
            fromDate = fromDate,
            toDate = toDate,
            beginningCashBalance = beginCash,
            operatingCashFlow = opFlow,
            investingCashFlow = invFlow,
            financingCashFlow = finFlow,
            netCashChange = netChange,
            endingCashBalance = beginCash.add(netChange)
        )
    }

    suspend fun generateEquityChanges(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): EquityChangesReport {
        val accounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        val equityIds = accounts.filter { it.accountType == AccountType.EQUITY }.map { it.id }.toSet()
        val entries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val (openingEntries, periodEntries) = AccountingEngine.partitionEntriesForRange(
            postedEntries = entries,
            carryForwardEntryIds = carryForwardIds,
            fromDate = fromDate,
            toDate = toDate
        )

        var beginEq = DecimalMath.ZERO
        for (je in openingEntries) {
            if (je.entry.entryType == EntryType.CLOSING) continue
            for (l in je.lines) {
                if (l.accountId !in equityIds) continue
                beginEq = beginEq.add(l.creditBase.subtract(l.debitBase))
            }
        }

        var capChanges = DecimalMath.ZERO
        for (je in periodEntries) {
            if (je.entry.entryType == EntryType.CLOSING) continue
            for (l in je.lines) {
                if (l.accountId !in equityIds) continue
                capChanges = capChanges.add(l.creditBase.subtract(l.debitBase))
            }
        }
        val pnl = generateIncomeStatement(companyId, fromDate, toDate)
        return EquityChangesReport(
            beginningEquity = beginEq,
            capitalAndReserveChanges = capChanges,
            periodNetIncome = pnl.netIncome,
            endingEquity = beginEq.add(capChanges).add(pnl.netIncome)
        )
    }

    suspend fun generateMonthlyPnl(companyId: Long, year: Int): List<MonthlyPnlRow> {
        val rows = ArrayList<MonthlyPnlRow>(12)
        for (m in 1..12) {
            val pnl = generateIncomeStatement(companyId, DateUtils.startOfMonth(year, m), DateUtils.endOfMonth(year, m))
            rows.add(
                MonthlyPnlRow(
                    monthNumber = m,
                    monthNameAr = DateUtils.arabicMonthName(m),
                    revenue = pnl.totalRevenue,
                    cogs = pnl.totalCogs,
                    expense = pnl.totalExpense,
                    netIncome = pnl.netIncome
                )
            )
        }
        return rows
    }

    suspend fun generateSalesAndPurchasesSummary(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): SalesAndPurchasesSummary {
        val baseDecimals = orgDao.getCompanyById(companyId)
            ?.let { db.currencyDao().getCurrencyByCode(it.baseCurrencyCode)?.decimalPlaces } ?: 2
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId)
            .map { it.invoice }
            .filter { it.status == DocumentStatus.POSTED && it.invoiceDate in fromDate..toDate }

        var sCount = 0
        var sTot = DecimalMath.ZERO
        var sRet = DecimalMath.ZERO
        var sTax = DecimalMath.ZERO
        var cogs = DecimalMath.ZERO
        var pCount = 0
        var pTot = DecimalMath.ZERO
        var pRet = DecimalMath.ZERO
        var pTax = DecimalMath.ZERO

        for (inv in invoices) {
            val taxBase = DecimalMath.convertToBase(inv.taxForeign, inv.exchangeRate, baseDecimals)
            when (inv.invoiceType) {
                InvoiceType.SALES -> {
                    sCount++
                    sTot = sTot.add(inv.totalBase)
                    sTax = sTax.add(taxBase)
                    cogs = cogs.add(inv.totalCostBase)
                }
                InvoiceType.SALES_RETURN -> {
                    sRet = sRet.add(inv.totalBase)
                    sTax = sTax.subtract(taxBase)
                    cogs = cogs.subtract(inv.totalCostBase)
                }
                InvoiceType.PURCHASE -> {
                    pCount++
                    pTot = pTot.add(inv.totalBase)
                    pTax = pTax.add(taxBase)
                }
                InvoiceType.PURCHASE_RETURN -> {
                    pRet = pRet.add(inv.totalBase)
                    pTax = pTax.subtract(taxBase)
                }
            }
        }
        return SalesAndPurchasesSummary(
            salesCount = sCount,
            totalSalesBase = sTot,
            totalSalesReturnsBase = sRet,
            netSalesBase = sTot.subtract(sRet),
            salesTaxBase = sTax,
            cogsBase = cogs,
            purchasesCount = pCount,
            totalPurchasesBase = pTot,
            totalPurchaseReturnsBase = pRet,
            netPurchasesBase = pTot.subtract(pRet),
            purchasesTaxBase = pTax
        )
    }

    suspend fun generateInventoryValuationReport(companyId: Long): InventoryValuationReport {
        val warehouses = inventoryDao.getWarehousesForCompany(companyId).associateBy { it.id }
        val items = inventoryDao.getItemsForCompany(companyId).associateBy { it.id }
        val stocks = inventoryDao.getStocksForCompany(companyId)
        val movements = inventoryDao.getMovementsForCompany(companyId).sortedByDescending { it.movementDate }

        val rows = stocks.mapNotNull { st ->
            val wh = warehouses[st.warehouseId] ?: return@mapNotNull null
            val item = items[st.itemId] ?: return@mapNotNull null
            InventoryValuationRow(wh, item, st)
        }
        val subledgerVal = DecimalMath.sum(rows.map { it.stock.totalValueBase })

        val invAccIds = accountDao.getAccountsForCompany(companyId)
            .filter { it.isPostable && it.classification == AccountClassification.INVENTORY }
            .map { it.id }.toSet()
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val snapshotLines = AccountingEngine.filterSnapshotEntries(
            postedEntries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId)),
            carryForwardEntryIds = carryForwardIds,
            asOfDate = Long.MAX_VALUE
        ).flatMap { it.lines }
        val postedLines = snapshotLines.filter { it.accountId in invAccIds }
        val glBal = DecimalMath.sum(postedLines.map { it.debitBase.subtract(it.creditBase) })

        return InventoryValuationReport(
            rows = rows,
            totalSubledgerValueBase = subledgerVal,
            glInventoryBalanceBase = glBal,
            movements = movements
        )
    }

    suspend fun generateTreasuryStatusReport(companyId: Long): List<TreasuryStatusRow> {
        val treasuries = partyTreasuryDao.getTreasuryForCompany(companyId)
        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val postedLines = AccountingEngine.filterSnapshotEntries(
            postedEntries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId)),
            carryForwardEntryIds = carryForwardIds,
            asOfDate = Long.MAX_VALUE
        ).flatMap { it.lines }

        return treasuries.map { tr ->
            val bal = DecimalMath.sum(
                postedLines.filter { it.accountId == tr.glAccountId }
                    .map { it.debitBase.subtract(it.creditBase) }
            )
            val trVouchers = vouchers.filter { it.treasuryAccountId == tr.id || it.targetTreasuryAccountId == tr.id }
            TreasuryStatusRow(
                treasury = tr,
                glBalanceBase = bal,
                totalVouchersCount = trVouchers.size,
                reconciledCount = trVouchers.count { it.isBankReconciled },
                unreconciledCount = trVouchers.count { !it.isBankReconciled }
            )
        }
    }

    suspend fun generateBranchPnlReport(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): List<BranchOrCostCenterPnlRow> {
        val branches = orgDao.getAllBranches().filter { it.companyId == companyId }
        val accounts = accountDao.getAccountsForCompany(companyId).associateBy { it.id }
        val entries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
            .filter { it.entry.entryType != EntryType.CLOSING && it.entry.entryDate in fromDate..toDate }

        return branches.map { br ->
            var rev = DecimalMath.ZERO
            var exp = DecimalMath.ZERO
            entries.filter { it.entry.branchId == br.id }.forEach { je ->
                je.lines.forEach { l ->
                    val acc = accounts[l.accountId] ?: return@forEach
                    when (acc.accountType) {
                        AccountType.REVENUE -> rev = rev.add(l.creditBase.subtract(l.debitBase))
                        AccountType.EXPENSE, AccountType.COST_OF_SALES -> exp = exp.add(l.debitBase.subtract(l.creditBase))
                        else -> Unit
                    }
                }
            }
            BranchOrCostCenterPnlRow(br.id, br.code, br.nameAr, rev, exp, rev.subtract(exp))
        }
    }

    suspend fun generateCostCenterPnlReport(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): List<BranchOrCostCenterPnlRow> {
        val ccs = orgDao.getAllCostCenters().filter { it.companyId == companyId }
        val accounts = accountDao.getAccountsForCompany(companyId).associateBy { it.id }
        val entries = postedEntries(journalDao.getEntriesWithLinesForCompany(companyId))
            .filter { it.entry.entryType != EntryType.CLOSING && it.entry.entryDate in fromDate..toDate }

        return ccs.map { cc ->
            var rev = DecimalMath.ZERO
            var exp = DecimalMath.ZERO
            entries.forEach { je ->
                je.lines.filter { it.costCenterId == cc.id }.forEach { l ->
                    val acc = accounts[l.accountId] ?: return@forEach
                    when (acc.accountType) {
                        AccountType.REVENUE -> rev = rev.add(l.creditBase.subtract(l.debitBase))
                        AccountType.EXPENSE, AccountType.COST_OF_SALES -> exp = exp.add(l.debitBase.subtract(l.creditBase))
                        else -> Unit
                    }
                }
            }
            BranchOrCostCenterPnlRow(cc.id, cc.code, cc.nameAr, rev, exp, rev.subtract(exp))
        }
    }

    suspend fun generateManufacturingReport(companyId: Long): ManufacturingCostSummary {
        val orders = mfgDao.getProductionOrdersForCompany(companyId)
        return ManufacturingCostSummary(
            orders = orders,
            totalPlannedQty = DecimalMath.sum(orders.map { it.plannedQty }),
            totalGoodQty = DecimalMath.sum(orders.map { it.actualGoodQty }),
            totalScrapQty = DecimalMath.sum(orders.map { it.scrapQty }),
            totalMaterialCostBase = DecimalMath.sum(orders.map { it.materialCostBase }),
            totalOverheadCostBase = DecimalMath.sum(orders.map { it.overheadCostBase }),
            totalProductionCostBase = DecimalMath.sum(orders.map { it.totalCostBase })
        )
    }

    suspend fun generateFixedAssetsReport(companyId: Long): FixedAssetsSummaryReport {
        val assets = assetDao.getFixedAssetsForCompany(companyId)
        val active = assets.filter { it.status != com.example.data.local.enums.FixedAssetStatus.DISPOSED }
        val orig = DecimalMath.sum(active.map { it.costBase })
        val accum = DecimalMath.sum(active.map { it.accumulatedDepreciationBase })
        val proceeds = DecimalMath.sum(assets.mapNotNull { it.disposalProceedsBase })
        return FixedAssetsSummaryReport(
            assets = assets,
            totalOriginalCost = orig,
            totalAccumulatedDep = accum,
            totalNetBookValue = orig.subtract(accum),
            totalDisposalProceeds = proceeds
        )
    }

    suspend fun computeCustomerAging(companyId: Long, asOfDate: Long) =
        treasuryEngine.computeDebtAging(companyId, forReceivables = true, asOfDate = asOfDate)

    suspend fun computeSupplierAging(companyId: Long, asOfDate: Long) =
        treasuryEngine.computeDebtAging(companyId, forReceivables = false, asOfDate = asOfDate)

    suspend fun generatePartyStatement(companyId: Long, partyId: Long, fromDate: Long, toDate: Long) =
        treasuryEngine.generatePartyStatement(companyId, partyId, fromDate, toDate)

    suspend fun getTrialBalance(companyId: Long, fromDate: Long, toDate: Long) =
        accountingEngine.computeTrialBalance(companyId, fromDate, toDate)
}
