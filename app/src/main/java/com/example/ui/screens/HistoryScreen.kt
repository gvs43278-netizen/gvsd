package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppLockGuard
import com.example.data.ReportExporter
import com.example.domain.Account
import com.example.domain.AccountingEngine
import com.example.domain.AuditLog
import com.example.domain.BalanceAddSource
import com.example.domain.BalanceWithdrawReason
import com.example.domain.BusinessConstants
import com.example.domain.LedgerTransaction
import com.example.domain.MoneyUtils
import com.example.domain.Partner
import com.example.domain.TxDraft
import com.example.domain.TxType
import com.example.ui.components.AccountPickerField
import com.example.ui.components.BdtAmountField
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusChip
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
import com.example.ui.theme.ProfitGreen
import java.util.UUID

enum class HistoryDateFilter(val labelBn: String) {
    ALL("সব সময়"),
    TODAY("আজ"),
    THIS_WEEK("এই সপ্তাহ"),
    THIS_MONTH("এই মাস"),
    CUSTOM("কাস্টম")
}

enum class HistoryCategoryFilter(val labelBn: String) {
    ALL("সব ধরন"),
    ACCOUNT_TRANSFER("অ্যাকাউন্ট ও ট্রান্সফার"),
    PARTNER("পার্টনার"),
    LOAN("লোন"),
    COMMISSION("কমিশন"),
    RECHARGE_BILL_EXPENSE("রিচার্জ / বিল / খরচ"),
    REVERSAL_EDIT("রিভার্সাল / সম্পাদনা")
}

enum class AuditLogFilter(val labelBn: String) {
    ALL("সব"),
    EDIT("সম্পাদনা"),
    REVERSAL("রিভার্সাল"),
    LOAN("লোন"),
    PARTNER("পার্টনার"),
    ACCOUNT("অ্যাকাউন্ট")
}

@Composable
fun HistoryScreen(
    transactions: List<LedgerTransaction>,
    auditLogs: List<AuditLog>,
    accounts: List<Account>,
    partners: List<Partner> = emptyList(),
    isBusy: Boolean,
    initialAccountFilter: String? = null,
    filterRequestKey: Int = 0,
    onReverseTx: (LedgerTransaction, String, () -> Unit) -> Unit,
    onEditTx: (LedgerTransaction, TxDraft, String, () -> Unit) -> Unit = { _, _, _, _ -> },
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var showAuditLogs by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedAccountId by remember(initialAccountFilter, filterRequestKey) {
        mutableStateOf(initialAccountFilter)
    }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }
    var categoryFilter by remember { mutableStateOf(HistoryCategoryFilter.ALL) }
    var customStartMillis by remember { mutableLongStateOf(MoneyUtils.startOfMonthMillis()) }
    var customEndMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var auditSearchQuery by remember { mutableStateOf("") }
    var auditFilter by remember { mutableStateOf(AuditLogFilter.ALL) }

    var reverseTarget by remember { mutableStateOf<LedgerTransaction?>(null) }
    var reverseReason by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf<LedgerTransaction?>(null) }
    var receiptTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }

    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val filteredTxs = remember(
        transactions,
        searchQuery,
        selectedAccountId,
        dateFilter,
        categoryFilter,
        customStartMillis,
        customEndMillis,
        accountMap
    ) {
        val now = System.currentTimeMillis()
        val (rangeStart, rangeEnd) = when (dateFilter) {
            HistoryDateFilter.ALL -> null to null
            HistoryDateFilter.TODAY -> MoneyUtils.startOfTodayMillis(now) to MoneyUtils.endOfDayMillis(now)
            HistoryDateFilter.THIS_WEEK -> MoneyUtils.startOfWeekMillis(now) to MoneyUtils.endOfDayMillis(now)
            HistoryDateFilter.THIS_MONTH -> MoneyUtils.startOfMonthMillis(now) to MoneyUtils.endOfDayMillis(now)
            HistoryDateFilter.CUSTOM -> {
                val start = minOf(customStartMillis, customEndMillis)
                val end = maxOf(customStartMillis, customEndMillis)
                MoneyUtils.startOfTodayMillis(start) to MoneyUtils.endOfDayMillis(end)
            }
        }
        val q = searchQuery.trim().lowercase()

        transactions.filter { tx ->
            val matchesAccount = selectedAccountId == null ||
                tx.receiveAccountId == selectedAccountId ||
                tx.payAccountId == selectedAccountId ||
                (tx.commissionIncomePaisa > 0L && tx.commissionAccountId == selectedAccountId)

            val matchesDate = rangeStart == null || rangeEnd == null ||
                (tx.businessDateMillis in rangeStart..rangeEnd)

            val matchesCategory = when (categoryFilter) {
                HistoryCategoryFilter.ALL -> true
                HistoryCategoryFilter.ACCOUNT_TRANSFER ->
                    tx.type == TxType.BALANCE_ADD ||
                        tx.type == TxType.BALANCE_WITHDRAW ||
                        tx.type == TxType.INTERNAL_TRANSFER ||
                        tx.type == TxType.CUSTOMER_TX
                HistoryCategoryFilter.PARTNER ->
                    tx.type == TxType.PARTNER_SEND ||
                        tx.type == TxType.PARTNER_RECEIVE ||
                        tx.subType == "PARTNER_SETTLEMENT_COMMISSION" ||
                        tx.subType == "PARTNER_MATCHED_COMMISSION"
                HistoryCategoryFilter.LOAN ->
                    tx.type == TxType.LOAN_DISBURSE || tx.type == TxType.LOAN_REPAYMENT
                HistoryCategoryFilter.COMMISSION ->
                    tx.commissionIncomePaisa > 0L ||
                        tx.commissionExpensePaisa > 0L ||
                        tx.subType == "PARTNER_SETTLEMENT_COMMISSION" ||
                        tx.subType == "PARTNER_MATCHED_COMMISSION"
                HistoryCategoryFilter.RECHARGE_BILL_EXPENSE ->
                    tx.type == TxType.MOBILE_RECHARGE ||
                        tx.type == TxType.BILL_PAYMENT ||
                        tx.type == TxType.SHOP_EXPENSE
                HistoryCategoryFilter.REVERSAL_EDIT ->
                    tx.reversed || tx.type == TxType.REVERSAL || tx.subType == "SAFE_EDIT"
            }

            val recAccName = accountMap[tx.receiveAccountId]?.displayName?.lowercase().orEmpty()
            val payAccName = accountMap[tx.payAccountId]?.displayName?.lowercase().orEmpty()
            val commAccName = accountMap[tx.commissionAccountId]?.displayName?.lowercase().orEmpty()
            val typeLabel = AccountingEngine.txTypeLabelBn(tx.type).lowercase()
            val matchesQuery = q.isEmpty() ||
                tx.title.lowercase().contains(q) ||
                tx.partyName.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.externalTxId.lowercase().contains(q) ||
                tx.phone.lowercase().contains(q) ||
                tx.submittedByName.lowercase().contains(q) ||
                tx.reversalReason.lowercase().contains(q) ||
                tx.operatorName.lowercase().contains(q) ||
                recAccName.contains(q) ||
                payAccName.contains(q) ||
                commAccName.contains(q) ||
                typeLabel.contains(q)

            matchesAccount && matchesDate && matchesCategory && matchesQuery
        }
    }

    val filteredAuditLogs = remember(auditLogs, auditSearchQuery, auditFilter) {
        val aq = auditSearchQuery.trim().lowercase()
        auditLogs.filter { log ->
            val act = log.action.uppercase()
            val matchesType = when (auditFilter) {
                AuditLogFilter.ALL -> true
                AuditLogFilter.EDIT -> act.contains("EDIT")
                AuditLogFilter.REVERSAL -> act.contains("REVERSAL") || act.contains("CANCEL")
                AuditLogFilter.LOAN -> act.contains("LOAN")
                AuditLogFilter.PARTNER -> act.contains("PARTNER")
                AuditLogFilter.ACCOUNT -> act.contains("ACCOUNT") || act.contains("BALANCE") || act.contains("TX")
            }
            val matchesQuery = aq.isEmpty() ||
                log.summary.lowercase().contains(aq) ||
                log.action.lowercase().contains(aq) ||
                log.actorEmail.lowercase().contains(aq) ||
                log.targetId.lowercase().contains(aq)
            matchesType && matchesQuery
        }
    }

    val hasActiveFilter = selectedAccountId != null ||
        dateFilter != HistoryDateFilter.ALL ||
        categoryFilter != HistoryCategoryFilter.ALL ||
        searchQuery.isNotBlank()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showAuditLogs,
                onClick = { showAuditLogs = false },
                label = { Text("লেনদেন ইতিহাস (${MoneyUtils.toBengaliDigits(filteredTxs.size.toString())})") },
                modifier = Modifier.testTag("history_tab_tx")
            )
            FilterChip(
                selected = showAuditLogs,
                onClick = { showAuditLogs = true },
                label = { Text("Audit Log (${MoneyUtils.toBengaliDigits(filteredAuditLogs.size.toString())})") },
                modifier = Modifier.testTag("history_tab_audit")
            )
        }

        if (!showAuditLogs) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "খোঁজা মুছুন")
                        }
                    }
                },
                label = { Text("খুঁজুন (নাম, অ্যাকাউন্ট, নোট, TrxID)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag("history_search_input")
            )

            // Date Range Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryDateFilter.entries.forEach { option ->
                    FilterChip(
                        selected = dateFilter == option,
                        onClick = { dateFilter = option },
                        label = { Text(option.labelBn) },
                        modifier = Modifier.testTag("history_date_${option.name.lowercase()}")
                    )
                }
            }

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryCategoryFilter.entries.forEach { category ->
                    FilterChip(
                        selected = categoryFilter == category,
                        onClick = { categoryFilter = category },
                        label = { Text(category.labelBn) },
                        modifier = Modifier.testTag("history_cat_${category.name.lowercase()}")
                    )
                }
            }

            // Custom Date Range Pickers
            if (dateFilter == HistoryDateFilter.CUSTOM) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DatePickerField(
                        label = "শুরুর তারিখ",
                        dateMillis = customStartMillis,
                        onDateSelected = { customStartMillis = it },
                        modifier = Modifier.weight(1f),
                        testTag = "history_custom_start"
                    )
                    DatePickerField(
                        label = "শেষ তারিখ",
                        dateMillis = customEndMillis,
                        onDateSelected = { customEndMillis = it },
                        modifier = Modifier.weight(1f),
                        testTag = "history_custom_end"
                    )
                }
            }

            // Account Filter Bar + Reset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    val selectedAccLabel = selectedAccountId?.let { id ->
                        accountMap[id]?.displayName ?: id
                    } ?: "সব অ্যাকাউন্ট"
                    OutlinedButton(
                        onClick = { accountMenuExpanded = true },
                        modifier = Modifier.testTag("history_account_filter")
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("অ্যাকাউন্ট: $selectedAccLabel")
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = accountMenuExpanded,
                        onDismissRequest = { accountMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("সব অ্যাকাউন্ট", fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                selectedAccountId = null
                                accountMenuExpanded = false
                            }
                        )
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.displayName) },
                                onClick = {
                                    selectedAccountId = acc.id
                                    accountMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (hasActiveFilter) {
                    TextButton(
                        onClick = {
                            selectedAccountId = null
                            dateFilter = HistoryDateFilter.ALL
                            categoryFilter = HistoryCategoryFilter.ALL
                            searchQuery = ""
                        },
                        modifier = Modifier.testTag("history_reset_filters")
                    ) {
                        Text("ফিল্টার রিসেট")
                    }
                }
            }

            if (hasActiveFilter && filteredTxs.isNotEmpty()) {
                val activeFiltered = filteredTxs.filter { !it.reversed && it.type != TxType.REVERSAL }
                val totalIn = activeFiltered.sumOf { tx ->
                    val principalIn = if (selectedAccountId == null || tx.receiveAccountId == selectedAccountId) tx.receiveAmountPaisa else 0L
                    val commIn = if (tx.commissionIncomePaisa > 0L && (selectedAccountId == null || tx.commissionAccountId == selectedAccountId)) {
                        tx.commissionIncomePaisa
                    } else 0L
                    principalIn + commIn
                }
                val totalOut = activeFiltered.sumOf { tx ->
                    if (selectedAccountId == null || tx.payAccountId == selectedAccountId) tx.payAmountPaisa else 0L
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "পাওয়া গেছে: ${MoneyUtils.toBengaliDigits(filteredTxs.size.toString())}টি",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "জমা: ${MoneyUtils.formatBdt(totalIn)} | প্রদান: ${MoneyUtils.formatBdt(totalOut)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (filteredTxs.isEmpty()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.History,
                        title = "কোনো লেনদেন পাওয়া যায়নি",
                        subtitle = if (hasActiveFilter) {
                            "নির্বাচিত ফিল্টার বা খোঁজার শব্দের সাথে কোনো লেনদেন মেলেনি।"
                        } else {
                            "অনুমোদিত লেনদেনগুলো এখানে বিস্তারিত ইতিহাসসহ প্রদর্শিত হবে।"
                        }
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredTxs, key = { it.id }) { tx ->
                        var menuExpanded by remember(tx.id) { mutableStateOf(false) }
                        val canSafeEdit = tx.type != TxType.LOAN_DISBURSE &&
                            tx.type != TxType.LOAN_REPAYMENT &&
                            tx.subType != "OPENING_BALANCE" &&
                            tx.subType != "PARTNER_MATCHED_COMMISSION" &&
                            tx.subType != "PARTNER_SETTLEMENT_COMMISSION"

                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("history_tx_${tx.id}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(tx.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    if (tx.reversed) {
                                        StatusChip("রিভার্সড", LossRed)
                                    } else {
                                        StatusChip(AccountingEngine.txTypeLabelBn(tx.type), MaterialTheme.colorScheme.primary)
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("history_tx_menu_${tx.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "অপশন মেনু",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("রিসিট (PDF / WhatsApp)") },
                                                leadingIcon = { Icon(Icons.Filled.ReceiptLong, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    receiptTargetTx = tx
                                                },
                                                modifier = Modifier.testTag("receipt_tx_${tx.id}")
                                            )
                                            if (!tx.reversed && tx.type != TxType.REVERSAL && canSafeEdit) {
                                                DropdownMenuItem(
                                                    text = { Text("সম্পাদনা (Safe Edit)") },
                                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                                    enabled = !isBusy,
                                                    onClick = {
                                                        menuExpanded = false
                                                        editTarget = tx
                                                    },
                                                    modifier = Modifier.testTag("edit_tx_${tx.id}")
                                                )
                                            }
                                            if (!tx.reversed && tx.type != TxType.REVERSAL) {
                                                DropdownMenuItem(
                                                    text = { Text("বাতিল / Reversal", color = LossRed) },
                                                    leadingIcon = { Icon(Icons.Filled.Undo, contentDescription = null, tint = LossRed) },
                                                    enabled = !isBusy,
                                                    onClick = {
                                                        menuExpanded = false
                                                        reverseTarget = tx
                                                        reverseReason = ""
                                                    },
                                                    modifier = Modifier.testTag("reverse_tx_${tx.id}")
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("বিবরণ শেয়ার করুন") },
                                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    val lines = buildList {
                                                        add(tx.title)
                                                        add("ধরন: ${AccountingEngine.txTypeLabelBn(tx.type)}")
                                                        add("সময়: ${MoneyUtils.formatDateTimeBn(tx.businessDateMillis)}")
                                                        if (tx.receiveAmountPaisa > 0L) {
                                                            add("জমা: ${MoneyUtils.formatBdt(tx.receiveAmountPaisa)}")
                                                        }
                                                        if (tx.payAmountPaisa > 0L) {
                                                            add("প্রদান: ${MoneyUtils.formatBdt(tx.payAmountPaisa)}")
                                                        }
                                                        if (tx.commissionIncomePaisa > 0L) {
                                                            add("কমিশন আয়: ${MoneyUtils.formatBdt(tx.commissionIncomePaisa)}")
                                                        }
                                                        if (tx.externalTxId.isNotBlank()) add("TrxID: ${tx.externalTxId}")
                                                        if (tx.note.isNotBlank()) add("নোট: ${tx.note}")
                                                        add("— Business Manager Pro")
                                                    }.joinToString("\n")
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, lines)
                                                    }
                                                    try {
                                                        AppLockGuard.suppressNextLock()
                                                        context.startActivity(Intent.createChooser(intent, "লেনদেন শেয়ার করুন"))
                                                    } catch (_: Exception) {
                                                        onNotify("শেয়ার করার অ্যাপ পাওয়া যায়নি।")
                                                    }
                                                },
                                                modifier = Modifier.testTag("share_tx_${tx.id}")
                                            )
                                        }
                                    }
                                }

                                Text(
                                    "সময়: ${MoneyUtils.formatDateTimeBn(tx.businessDateMillis)} | জমা: ${tx.submittedByName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (tx.receiveAmountPaisa > 0L) {
                                    val accName = if (tx.receiveAccountId.isBlank()) {
                                        "পূর্বের জের (ক্যারি-ফরওয়ার্ড)"
                                    } else {
                                        accountMap[tx.receiveAccountId]?.displayName ?: tx.receiveAccountId
                                    }
                                    Text("জমা (+): $accName → ${MoneyUtils.formatBdt(tx.receiveAmountPaisa)}", color = ProfitGreen, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (tx.payAmountPaisa > 0L) {
                                    val accName = if (tx.payAccountId.isBlank()) {
                                        "পূর্বের জের (ক্যারি-ফরওয়ার্ড)"
                                    } else {
                                        accountMap[tx.payAccountId]?.displayName ?: tx.payAccountId
                                    }
                                    Text("প্রদান (-): $accName → ${MoneyUtils.formatBdt(tx.payAmountPaisa)}", color = LossRed, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (tx.commissionIncomePaisa > 0L) {
                                    val commTarget = if (tx.commissionAccountId.isNotBlank()) {
                                        " → ${accountMap[tx.commissionAccountId]?.displayName ?: tx.commissionAccountId}"
                                    } else ""
                                    Text(
                                        text = "কমিশন আয়: ${MoneyUtils.formatBdt(tx.commissionIncomePaisa)}$commTarget",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ProfitGreen
                                    )
                                }
                                if (tx.commissionExpensePaisa > 0L) {
                                    Text("পার্টনারকে দেওয়া কমিশন: ${MoneyUtils.formatBdt(tx.commissionExpensePaisa)}", style = MaterialTheme.typography.bodySmall, color = LossRed)
                                }
                                if (tx.externalTxId.isNotBlank()) {
                                    Text("TrxID: ${tx.externalTxId}", style = MaterialTheme.typography.labelSmall)
                                }
                                if (tx.note.isNotBlank()) {
                                    Text("নোট: ${tx.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (tx.reversed && tx.reversalReason.isNotBlank()) {
                                    Text("রিভার্সাল কারণ: ${tx.reversalReason}", style = MaterialTheme.typography.bodySmall, color = LossRed)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = auditSearchQuery,
                onValueChange = { auditSearchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (auditSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { auditSearchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "খোঁজা মুছুন")
                        }
                    }
                },
                label = { Text("Audit Log খুঁজুন (অ্যাকশন, বিবরণ, ইমেইল)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag("audit_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuditLogFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = auditFilter == filter,
                        onClick = { auditFilter = filter },
                        label = { Text(filter.labelBn) },
                        modifier = Modifier.testTag("audit_filter_${filter.name.lowercase()}")
                    )
                }
            }

            if (filteredAuditLogs.isEmpty()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.History,
                        title = "কোনো Audit Log পাওয়া যায়নি",
                        subtitle = "নির্বাচিত ফিল্টার বা খোঁজার শব্দের সাথে কোনো লগ মেলেনি।"
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredAuditLogs, key = { it.id }) { log ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(log.action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text(MoneyUtils.formatDateTimeBn(log.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.labelSmall)
                                }
                                Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                                Text("Actor: ${log.actorEmail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    reverseTarget?.let { tx ->
        AlertDialog(
            onDismissRequest = { reverseTarget = null },
            title = { Text("লেনদেন Reversal নিশ্চিতকরণ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${tx.title} লেনদেনটি Reversal করলে সংশ্লিষ্ট অ্যাকাউন্টগুলোর ব্যালেন্স পূর্বের অবস্থায় ফিরে যাবে।")
                    OutlinedTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = { Text("Reversal কারণ লিখুন") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = LossRed),
                    onClick = {
                        onReverseTx(tx, reverseReason.ifBlank { "Owner কর্তৃক সংশোধন" }) {
                            reverseTarget = null
                        }
                    }
                ) { Text("Reversal নিশ্চিত করুন") }
            },
            dismissButton = {
                OutlinedButton(onClick = { reverseTarget = null }) { Text("বাতিল") }
            }
        )
    }

    editTarget?.let { tx ->
        if (tx.type == TxType.PARTNER_SEND || tx.type == TxType.PARTNER_RECEIVE) {
            val partner = partners.firstOrNull { it.id == tx.partnerId } ?: Partner(
                id = tx.partnerId,
                name = tx.partyName.ifBlank { "Partner" }
            )
            PartnerTransactionDialog(
                partner = partner,
                accounts = accounts,
                isSending = tx.type == TxType.PARTNER_SEND,
                isBusy = isBusy,
                editingTx = tx,
                onDismiss = { editTarget = null },
                onSubmit = {},
                onSubmitEdit = { draft, reason ->
                    onEditTx(tx, draft, reason) {
                        editTarget = null
                    }
                }
            )
        } else {
            SafeEditGeneralTxDialog(
                tx = tx,
                accounts = accounts,
                isBusy = isBusy,
                onDismiss = { editTarget = null },
                onSave = { draft, reason ->
                    onEditTx(tx, draft, reason) {
                        editTarget = null
                    }
                }
            )
        }
    }

    receiptTargetTx?.let { tx ->
        TransactionReceiptDialog(
            receipt = ReportExporter.buildReceiptFromTransaction(tx, accountMap),
            onDismiss = { receiptTargetTx = null },
            onNotify = onNotify
        )
    }
}

@Composable
private fun SafeEditGeneralTxDialog(
    tx: LedgerTransaction,
    accounts: List<Account>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (TxDraft, String) -> Unit
) {
    val hasReceive = tx.receiveAccountId.isNotBlank() || tx.receiveAmountPaisa > 0L
    val hasPay = tx.payAccountId.isNotBlank() || tx.payAmountPaisa > 0L
    val showCommIn = tx.commissionIncomePaisa > 0L ||
        tx.type == TxType.CUSTOMER_TX ||
        tx.type == TxType.MOBILE_RECHARGE ||
        tx.type == TxType.BILL_PAYMENT

    var title by remember(tx.id) { mutableStateOf(tx.title) }
    var partyName by remember(tx.id) { mutableStateOf(tx.partyName) }
    var phone by remember(tx.id) { mutableStateOf(tx.phone) }
    var receiveAccId by remember(tx.id) { mutableStateOf(tx.receiveAccountId) }
    var receiveAmtText by remember(tx.id) { mutableStateOf(historyPaisaToInput(tx.receiveAmountPaisa)) }
    var payAccId by remember(tx.id) { mutableStateOf(tx.payAccountId) }
    var payAmtText by remember(tx.id) { mutableStateOf(historyPaisaToInput(tx.payAmountPaisa)) }
    var commInText by remember(tx.id) { mutableStateOf(historyPaisaToInput(tx.commissionIncomePaisa)) }
    var commissionAccId by remember(tx.id) { mutableStateOf(tx.commissionAccountId.ifBlank { BusinessConstants.ACC_CASH }) }
    var extTxId by remember(tx.id) { mutableStateOf(tx.externalTxId) }
    var dateMillis by remember(tx.id) { mutableLongStateOf(tx.businessDateMillis) }
    var note by remember(tx.id) { mutableStateOf(tx.note) }
    var reason by remember(tx.id) { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("লেনদেন সংশোধন (Safe Edit)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = AccountingEngine.txTypeLabelBn(tx.type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (hasReceive) {
                    AccountPickerField(
                        label = "গ্রহণের অ্যাকাউন্ট (+)",
                        accounts = accounts,
                        selectedAccountId = receiveAccId,
                        onAccountSelected = { receiveAccId = it.id }
                    )
                    BdtAmountField(
                        value = receiveAmtText,
                        onValueChange = { receiveAmtText = it },
                        label = "গ্রহণের পরিমাণ (+)",
                        testTag = "safe_edit_receive_amount"
                    )
                }
                if (hasPay) {
                    AccountPickerField(
                        label = "প্রদানের অ্যাকাউন্ট (-)",
                        accounts = accounts,
                        selectedAccountId = payAccId,
                        onAccountSelected = { payAccId = it.id }
                    )
                    BdtAmountField(
                        value = payAmtText,
                        onValueChange = { payAmtText = it },
                        label = "প্রদানের পরিমাণ (-)",
                        testTag = "safe_edit_pay_amount"
                    )
                }
                if (showCommIn) {
                    BdtAmountField(
                        value = commInText,
                        onValueChange = { commInText = it },
                        label = "কমিশন আয় (ঐচ্ছিক)"
                    )
                    AccountPickerField(
                        label = "কমিশন জমা অ্যাকাউন্ট (+)",
                        accounts = accounts,
                        selectedAccountId = commissionAccId,
                        onAccountSelected = { commissionAccId = it.id },
                        showBalance = true,
                        testTag = "safe_edit_commission_account"
                    )
                }
                if (tx.partyName.isNotBlank() || tx.type == TxType.CUSTOMER_TX) {
                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it },
                        label = { Text("গ্রাহক / ব্যক্তির নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (tx.phone.isNotBlank() || tx.type == TxType.MOBILE_RECHARGE) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("মোবাইল নম্বর") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                DatePickerField(label = "তারিখ", dateMillis = dateMillis, onDateSelected = { dateMillis = it })
                OutlinedTextField(
                    value = extTxId,
                    onValueChange = { extTxId = it },
                    label = { Text("Transaction ID (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("মন্তব্য / নোট") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("সংশোধনের কারণ") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    if (title.isBlank()) {
                        errorMsg = "শিরোনাম খালি রাখা যাবে না।"
                        return@Button
                    }
                    val recAmt = if (hasReceive) (MoneyUtils.parseBdtToPaisa(receiveAmtText) ?: 0L) else 0L
                    val payAmt = if (hasPay) (MoneyUtils.parseBdtToPaisa(payAmtText) ?: 0L) else 0L
                    if (recAmt <= 0L && payAmt <= 0L) {
                        errorMsg = "সঠিক টাকার পরিমাণ লিখুন।"
                        return@Button
                    }
                    val commIn = if (showCommIn && commInText.isNotBlank()) (MoneyUtils.parseBdtToPaisa(commInText) ?: 0L) else 0L
                    val newExpense = if (tx.type == TxType.SHOP_EXPENSE) payAmt else tx.expenseAmountPaisa
                    val newCapDelta = when {
                        tx.type == TxType.BALANCE_ADD && tx.subType == BalanceAddSource.CAPITAL -> recAmt
                        tx.type == TxType.BALANCE_WITHDRAW && tx.subType == BalanceWithdrawReason.CAPITAL_WITHDRAWAL -> -payAmt
                        else -> tx.capitalDeltaPaisa
                    }
                    val draft = TxDraft(
                        type = tx.type,
                        subType = tx.subType,
                        title = title.trim(),
                        partyName = partyName.trim(),
                        phone = phone.trim(),
                        receiveAccountId = if (hasReceive) receiveAccId else "",
                        receiveAmountPaisa = recAmt,
                        payAccountId = if (hasPay) payAccId else "",
                        payAmountPaisa = payAmt,
                        commissionIncomePaisa = commIn,
                        commissionAccountId = if (commIn > 0L) commissionAccId else "",
                        commissionExpensePaisa = tx.commissionExpensePaisa,
                        expenseAmountPaisa = newExpense,
                        interestIncomePaisa = tx.interestIncomePaisa,
                        interestExpensePaisa = tx.interestExpensePaisa,
                        capitalDeltaPaisa = newCapDelta,
                        externalTxId = extTxId.trim(),
                        idempotencyKey = UUID.randomUUID().toString(),
                        note = note.trim(),
                        businessDateMillis = dateMillis,
                        partnerId = tx.partnerId,
                        loanId = tx.loanId,
                        operatorName = tx.operatorName
                    )
                    onSave(draft, reason.trim().ifBlank { "নিরাপদ সংশোধন" })
                },
                modifier = Modifier.testTag("safe_edit_save_btn")
            ) { Text("সংশোধন সংরক্ষণ") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

private fun historyPaisaToInput(paisa: Long): String {
    if (paisa <= 0L) return ""
    val whole = paisa / 100L
    val rem = paisa % 100L
    return if (rem == 0L) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
}
