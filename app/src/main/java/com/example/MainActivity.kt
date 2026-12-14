package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AppLockGuard
import com.example.data.BusinessRepository
import com.example.data.OwnerProfileStorage
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.domain.UiState
import com.example.domain.UserRoleState
import com.example.ui.BusinessViewModel
import com.example.ui.components.QuotaWarningBanner
import com.example.ui.components.StatusChip
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AdminSettingsScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LoanLedgerScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.OwnerUidVerificationScreen
import com.example.ui.screens.PartnerLedgerScreen
import com.example.ui.screens.PartnersScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SetAppPinDialog
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.TxFormMode
import com.example.ui.screens.UnauthorizedScreen
import com.example.ui.theme.BusinessManagerTheme
import com.example.ui.theme.ProfitGreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    val labelBn: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Dashboard),
    TRANSACTIONS("transactions", "লেনদেন", Icons.Filled.SwapHoriz),
    ACCOUNTS("accounts", "Accounts", Icons.Filled.AccountBalanceWallet),
    PARTNERS("partners", "Partners", Icons.Filled.Group),
    LOANS("loans", "Loans", Icons.Filled.Payments),
    BILLS("bills", "Bills", Icons.Filled.CreditCard),
    EXPENSES("expenses", "Expenses", Icons.Filled.ReceiptLong),
    HISTORY("history", "History", Icons.Filled.History),
    REPORTS("reports", "Reports", Icons.Filled.Assessment),
    ADMIN_SETTINGS("admin_settings", "Admin Settings", Icons.Filled.AdminPanelSettings)
}

private const val ROUTE_PARTNER_LEDGER = "partner_ledger/{partnerId}"
private const val ROUTE_LOAN_LEDGER = "loan_ledger/{direction}/{personEncoded}"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusinessManagerTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                var isAppLocked by remember {
                    mutableStateOf(OwnerProfileStorage.isAppLockEnabled(context))
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            if (OwnerProfileStorage.isAppLockEnabled(context) &&
                                !AppLockGuard.consumeSuppressFlag()
                            ) {
                                isAppLocked = true
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                    if (isAppLocked) {
                        BackHandler(enabled = true) {}
                        AppLockScreen(onUnlocked = { isAppLocked = false })
                    }
                }
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: BusinessViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        BusinessViewModel(BusinessRepository(db, auth), uid)
                    }
                }
            )
            AuthenticatedAppShell(
                viewModel = viewModel,
                onSignOut = {
                    signOut(credentialManager, scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedAppShell(
    viewModel: BusinessViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val roleState by viewModel.roleState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val quotaWarning by viewModel.quotaExceededWarning.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val role = roleState) {
        is UserRoleState.Checking -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Firebase ভূমিকা যাচাই হচ্ছে...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is UserRoleState.OwnerNeedsUidVerification -> {
            OwnerUidVerificationScreen(
                currentUid = role.currentUid,
                email = role.email,
                storedOwnerUid = role.storedOwnerUid,
                isBusy = isBusy,
                onConfirmBindUid = { viewModel.verifyAndBindOwnerUid() },
                onSignOut = onSignOut
            )
        }
        is UserRoleState.Unauthorized -> {
            UnauthorizedScreen(
                uid = role.uid,
                email = role.email,
                reason = role.reason,
                onRetry = { viewModel.refreshRole() },
                onSignOut = onSignOut
            )
        }
        is UserRoleState.VerifiedOwner, is UserRoleState.ActiveEmployee -> {
            val isOwner = role is UserRoleState.VerifiedOwner
            val accountsState by viewModel.accountsState.collectAsStateWithLifecycle()
            val partnersState by viewModel.partnersState.collectAsStateWithLifecycle()
            val txsState by viewModel.transactionsState.collectAsStateWithLifecycle()
            val pendingState by viewModel.pendingTransactionsState.collectAsStateWithLifecycle()
            val loansState by viewModel.loansState.collectAsStateWithLifecycle()
            val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
            val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
            val summary by viewModel.dashboardSummary.collectAsStateWithLifecycle()

            val accounts = (accountsState as? UiState.Success)?.data ?: emptyList()
            val partners = (partnersState as? UiState.Success)?.data ?: emptyList()
            val transactions = (txsState as? UiState.Success)?.data ?: emptyList()
            val pendingTxs = (pendingState as? UiState.Success)?.data ?: emptyList()
            val loans = (loansState as? UiState.Success)?.data ?: emptyList()
            val employees = (employeesState as? UiState.Success)?.data ?: emptyList()
            val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()

            val destinations = remember(isOwner) {
                if (isOwner) {
                    AppDestination.entries
                } else {
                    listOf(
                        AppDestination.TRANSACTIONS,
                        AppDestination.PARTNERS,
                        AppDestination.BILLS,
                        AppDestination.EXPENSES,
                        AppDestination.ACCOUNTS
                    )
                }
            }

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: destinations.first().route
            val currentDest = AppDestination.entries.firstOrNull { it.route == currentRoute } ?: destinations.first()
            val isLedgerSubScreen = currentRoute == ROUTE_PARTNER_LEDGER || currentRoute == ROUTE_LOAN_LEDGER

            var txInitialMode by remember { mutableStateOf(TxFormMode.CUSTOMER) }
            var txModeRequestKey by remember { mutableIntStateOf(0) }
            var selectedAccountId by remember { mutableStateOf<String?>(null) }
            var historyAccountFilter by remember { mutableStateOf<String?>(null) }
            var historyFilterKey by remember { mutableIntStateOf(0) }
            var isPrivacyMasked by remember { mutableStateOf(OwnerProfileStorage.isPrivacyMasked(context)) }
            var showMoreSheet by remember { mutableStateOf(false) }
            var showQuickPinDialog by remember { mutableStateOf(false) }
            var quickAppLockEnabled by remember { mutableStateOf(OwnerProfileStorage.isAppLockEnabled(context)) }

            fun navigateTo(dest: AppDestination) {
                navController.navigate(dest.route) {
                    launchSingleTop = true
                    restoreState = true
                }
            }

            fun openTxMode(mode: TxFormMode) {
                txInitialMode = mode
                txModeRequestKey++
                navigateTo(AppDestination.TRANSACTIONS)
            }

            if (showMoreSheet) {
                BackHandler { showMoreSheet = false }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 680.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Spacer(Modifier.height(12.dp))
                            destinations.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest) },
                                    icon = { Icon(dest.icon, contentDescription = dest.labelBn) },
                                    label = { Text(dest.labelBn, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            val topTitle = when (currentRoute) {
                                ROUTE_PARTNER_LEDGER -> {
                                    val pid = backStackEntry?.arguments?.getString("partnerId").orEmpty()
                                    val pName = partners.firstOrNull { it.id == pid }?.name ?: "পার্টনার"
                                    "$pName — লেনদেনের হিসাব"
                                }
                                ROUTE_LOAN_LEDGER -> {
                                    val rawName = backStackEntry?.arguments?.getString("personEncoded").orEmpty()
                                    val pName = Uri.decode(rawName).ifBlank { "লোন" }
                                    "$pName — লোন হিসাব"
                                }
                                else -> currentDest.labelBn
                            }
                            TopAppBar(
                                navigationIcon = {
                                    if (isLedgerSubScreen) {
                                        IconButton(onClick = { navController.popBackStack() }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "ফিরে যান"
                                            )
                                        }
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = topTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isOwner) "Owner • Business Manager Pro" else "Employee (${(role as UserRoleState.ActiveEmployee).name})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                actions = {
                                    if (!isOwner) {
                                        IconButton(onClick = onSignOut) {
                                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "সাইন আউট")
                                        }
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            if (!useNavigationRail && !isLedgerSubScreen) {
                                val phoneTabs = if (isOwner) {
                                    listOf(
                                        AppDestination.DASHBOARD,
                                        AppDestination.TRANSACTIONS,
                                        AppDestination.ACCOUNTS,
                                        AppDestination.REPORTS
                                    )
                                } else {
                                    listOf(
                                        AppDestination.TRANSACTIONS,
                                        AppDestination.PARTNERS,
                                        AppDestination.BILLS,
                                        AppDestination.EXPENSES
                                    )
                                }
                                val navItemColors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                )
                                NavigationBar {
                                    phoneTabs.forEach { dest ->
                                        NavigationBarItem(
                                            selected = currentRoute == dest.route,
                                            onClick = { navigateTo(dest) },
                                            icon = { Icon(dest.icon, contentDescription = dest.labelBn) },
                                            label = { Text(dest.labelBn, maxLines = 1) },
                                            colors = navItemColors,
                                            modifier = Modifier.testTag("nav_${dest.route}")
                                        )
                                    }
                                    if (isOwner) {
                                        NavigationBarItem(
                                            selected = currentDest !in phoneTabs,
                                            onClick = {
                                                quickAppLockEnabled = OwnerProfileStorage.isAppLockEnabled(context)
                                                showMoreSheet = true
                                            },
                                            icon = { Icon(Icons.Filled.Apps, contentDescription = "আরও") },
                                            label = { Text("আরও", maxLines = 1) },
                                            colors = navItemColors,
                                            modifier = Modifier.testTag("nav_more")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            QuotaWarningBanner(visible = quotaWarning)

                            NavHost(
                                navController = navController,
                                startDestination = destinations.first().route,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(AppDestination.DASHBOARD.route) {
                                    val ownerEmail = (role as? UserRoleState.VerifiedOwner)?.email ?: ""
                                    DashboardScreen(
                                        summary = summary,
                                        accounts = accounts,
                                        pendingTransactions = pendingTxs,
                                        loans = loans,
                                        isOwner = isOwner,
                                        ownerEmail = ownerEmail,
                                        isPrivacyMasked = isPrivacyMasked,
                                        onTogglePrivacyMask = {
                                            val next = !isPrivacyMasked
                                            isPrivacyMasked = next
                                            OwnerProfileStorage.setPrivacyMasked(context, next)
                                        },
                                        onOpenBalanceAdd = { openTxMode(TxFormMode.BALANCE_ADD) },
                                        onOpenBalanceWithdraw = { openTxMode(TxFormMode.BALANCE_WITHDRAW) },
                                        onOpenCustomerTx = { openTxMode(TxFormMode.CUSTOMER) },
                                        onOpenQuickTransfer = { openTxMode(TxFormMode.TRANSFER) },
                                        onOpenPendingQueue = { openTxMode(TxFormMode.PENDING_QUEUE) },
                                        onOpenAccountDetail = { acc ->
                                            selectedAccountId = acc.id
                                            navigateTo(AppDestination.ACCOUNTS)
                                        },
                                        onOpenLoans = {
                                            navigateTo(AppDestination.LOANS)
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(AppDestination.TRANSACTIONS.route) {
                                    TransactionsScreen(
                                        accounts = accounts,
                                        pendingTransactions = pendingTxs,
                                        isOwner = isOwner,
                                        isBusy = isBusy,
                                        initialMode = txInitialMode,
                                        modeRequestKey = txModeRequestKey,
                                        onSubmitTx = { draft, onDone -> viewModel.submitTransaction(draft, onDone) },
                                        onApprovePending = { viewModel.approvePending(it) },
                                        onRejectPending = { id, reason -> viewModel.rejectPending(id, reason) }
                                    )
                                }

                                composable(AppDestination.ACCOUNTS.route) {
                                    AccountsScreen(
                                        accounts = accounts,
                                        transactions = transactions,
                                        isOwner = isOwner,
                                        isBusy = isBusy,
                                        selectedAccountId = selectedAccountId,
                                        onSelectAccount = { selectedAccountId = it },
                                        onOpenBalanceAdd = { openTxMode(TxFormMode.BALANCE_ADD) },
                                        onOpenBalanceWithdraw = { openTxMode(TxFormMode.BALANCE_WITHDRAW) },
                                        onOpenTransfer = { openTxMode(TxFormMode.TRANSFER) },
                                        onOpenAccountHistory = { accId ->
                                            historyAccountFilter = accId
                                            historyFilterKey++
                                            navigateTo(AppDestination.HISTORY)
                                        },
                                        onCreateCustomAccount = { name, category, lastFour, onDone ->
                                            viewModel.createCustomAccount(name, category, lastFour, onDone)
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(AppDestination.PARTNERS.route) {
                                    PartnersScreen(
                                        partners = partners,
                                        accounts = accounts,
                                        isOwner = isOwner,
                                        isBusy = isBusy,
                                        onSubmitTx = { draft, onDone -> viewModel.submitTransaction(draft, onDone) },
                                        onOpenPartnerLedger = { partner ->
                                            navController.navigate("partner_ledger/${partner.id}")
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(
                                    route = ROUTE_PARTNER_LEDGER,
                                    arguments = listOf(navArgument("partnerId") { type = NavType.StringType })
                                ) { entry ->
                                    BackHandler { navController.popBackStack() }
                                    val partnerId = entry.arguments?.getString("partnerId").orEmpty()
                                    val partner = partners.firstOrNull { it.id == partnerId }
                                    if (partner != null) {
                                        PartnerLedgerScreen(
                                            partner = partner,
                                            accounts = accounts,
                                            transactions = transactions,
                                            isOwner = isOwner,
                                            isBusy = isBusy,
                                            onSubmitTx = { draft, done -> viewModel.submitTransaction(draft, done) },
                                            onEditTx = { oldTx, draft, reason, done ->
                                                viewModel.editTransaction(oldTx, draft, reason, done)
                                            },
                                            onReverseTx = { tx, reason, done ->
                                                viewModel.reverseTransaction(tx, reason, done)
                                            },
                                            onClearAndResetPartner = { p, snap, onSaved ->
                                                viewModel.clearAndResetPartnerAccount(p, snap, onSaved)
                                            },
                                            onNotify = { msg ->
                                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        )
                                    }
                                }

                                composable(AppDestination.LOANS.route) {
                                    LoansScreen(
                                        loans = loans,
                                        accounts = accounts,
                                        isBusy = isBusy,
                                        observeRepayments = { viewModel.observeLoanRepayments(it) },
                                        onCreateLoan = { d, n, p, a, pr, i, s, du, no, done ->
                                            viewModel.createLoan(d, n, p, a, pr, i, s, du, no, done)
                                        },
                                        onRecordRepayment = { l, pp, ip, a, dt, no, done ->
                                            viewModel.recordLoanRepayment(l, pp, ip, a, dt, no, done)
                                        },
                                        onEditLoan = { l, n, p, a, pr, i, s, du, no, done ->
                                            viewModel.editLoan(l, n, p, a, pr, i, s, du, no, done)
                                        },
                                        onCancelLoan = { l, reason, done ->
                                            viewModel.cancelLoan(l, reason, done)
                                        },
                                        onOpenLoanLedger = { dir, name ->
                                            val encoded = Uri.encode(name.trim())
                                            navController.navigate("loan_ledger/$dir/$encoded")
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(
                                    route = ROUTE_LOAN_LEDGER,
                                    arguments = listOf(
                                        navArgument("direction") { type = NavType.StringType },
                                        navArgument("personEncoded") { type = NavType.StringType }
                                    )
                                ) { entry ->
                                    BackHandler { navController.popBackStack() }
                                    val direction = entry.arguments?.getString("direction") ?: "RECEIVABLE"
                                    val personName = Uri.decode(entry.arguments?.getString("personEncoded").orEmpty())
                                    LoanLedgerScreen(
                                        direction = direction,
                                        personName = personName,
                                        loans = loans,
                                        transactions = transactions,
                                        accounts = accounts,
                                        isBusy = isBusy,
                                        onCreateLoan = { d, n, p, a, pr, i, s, du, no, done ->
                                            viewModel.createLoan(d, n, p, a, pr, i, s, du, no, done)
                                        },
                                        onRecordRepayment = { l, pp, ip, a, dt, no, done ->
                                            viewModel.recordLoanRepayment(l, pp, ip, a, dt, no, done)
                                        },
                                        onEditLoan = { l, n, p, a, pr, i, s, du, no, done ->
                                            viewModel.editLoan(l, n, p, a, pr, i, s, du, no, done)
                                        },
                                        onCancelLoan = { l, reason, done ->
                                            viewModel.cancelLoan(l, reason, done)
                                        },
                                        onReverseTx = { tx, reason, done ->
                                            viewModel.reverseTransaction(tx, reason, done)
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(AppDestination.BILLS.route) {
                                    BillsScreen(
                                        accounts = accounts,
                                        isOwner = isOwner,
                                        isBusy = isBusy,
                                        onSubmitTx = { draft, onDone -> viewModel.submitTransaction(draft, onDone) }
                                    )
                                }

                                composable(AppDestination.EXPENSES.route) {
                                    ExpensesScreen(
                                        accounts = accounts,
                                        isOwner = isOwner,
                                        isBusy = isBusy,
                                        onSubmitTx = { draft, onDone -> viewModel.submitTransaction(draft, onDone) }
                                    )
                                }

                                composable(AppDestination.HISTORY.route) {
                                    HistoryScreen(
                                        transactions = transactions,
                                        auditLogs = auditLogs,
                                        accounts = accounts,
                                        partners = partners,
                                        isBusy = isBusy,
                                        initialAccountFilter = historyAccountFilter,
                                        filterRequestKey = historyFilterKey,
                                        onReverseTx = { tx, reason, done -> viewModel.reverseTransaction(tx, reason, done) },
                                        onEditTx = { oldTx, draft, reason, done ->
                                            viewModel.editTransaction(oldTx, draft, reason, done)
                                        },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(AppDestination.REPORTS.route) {
                                    ReportsScreen(
                                        accounts = accounts,
                                        partners = partners,
                                        transactions = transactions,
                                        pendingTransactions = pendingTxs,
                                        loans = loans,
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
                                }

                                composable(AppDestination.ADMIN_SETTINGS.route) {
                                    val ownerRole = role as? UserRoleState.VerifiedOwner
                                    AdminSettingsScreen(
                                        ownerUid = ownerRole?.uid ?: "",
                                        ownerEmail = ownerRole?.email ?: "",
                                        employees = employees,
                                        isBusy = isBusy,
                                        onReverifyUid = { viewModel.verifyAndBindOwnerUid() },
                                        onAddEmployee = { n, e, done -> viewModel.addEmployee(n, e, done) },
                                        onToggleEmployeeActive = { viewModel.toggleEmployeeActive(it) },
                                        onRemoveEmployee = { viewModel.removeEmployee(it) },
                                        onBuildBackupJson = { viewModel.buildBackupJson() },
                                        onRestoreBackup = { raw -> viewModel.restoreBackup(context, raw) },
                                        onNotify = { msg ->
                                            uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }
                    }
                }

                if (showMoreSheet && isOwner) {
                    ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "সকল মডিউল",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            val extraDestinations = listOf(
                                AppDestination.PARTNERS,
                                AppDestination.LOANS,
                                AppDestination.BILLS,
                                AppDestination.EXPENSES,
                                AppDestination.HISTORY,
                                AppDestination.ADMIN_SETTINGS
                            )
                            extraDestinations.forEach { dest ->
                                Surface(
                                    onClick = {
                                        showMoreSheet = false
                                        navigateTo(dest)
                                    },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (currentRoute == dest.route) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("more_${dest.route}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(dest.icon, contentDescription = dest.labelBn, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(14.dp))
                                        Text(dest.labelBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            // Quick App Lock PIN / Biometric Toggle inside More sheet
                            Surface(
                                onClick = {
                                    showMoreSheet = false
                                    showQuickPinDialog = true
                                },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("more_app_lock")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Lock, contentDescription = "অ্যাপ লক", tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(14.dp))
                                        Text("অ্যাপ লক (PIN / বায়োমেট্রিক)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    StatusChip(
                                        label = if (quickAppLockEnabled) "সক্রিয়" else "নিষ্ক্রিয়",
                                        color = if (quickAppLockEnabled) ProfitGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }

                if (showQuickPinDialog) {
                    SetAppPinDialog(
                        initialBiometricEnabled = OwnerProfileStorage.isBiometricLockEnabled(context),
                        hasExistingPin = OwnerProfileStorage.hasAppPin(context),
                        onDismiss = { showQuickPinDialog = false },
                        onSavePin = { pin, bio ->
                            OwnerProfileStorage.setAppPinAndEnable(context, pin, bio)
                            quickAppLockEnabled = OwnerProfileStorage.isAppLockEnabled(context)
                            showQuickPinDialog = false
                            uiScope.launch { snackbarHostState.showSnackbar("অ্যাপ লক PIN সংরক্ষিত হয়েছে।") }
                        },
                        onDisableLock = {
                            OwnerProfileStorage.clearAppLock(context)
                            quickAppLockEnabled = false
                            showQuickPinDialog = false
                            uiScope.launch { snackbarHostState.showSnackbar("অ্যাপ লক বন্ধ করা হয়েছে।") }
                        }
                    )
                }
            }
        }
    }
}
