package com.example.domain.engine

import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.CompanyEntity
import com.example.ui.viewmodel.ComprehensiveReportsBundle
import com.example.ui.viewmodel.ReportKind

object ReportTableBuilder {

    fun build(
        kind: ReportKind,
        company: CompanyEntity,
        trialBalance: TrialBalanceReport?,
        bundle: ComprehensiveReportsBundle
    ): ReportTableData {
        val periodLabel = "${DateUtils.formatDate(bundle.fromDate)} - ${DateUtils.formatDate(bundle.toDate)}"
        val ccy = company.baseCurrencyCode

        return when (kind) {
            ReportKind.TRIAL_BALANCE -> {
                val tb = trialBalance
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "العملة: $ccy | التوازن: ${if (tb?.isBalanced == true) "متوازن" else "مختل"}",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("الكود", "الحساب", "أول مدين", "أول دائن", "حركة مدين", "حركة دائن", "ختام مدين", "ختام دائن"),
                    rows = tb?.rows.orEmpty().map { r ->
                        listOf(
                            r.account.code,
                            r.account.nameAr,
                            DecimalMath.scaleAmount(r.openingDebit).toPlainString(),
                            DecimalMath.scaleAmount(r.openingCredit).toPlainString(),
                            DecimalMath.scaleAmount(r.periodDebit).toPlainString(),
                            DecimalMath.scaleAmount(r.periodCredit).toPlainString(),
                            DecimalMath.scaleAmount(r.closingDebit).toPlainString(),
                            DecimalMath.scaleAmount(r.closingCredit).toPlainString()
                        )
                    },
                    footerTotals = tb?.let {
                        listOf(
                            "الإجمالي",
                            "${it.rows.size} حساب",
                            DecimalMath.scaleAmount(it.totalOpeningDebit).toPlainString(),
                            DecimalMath.scaleAmount(it.totalOpeningCredit).toPlainString(),
                            DecimalMath.scaleAmount(it.totalPeriodDebit).toPlainString(),
                            DecimalMath.scaleAmount(it.totalPeriodCredit).toPlainString(),
                            DecimalMath.scaleAmount(it.totalClosingDebit).toPlainString(),
                            DecimalMath.scaleAmount(it.totalClosingCredit).toPlainString()
                        )
                    }.orEmpty()
                )
            }
            ReportKind.INCOME_STATEMENT -> {
                val pnl = bundle.incomeStatement
                val rows = buildList {
                    pnl?.revenueRows?.forEach { add(listOf("إيراد", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.amountBase, 2, ccy))) }
                    pnl?.cogsRows?.forEach { add(listOf("تكلفة مبيعات", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.amountBase, 2, ccy))) }
                    pnl?.expenseRows?.forEach { add(listOf("مصروف", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.amountBase, 2, ccy))) }
                }
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "مجمل الربح: ${pnl?.let { DecimalMath.formatMoney(it.grossProfit, 2, ccy) } ?: "-"}",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("التصنيف", "الكود", "الحساب", "المبلغ"),
                    rows = rows,
                    footerTotals = pnl?.let { listOf("صافي الربح/الخسارة", "", "", DecimalMath.formatMoney(it.netIncome, 2, ccy)) }.orEmpty()
                )
            }
            ReportKind.BALANCE_SHEET -> {
                val bs = bundle.balanceSheet
                val rows = buildList {
                    bs?.assetRows?.forEach { add(listOf("أصل", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.balanceBase, 2, ccy))) }
                    bs?.liabilityRows?.forEach { add(listOf("التزام", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.balanceBase, 2, ccy))) }
                    bs?.equityRows?.forEach { add(listOf("حقوق ملكية", it.account.code, it.account.nameAr, DecimalMath.formatMoney(it.balanceBase, 2, ccy))) }
                    if (bs != null) {
                        add(listOf("صافي ربح الفترة", "-", "نتيجة السنة الجارية", DecimalMath.formatMoney(bs.currentNetIncome, 2, ccy)))
                    }
                }
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "الأصول مقابل الخصوم وحقوق الملكية",
                    company = company,
                    fiscalPeriodLabel = DateUtils.formatDate(bundle.toDate),
                    headers = listOf("القسم", "الكود", "البند", "الرصيد"),
                    rows = rows,
                    footerTotals = bs?.let {
                        listOf("الأصول: ${DecimalMath.formatMoney(it.totalAssets)}", "الخصوم+حقوق الملكية:", "", DecimalMath.formatMoney(it.totalLiabilitiesAndEquity))
                    }.orEmpty()
                )
            }
            ReportKind.CASH_FLOW -> {
                val cf = bundle.cashFlow
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "مطابق لحسابات النقدية والبنوك في الأستاذ العام",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("النشاط", "القيمة"),
                    rows = cf?.let {
                        listOf(
                            listOf("رصيد النقدية أول الفترة", DecimalMath.formatMoney(it.beginningCashBalance, 2, ccy)),
                            listOf("التدفقات النقدية التشغيلية", DecimalMath.formatMoney(it.operatingCashFlow, 2, ccy)),
                            listOf("التدفقات النقدية الاستثمارية", DecimalMath.formatMoney(it.investingCashFlow, 2, ccy)),
                            listOf("التدفقات النقدية التمويلية", DecimalMath.formatMoney(it.financingCashFlow, 2, ccy)),
                            listOf("صافي التغير في النقدية", DecimalMath.formatMoney(it.netCashChange, 2, ccy))
                        )
                    }.orEmpty(),
                    footerTotals = cf?.let { listOf("رصيد النقدية آخر الفترة", DecimalMath.formatMoney(it.endingCashBalance, 2, ccy)) }.orEmpty()
                )
            }
            ReportKind.EQUITY_CHANGES -> {
                val eq = bundle.equityChanges
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "التحليل التفصيلي للتغيرات في حقوق الملاك",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("البند", "المبلغ"),
                    rows = eq?.let {
                        listOf(
                            listOf("حقوق الملكية في بداية الفترة", DecimalMath.formatMoney(it.beginningEquity, 2, ccy)),
                            listOf("إضافات رأس المال والاحتياطيات", DecimalMath.formatMoney(it.capitalAndReserveChanges, 2, ccy)),
                            listOf("صافي ربح / خسارة الفترة", DecimalMath.formatMoney(it.periodNetIncome, 2, ccy))
                        )
                    }.orEmpty(),
                    footerTotals = eq?.let { listOf("حقوق الملكية في نهاية الفترة", DecimalMath.formatMoney(it.endingEquity, 2, ccy)) }.orEmpty()
                )
            }
            ReportKind.MONTHLY_PNL -> ReportTableData(
                titleAr = kind.titleAr,
                subtitleAr = "السنة: ${bundle.selectedYear}",
                company = company,
                fiscalPeriodLabel = "${bundle.selectedYear}",
                headers = listOf("الشهر", "الإيرادات", "التكاليف", "المصروفات", "صافي الربح"),
                rows = bundle.monthlyPnl.map {
                    listOf(
                        it.monthNameAr,
                        DecimalMath.scaleAmount(it.revenue).toPlainString(),
                        DecimalMath.scaleAmount(it.cogs).toPlainString(),
                        DecimalMath.scaleAmount(it.expense).toPlainString(),
                        DecimalMath.scaleAmount(it.netIncome).toPlainString()
                    )
                }
            )
            ReportKind.SALES_PURCHASES -> {
                val sp = bundle.salesPurchases
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "تحليل الفواتير المرحلة والمرتجعات والضرائب",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("المؤشر", "القيمة"),
                    rows = sp?.let {
                        listOf(
                            listOf("عدد فواتير المبيعات", "${it.salesCount}"),
                            listOf("إجمالي المبيعات", DecimalMath.formatMoney(it.totalSalesBase, 2, ccy)),
                            listOf("مرتجعات المبيعات", DecimalMath.formatMoney(it.totalSalesReturnsBase, 2, ccy)),
                            listOf("صافي المبيعات", DecimalMath.formatMoney(it.netSalesBase, 2, ccy)),
                            listOf("ضريبة المبيعات المحصلة", DecimalMath.formatMoney(it.salesTaxBase, 2, ccy)),
                            listOf("تكلفة البضاعة المباعة", DecimalMath.formatMoney(it.cogsBase, 2, ccy)),
                            listOf("عدد فواتير المشتريات", "${it.purchasesCount}"),
                            listOf("صافي المشتريات", DecimalMath.formatMoney(it.netPurchasesBase, 2, ccy)),
                            listOf("ضريبة المشتريات المدفوعة", DecimalMath.formatMoney(it.purchasesTaxBase, 2, ccy))
                        )
                    }.orEmpty()
                )
            }
            ReportKind.CUSTOMER_AGING, ReportKind.SUPPLIER_AGING -> {
                val rows = if (kind == ReportKind.CUSTOMER_AGING) bundle.customerAging else bundle.supplierAging
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "تصنيف حسب العمر (FIFO)",
                    company = company,
                    fiscalPeriodLabel = DateUtils.formatDate(bundle.toDate),
                    headers = listOf("الطرف", "0-30 يوم", "31-60 يوم", "61-90 يوم", "+90 يوم", "الإجمالي"),
                    rows = rows.map { r ->
                        listOf(
                            r.party.nameAr,
                            DecimalMath.scaleAmount(r.bucket0To30).toPlainString(),
                            DecimalMath.scaleAmount(r.bucket31To60).toPlainString(),
                            DecimalMath.scaleAmount(r.bucket61To90).toPlainString(),
                            DecimalMath.scaleAmount(r.bucketOver90).toPlainString(),
                            DecimalMath.scaleAmount(r.totalOutstandingBase).toPlainString()
                        )
                    }
                )
            }
            ReportKind.INVENTORY_VALUATION -> {
                val inv = bundle.inventoryValuation
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "رصيد الأستاذ العام: ${inv?.let { DecimalMath.formatMoney(it.glInventoryBalanceBase) } ?: "-"}",
                    company = company,
                    fiscalPeriodLabel = DateUtils.formatDate(System.currentTimeMillis()),
                    headers = listOf("المستودع", "الصنف", "الكمية", "متوسط التكلفة", "القيمة الإجمالية"),
                    rows = inv?.rows.orEmpty().map { r ->
                        listOf(
                            r.warehouse.nameAr,
                            r.item.nameAr,
                            r.stock.quantityOnHand.toPlainString(),
                            r.stock.weightedAvgCostBase.toPlainString(),
                            DecimalMath.formatMoney(r.stock.totalValueBase, 2, ccy)
                        )
                    },
                    footerTotals = inv?.let { listOf("إجمالي المخزون", "", "", "", DecimalMath.formatMoney(it.totalSubledgerValueBase, 2, ccy)) }.orEmpty()
                )
            }
            ReportKind.TREASURY_STATUS -> ReportTableData(
                titleAr = kind.titleAr,
                subtitleAr = "حالة المطابقة البنكية والأرصدة",
                company = company,
                fiscalPeriodLabel = periodLabel,
                headers = listOf("الحساب", "النوع", "الرصيد الدفتري", "مطابق", "غير مطابق"),
                rows = bundle.treasuryStatus.map {
                    listOf(
                        it.treasury.nameAr,
                        it.treasury.treasuryType.labelAr,
                        DecimalMath.formatMoney(it.glBalanceBase, 2, ccy),
                        "${it.reconciledCount}",
                        "${it.unreconciledCount}"
                    )
                }
            )
            ReportKind.BRANCH_PNL, ReportKind.COST_CENTER_PNL -> {
                val list = if (kind == ReportKind.BRANCH_PNL) bundle.branchPnl else bundle.costCenterPnl
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "الأداء المالي التحليلي",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("الرمز", "الاسم", "الإيرادات", "التكاليف والمصروفات", "صافي الربح"),
                    rows = list.map {
                        listOf(
                            it.code,
                            it.nameAr,
                            DecimalMath.scaleAmount(it.revenueBase).toPlainString(),
                            DecimalMath.scaleAmount(it.cogsAndExpenseBase).toPlainString(),
                            DecimalMath.scaleAmount(it.netProfitBase).toPlainString()
                        )
                    }
                )
            }
            ReportKind.MANUFACTURING -> {
                val m = bundle.manufacturingSummary
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "إجمالي تكلفة التصنيع: ${m?.let { DecimalMath.formatMoney(it.totalProductionCostBase, 2, ccy) } ?: "-"}",
                    company = company,
                    fiscalPeriodLabel = periodLabel,
                    headers = listOf("أمر الإنتاج", "الحالة", "مخطط", "جيد", "هالك", "التكلفة", "تكلفة الوحدة"),
                    rows = m?.orders.orEmpty().map { o ->
                        listOf(
                            o.orderNumber,
                            o.status.labelAr,
                            o.plannedQty.toPlainString(),
                            o.actualGoodQty.toPlainString(),
                            o.scrapQty.toPlainString(),
                            o.totalCostBase.toPlainString(),
                            o.unitCostBase.toPlainString()
                        )
                    }
                )
            }
            ReportKind.FIXED_ASSETS -> {
                val fa = bundle.fixedAssetsReport
                ReportTableData(
                    titleAr = kind.titleAr,
                    subtitleAr = "صافي القيمة الدفترية: ${fa?.let { DecimalMath.formatMoney(it.totalNetBookValue, 2, ccy) } ?: "-"}",
                    company = company,
                    fiscalPeriodLabel = DateUtils.formatDate(System.currentTimeMillis()),
                    headers = listOf("الرمز", "الأصل", "التكلفة", "مجمع الإهلاك", "القيمة الدفترية", "الحالة"),
                    rows = fa?.assets.orEmpty().map { a ->
                        listOf(
                            a.assetCode,
                            a.nameAr,
                            a.costBase.toPlainString(),
                            a.accumulatedDepreciationBase.toPlainString(),
                            a.costBase.subtract(a.accumulatedDepreciationBase).toPlainString(),
                            a.status.labelAr
                        )
                    }
                )
            }
        }
    }
}
