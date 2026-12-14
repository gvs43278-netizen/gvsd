package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.domain.LedgerTransaction
import com.example.domain.MoneyUtils
import com.example.ui.components.AccountMiniCard
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
import com.example.ui.theme.ProfitGreen

@Composable
fun AccountsScreen(
    accounts: List<Account>,
    transactions: List<LedgerTransaction>,
    isOwner: Boolean,
    isBusy: Boolean = false,
    selectedAccountId: String?,
    onSelectAccount: (String?) -> Unit,
    onOpenBalanceAdd: () -> Unit,
    onOpenBalanceWithdraw: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAccountHistory: (String) -> Unit = {},
    onCreateCustomAccount: (name: String, category: String, lastFourDigits: String, onSuccess: () -> Unit) -> Unit = { _, _, _, _ -> },
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val totalBalance = accounts.sumOf { it.balancePaisa }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val accountTxs = if (selectedAccount != null && isOwner) {
        transactions.filter {
            it.receiveAccountId == selectedAccount.id ||
                it.payAccountId == selectedAccount.id ||
                (it.commissionIncomePaisa > 0L && it.commissionAccountId == selectedAccount.id)
        }.take(25)
    } else emptyList()
    var receiptTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var showCreateAccountDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "মোট ${MoneyUtils.toBengaliDigits(accounts.size.toString())}টি অ্যাকাউন্ট ব্যালেন্স",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = MoneyUtils.formatBdt(totalBalance),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (isOwner) {
                            OutlinedButton(
                                onClick = { showCreateAccountDialog = true },
                                modifier = Modifier.testTag("add_custom_account_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("নতুন অ্যাকাউন্ট")
                            }
                        }
                    }
                    if (isOwner) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenBalanceAdd, modifier = Modifier.weight(1f)) {
                                Text("যোগ")
                            }
                            OutlinedButton(onClick = onOpenBalanceWithdraw, modifier = Modifier.weight(1f)) {
                                Text("উত্তোলন")
                            }
                            OutlinedButton(onClick = onOpenTransfer, modifier = Modifier.weight(1f)) {
                                Text("ট্রান্সফার")
                            }
                        }
                    }
                }
            }
        }

        items(accounts, key = { it.id }) { acc ->
            AccountMiniCard(
                account = acc,
                onClick = {
                    onSelectAccount(if (selectedAccountId == acc.id) null else acc.id)
                }
            )
        }

        if (selectedAccount != null && isOwner) {
            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedAccount.displayName} - সাম্প্রতিক হিসাব",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onOpenAccountHistory(selectedAccount.id) }) {
                        Text("সব ইতিহাস")
                    }
                }
            }
            if (accountTxs.isEmpty()) {
                item {
                    Text(
                        text = "এই অ্যাকাউন্টে এখনও কোনো লেনদেন নেই।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(accountTxs, key = { it.id }) { tx ->
                    val isCommOnly = tx.receiveAccountId != selectedAccount.id &&
                        tx.payAccountId != selectedAccount.id &&
                        tx.commissionAccountId == selectedAccount.id &&
                        tx.commissionIncomePaisa > 0L
                    val isIn = tx.receiveAccountId == selectedAccount.id || isCommOnly
                    val amt = when {
                        tx.receiveAccountId == selectedAccount.id -> tx.receiveAmountPaisa +
                            if (tx.commissionAccountId == selectedAccount.id) tx.commissionIncomePaisa else 0L
                        isCommOnly -> tx.commissionIncomePaisa
                        else -> tx.payAmountPaisa
                    }
                    var menuExpanded by remember(tx.id) { mutableStateOf(false) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { receiptTargetTx = tx },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCommOnly) "${tx.title} (কমিশন)" else tx.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = MoneyUtils.formatDateTimeBn(tx.businessDateMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = (if (isIn) "+" else "-") + MoneyUtils.formatBdt(amt),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isIn) ProfitGreen else LossRed
                            )
                            Spacer(Modifier.width(2.dp))
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("account_tx_menu_${tx.id}")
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
                                        modifier = Modifier.testTag("account_tx_receipt_${tx.id}")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("সব ইতিহাস দেখুন") },
                                        leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenAccountHistory(selectedAccount.id)
                                        },
                                        modifier = Modifier.testTag("account_tx_all_history_${tx.id}")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("বিবরণ শেয়ার করুন") },
                                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            val shareText = "${selectedAccount.displayName}\n${tx.title}\nপরিমাণ: ${(if (isIn) "+" else "-") + MoneyUtils.formatBdt(amt)}\nসময়: ${MoneyUtils.formatDateTimeBn(tx.businessDateMillis)}\n— Business Manager Pro"
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            try {
                                                AppLockGuard.suppressNextLock()
                                                context.startActivity(Intent.createChooser(intent, "লেনদেন শেয়ার করুন"))
                                            } catch (_: Exception) {
                                                onNotify("শেয়ার করার অ্যাপ পাওয়া যায়নি।")
                                            }
                                        },
                                        modifier = Modifier.testTag("account_tx_share_${tx.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateAccountDialog) {
        CreateCustomAccountDialog(
            isBusy = isBusy,
            onDismiss = { showCreateAccountDialog = false },
            onCreate = { name, category, lastFour ->
                onCreateCustomAccount(name, category, lastFour) {
                    showCreateAccountDialog = false
                }
            }
        )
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
private fun CreateCustomAccountDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, category: String, lastFourDigits: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("BANK") }
    var lastFour by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val categories = listOf(
        "BKASH" to "bKash",
        "NAGAD" to "Nagad",
        "ROCKET" to "Rocket",
        "UPAY" to "Upay",
        "BANK" to "ব্যাংক",
        "CASH" to "ক্যাশ",
        "EASY_RECHARGE" to "রিচার্জ"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন কাস্টম অ্যাকাউন্ট যোগ", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("অ্যাকাউন্টের নাম (যেমন: Dutch-Bangla, bKash এজেন্ট)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_account_name")
                )
                Text("ধরন নির্বাচন করুন", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { (code, label) ->
                        FilterChip(
                            selected = category == code,
                            onClick = { category = code },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = lastFour,
                    onValueChange = { if (it.length <= 4) lastFour = it.filter { ch -> ch.isDigit() } },
                    label = { Text("শেষ ৪ ডিজিট (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_account_last4")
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
                    if (name.trim().length < 2) {
                        errorMsg = "সঠিক অ্যাকাউন্টের নাম লিখুন।"
                        return@Button
                    }
                    onCreate(name.trim(), category, lastFour.trim())
                },
                modifier = Modifier.testTag("custom_account_submit")
            ) { Text("তৈরি করুন") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

