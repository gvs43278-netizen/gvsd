package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    selectedAccountId: String?,
    onSelectAccount: (String?) -> Unit,
    onOpenBalanceAdd: () -> Unit,
    onOpenBalanceWithdraw: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAccountHistory: (String) -> Unit = {},
    onNotify: (String) -> Unit = {}
) {
    val totalBalance = accounts.sumOf { it.balancePaisa }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val accountTxs = if (selectedAccount != null && isOwner) {
        transactions.filter {
            it.receiveAccountId == selectedAccount.id || it.payAccountId == selectedAccount.id
        }.take(25)
    } else emptyList()
    var receiptTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }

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
                    Text(
                        text = "মোট ১১টি অ্যাকাউন্ট ব্যালেন্স",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = MoneyUtils.formatBdt(totalBalance),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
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
                    val isIn = tx.receiveAccountId == selectedAccount.id
                    val amt = if (isIn) tx.receiveAmountPaisa else tx.payAmountPaisa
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
                                Text(tx.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(MoneyUtils.formatDateBn(tx.businessDateMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = (if (isIn) "+" else "-") + MoneyUtils.formatBdt(amt),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isIn) ProfitGreen else LossRed
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { receiptTargetTx = tx },
                                modifier = Modifier.testTag("account_tx_receipt_${tx.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = "রিসিট",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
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
