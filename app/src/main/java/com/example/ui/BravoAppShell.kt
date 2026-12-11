package com.example.ui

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ReceiptLong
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.date.DateUtils
import com.example.ui.components.ContextSwitcherDialog
import com.example.ui.components.StatusPill
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.ChartOfAccountsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.JournalsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.BravoViewModel
import kotlinx.coroutines.launch

enum class AppDestination(
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    ACCOUNTS("الشجرة", Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_accounts"),
    JOURNALS("القيود", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_journals"),
    REPORTS("الميزان", Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports"),
    ADMIN("النظام", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin")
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
    var openJournalComposer by remember { mutableStateOf(false) }
    var showContextDialog by remember { mutableStateOf(false) }

    // SAF Launchers for Zero-Permission Backup / Restore / CSV Export
    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = viewModel.exportBackupJson()
                res.onSuccess { json ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
                if (!raw.isNullOrBlank()) {
                    viewModel.restoreBackupJson(raw)
                }
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csv = viewModel.buildTrialBalanceCsv()
            if (csv != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val coaExcelExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = viewModel.exportCoaExcel()
                res.onSuccess { bytes ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    }
                }
            }
        }
    }

    val coaExcelImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.importCoaExcel(bytes)
                }
            }
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentDestination != AppDestination.DASHBOARD) {
        currentDestination = AppDestination.DASHBOARD
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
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
                                StatusPill(
                                    label = u.role.labelAr,
                                    containerColor = CrimsonAccent,
                                    contentColor = PureWhite
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { showContextDialog = true },
                                modifier = Modifier.testTag("switch_context_btn")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = "تبديل الشركة أو المستخدم")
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
                            AppDestination.entries.forEach { dest ->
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
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isExpanded) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.labelAr
                                        )
                                    },
                                    label = { Text(dest.labelAr) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (state.isLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = NavyPrimary)
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                                    when (currentDestination) {
                                        AppDestination.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            onNavigateToNewJournal = {
                                                openJournalComposer = true
                                                currentDestination = AppDestination.JOURNALS
                                            },
                                            onNavigateToAccounts = { currentDestination = AppDestination.ACCOUNTS },
                                            onNavigateToReports = {
                                                viewModel.refreshTrialBalance()
                                                currentDestination = AppDestination.REPORTS
                                            },
                                            onNavigateToAdmin = { currentDestination = AppDestination.ADMIN }
                                        )
                                        AppDestination.ACCOUNTS -> ChartOfAccountsScreen(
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
                                                val fileName = "Bravo_ChartOfAccounts_${DateUtils.formatDate(System.currentTimeMillis())}.xlsx"
                                                coaExcelExportLauncher.launch(fileName)
                                            },
                                            onImportCoaExcel = {
                                                coaExcelImportLauncher.launch(
                                                    arrayOf(
                                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                        "text/csv",
                                                        "text/comma-separated-values",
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
                                        AppDestination.JOURNALS -> JournalsScreen(
                                            state = state,
                                            openComposerImmediately = openJournalComposer,
                                            onComposerOpenedConsumed = { openJournalComposer = false },
                                            onLookupHistoricalRate = viewModel::lookupHistoricalRate,
                                            onCreateEntry = viewModel::createJournalEntry,
                                            onPostEntry = viewModel::postEntry,
                                            onDeleteDraft = viewModel::deleteDraftEntry,
                                            onReverseEntry = viewModel::reverseEntry
                                        )
                                        AppDestination.REPORTS -> ReportsScreen(
                                            state = state,
                                            onRefreshTrialBalance = { viewModel.refreshTrialBalance() },
                                            onExportCsv = {
                                                val fileName = "Bravo_TrialBalance_${DateUtils.formatDate(System.currentTimeMillis())}.csv"
                                                csvExportLauncher.launch(fileName)
                                            },
                                            onOpenAccountStatement = viewModel::loadAccountStatement,
                                            onDismissStatement = viewModel::clearAccountStatement
                                        )
                                        AppDestination.ADMIN -> AdminScreen(
                                            state = state,
                                            onCreateCompany = viewModel::createCompany,
                                            onCreateBranch = viewModel::createBranch,
                                            onCreateCostCenter = viewModel::createCostCenter,
                                            onSelectCompany = viewModel::switchCompany,
                                            onSelectBranch = viewModel::switchBranch,
                                            onSelectUser = viewModel::switchUser,
                                            onAddExchangeRate = viewModel::addExchangeRate,
                                            onClosePeriod = viewModel::closeFiscalPeriod,
                                            onReopenPeriod = viewModel::reopenFiscalPeriod,
                                            onTriggerBackup = {
                                                val fileName = "Bravo_Backup_${DateUtils.formatDate(System.currentTimeMillis())}.json"
                                                backupExportLauncher.launch(fileName)
                                            },
                                            onTriggerRestore = {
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
                onSelectUser = viewModel::switchUser,
                onDismiss = { showContextDialog = false }
            )
        }
    }
}
