package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.data.LedgerStatementData
import com.example.data.LedgerStatementRow
import com.example.data.ReportExporter
import com.example.data.TransactionReceiptData
import com.example.domain.Account
import com.example.domain.LedgerTransaction
import com.example.domain.LoanRecord
import com.example.domain.MoneyUtils
import com.example.domain.TxType
import com.example.ui.components.LedgerStatementView
import com.example.ui.components.LedgerSummaryBoxModel
import com.example.ui.components.LedgerTableEntry
import com.example.ui.components.LedgerTone
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
import com.example.ui.theme.ProfitGreen

@Composable
fun LoanLedgerScreen(
    direction: String,
    personName: String,
    loans: List<LoanRecord>,
    transactions: List<LedgerTransaction>,
    accounts: List<Account>,
    isBusy: Boolean,
    onCreateLoan: (
        direction: String,
        personName: String,
        phone: String,
        accountId: String,
        principalPaisa: Long,
        interestPaisa: Long,
        startDateMillis: Long,
        dueDateMillis: Long,
        note: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onRecordRepayment: (
        loan: LoanRecord,
        principalPayPaisa: Long,
        interestPayPaisa: Long,
        accountId: String,
        repaymentDateMillis: Long,
        note: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onEditLoan: (
        loan: LoanRecord,
        personName: String,
        phone: String,
        accountId: String,
        principalPaisa: Long,
        interestPaisa: Long,
        startDateMillis: Long,
        dueDateMillis: Long,
        note: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onCancelLoan: (LoanRecord, String, () -> Unit) -> Unit,
    onReverseTx: (LedgerTransaction, String, () -> Unit) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val isReceivable = direction == "RECEIVABLE"
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    var selectedMethod by remember { mutableStateOf<String?>(null) }
    var selectedType by remember { mutableStateOf<String?>(null) }

    var showEntryChoiceDialog by remember { mutableStateOf(false) }
    var showCreateLoanDialog by remember { mutableStateOf(false) }
    var repayTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var actionTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var actionTargetRepaymentTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var receiptTargetData by remember { mutableStateOf<TransactionReceiptData?>(null) }
    var editTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var cancelTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var reverseTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var reverseReason by remember { mutableStateOf("") }

    val normalizedTarget = personName.trim()
    val personLoans = remember(loans, direction, normalizedTarget) {
        loans.filter {
            it.direction == direction &&
                it.status != "CANCELLED" &&
                it.personName.trim().equals(normalizedTarget, ignoreCase = true)
        }.sortedByDescending { it.startDateMillis }
    }
    val personLoanIds = remember(personLoans) { personLoans.map { it.id }.toSet() }
    val activeUnpaidLoan = remember(personLoans) {
        personLoans.firstOrNull { it.status != "PAID" && it.totalRemainingPaisa > 0L }
    }
    val personPhone = remember(personLoans) {
        personLoans.firstOrNull { it.phone.isNotBlank() }?.phone ?: ""
    }

    val repaymentTxs = remember(transactions, personLoanIds) {
        transactions.filter {
            !it.reversed &&
                it.type == TxType.LOAN_REPAYMENT &&
                it.loanId in personLoanIds
        }
    }

    val totalLoanAmount = personLoans.sumOf { it.principalPaisa + it.interestPaisa }
    val totalSettledAmount = personLoans.sumOf { it.paidPrincipalPaisa + it.paidInterestPaisa }
    val totalRemainingAmount = personLoans
        .filter { it.status != "PAID" }
        .sumOf { it.totalRemainingPaisa }

    val disburseTypeLabel = if (isReceivable) "লোন দিলাম" else "লোন নিলাম"
    val repayTypeLabel = if (isReceivable) "ফেরত পেলাম" else "পরিশোধ করলাম"

    val allEntries = remember(personLoans, repaymentTxs, accountMap, isReceivable, disburseTypeLabel, repayTypeLabel) {
        val list = mutableListOf<LedgerTableEntry>()

        personLoans.forEach { loan ->
            val accCat = accountMap[loan.accountId]?.category ?: "CASH"
            val noteParts = buildList {
                if (loan.note.isNotBlank()) add(loan.note)
                if (loan.interestPaisa > 0L) {
                    add("আসল ${MoneyUtils.formatBdt(loan.principalPaisa)} + সুদ ${MoneyUtils.formatBdt(loan.interestPaisa)}")
                }
                add("শেষ তারিখ: ${MoneyUtils.formatDateDmy(loan.dueDateMillis)}")
            }
            list += LedgerTableEntry(
                id = "loan_${loan.id}",
                dateMillis = loan.startDateMillis,
                methodCategory = accCat,
                methodLabel = MoneyUtils.methodLabelBn(accCat),
                txTypeLabel = disburseTypeLabel,
                isOutgoing = isReceivable,
                amountPaisa = loan.principalPaisa + loan.interestPaisa,
                note = noteParts.joinToString(" • "),
                editableHint = true
            )
        }

        repaymentTxs.forEach { tx ->
            val accId = if (isReceivable) tx.receiveAccountId else tx.payAccountId
            val accCat = accountMap[accId]?.category ?: "CASH"
            val amt = if (isReceivable) tx.receiveAmountPaisa else tx.payAmountPaisa
            val interestPart = if (isReceivable) tx.interestIncomePaisa else tx.interestExpensePaisa
            val noteParts = buildList {
                if (tx.note.isNotBlank()) add(tx.note)
                if (interestPart > 0L) add("সুদ: ${MoneyUtils.formatBdt(interestPart)}")
            }
            list += LedgerTableEntry(
                id = "tx_${tx.id}",
                dateMillis = tx.businessDateMillis,
                methodCategory = accCat,
                methodLabel = MoneyUtils.methodLabelBn(accCat),
                txTypeLabel = repayTypeLabel,
                isOutgoing = !isReceivable,
                amountPaisa = amt,
                note = noteParts.joinToString(" • "),
                editableHint = true
            )
        }

        list.sortedByDescending { it.dateMillis }
    }

    val methodOptions = remember(allEntries) {
        allEntries.map { it.methodLabel }.distinct()
    }
    val typeOptions = remember(disburseTypeLabel, repayTypeLabel) {
        listOf(disburseTypeLabel, repayTypeLabel)
    }

    val filteredEntries = remember(allEntries, selectedMethod, selectedType) {
        allEntries.filter { entry ->
            (selectedMethod == null || entry.methodLabel == selectedMethod) &&
                (selectedType == null || entry.txTypeLabel == selectedType)
        }
    }

    val summaryBoxes = remember(isReceivable, totalLoanAmount, totalSettledAmount, totalRemainingAmount) {
        if (isReceivable) {
            listOf(
                LedgerSummaryBoxModel(
                    label = "মোট লোন দিলাম",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalLoanAmount),
                    tone = LedgerTone.OUTGOING_CORAL
                ),
                LedgerSummaryBoxModel(
                    label = "মোট ফেরত পেলাম",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalSettledAmount),
                    tone = LedgerTone.INCOMING_MINT
                ),
                LedgerSummaryBoxModel(
                    label = "বর্তমান বাকি পাওনা",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalRemainingAmount),
                    statusSubtitle = if (totalRemainingAmount == 0L && totalLoanAmount > 0L) "সম্পূর্ণ পরিশোধিত (Settled)" else "মূল টাকা লাভ-ক্ষতিতে গণনা নয়",
                    tone = LedgerTone.NET_INDIGO
                )
            )
        } else {
            listOf(
                LedgerSummaryBoxModel(
                    label = "মোট লোন নিলাম",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalLoanAmount),
                    tone = LedgerTone.INCOMING_MINT
                ),
                LedgerSummaryBoxModel(
                    label = "মোট পরিশোধ করলাম",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalSettledAmount),
                    tone = LedgerTone.OUTGOING_CORAL
                ),
                LedgerSummaryBoxModel(
                    label = "বর্তমান বাকি দেনা",
                    amountText = MoneyUtils.formatBdtFixedDecimals(totalRemainingAmount),
                    statusSubtitle = if (totalRemainingAmount == 0L && totalLoanAmount > 0L) "সম্পূর্ণ পরিশোধিত (Settled)" else "মূল টাকা লাভ-ক্ষতিতে গণনা নয়",
                    tone = LedgerTone.NET_INDIGO
                )
            )
        }
    }

    val bannerTitle = "$personName — লোন হিসাব"
    val bannerSubtitle = buildString {
        append(if (isReceivable) "লোন প্রদান (পাওনা)" else "লোন গ্রহণ (দেনা)")
        if (personPhone.isNotBlank()) append(" • $personPhone")
        append(" • এন্ট্রি: ${MoneyUtils.toBengaliDigits(allEntries.size.toString())}")
    }

    val statementData = remember(bannerTitle, summaryBoxes, filteredEntries, totalLoanAmount, totalSettledAmount, totalRemainingAmount) {
        LedgerStatementData(
            title = bannerTitle,
            subtitle = "তারিখ: ${MoneyUtils.formatDateTimeBn(System.currentTimeMillis())} • এন্ট্রি: ${MoneyUtils.toBengaliDigits(filteredEntries.size.toString())}",
            summaryBoxes = summaryBoxes.map { Triple(it.label, it.amountText, it.statusSubtitle) },
            rows = filteredEntries.map { e ->
                LedgerStatementRow(
                    dateDmy = MoneyUtils.formatDateDmy(e.dateMillis),
                    methodLabel = e.methodLabel,
                    methodCategory = e.methodCategory,
                    txTypeLabel = e.txTypeLabel,
                    isOutgoing = e.isOutgoing,
                    amountFormatted = MoneyUtils.formatBdtFixedDecimals(e.amountPaisa),
                    note = e.note
                )
            },
            footerSummary = "${summaryBoxes[0].label}: ${MoneyUtils.formatBdtFixedDecimals(totalLoanAmount)} | ${summaryBoxes[1].label}: ${MoneyUtils.formatBdtFixedDecimals(totalSettledAmount)} | বাকি: ${MoneyUtils.formatBdtFixedDecimals(totalRemainingAmount)}"
        )
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportExporter.writeLedgerPdf(statementData, out)
                }
                onNotify("লোন হিসাব বিবরণী PDF সফলভাবে সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                onNotify("PDF সংরক্ষণ করতে সমস্যা হয়েছে: ${e.localizedMessage}")
            }
        }
    }

    LedgerStatementView(
        bannerTitle = bannerTitle,
        bannerSubtitle = bannerSubtitle,
        avatarName = personName,
        summaryBoxes = summaryBoxes,
        methodOptions = methodOptions,
        selectedMethod = selectedMethod,
        onSelectMethod = { selectedMethod = it },
        typeOptions = typeOptions,
        selectedType = selectedType,
        onSelectType = { selectedType = it },
        entries = filteredEntries,
        canAddEntry = true,
        onAddEntryClick = {
            if (activeUnpaidLoan != null) {
                showEntryChoiceDialog = true
            } else {
                showCreateLoanDialog = true
            }
        },
        onSharePdf = {
            ReportExporter.shareLedgerPdf(context, statementData, "loan_${personName.take(20)}")
                .onFailure { onNotify("PDF শেয়ার করতে সমস্যা হয়েছে: ${it.localizedMessage}") }
        },
        onExportPdf = {
            AppLockGuard.suppressNextLock()
            pdfExportLauncher.launch("loan_ledger_${personName.take(20)}.pdf")
        },
        onPrint = { ReportExporter.printLedgerStatement(context, statementData) },
        onEntryClick = { entry ->
            if (entry.id.startsWith("loan_")) {
                val loanId = entry.id.removePrefix("loan_")
                actionTargetLoan = personLoans.firstOrNull { it.id == loanId }
            } else if (entry.id.startsWith("tx_")) {
                val txId = entry.id.removePrefix("tx_")
                actionTargetRepaymentTx = repaymentTxs.firstOrNull { it.id == txId }
            }
        },
        headerExtraContent = if (activeUnpaidLoan != null) {
            {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { repayTargetLoan = activeUnpaidLoan },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1.2f).testTag("loan_ledger_quick_repay")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isReceivable) "ফেরত / পরিশোধ" else "পরিশোধ করুন")
                        }
                        OutlinedButton(
                            onClick = {
                                val msg = buildBanglaLoanReminderMessage(activeUnpaidLoan)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("লোন রিমাইন্ডার", msg))
                                onNotify("রিমাইন্ডার বার্তা কপি করা হয়েছে।")
                            },
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("কপি")
                        }
                        OutlinedButton(
                            onClick = {
                                val msg = buildBanglaLoanReminderMessage(activeUnpaidLoan)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                try {
                                    AppLockGuard.suppressNextLock()
                                    context.startActivity(Intent.createChooser(shareIntent, "রিমাইন্ডার শেয়ার করুন"))
                                } catch (_: Exception) {
                                    onNotify("শেয়ার করার অ্যাপ পাওয়া যায়নি।")
                                }
                            },
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("শেয়ার")
                        }
                    }
                }
            }
        } else null
    )

    if (showEntryChoiceDialog && activeUnpaidLoan != null) {
        AlertDialog(
            onDismissRequest = { showEntryChoiceDialog = false },
            title = { Text("$personName — নতুন এন্ট্রি", fontWeight = FontWeight.Bold) },
            text = {
                Text("আপনি কি চলমান লোনের পরিশোধ / আদায় যুক্ত করতে চান, নাকি নতুন আরেকটি লোন যোগ করতে চান?")
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showEntryChoiceDialog = false
                            repayTargetLoan = activeUnpaidLoan
                        }
                    ) { Text(if (isReceivable) "ফেরত পেলাম" else "পরিশোধ করলাম") }
                    OutlinedButton(
                        onClick = {
                            showEntryChoiceDialog = false
                            showCreateLoanDialog = true
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("নতুন লোন")
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEntryChoiceDialog = false }) { Text("বাতিল") }
            }
        )
    }

    if (showCreateLoanDialog) {
        CreateLoanDialog(
            initialDirection = direction,
            accounts = accounts,
            isBusy = isBusy,
            initialPersonName = personName,
            initialPhone = personPhone,
            onDismiss = { showCreateLoanDialog = false },
            onSave = { dir, name, phone, accId, principal, interest, start, due, note ->
                onCreateLoan(dir, name, phone, accId, principal, interest, start, due, note) {
                    showCreateLoanDialog = false
                }
            }
        )
    }

    repayTargetLoan?.let { loan ->
        RepayLoanDialog(
            loan = loan,
            accounts = accounts,
            isBusy = isBusy,
            onDismiss = { repayTargetLoan = null },
            onSubmit = { pPay, iPay, accId, date, note ->
                onRecordRepayment(loan, pPay, iPay, accId, date, note) {
                    repayTargetLoan = null
                }
            }
        )
    }

    actionTargetLoan?.let { loan ->
        val accName = accountMap[loan.accountId]?.displayName ?: loan.accountId
        AlertDialog(
            onDismissRequest = { actionTargetLoan = null },
            title = { Text("লোন এন্ট্রি পরিচালনা", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${loan.personName} • $disburseTypeLabel", fontWeight = FontWeight.SemiBold)
                    Text("তারিখ: ${MoneyUtils.formatDateDmy(loan.startDateMillis)} | মাধ্যম: $accName")
                    Text(
                        "মোট: ${MoneyUtils.formatBdtFixedDecimals(loan.principalPaisa + loan.interestPaisa)} | বাকি: ${MoneyUtils.formatBdtFixedDecimals(loan.totalRemainingPaisa)}",
                        fontWeight = FontWeight.Bold,
                        color = if (isReceivable) ProfitGreen else LossRed
                    )
                    FilledTonalButton(
                        onClick = {
                            receiptTargetData = ReportExporter.buildReceiptFromLoan(loan, accountMap)
                            actionTargetLoan = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("loan_ledger_receipt_btn")
                    ) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("রিসিট দেখুন / শেয়ার (Receipt)")
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            editTargetLoan = loan
                            actionTargetLoan = null
                        }
                    ) { Text("সম্পাদনা") }
                    if (loan.paidPrincipalPaisa == 0L && loan.paidInterestPaisa == 0L) {
                        OutlinedButton(
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LossRed),
                            onClick = {
                                cancelTargetLoan = loan
                                actionTargetLoan = null
                            }
                        ) { Text("বাতিল") }
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { actionTargetLoan = null }) { Text("বন্ধ করুন") }
            }
        )
    }

    editTargetLoan?.let { loan ->
        EditLoanDialog(
            loan = loan,
            accounts = accounts,
            isBusy = isBusy,
            onDismiss = { editTargetLoan = null },
            onSave = { name, phone, accId, principal, interest, start, due, note ->
                onEditLoan(loan, name, phone, accId, principal, interest, start, due, note) {
                    editTargetLoan = null
                }
            }
        )
    }

    cancelTargetLoan?.let { loan ->
        CancelLoanDialog(
            loan = loan,
            isBusy = isBusy,
            onDismiss = { cancelTargetLoan = null },
            onConfirm = { reason ->
                onCancelLoan(loan, reason) {
                    cancelTargetLoan = null
                }
            }
        )
    }

    reverseTargetTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { reverseTargetTx = null },
            title = { Text("কিস্তি এন্ট্রি বাতিল / Reversal", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${tx.title} এন্ট্রিটি বাতিল করলে অ্যাকাউন্ট ব্যালেন্স ও লোনের বাকি হিসাব পূর্বের অবস্থায় ফিরে যাবে।")
                    OutlinedTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = { Text("বাতিলের কারণ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = LossRed),
                    onClick = {
                        onReverseTx(tx, reverseReason.trim().ifBlank { "কিস্তি বাতিল" }) {
                            reverseTargetTx = null
                        }
                    }
                ) { Text("বাতিল নিশ্চিত করুন") }
            },
            dismissButton = {
                OutlinedButton(onClick = { reverseTargetTx = null }) { Text("ফিরে যান") }
            }
        )
    }

    actionTargetRepaymentTx?.let { tx ->
        val accId = if (isReceivable) tx.receiveAccountId else tx.payAccountId
        val accName = accountMap[accId]?.displayName ?: accId
        val amt = if (isReceivable) tx.receiveAmountPaisa else tx.payAmountPaisa
        AlertDialog(
            onDismissRequest = { actionTargetRepaymentTx = null },
            title = { Text("কিস্তি এন্ট্রি পরিচালনা", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${loanPersonTitle(personName)} • $repayTypeLabel", fontWeight = FontWeight.SemiBold)
                    Text("তারিখ: ${MoneyUtils.formatDateDmy(tx.businessDateMillis)} | মাধ্যম: $accName")
                    Text("টাকার পরিমাণ: ${MoneyUtils.formatBdtFixedDecimals(amt)}", fontWeight = FontWeight.Bold)
                    FilledTonalButton(
                        onClick = {
                            receiptTargetData = ReportExporter.buildReceiptFromTransaction(tx, accountMap)
                            actionTargetRepaymentTx = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("loan_repayment_receipt_btn")
                    ) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("রিসিট দেখুন / শেয়ার (Receipt)")
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LossRed),
                    onClick = {
                        reverseTargetTx = tx
                        reverseReason = ""
                        actionTargetRepaymentTx = null
                    }
                ) { Text("বাতিল (Reversal)") }
            },
            dismissButton = {
                OutlinedButton(onClick = { actionTargetRepaymentTx = null }) { Text("বন্ধ করুন") }
            }
        )
    }

    receiptTargetData?.let { receipt ->
        TransactionReceiptDialog(
            receipt = receipt,
            onDismiss = { receiptTargetData = null },
            onNotify = onNotify
        )
    }
}

private fun loanPersonTitle(name: String): String = name.trim().ifBlank { "লোন হিসাব" }
