package com.example.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.date.DateUtils
import com.example.data.local.enums.LinkEntityType
import com.example.ui.components.ContextSwitcherDialog
import com.example.ui.components.StatusPill
import com.example.ui.navigation.BravoRoute
import com.example.ui.navigation.isRootHub
import com.example.ui.screens.AccountStatementScreen
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.ChartOfAccountsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.JournalsScreen
import com.example.ui.screens.LoginLockScreen
import com.example.ui.screens.OperationsHubScreen
import com.example.ui.screens.ReportViewerScreen
import com.example.ui.screens.ReportsHubScreen
import com.example.ui.screens.SupplyHubScreen
import com.example.ui.screens.accounts.AccountDetailScreen
import com.example.ui.screens.accounts.AccountFormScreen
import com.example.ui.screens.accounts.AccountLinkingScreen
import com.example.ui.screens.accounts.AccountMappingFormScreen
import com.example.ui.screens.accounts.AccountingHubScreen
import com.example.ui.screens.accounts.CoaExcelImportScreen
import com.example.ui.screens.accounts.OpeningBalanceComposerScreen
import com.example.ui.screens.accounts.OpeningBalancesScreen
import com.example.ui.screens.admin.BranchFormScreen
import com.example.ui.screens.admin.ChangePinScreen
import com.example.ui.screens.admin.CompanyFormScreen
import com.example.ui.screens.admin.CostCenterFormScreen
import com.example.ui.screens.admin.ExchangeRateFormScreen
import com.example.ui.screens.admin.SettingsAndBackupScreen
import com.example.ui.screens.admin.UserCreateScreen
import com.example.ui.screens.admin.UserPermissionsScreen
import com.example.ui.screens.admin.UsersAndPermissionsScreen
import com.example.ui.screens.inventory.BomFormScreen
import com.example.ui.screens.inventory.CompleteProductionScreen
import com.example.ui.screens.inventory.DisposeAssetScreen
import com.example.ui.screens.inventory.FixedAssetDetailScreen
import com.example.ui.screens.inventory.FixedAssetFormScreen
import com.example.ui.screens.inventory.FixedAssetsScreen
import com.example.ui.screens.inventory.InventoryItemFormScreen
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.screens.inventory.ItemDetailScreen
import com.example.ui.screens.inventory.ManufacturingScreen
import com.example.ui.screens.inventory.ProductionOrderDetailScreen
import com.example.ui.screens.inventory.ProductionOrderFormScreen
import com.example.ui.screens.inventory.RunDepreciationScreen
import com.example.ui.screens.inventory.StockAdjustmentScreen
import com.example.ui.screens.inventory.StockTransferScreen
import com.example.ui.screens.inventory.WarehouseFormScreen
import com.example.ui.screens.journals.FxRevaluationScreen
import com.example.ui.screens.journals.JournalComposerScreen
import com.example.ui.screens.journals.JournalDetailScreen
import com.example.ui.screens.operations.InvoiceComposerScreen
import com.example.ui.screens.operations.InvoiceDetailScreen
import com.example.ui.screens.operations.InvoicesScreen
import com.example.ui.screens.operations.PartiesScreen
import com.example.ui.screens.operations.PartyDetailScreen
import com.example.ui.screens.operations.PartyFormScreen
import com.example.ui.screens.operations.TaxFormScreen
import com.example.ui.screens.operations.TaxesScreen
import com.example.ui.screens.operations.TreasuryDetailScreen
import com.example.ui.screens.operations.TreasuryFormScreen
import com.example.ui.screens.operations.TreasuryScreen
import com.example.ui.screens.operations.VoucherComposerScreen
import com.example.ui.screens.operations.VoucherDetailScreen
import com.example.ui.screens.operations.VouchersScreen
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.DarkHeaderSurface
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoViewModel
import com.example.ui.viewmodel.ReportKind
import kotlinx.coroutines.launch
import java.io.File

private data class RootNavItem(
    val route: BravoRoute,
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val rootHubNavItems = listOf(
    RootNavItem(BravoRoute.DashboardHub, "الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    RootNavItem(BravoRoute.OperationsHub, "العمليات", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_operations"),
    RootNavItem(BravoRoute.SupplyHub, "المخزون", Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_supply"),
    RootNavItem(BravoRoute.AccountingHub, "المحاسبة", Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_accounting"),
    RootNavItem(BravoRoute.ReportsHub, "التقارير", Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BravoAppShell(
    viewModel: BravoViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var backStack by remember { mutableStateOf<List<BravoRoute>>(listOf(BravoRoute.DashboardHub)) }
    val currentRoute = backStack.lastOrNull() ?: BravoRoute.DashboardHub

    fun navigateToHub(hub: BravoRoute) {
        backStack = listOf(hub)
    }

    fun pushRoute(route: BravoRoute) {
        if (backStack.lastOrNull() != route) {
            backStack = backStack + route
        }
    }

    fun popRoute() {
        backStack = if (backStack.size > 1) backStack.dropLast(1) else listOf(BravoRoute.DashboardHub)
    }

    fun replaceTop(route: BravoRoute) {
        backStack = if (backStack.isNotEmpty()) backStack.dropLast(1) + route else listOf(route)
    }

    var showContextDialog by remember { mutableStateOf(false) }
    LaunchedEffect(state.isSessionUnlocked) {
        if (!state.isSessionUnlocked) {
            backStack = listOf(BravoRoute.DashboardHub)
            showContextDialog = false
        }
    }

    var pendingExportKind by remember { mutableStateOf(ReportKind.TRIAL_BALANCE) }
    var pendingImportUpdateExisting by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.exportBackupJson().onSuccess { json ->
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!raw.isNullOrBlank()) viewModel.restoreBackupJson(raw)
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            viewModel.buildTrialBalanceCsv()?.let { csv ->
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            viewModel.exportReportPdfBytes(pendingExportKind)?.let { bytes ->
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }
        }
    }

    val xlsxExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            viewModel.exportReportXlsxBytes(pendingExportKind)?.let { bytes ->
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }
        }
    }

    val coaTemplateDownloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCoaTemplateExcel().onSuccess { bytes ->
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }
        }
    }

    val coaExcelExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.exportCoaExcel().onSuccess { bytes ->
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
            }
        }
    }

    val coaExcelImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.importCoaExcel(bytes, pendingImportUpdateExisting)
                }
            }
        }
    }

    val aiFileInspectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment ?: "document.xlsx"
            viewModel.inspectPickedFile(uri, name)
        }
    }

    fun exportReportPdf(kind: ReportKind) {
        pendingExportKind = kind
        viewModel.setAwaitingExternalActivity(true)
        pdfExportLauncher.launch("Bravo_${kind.name}_${DateUtils.formatDate(System.currentTimeMillis())}.pdf")
    }

    fun exportReportXlsx(kind: ReportKind) {
        pendingExportKind = kind
        viewModel.setAwaitingExternalActivity(true)
        xlsxExportLauncher.launch("Bravo_${kind.name}_${DateUtils.formatDate(System.currentTimeMillis())}.xlsx")
    }

    fun shareReportPdf(kind: ReportKind) {
        val bytes = viewModel.exportReportPdfBytes(kind) ?: return
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val outFile = File(dir, "Bravo_${kind.name}.pdf").apply { writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModel.setAwaitingExternalActivity(true)
        context.startActivity(Intent.createChooser(intent, "مشاركة ${kind.titleAr}"))
    }

    fun launchCoaTemplateDownload() {
        viewModel.setAwaitingExternalActivity(true)
        coaTemplateDownloadLauncher.launch("Bravo_COA_Template.xlsx")
    }

    fun launchCoaExcelExport() {
        viewModel.setAwaitingExternalActivity(true)
        coaExcelExportLauncher.launch("Bravo_COA_${DateUtils.formatDate(System.currentTimeMillis())}.xlsx")
    }

    fun launchCoaExcelImport(updateExisting: Boolean) {
        pendingImportUpdateExisting = updateExisting
        viewModel.setAwaitingExternalActivity(true)
        coaExcelImportLauncher.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "text/csv",
                "text/tab-separated-values",
                "*/*"
            )
        )
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = state.isSessionUnlocked && (backStack.size > 1 || currentRoute != BravoRoute.DashboardHub)) {
        if (backStack.size > 1) popRoute() else navigateToHub(BravoRoute.DashboardHub)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NavyPrimary)
            }
        } else if (!state.isSessionUnlocked) {
            LoginLockScreen(
                isFirstRunSetup = state.isFirstRunSetupRequired,
                errorMessage = if (state.isErrorSnackbar) state.snackbarMessage else null,
                onLogin = viewModel::loginWithPin,
                onSetupInitialAdmin = viewModel::setupInitialAdmin
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                viewModel.recordUserInteraction()
                            }
                        }
                    }
            ) {
                val isExpanded = maxWidth >= 600.dp

                if (currentRoute.isRootHub()) {
                    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = if (isDark) DarkHeaderSurface else NavyPrimary,
                                    titleContentColor = PureWhite,
                                    actionIconContentColor = PureWhite
                                ),
                                title = {
                                    Column {
                                        Text(
                                            text = "Bravo AI Accountant",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${state.activeCompany?.nameAr ?: "..."} • ${state.activeBranch?.nameAr ?: ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PureWhite.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                actions = {
                                    state.activeUser?.let { u ->
                                        StatusPill(u.role.labelAr, CrimsonAccent, PureWhite)
                                    }
                                    IconButton(
                                        onClick = { showContextDialog = true },
                                        modifier = Modifier.testTag("switch_context_btn")
                                    ) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = "تبديل الشركة أو المستخدم")
                                    }
                                    IconButton(
                                        onClick = { pushRoute(BravoRoute.UsersAndPermissions) },
                                        modifier = Modifier.testTag("nav_users")
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = "المستخدمين والصلاحيات")
                                    }
                                    IconButton(
                                        onClick = { pushRoute(BravoRoute.SettingsAndBackup) },
                                        modifier = Modifier.testTag("nav_admin")
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات والنسخ الاحتياطي")
                                    }
                                    IconButton(
                                        onClick = { viewModel.lockSession() },
                                        modifier = Modifier.testTag("lock_session_btn")
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = "قفل الجلسة")
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            if (!isExpanded) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    rootHubNavItems.forEach { item ->
                                        val selected = currentRoute == item.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                if (item.route == BravoRoute.ReportsHub) viewModel.refreshAllReports()
                                                navigateToHub(item.route)
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.labelAr
                                                )
                                            },
                                            label = { Text(item.labelAr, maxLines = 1) },
                                            modifier = Modifier.testTag(item.testTag)
                                        )
                                    }
                                }
                            }
                        },
                        snackbarHost = {
                            SnackbarHost(snackbarHostState) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    containerColor = if (state.isErrorSnackbar) CrimsonAccent else NavyPrimary,
                                    contentColor = PureWhite
                                )
                            }
                        }
                    ) { innerPadding ->
                        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            if (isExpanded) {
                                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                    rootHubNavItems.forEach { item ->
                                        val selected = currentRoute == item.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                if (item.route == BravoRoute.ReportsHub) viewModel.refreshAllReports()
                                                navigateToHub(item.route)
                                            },
                                            icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, contentDescription = item.labelAr) },
                                            label = { Text(item.labelAr) },
                                            modifier = Modifier.testTag(item.testTag)
                                        )
                                    }
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { pushRoute(BravoRoute.UsersAndPermissions) },
                                        icon = { Icon(Icons.Default.Security, contentDescription = "المستخدمون") },
                                        label = { Text("المستخدمون") }
                                    )
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { pushRoute(BravoRoute.SettingsAndBackup) },
                                        icon = { Icon(Icons.Default.Settings, contentDescription = "الإعدادات") },
                                        label = { Text("الإعدادات") }
                                    )
                                }
                            }

                            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                    Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                                        when (currentRoute) {
                                            BravoRoute.DashboardHub -> DashboardScreen(
                                                state = state,
                                                onNavigateToNewJournal = { pushRoute(BravoRoute.JournalComposer) },
                                                onNavigateToChartOfAccounts = { pushRoute(BravoRoute.ChartOfAccounts) },
                                                onNavigateToJournals = { pushRoute(BravoRoute.Journals) },
                                                onNavigateToVouchers = { pushRoute(BravoRoute.Vouchers) },
                                                onNavigateToInvoices = { pushRoute(BravoRoute.Invoices) },
                                                onNavigateToParties = { pushRoute(BravoRoute.Parties) },
                                                onNavigateToInventory = { pushRoute(BravoRoute.InventoryAndWarehouses) },
                                                onNavigateToTreasury = { pushRoute(BravoRoute.TreasuryAndBanks) },
                                                onNavigateToManufacturing = { pushRoute(BravoRoute.Manufacturing) },
                                                onNavigateToFixedAssets = { pushRoute(BravoRoute.FixedAssets) },
                                                onNavigateToReports = {
                                                    viewModel.refreshAllReports()
                                                    navigateToHub(BravoRoute.ReportsHub)
                                                },
                                                onNavigateToUsers = { pushRoute(BravoRoute.UsersAndPermissions) },
                                                onNavigateToSettings = { pushRoute(BravoRoute.SettingsAndBackup) }
                                            )

                                            BravoRoute.OperationsHub -> OperationsHubScreen(
                                                state = state,
                                                onOpenInvoices = { pushRoute(BravoRoute.Invoices) },
                                                onOpenNewInvoice = { pushRoute(BravoRoute.InvoiceComposer) },
                                                onOpenVouchers = { pushRoute(BravoRoute.Vouchers) },
                                                onOpenNewVoucher = { pushRoute(BravoRoute.VoucherComposer) },
                                                onOpenTreasury = { pushRoute(BravoRoute.TreasuryAndBanks) },
                                                onOpenParties = { pushRoute(BravoRoute.Parties) },
                                                onOpenNewParty = { pushRoute(BravoRoute.PartyForm) },
                                                onOpenTaxes = { pushRoute(BravoRoute.Taxes) }
                                            )

                                            BravoRoute.SupplyHub -> SupplyHubScreen(
                                                state = state,
                                                onOpenInventory = { pushRoute(BravoRoute.InventoryAndWarehouses) },
                                                onOpenStockTransfer = { pushRoute(BravoRoute.StockTransfer) },
                                                onOpenStockAdjustment = { pushRoute(BravoRoute.StockAdjustment) },
                                                onOpenManufacturing = { pushRoute(BravoRoute.Manufacturing) },
                                                onOpenFixedAssets = { pushRoute(BravoRoute.FixedAssets) },
                                                onOpenRunDepreciation = { pushRoute(BravoRoute.RunDepreciation) }
                                            )

                                            BravoRoute.AccountingHub -> AccountingHubScreen(
                                                state = state,
                                                onOpenChartOfAccounts = { pushRoute(BravoRoute.ChartOfAccounts) },
                                                onOpenJournals = { pushRoute(BravoRoute.Journals) },
                                                onOpenOpeningBalances = { pushRoute(BravoRoute.OpeningBalances) },
                                                onOpenAccountLinking = { pushRoute(BravoRoute.AccountLinking) },
                                                onOpenFxRevaluation = { pushRoute(BravoRoute.FxRevaluation) },
                                                onOpenCoaImport = { pushRoute(BravoRoute.CoaExcelImport) }
                                            )

                                            BravoRoute.ReportsHub -> ReportsHubScreen(
                                                state = state,
                                                onRefreshAllReports = { viewModel.refreshAllReports() },
                                                onOpenReport = { kind -> pushRoute(BravoRoute.ReportViewer(kind)) },
                                                onOpenAiAdvisor = { pushRoute(BravoRoute.AiAdvisor) }
                                            )

                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Full-screen independent modules, forms, and detail views (hides root chrome)
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (val route = currentRoute) {
                            // 1. Chart of Accounts & Sub-screens
                            BravoRoute.ChartOfAccounts -> ChartOfAccountsScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewAccount = { parent -> pushRoute(BravoRoute.AccountForm(editingAccountId = null, initialParentId = parent?.id)) },
                                onOpenEditAccount = { acc -> pushRoute(BravoRoute.AccountForm(editingAccountId = acc.id, initialParentId = acc.parentId)) },
                                onOpenAccountDetail = { acc -> pushRoute(BravoRoute.AccountDetail(acc.id)) },
                                onOpenImportScreen = { pushRoute(BravoRoute.CoaExcelImport) },
                                onOpenOpeningBalances = { pushRoute(BravoRoute.OpeningBalances) },
                                onOpenAccountLinking = { pushRoute(BravoRoute.AccountLinking) },
                                onToggleActive = viewModel::toggleAccountActive,
                                onDeleteAccount = viewModel::deleteAccount,
                                onExportCoaExcel = ::launchCoaExcelExport,
                                onDownloadCoaTemplate = ::launchCoaTemplateDownload
                            )

                            is BravoRoute.AccountForm -> {
                                val editing = route.editingAccountId?.let { id -> state.accounts.firstOrNull { it.id == id } }
                                val initialParent = route.initialParentId?.let { pid -> state.accounts.firstOrNull { it.id == pid } }
                                AccountFormScreen(
                                    accounts = state.accounts,
                                    currencies = state.currencies.map { it.code }.ifEmpty { listOf("SAR") },
                                    editingAccount = editing,
                                    initialParent = initialParent,
                                    onSuggestNextCode = viewModel::suggestNextAccountCode,
                                    onBack = { popRoute() },
                                    onCreate = { pid, code, nAr, nEn, type, cls, norm, postable, ccy, reqCc, notes ->
                                        viewModel.createAccount(pid, code, nAr, nEn, type, cls, norm, postable, ccy, reqCc, notes) {
                                            popRoute()
                                        }
                                    },
                                    onUpdate = { accId, pid, code, nAr, nEn, type, cls, norm, postable, ccy, reqCc, active, notes ->
                                        viewModel.updateAccount(accId, pid, code, nAr, nEn, type, cls, norm, postable, ccy, reqCc, active, notes) {
                                            popRoute()
                                        }
                                    }
                                )
                            }

                            is BravoRoute.AccountDetail -> AccountDetailScreen(
                                state = state,
                                accountId = route.accountId,
                                onBack = { popRoute() },
                                onAddChild = { acc -> pushRoute(BravoRoute.AccountForm(editingAccountId = null, initialParentId = acc.id)) },
                                onEdit = { acc -> pushRoute(BravoRoute.AccountForm(editingAccountId = acc.id, initialParentId = acc.parentId)) },
                                onToggleActive = viewModel::toggleAccountActive,
                                onDeleteAccount = viewModel::deleteAccount,
                                onOpenStatement = { acc ->
                                    viewModel.loadAccountStatement(acc)
                                    pushRoute(BravoRoute.AccountStatement(acc.id))
                                },
                                onOpenChildDetail = { child -> pushRoute(BravoRoute.AccountDetail(child.id)) }
                            )

                            BravoRoute.CoaExcelImport -> CoaExcelImportScreen(
                                onBack = { popRoute() },
                                onDownloadTemplate = ::launchCoaTemplateDownload,
                                onPickFile = ::launchCoaExcelImport
                            )

                            BravoRoute.OpeningBalances -> OpeningBalancesScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewComposer = { pushRoute(BravoRoute.OpeningBalanceComposer(null)) },
                                onOpenEditComposer = { batch -> pushRoute(BravoRoute.OpeningBalanceComposer(batch.batch.id)) },
                                onApproveBatch = viewModel::approveOpeningBalance,
                                onDeleteDraft = viewModel::deleteOpeningBalanceDraft
                            )

                            is BravoRoute.OpeningBalanceComposer -> {
                                val batch = route.editingBatchId?.let { id -> state.openingBalanceBatches.firstOrNull { it.batch.id == id } }
                                OpeningBalanceComposerScreen(
                                    state = state,
                                    initialBatch = batch,
                                    onLookupHistoricalRate = viewModel::lookupHistoricalRate,
                                    onBack = { popRoute() },
                                    onSaveDraft = { fyId, asOfDate, desc, lines ->
                                        viewModel.saveOpeningBalanceDraft(batch?.batch?.id, fyId, asOfDate, desc, lines) {
                                            popRoute()
                                        }
                                    },
                                    onSaveAndApprove = { fyId, asOfDate, desc, lines, postEntry ->
                                        viewModel.saveOpeningBalanceDraft(batch?.batch?.id, fyId, asOfDate, desc, lines) { savedId ->
                                            viewModel.approveOpeningBalance(savedId, postEntry) { popRoute() }
                                        }
                                    }
                                )
                            }

                            BravoRoute.AccountLinking -> AccountLinkingScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewMapping = { defType ->
                                    pushRoute(BravoRoute.AccountMappingForm(null, (defType ?: LinkEntityType.CUSTOMER).ordinal))
                                },
                                onOpenEditMapping = { mapping ->
                                    pushRoute(BravoRoute.AccountMappingForm(mapping.id, mapping.entityType.ordinal))
                                },
                                onToggleActive = viewModel::toggleAccountMappingActive,
                                onDeleteMapping = viewModel::deleteAccountMapping
                            )

                            is BravoRoute.AccountMappingForm -> {
                                val mapping = route.editingMappingId?.let { id -> state.accountMappings.firstOrNull { it.id == id } }
                                val defaultType = LinkEntityType.entries.getOrElse(route.defaultTypeOrdinal) { LinkEntityType.CUSTOMER }
                                AccountMappingFormScreen(
                                    accounts = state.accounts,
                                    initialMapping = mapping,
                                    defaultType = defaultType,
                                    onBack = { popRoute() },
                                    onSave = { entityType, linkRole, refCode, refName, accId, ccy, isDef, notes ->
                                        viewModel.upsertAccountMapping(mapping?.id, entityType, linkRole, refCode, refName, accId, ccy, isDef, notes) {
                                            popRoute()
                                        }
                                    }
                                )
                            }

                            // 2. Journals & FX Revaluation
                            BravoRoute.Journals -> JournalsScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenComposer = { pushRoute(BravoRoute.JournalComposer) },
                                onOpenEntryDetail = { id -> pushRoute(BravoRoute.JournalDetail(id)) },
                                onOpenFxRevaluation = { pushRoute(BravoRoute.FxRevaluation) },
                                onPostEntry = viewModel::postEntry,
                                onDeleteDraft = viewModel::deleteDraftEntry,
                                onReverseEntry = viewModel::reverseEntry
                            )

                            BravoRoute.JournalComposer -> JournalComposerScreen(
                                state = state,
                                onLookupHistoricalRate = viewModel::lookupHistoricalRate,
                                onBack = { popRoute() },
                                onSave = { docType, entryType, date, ccy, rate, refNo, desc, lines, postNow ->
                                    viewModel.createJournalEntry(docType, entryType, date, ccy, rate, refNo, desc, lines, postNow) {
                                        popRoute()
                                    }
                                }
                            )

                            is BravoRoute.JournalDetail -> JournalDetailScreen(
                                state = state,
                                entryId = route.entryId,
                                onBack = { popRoute() },
                                onPostEntry = viewModel::postEntry,
                                onDeleteDraft = viewModel::deleteDraftEntry,
                                onReverseEntry = viewModel::reverseEntry
                            )

                            BravoRoute.FxRevaluation -> FxRevaluationScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { accId, ccy, rateStr ->
                                    viewModel.postFxRevaluation(accId, ccy, rateStr) { popRoute() }
                                }
                            )

                            // 3. Receipt & Payment Vouchers
                            BravoRoute.Vouchers -> VouchersScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewVoucher = { pushRoute(BravoRoute.VoucherComposer) },
                                onOpenVoucherDetail = { id -> pushRoute(BravoRoute.VoucherDetail(id)) },
                                onToggleReconcile = viewModel::toggleBankReconciliation
                            )

                            BravoRoute.VoucherComposer -> VoucherComposerScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { vType, trId, targetTrId, partyId, counterId, ccId, ccyCode, amt, desc ->
                                    viewModel.createVoucher(vType, trId, targetTrId, partyId, counterId, ccId, ccyCode, amt, desc) {
                                        popRoute()
                                    }
                                }
                            )

                            is BravoRoute.VoucherDetail -> VoucherDetailScreen(
                                state = state,
                                voucherId = route.voucherId,
                                onBack = { popRoute() },
                                onToggleReconcile = viewModel::toggleBankReconciliation
                            )

                            // 4. Sales & Purchase Invoices + Taxes
                            BravoRoute.Invoices -> InvoicesScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewInvoice = { pushRoute(BravoRoute.InvoiceComposer) },
                                onOpenInvoiceDetail = { id -> pushRoute(BravoRoute.InvoiceDetail(id)) },
                                onOpenTaxes = { pushRoute(BravoRoute.Taxes) }
                            )

                            BravoRoute.InvoiceComposer -> InvoiceComposerScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { invType, payMethod, partyId, whId, trId, ccId, ccyCode, disc, notes, lines ->
                                    viewModel.createAndPostInvoice(invType, payMethod, partyId, whId, trId, ccId, ccyCode, disc, notes, lines) {
                                        popRoute()
                                    }
                                }
                            )

                            is BravoRoute.InvoiceDetail -> InvoiceDetailScreen(
                                state = state,
                                invoiceId = route.invoiceId,
                                onBack = { popRoute() }
                            )

                            BravoRoute.Taxes -> TaxesScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewTax = { pushRoute(BravoRoute.TaxForm) }
                            )

                            BravoRoute.TaxForm -> TaxFormScreen(
                                onBack = { popRoute() },
                                onConfirm = { code, name, rate ->
                                    viewModel.createTax(code, name, rate) { popRoute() }
                                }
                            )

                            // 5. Customers & Suppliers
                            BravoRoute.Parties -> PartiesScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewParty = { pushRoute(BravoRoute.PartyForm) },
                                onOpenPartyDetail = { id -> pushRoute(BravoRoute.PartyDetail(id)) }
                            )

                            BravoRoute.PartyForm -> PartyFormScreen(
                                onBack = { popRoute() },
                                onConfirm = { code, name, type, phone, tax, limit, terms ->
                                    viewModel.createParty(code, name, type, phone, tax, limit, terms) { popRoute() }
                                }
                            )

                            is BravoRoute.PartyDetail -> PartyDetailScreen(
                                state = state,
                                partyId = route.partyId,
                                onBack = { popRoute() },
                                onOpenNewInvoice = { pushRoute(BravoRoute.InvoiceComposer) },
                                onOpenNewVoucher = { pushRoute(BravoRoute.VoucherComposer) },
                                onOpenInvoiceDetail = { id -> pushRoute(BravoRoute.InvoiceDetail(id)) }
                            )

                            // 6. Inventory & Warehouses
                            BravoRoute.InventoryAndWarehouses -> InventoryScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewWarehouse = { pushRoute(BravoRoute.WarehouseForm) },
                                onOpenNewItem = { pushRoute(BravoRoute.InventoryItemForm) },
                                onOpenTransfer = { pushRoute(BravoRoute.StockTransfer) },
                                onOpenAdjustment = { pushRoute(BravoRoute.StockAdjustment) },
                                onOpenItemDetail = { id -> pushRoute(BravoRoute.ItemDetail(id)) }
                            )

                            BravoRoute.WarehouseForm -> WarehouseFormScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { c, n, ia, ca ->
                                    viewModel.createWarehouse(c, n, ia, ca) { popRoute() }
                                }
                            )

                            BravoRoute.InventoryItemForm -> InventoryItemFormScreen(
                                onBack = { popRoute() },
                                onConfirm = { sku, name, type, u, altU, f, p, c, r ->
                                    viewModel.createInventoryItem(sku, name, type, u, altU, f, p, c, r) { popRoute() }
                                }
                            )

                            BravoRoute.StockTransfer -> StockTransferScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { f, t, i, q, n ->
                                    viewModel.transferStock(f, t, i, q, n) { popRoute() }
                                }
                            )

                            BravoRoute.StockAdjustment -> StockAdjustmentScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { w, i, q, uc, n ->
                                    viewModel.postStockAdjustment(w, i, q, uc, n) { popRoute() }
                                }
                            )

                            is BravoRoute.ItemDetail -> ItemDetailScreen(
                                state = state,
                                itemId = route.itemId,
                                onBack = { popRoute() },
                                onOpenTransfer = { pushRoute(BravoRoute.StockTransfer) },
                                onOpenAdjustment = { pushRoute(BravoRoute.StockAdjustment) }
                            )

                            // 7. Treasury & Banks
                            BravoRoute.TreasuryAndBanks -> TreasuryScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewTreasury = { pushRoute(BravoRoute.TreasuryForm) },
                                onOpenNewVoucher = { pushRoute(BravoRoute.VoucherComposer) },
                                onOpenTreasuryDetail = { id -> pushRoute(BravoRoute.TreasuryDetail(id)) }
                            )

                            BravoRoute.TreasuryForm -> TreasuryFormScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { code, name, type, accId, ccyCode, iban ->
                                    viewModel.createTreasuryAccount(code, name, type, accId, ccyCode, iban) { popRoute() }
                                }
                            )

                            is BravoRoute.TreasuryDetail -> TreasuryDetailScreen(
                                state = state,
                                treasuryId = route.treasuryId,
                                onBack = { popRoute() },
                                onToggleReconcile = viewModel::toggleBankReconciliation,
                                onOpenNewVoucher = { pushRoute(BravoRoute.VoucherComposer) }
                            )

                            // 8. Manufacturing & Production
                            BravoRoute.Manufacturing -> ManufacturingScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewBom = { pushRoute(BravoRoute.BomForm) },
                                onOpenNewOrder = { pushRoute(BravoRoute.ProductionOrderForm) },
                                onOpenOrderDetail = { id -> pushRoute(BravoRoute.ProductionOrderDetail(id)) },
                                onReleaseOrder = viewModel::releaseProductionOrder,
                                onOpenCompleteOrder = { id -> pushRoute(BravoRoute.CompleteProductionForm(id)) }
                            )

                            BravoRoute.BomForm -> BomFormScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { c, n, f, bq, oh, l ->
                                    viewModel.createBom(c, n, f, bq, oh, l) { popRoute() }
                                }
                            )

                            BravoRoute.ProductionOrderForm -> ProductionOrderFormScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { bomId, rw, fw, cc, qty, n ->
                                    viewModel.createProductionOrder(bomId, rw, fw, cc, qty, n) { popRoute() }
                                }
                            )

                            is BravoRoute.CompleteProductionForm -> CompleteProductionScreen(
                                state = state,
                                orderId = route.orderId,
                                onBack = { popRoute() },
                                onConfirm = { oid, g, s, o ->
                                    viewModel.completeProductionOrder(oid, g, s, o) { popRoute() }
                                }
                            )

                            is BravoRoute.ProductionOrderDetail -> ProductionOrderDetailScreen(
                                state = state,
                                orderId = route.orderId,
                                onBack = { popRoute() },
                                onReleaseOrder = viewModel::releaseProductionOrder,
                                onOpenCompleteOrder = { id -> pushRoute(BravoRoute.CompleteProductionForm(id)) }
                            )

                            // 9. Fixed Assets
                            BravoRoute.FixedAssets -> FixedAssetsScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenNewAsset = { pushRoute(BravoRoute.FixedAssetForm) },
                                onOpenRunDepreciation = { pushRoute(BravoRoute.RunDepreciation) },
                                onOpenDisposeAsset = { id -> pushRoute(BravoRoute.DisposeAssetForm(id)) },
                                onOpenAssetDetail = { id -> pushRoute(BravoRoute.FixedAssetDetail(id)) }
                            )

                            BravoRoute.FixedAssetForm -> FixedAssetFormScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { c, n, cat, cost, sal, life, m, r, cc, postAcq, fAcc ->
                                    viewModel.registerFixedAsset(c, n, cat, cost, sal, life, m, r, cc, postAcq, fAcc) { popRoute() }
                                }
                            )

                            BravoRoute.RunDepreciation -> RunDepreciationScreen(
                                state = state,
                                onBack = { popRoute() },
                                onConfirm = { pk ->
                                    viewModel.runMonthlyDepreciation(pk) { popRoute() }
                                }
                            )

                            is BravoRoute.DisposeAssetForm -> DisposeAssetScreen(
                                state = state,
                                assetId = route.assetId,
                                onBack = { popRoute() },
                                onConfirm = { aid, pr, accId ->
                                    viewModel.disposeFixedAsset(aid, pr, accId) { popRoute() }
                                }
                            )

                            is BravoRoute.FixedAssetDetail -> FixedAssetDetailScreen(
                                state = state,
                                assetId = route.assetId,
                                onBack = { popRoute() },
                                onOpenDisposeAsset = { id -> pushRoute(BravoRoute.DisposeAssetForm(id)) },
                                onOpenRunDepreciation = { pushRoute(BravoRoute.RunDepreciation) }
                            )

                            // 10. Financial Reports, Account Statement & AI Advisor
                            is BravoRoute.ReportViewer -> ReportViewerScreen(
                                state = state,
                                kind = route.kind,
                                onBack = { popRoute() },
                                onRefreshAllReports = { viewModel.refreshAllReports() },
                                onExportPdf = ::exportReportPdf,
                                onExportXlsx = ::exportReportXlsx,
                                onPrintReport = { kind -> viewModel.printReport(context, kind) },
                                onSharePdf = ::shareReportPdf,
                                onExportCsv = {
                                    viewModel.setAwaitingExternalActivity(true)
                                    csvExportLauncher.launch("Bravo_TrialBalance_${DateUtils.formatDate(System.currentTimeMillis())}.csv")
                                },
                                onOpenAccountStatement = { acc ->
                                    viewModel.loadAccountStatement(acc)
                                    pushRoute(BravoRoute.AccountStatement(acc.id))
                                }
                            )

                            is BravoRoute.AccountStatement -> AccountStatementScreen(
                                state = state,
                                accountId = route.accountId,
                                onBack = {
                                    viewModel.clearAccountStatement()
                                    popRoute()
                                }
                            )

                            BravoRoute.AiAdvisor -> AiAdvisorScreen(
                                state = state,
                                onBack = { popRoute() },
                                onRunAiAudit = viewModel::runAiAudit,
                                onCreateDraftFromSuggestion = viewModel::createDraftFromAiSuggestion,
                                onPickFileToInspect = {
                                    viewModel.setAwaitingExternalActivity(true)
                                    aiFileInspectLauncher.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "*/*"))
                                }
                            )

                            // 11. Users & Permissions
                            BravoRoute.UsersAndPermissions -> UsersAndPermissionsScreen(
                                state = state,
                                onBack = { popRoute() },
                                onOpenCreateUser = { pushRoute(BravoRoute.UserCreate) },
                                onOpenUserPermissions = { id -> pushRoute(BravoRoute.UserPermissions(id)) },
                                onOpenChangePin = { pushRoute(BravoRoute.ChangePin) },
                                onSwitchUserWithPin = viewModel::switchUserWithPin
                            )

                            BravoRoute.UserCreate -> UserCreateScreen(
                                onBack = { popRoute() },
                                onConfirm = { u, fn, r, p, cp ->
                                    viewModel.createUser(u, fn, r, p, cp) { popRoute() }
                                }
                            )

                            is BravoRoute.UserPermissions -> UserPermissionsScreen(
                                state = state,
                                userId = route.userId,
                                onBack = { popRoute() },
                                onConfirm = { uid, r, cp, act, np ->
                                    viewModel.updateUserPermissions(uid, r, cp, act, np) { popRoute() }
                                }
                            )

                            BravoRoute.ChangePin -> ChangePinScreen(
                                onBack = { popRoute() },
                                onConfirm = { oldP, newP ->
                                    viewModel.changeOwnPin(oldP, newP) { popRoute() }
                                }
                            )

                            // 12. Settings & Backup
                            BravoRoute.SettingsAndBackup -> SettingsAndBackupScreen(
                                state = state,
                                onBack = { popRoute() },
                                onUpdateSettings = viewModel::updateCompanySettings,
                                onSelectCompany = viewModel::switchCompany,
                                onSelectBranch = viewModel::switchBranch,
                                onOpenCompanyForm = { pushRoute(BravoRoute.CompanyForm) },
                                onOpenBranchForm = { pushRoute(BravoRoute.BranchForm) },
                                onOpenCostCenterForm = { pushRoute(BravoRoute.CostCenterForm) },
                                onOpenExchangeRateForm = { pushRoute(BravoRoute.ExchangeRateForm) },
                                onClosePeriod = viewModel::closeFiscalPeriod,
                                onReopenPeriod = viewModel::reopenFiscalPeriod,
                                onCloseFiscalYear = viewModel::closeFiscalYear,
                                onTriggerBackup = {
                                    viewModel.setAwaitingExternalActivity(true)
                                    backupExportLauncher.launch("Bravo_Backup_v3_${DateUtils.formatDate(System.currentTimeMillis())}.json")
                                },
                                onTriggerRestore = {
                                    viewModel.setAwaitingExternalActivity(true)
                                    backupRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            )

                            BravoRoute.CompanyForm -> CompanyFormScreen(
                                currencies = state.currencies.map { it.code }.ifEmpty { listOf("SAR") },
                                onBack = { popRoute() },
                                onConfirm = { c, nA, nE, t, cur, tax ->
                                    viewModel.createCompany(c, nA, nE, t, cur, tax) { popRoute() }
                                }
                            )

                            BravoRoute.BranchForm -> BranchFormScreen(
                                onBack = { popRoute() },
                                onConfirm = { c, n, a ->
                                    viewModel.createBranch(c, n, a) { popRoute() }
                                }
                            )

                            BravoRoute.CostCenterForm -> CostCenterFormScreen(
                                onBack = { popRoute() },
                                onConfirm = { c, n ->
                                    viewModel.createCostCenter(null, c, n) { popRoute() }
                                }
                            )

                            BravoRoute.ExchangeRateForm -> ExchangeRateFormScreen(
                                baseCurrency = state.activeCompany?.baseCurrencyCode ?: "SAR",
                                currencies = state.currencies.map { it.code }.ifEmpty { listOf("SAR", "USD") },
                                onBack = { popRoute() },
                                onConfirm = { f, r, n ->
                                    viewModel.addExchangeRate(f, r, n) { popRoute() }
                                }
                            )

                            BravoRoute.DashboardHub,
                            BravoRoute.OperationsHub,
                            BravoRoute.SupplyHub,
                            BravoRoute.AccountingHub,
                            BravoRoute.ReportsHub -> navigateToHub(route)
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = if (state.isErrorSnackbar) CrimsonAccent else NavyPrimary,
                                contentColor = PureWhite
                            )
                        }
                    }
                }
            }

            if (showContextDialog) {
                ContextSwitcherDialog(
                    companies = state.companies,
                    activeCompany = state.activeCompany,
                    branches = state.branches,
                    activeBranch = state.activeBranch,
                    users = state.users,
                    activeUser = state.activeUser,
                    onSelectCompany = viewModel::switchCompany,
                    onSelectBranch = viewModel::switchBranch,
                    onSwitchUserWithPin = viewModel::switchUserWithPin,
                    onDismiss = { showContextDialog = false }
                )
            }
        }
    }
}
