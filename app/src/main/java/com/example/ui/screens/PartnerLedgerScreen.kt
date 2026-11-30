package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLockGuard
import com.example.data.LedgerStatementData
import com.example.data.LedgerStatementRow
import com.example.data.OwnerProfileStorage
import com.example.data.ReportExporter
import com.example.domain.Account
import com.example.domain.LedgerTransaction
import com.example.domain.MoneyUtils
import com.example.domain.Partner
import com.example.domain.TxDraft
import com.example.domain.TxType
import com.example.ui.components.LedgerStatementView
import com.example.ui.components.LedgerSummaryBoxModel
import com.example.ui.components.LedgerTableEntry
import com.example.ui.components.LedgerTone
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PartnerLedgerScreen(
    partner: Partner,
    accounts: List<Account>,
    transactions: List<LedgerTransaction>,
    isOwner: Boolean,
    isBusy: Boolean,
    onSubmitTx: (TxDraft, () -> Unit) -> Unit,
    onEditTx: (LedgerTransaction, TxDraft, String, () -> Unit) -> Unit,
    onReverseTx: (LedgerTransaction, String, () -> Unit) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val partnerPhotoVersion by OwnerProfileStorage.partnerPhotoVersion.collectAsStateWithLifecycle()
    var partnerPhoto by remember(partner.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(partner.id, partnerPhotoVersion) {
        partnerPhoto = OwnerProfileStorage.loadPartnerPhoto(context, partner.id)
    }

    val partnerPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = OwnerProfileStorage.savePartnerPhotoFromUri(context, partner.id, uri)
                if (res.isSuccess) {
                    onNotify("পার্টনারের প্রোফাইল ছবি সংরক্ষিত হয়েছে।")
                } else {
                    onNotify(res.exceptionOrNull()?.localizedMessage ?: "ছবি সংরক্ষণ করা যায়নি।")
                }
            }
        }
    }

    var selectedMethod by remember { mutableStateOf<String?>(null) }
    var selectedType by remember { mutableStateOf<String?>(null) }

    var showAddDialog by remember { mutableStateOf(false) }
    var actionTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var receiptTargetTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var editingTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var reversingTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var reverseReason by remember { mutableStateOf("") }

    val partnerTxs = remember(transactions, partner.id) {
        transactions
            .filter {
                !it.reversed &&
                    it.partnerId == partner.id &&
                    (it.type == TxType.PARTNER_SEND || it.type == TxType.PARTNER_RECEIVE)
            }
            .sortedByDescending { it.businessDateMillis }
    }

    val totalSent = if (partnerTxs.isNotEmpty()) {
        partnerTxs.filter { it.type == TxType.PARTNER_SEND }.sumOf { it.payAmountPaisa }
    } else {
        partner.totalSentPaisa
    }
    val totalReceived = if (partnerTxs.isNotEmpty()) {
        partnerTxs.filter { it.type == TxType.PARTNER_RECEIVE }.sumOf { it.receiveAmountPaisa }
    } else {
        partner.totalReceivedPaisa
    }
    val totalCommission = if (partnerTxs.isNotEmpty()) {
        partnerTxs.sumOf { it.commissionExpensePaisa }
    } else {
        partner.totalCommissionExpensePaisa
    }
    val netBalance = totalSent - totalReceived

    val allEntries = remember(partnerTxs, accountMap, isOwner) {
        partnerTxs.map { tx ->
            val isOutgoing = tx.type == TxType.PARTNER_SEND
            val accId = if (isOutgoing) tx.payAccountId else tx.receiveAccountId
            val accCategory = accountMap[accId]?.category ?: "CASH"
            val methodLabel = MoneyUtils.methodLabelBn(accCategory)
            val amount = if (isOutgoing) tx.payAmountPaisa else tx.receiveAmountPaisa
            val noteParts = buildList {
                if (tx.note.isNotBlank()) add(tx.note)
                if (tx.commissionExpensePaisa > 0L) {
                    add("পার্টনারকে দেওয়া কমিশন: ${MoneyUtils.formatBdt(tx.commissionExpensePaisa)}")
                }
                if (tx.externalTxId.isNotBlank()) add("TrxID: ${tx.externalTxId}")
            }
            LedgerTableEntry(
                id = tx.id,
                dateMillis = tx.businessDateMillis,
                methodCategory = accCategory,
                methodLabel = methodLabel,
                txTypeLabel = if (isOutgoing) "টাকা দিলাম" else "গ্রহণ করলাম",
                isOutgoing = isOutgoing,
                amountPaisa = amount,
                note = noteParts.joinToString(" • "),
                editableHint = isOwner
            )
        }
    }

    val methodOptions = remember(allEntries) {
        allEntries.map { it.methodLabel }.distinct()
    }
    val typeOptions = remember { listOf("টাকা দিলাম", "গ্রহণ করলাম") }

    val filteredEntries = remember(allEntries, selectedMethod, selectedType) {
        allEntries.filter { entry ->
            (selectedMethod == null || entry.methodLabel == selectedMethod) &&
                (selectedType == null || entry.txTypeLabel == selectedType)
        }
    }

    val summaryBoxes = remember(totalSent, totalReceived, netBalance) {
        val netStatus = when {
            netBalance > 0L -> "পার্টনারের কাছে পাওনা"
            netBalance < 0L -> "পার্টনারকে দেনা"
            else -> "হিসাব সমান"
        }
        listOf(
            LedgerSummaryBoxModel(
                label = "মোট টাকা দিলাম",
                amountText = MoneyUtils.formatBdtFixedDecimals(totalSent),
                tone = LedgerTone.OUTGOING_CORAL
            ),
            LedgerSummaryBoxModel(
                label = "মোট গ্রহণ করলাম",
                amountText = MoneyUtils.formatBdtFixedDecimals(totalReceived),
                tone = LedgerTone.INCOMING_MINT
            ),
            LedgerSummaryBoxModel(
                label = "বর্তমান নেট হিসাব",
                amountText = MoneyUtils.formatBdtFixedDecimals(abs(netBalance)),
                statusSubtitle = netStatus,
                tone = LedgerTone.NET_INDIGO
            )
        )
    }

    val bannerTitle = "${partner.name} — লেনদেনের হিসাব"
    val bannerSubtitle = if (totalCommission > 0L) {
        "পার্টনারকে দেওয়া কমিশন: ${MoneyUtils.formatBdtFixedDecimals(totalCommission)} • মোট এন্ট্রি: ${MoneyUtils.toBengaliDigits(allEntries.size.toString())}"
    } else {
        "সকল লেনদেনের হিসাব বিবরণী • মোট এন্ট্রি: ${MoneyUtils.toBengaliDigits(allEntries.size.toString())}"
    }

    val statementData = remember(bannerTitle, bannerSubtitle, summaryBoxes, filteredEntries, netBalance) {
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
            footerSummary = "মোট টাকা দিলাম: ${MoneyUtils.formatBdtFixedDecimals(totalSent)} | মোট গ্রহণ: ${MoneyUtils.formatBdtFixedDecimals(totalReceived)} | নেট: ${MoneyUtils.formatBdtFixedDecimals(netBalance)}"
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
                onNotify("পার্টনার হিসাব বিবরণী PDF সফলভাবে সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                onNotify("PDF সংরক্ষণ করতে সমস্যা হয়েছে: ${e.localizedMessage}")
            }
        }
    }

    LedgerStatementView(
        bannerTitle = bannerTitle,
        bannerSubtitle = bannerSubtitle,
        avatarName = partner.name,
        avatarBitmap = partnerPhoto,
        showAvatarCameraBadge = true,
        avatarTestTag = "partner_ledger_avatar_${partner.id}",
        onAvatarClick = {
            AppLockGuard.suppressNextLock()
            partnerPhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        summaryBoxes = summaryBoxes,
        methodOptions = methodOptions,
        selectedMethod = selectedMethod,
        onSelectMethod = { selectedMethod = it },
        typeOptions = typeOptions,
        selectedType = selectedType,
        onSelectType = { selectedType = it },
        entries = filteredEntries,
        canAddEntry = true,
        onAddEntryClick = { showAddDialog = true },
        onSharePdf = {
            ReportExporter.shareLedgerPdf(context, statementData, "partner_${partner.id}")
                .onFailure { onNotify("PDF শেয়ার করতে সমস্যা হয়েছে: ${it.localizedMessage}") }
        },
        onExportPdf = {
            AppLockGuard.suppressNextLock()
            pdfExportLauncher.launch("${partner.id}_ledger_statement.pdf")
        },
        onPrint = { ReportExporter.printLedgerStatement(context, statementData) },
        onEntryClick = { entry ->
            val matched = partnerTxs.firstOrNull { it.id == entry.id }
            if (isOwner) {
                actionTargetTx = matched
            } else {
                receiptTargetTx = matched
            }
        }
    )

    if (showAddDialog) {
        PartnerTransactionDialog(
            partner = partner,
            accounts = accounts,
            isSending = true,
            isBusy = isBusy,
            onDismiss = { showAddDialog = false },
            onSubmit = { draft ->
                onSubmitTx(draft) { showAddDialog = false }
            }
        )
    }

    actionTargetTx?.let { tx ->
        val isOut = tx.type == TxType.PARTNER_SEND
        val accName = accountMap[if (isOut) tx.payAccountId else tx.receiveAccountId]?.displayName ?: "-"
        val amt = if (isOut) tx.payAmountPaisa else tx.receiveAmountPaisa
        AlertDialog(
            onDismissRequest = { actionTargetTx = null },
            title = { Text("এন্ট্রি পরিচালনা", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${partner.name} • ${if (isOut) "টাকা দিলাম" else "গ্রহণ করলাম"}", fontWeight = FontWeight.SemiBold)
                    Text("তারিখ: ${MoneyUtils.formatDateDmy(tx.businessDateMillis)} | মাধ্যম: $accName")
                    Text("টাকার পরিমাণ: ${MoneyUtils.formatBdtFixedDecimals(amt)}", fontWeight = FontWeight.Bold)
                    if (tx.note.isNotBlank()) Text("মন্তব্য: ${tx.note}", style = MaterialTheme.typography.bodySmall)
                    FilledTonalButton(
                        onClick = {
                            receiptTargetTx = tx
                            actionTargetTx = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_ledger_receipt_btn")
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
                            editingTx = tx
                            actionTargetTx = null
                        },
                        modifier = Modifier.testTag("partner_ledger_edit_btn")
                    ) { Text("সম্পাদনা") }
                    OutlinedButton(
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LossRed),
                        onClick = {
                            reversingTx = tx
                            reverseReason = ""
                            actionTargetTx = null
                        },
                        modifier = Modifier.testTag("partner_ledger_reverse_btn")
                    ) { Text("বাতিল (Reversal)") }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { actionTargetTx = null }) { Text("বন্ধ করুন") }
            }
        )
    }

    editingTx?.let { tx ->
        PartnerTransactionDialog(
            partner = partner,
            accounts = accounts,
            isSending = tx.type == TxType.PARTNER_SEND,
            isBusy = isBusy,
            editingTx = tx,
            onDismiss = { editingTx = null },
            onSubmit = {},
            onSubmitEdit = { draft, reason ->
                onEditTx(tx, draft, reason) {
                    editingTx = null
                }
            }
        )
    }

    reversingTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { reversingTx = null },
            title = { Text("এন্ট্রি বাতিল / Reversal", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("এই পার্টনার লেনদেনটি বাতিল করলে অ্যাকাউন্ট ও পার্টনার ব্যালেন্স পূর্বাবস্থায় ফিরে যাবে।")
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
                        onReverseTx(tx, reverseReason.trim().ifBlank { "ভুল এন্ট্রি বাতিল" }) {
                            reversingTx = null
                        }
                    }
                ) { Text("বাতিল নিশ্চিত করুন") }
            },
            dismissButton = {
                OutlinedButton(onClick = { reversingTx = null }) { Text("ফিরে যান") }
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
