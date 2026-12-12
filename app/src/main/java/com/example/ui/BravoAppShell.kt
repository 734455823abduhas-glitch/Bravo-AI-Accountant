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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.ui.components.ContextSwitcherDialog
import com.example.ui.components.StatusPill
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.ChartOfAccountsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryAndMfgScreen
import com.example.ui.screens.JournalsScreen
import com.example.ui.screens.LoginLockScreen
import com.example.ui.screens.OperationsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoViewModel
import com.example.ui.viewmodel.ReportKind
import kotlinx.coroutines.launch
import java.io.File

enum class AppDestination(
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    OPERATIONS("العمليات", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_operations"),
    SUPPLY("المخزون", Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_supply"),
    ACCOUNTING("المحاسبة", Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_accounting"),
    REPORTS("التقارير", Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports"),
    ADMIN("النظام", Icons.Filled.Settings, Icons.Filled.Settings, "nav_admin")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BravoAppShell(
    viewModel: BravoViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentDestination by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var showJournalsSubTab by remember { mutableStateOf(false) }
    var openJournalComposer by remember { mutableStateOf(false) }
    var showContextDialog by remember { mutableStateOf(false) }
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

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentDestination != AppDestination.DASHBOARD && state.isSessionUnlocked) {
        currentDestination = AppDestination.DASHBOARD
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
            val mobileNavItems = listOf(
                AppDestination.DASHBOARD,
                AppDestination.OPERATIONS,
                AppDestination.SUPPLY,
                AppDestination.ACCOUNTING,
                AppDestination.REPORTS
            )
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

                Scaffold(
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = NavyPrimary,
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
                                    onClick = { currentDestination = AppDestination.ADMIN },
                                    modifier = Modifier.testTag("nav_admin")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "إدارة النظام")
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
                                mobileNavItems.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.labelAr
                                            )
                                        },
                                        label = { Text(dest.labelAr, maxLines = 1) },
                                        modifier = Modifier.testTag(dest.testTag)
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
                                AppDestination.entries.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = { Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = dest.labelAr) },
                                        label = { Text(dest.labelAr) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                                    when (currentDestination) {
                                        AppDestination.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            onNavigateToNewJournal = {
                                                openJournalComposer = true
                                                showJournalsSubTab = true
                                                currentDestination = AppDestination.ACCOUNTING
                                            },
                                            onNavigateToOperations = { currentDestination = AppDestination.OPERATIONS },
                                            onNavigateToSupply = { currentDestination = AppDestination.SUPPLY },
                                            onNavigateToAccounts = {
                                                showJournalsSubTab = false
                                                currentDestination = AppDestination.ACCOUNTING
                                            },
                                            onNavigateToReports = {
                                                viewModel.refreshAllReports()
                                                currentDestination = AppDestination.REPORTS
                                            },
                                            onNavigateToAdmin = { currentDestination = AppDestination.ADMIN }
                                        )
                                        AppDestination.OPERATIONS -> OperationsScreen(
                                            state = state,
                                            onCreateInvoice = viewModel::createAndPostInvoice,
                                            onCreateTax = viewModel::createTax,
                                            onCreateTreasury = viewModel::createTreasuryAccount,
                                            onCreateVoucher = viewModel::createVoucher,
                                            onToggleReconcile = viewModel::toggleBankReconciliation,
                                            onCreateParty = viewModel::createParty
                                        )
                                        AppDestination.SUPPLY -> InventoryAndMfgScreen(
                                            state = state,
                                            onCreateWarehouse = viewModel::createWarehouse,
                                            onCreateItem = viewModel::createInventoryItem,
                                            onTransferStock = viewModel::transferStock,
                                            onPostAdjustment = viewModel::postStockAdjustment,
                                            onCreateBom = viewModel::createBom,
                                            onCreateProductionOrder = viewModel::createProductionOrder,
                                            onReleaseProductionOrder = viewModel::releaseProductionOrder,
                                            onCompleteProductionOrder = viewModel::completeProductionOrder,
                                            onRegisterAsset = viewModel::registerFixedAsset,
                                            onRunDepreciation = viewModel::runMonthlyDepreciation,
                                            onDisposeAsset = viewModel::disposeFixedAsset
                                        )
                                        AppDestination.ACCOUNTING -> Column(modifier = Modifier.fillMaxSize()) {
                                            SingleChoiceSegmentedButtonRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                            ) {
                                                SegmentedButton(
                                                    selected = !showJournalsSubTab,
                                                    onClick = { showJournalsSubTab = false },
                                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                                    modifier = Modifier.testTag("nav_accounts")
                                                ) { Text("شجرة الحسابات والأرصدة") }
                                                SegmentedButton(
                                                    selected = showJournalsSubTab,
                                                    onClick = { showJournalsSubTab = true },
                                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                                    modifier = Modifier.testTag("nav_journals")
                                                ) { Text("القيود اليومية والتقييم") }
                                            }
                                            if (!showJournalsSubTab) {
                                                ChartOfAccountsScreen(
                                                    state = state,
                                                    onSuggestNextCode = viewModel::suggestNextAccountCode,
                                                    onCreateAccount = viewModel::createAccount,
                                                    onUpdateAccount = viewModel::updateAccount,
                                                    onToggleActive = viewModel::toggleAccountActive,
                                                    onDeleteAccount = viewModel::deleteAccount,
                                                    onOpenStatement = { acc ->
                                                        viewModel.loadAccountStatement(acc)
                                                        currentDestination = AppDestination.REPORTS
                                                    },
                                                    onExportCoaExcel = {
                                                        viewModel.setAwaitingExternalActivity(true)
                                                        coaExcelExportLauncher.launch("Bravo_COA_${DateUtils.formatDate(System.currentTimeMillis())}.xlsx")
                                                    },
                                                    onDownloadCoaTemplate = {
                                                        viewModel.setAwaitingExternalActivity(true)
                                                        coaTemplateDownloadLauncher.launch("Bravo_COA_Template.xlsx")
                                                    },
                                                    onImportCoaExcel = { updateExisting ->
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
                                                    },
                                                    onLookupHistoricalRate = viewModel::lookupHistoricalRate,
                                                    onSaveOpeningDraft = viewModel::saveOpeningBalanceDraft,
                                                    onApproveOpeningBalance = viewModel::approveOpeningBalance,
                                                    onDeleteOpeningDraft = viewModel::deleteOpeningBalanceDraft,
                                                    onUpsertMapping = viewModel::upsertAccountMapping,
                                                    onToggleMappingActive = viewModel::toggleAccountMappingActive,
                                                    onDeleteMapping = viewModel::deleteAccountMapping
                                                )
                                            } else {
                                                JournalsScreen(
                                                    state = state,
                                                    openComposerImmediately = openJournalComposer,
                                                    onComposerOpenedConsumed = { openJournalComposer = false },
                                                    onLookupHistoricalRate = viewModel::lookupHistoricalRate,
                                                    onCreateEntry = viewModel::createJournalEntry,
                                                    onPostEntry = viewModel::postEntry,
                                                    onDeleteDraft = viewModel::deleteDraftEntry,
                                                    onReverseEntry = viewModel::reverseEntry,
                                                    onPostFxRevaluation = viewModel::postFxRevaluation
                                                )
                                            }
                                        }
                                        AppDestination.REPORTS -> ReportsScreen(
                                            state = state,
                                            onRefreshAllReports = { viewModel.refreshAllReports() },
                                            onExportPdf = { kind ->
                                                pendingExportKind = kind
                                                viewModel.setAwaitingExternalActivity(true)
                                                pdfExportLauncher.launch("Bravo_${kind.name}_${DateUtils.formatDate(System.currentTimeMillis())}.pdf")
                                            },
                                            onExportXlsx = { kind ->
                                                pendingExportKind = kind
                                                viewModel.setAwaitingExternalActivity(true)
                                                xlsxExportLauncher.launch("Bravo_${kind.name}_${DateUtils.formatDate(System.currentTimeMillis())}.xlsx")
                                            },
                                            onPrintReport = { kind -> viewModel.printReport(context, kind) },
                                            onSharePdf = { kind ->
                                                val bytes = viewModel.exportReportPdfBytes(kind)
                                                if (bytes != null) {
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
                                            },
                                            onExportCsv = {
                                                viewModel.setAwaitingExternalActivity(true)
                                                csvExportLauncher.launch("Bravo_TrialBalance_${DateUtils.formatDate(System.currentTimeMillis())}.csv")
                                            },
                                            onOpenAccountStatement = viewModel::loadAccountStatement,
                                            onDismissStatement = viewModel::clearAccountStatement,
                                            onRunAiAudit = viewModel::runAiAudit,
                                            onCreateDraftFromSuggestion = viewModel::createDraftFromAiSuggestion,
                                            onPickFileToInspect = {
                                                viewModel.setAwaitingExternalActivity(true)
                                                aiFileInspectLauncher.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "*/*"))
                                            }
                                        )
                                        AppDestination.ADMIN -> AdminScreen(
                                            state = state,
                                            onCreateCompany = viewModel::createCompany,
                                            onCreateBranch = viewModel::createBranch,
                                            onCreateCostCenter = viewModel::createCostCenter,
                                            onUpdateSettings = viewModel::updateCompanySettings,
                                            onSelectCompany = viewModel::switchCompany,
                                            onSelectBranch = viewModel::switchBranch,
                                            onSwitchUserWithPin = viewModel::switchUserWithPin,
                                            onCreateUser = viewModel::createUser,
                                            onUpdateUserPermissions = viewModel::updateUserPermissions,
                                            onChangeOwnPin = viewModel::changeOwnPin,
                                            onAddExchangeRate = viewModel::addExchangeRate,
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
                                    }
                                }
                            }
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
