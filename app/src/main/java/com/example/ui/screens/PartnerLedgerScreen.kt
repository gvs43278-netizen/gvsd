package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.domain.AccountingEngine
import com.example.domain.LedgerTransaction
import com.example.domain.MoneyUtils
import com.example.domain.Partner
import com.example.domain.PartnerSettlementSnapshot
import com.example.domain.TxDraft
import com.example.domain.TxType
import com.example.ui.components.BdtAmountField
import com.example.ui.components.LedgerStatementView
import com.example.ui.components.LedgerSummaryBoxModel
import com.example.ui.components.LedgerTableEntry
import com.example.ui.components.LedgerTone
import com.example.ui.components.PartnerSettlementReceiptDialog
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
import com.example.ui.theme.ProfitGreen
import kotlinx.coroutines.launch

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
    onClearAndResetPartner: (Partner, PartnerSettlementSnapshot, (PartnerSettlementSnapshot) -> Unit) -> Unit = { _, _, _ -> },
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
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var settlementReceiptSnapshot by remember { mutableStateOf<PartnerSettlementSnapshot?>(null) }
    var autoGeneratedPdfName by remember { mutableStateOf<String?>(null) }

    val partnerTxs = remember(transactions, partner.id) {
        transactions
            .filter {
                !it.reversed &&
                    it.partnerId == partner.id &&
                    (it.type == TxType.PARTNER_SEND || it.type == TxType.PARTNER_RECEIVE)
            }
            .sortedByDescending { it.businessDateMillis }
    }

    val metrics = remember(partner, partnerTxs, accounts) {
        AccountingEngine.computePartnerCycleMetrics(
            partner = partner,
            transactions = partnerTxs,
            accounts = accounts
        )
    }

    val netStatus = remember(metrics.netBalancePaisa) {
        when {
            metrics.netBalancePaisa > 0L -> "পার্টনারের কাছে পাওনা"
            metrics.netBalancePaisa < 0L -> "পার্টনারকে দেনা"
            else -> "হিসাব সমান"
        }
    }

    val allEntries = remember(partnerTxs, accountMap, isOwner) {
        partnerTxs.map { tx ->
            val isOutgoing = tx.type == TxType.PARTNER_SEND
            val isOpening = tx.subType == "OPENING_BALANCE"
            val accId = if (isOutgoing) tx.payAccountId else tx.receiveAccountId
            val accCategory = if (isOpening) "OPENING" else (accountMap[accId]?.category ?: "CASH")
            val methodLabel = if (isOpening) "পূর্বের জের" else MoneyUtils.methodLabelBn(accCategory)
            val txTypeLabel = when {
                isOpening && isOutgoing -> "পূর্বের জের (পাওনা)"
                isOpening && !isOutgoing -> "পূর্বের জের (দেনা)"
                isOutgoing -> "টাকা দিলাম"
                else -> "গ্রহণ করলাম"
            }
            val amount = if (isOutgoing) tx.payAmountPaisa else tx.receiveAmountPaisa
            val noteParts = buildList {
                if (tx.note.isNotBlank()) add(tx.note)
                if (!isOutgoing && tx.commissionExpensePaisa > 0L) {
                    add("কমিশন: ${MoneyUtils.formatBdt(tx.commissionExpensePaisa)}")
                }
                if (tx.externalTxId.isNotBlank()) add("TrxID: ${tx.externalTxId}")
            }
            LedgerTableEntry(
                id = tx.id,
                dateMillis = tx.businessDateMillis,
                methodCategory = accCategory,
                methodLabel = methodLabel,
                txTypeLabel = txTypeLabel,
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
    val typeOptions = remember(allEntries) {
        (listOf("টাকা দিলাম", "গ্রহণ করলাম") + allEntries.map { it.txTypeLabel }).distinct()
    }

    val filteredEntries = remember(allEntries, selectedMethod, selectedType) {
        allEntries.filter { entry ->
            (selectedMethod == null || entry.methodLabel == selectedMethod) &&
                (selectedType == null || entry.txTypeLabel == selectedType)
        }
    }

    val summaryBoxes = remember(metrics, netStatus) {
        val givenSubtitle = if (metrics.openingCarryForwardPaisa > 0L) {
            "পূর্বের জেরসহ আসল প্রদত্ত"
        } else {
            "পার্টনারকে প্রদত্ত আসল"
        }
        listOf(
            LedgerSummaryBoxModel(
                label = "মোট টাকা দিলাম",
                amountText = MoneyUtils.formatBdtFixedDecimals(metrics.totalGivenPaisa),
                statusSubtitle = givenSubtitle,
                tone = LedgerTone.OUTGOING_CORAL
            ),
            LedgerSummaryBoxModel(
                label = "মোট গ্রহণ করলাম",
                amountText = MoneyUtils.formatBdtFixedDecimals(metrics.totalReceivedPaisa),
                statusSubtitle = "পার্টনারের পরিশোধ",
                tone = LedgerTone.INCOMING_MINT
            ),
            LedgerSummaryBoxModel(
                label = "নিষ্পত্তিকৃত টার্নওভার",
                amountText = MoneyUtils.formatBdtFixedDecimals(metrics.matchedTurnoverPaisa),
                statusSubtitle = "একক কমিশন (৫৳/১০০০৳): ${MoneyUtils.formatBdtFixedDecimals(metrics.partnerCommissionPaisa)}",
                tone = LedgerTone.NET_INDIGO
            ),
            LedgerSummaryBoxModel(
                label = "ক্যারি-ফরওয়ার্ড বাকি",
                amountText = MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa),
                statusSubtitle = if (metrics.unsettledBalancePaisa == 0L) "হিসাব সমান • কমিশন ছাড়া" else "$netStatus • কমিশন ছাড়া",
                tone = LedgerTone.WARNING_AMBER
            )
        )
    }

    val bannerTitle = "${partner.name} — লেনদেনের হিসাব"
    val bannerSubtitle =
        "অনিষ্পন্ন বাকি: ${MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa)} ($netStatus) • নিষ্পত্তিকৃত: ${MoneyUtils.formatBdtFixedDecimals(metrics.matchedTurnoverPaisa)} • কমিশন: ${MoneyUtils.formatBdtFixedDecimals(metrics.partnerCommissionPaisa)}"

    val statementData = remember(bannerTitle, summaryBoxes, filteredEntries, metrics) {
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
            footerSummary = "মোট দিলাম: ${MoneyUtils.formatBdtFixedDecimals(metrics.totalGivenPaisa)} | মোট গ্রহণ: ${MoneyUtils.formatBdtFixedDecimals(metrics.totalReceivedPaisa)} | নিষ্পত্তিকৃত: ${MoneyUtils.formatBdtFixedDecimals(metrics.matchedTurnoverPaisa)} | একক কমিশন: ${MoneyUtils.formatBdtFixedDecimals(metrics.partnerCommissionPaisa)} | বাকি: ${MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa)}"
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
        headerExtraContent = {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "একক মোড নিষ্পত্তি ও ক্যারি-ফরওয়ার্ড হিসাব",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    PartnerMetricRow(
                        label = "মোট টাকা দিলাম (আসল, কমিশন ছাড়া)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.totalGivenPaisa)
                    )
                    if (metrics.openingCarryForwardPaisa > 0L) {
                        PartnerMetricRow(
                            label = "পূর্বের ক্যারি-ফরওয়ার্ড জের",
                            value = MoneyUtils.formatBdtFixedDecimals(metrics.openingCarryForwardPaisa)
                        )
                    }
                    PartnerMetricRow(
                        label = "মোট গ্রহণ করলাম (আসল)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.totalReceivedPaisa),
                        valueColor = ProfitGreen
                    )
                    PartnerMetricRow(
                        label = "নিষ্পত্তিকৃত টার্নওভার (Matched/Settled)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.matchedTurnoverPaisa),
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    PartnerMetricRow(
                        label = "একক কমিশন (৫৳/১০০০৳ • ০.৫%)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.partnerCommissionPaisa),
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    PartnerMetricRow(
                        label = "ক্যারি-ফরওয়ার্ড বাকি (কমিশন ছাড়া)",
                        value = if (metrics.unsettledBalancePaisa == 0L) {
                            "${MoneyUtils.formatBdtFixedDecimals(0L)} (হিসাব সমান • কমিশন ছাড়া)"
                        } else {
                            "${MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa)} ($netStatus)"
                        },
                        valueColor = if (metrics.netBalancePaisa < 0L) LossRed else MaterialTheme.colorScheme.onSurface
                    )

                    val hasDataToClear = partnerTxs.isNotEmpty() ||
                        metrics.totalGivenPaisa > 0L ||
                        metrics.totalReceivedPaisa > 0L ||
                        metrics.recordedCommissionPaisa > 0L ||
                        metrics.unsettledBalancePaisa > 0L

                    if (isOwner && hasDataToClear) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Button(
                            onClick = { showClearConfirmDialog = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_clear_reset_btn")
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Clear & Reset (হিসাব ক্লিয়ার ও রিসেট)")
                        }
                    }
                }
            }
        },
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

    if (showClearConfirmDialog) {
        val defaultCommission = remember(metrics.matchedTurnoverPaisa) {
            AccountingEngine.calculatePartnerClearingCommission(metrics.matchedTurnoverPaisa)
        }
        var settleCommText by remember(showClearConfirmDialog, metrics.partnerCommissionPaisa, defaultCommission) {
            val initialComm = if (metrics.partnerCommissionPaisa > 0L) metrics.partnerCommissionPaisa else defaultCommission
            mutableStateOf(
                if (initialComm > 0L) ledgerPaisaToInputString(initialComm) else ""
            )
        }
        val finalSettlementComm = (MoneyUtils.parseBdtToPaisa(settleCommText) ?: 0L).coerceAtLeast(0L)

        AlertDialog(
            onDismissRequest = { if (!isBusy) showClearConfirmDialog = false },
            title = { Text("Clear & Reset নিশ্চিত করুন", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${partner.name}-এর ${MoneyUtils.toBengaliDigits(partnerTxs.size.toString())}টি লেনদেন নিষ্পত্তি করে ক্লিয়ার ও রিসেট করা হবে এবং স্বয়ংক্রিয় PDF নিষ্পত্তি রিসিপ্ট তৈরি হবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    HorizontalDivider()
                    PartnerMetricRow(
                        label = "মোট টাকা দিলাম (আসল)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.totalGivenPaisa)
                    )
                    PartnerMetricRow(
                        label = "মোট গ্রহণ করলাম (আসল)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.totalReceivedPaisa),
                        valueColor = ProfitGreen
                    )
                    PartnerMetricRow(
                        label = "নিষ্পত্তিকৃত টার্নওভার (Matched/Settled)",
                        value = MoneyUtils.formatBdtFixedDecimals(metrics.matchedTurnoverPaisa),
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    PartnerMetricRow(
                        label = "ক্যারি-ফরওয়ার্ড বাকি (কমিশন ছাড়া)",
                        value = if (metrics.unsettledBalancePaisa == 0L) {
                            "${MoneyUtils.formatBdtFixedDecimals(0L)} (হিসাব সমান • কমিশন ছাড়া)"
                        } else {
                            "${MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa)} ($netStatus)"
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BdtAmountField(
                            value = settleCommText,
                            onValueChange = { settleCommText = it },
                            label = "একক কমিশন (৫৳/১০০০৳)",
                            testTag = "settle_commission_input",
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                settleCommText = if (defaultCommission > 0L) {
                                    ledgerPaisaToInputString(defaultCommission)
                                } else ""
                            },
                            modifier = Modifier.testTag("settle_calc_default_comm_btn")
                        ) {
                            Text("৫৳/১০০০৳")
                        }
                    }
                    Text(
                        text = if (metrics.unsettledBalancePaisa > 0L) {
                            "পুরোনো লেনদেন ক্লিয়ার হয়ে ${MoneyUtils.formatBdtFixedDecimals(metrics.unsettledBalancePaisa)} বাকি কমিশন ছাড়া পরবর্তী চক্রে ক্যারি-ফরওয়ার্ড হবে এবং PDF রিসিপ্ট তৈরি হবে।"
                        } else {
                            "সব লেনদেন ক্লিয়ার হয়ে ব্যালেন্স ও কমিশন ০ হবে এবং PDF নিষ্পত্তি রিসিপ্ট তৈরি হবে।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        val settledAt = System.currentTimeMillis()
                        val snapshot = PartnerSettlementSnapshot(
                            receiptId = "STL-${settledAt.toString().takeLast(6)}",
                            partnerId = partner.id,
                            partnerName = partner.name,
                            settledAtMillis = settledAt,
                            transactions = partnerTxs.sortedBy { it.businessDateMillis },
                            metrics = metrics.copy(partnerCommissionPaisa = finalSettlementComm)
                        )
                        onClearAndResetPartner(partner, snapshot) { savedSnapshot ->
                            showClearConfirmDialog = false
                            val pdfFileRes = ReportExporter.generatePartnerSettlementPdfFile(
                                context = context,
                                snapshot = savedSnapshot,
                                accountMap = accountMap
                            )
                            autoGeneratedPdfName = pdfFileRes.getOrNull()?.name
                            settlementReceiptSnapshot = savedSnapshot
                            if (pdfFileRes.isSuccess) {
                                onNotify("হিসাব নিষ্পত্তি সম্পন্ন এবং PDF রিসিপ্ট স্বয়ংক্রিয়ভাবে তৈরি হয়েছে।")
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_reset_btn")
                ) { Text("Clear & Reset করুন") }
            },
            dismissButton = {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { showClearConfirmDialog = false }
                ) { Text("বাতিল") }
            }
        )
    }

    actionTargetTx?.let { tx ->
        val isOut = tx.type == TxType.PARTNER_SEND
        val isOpening = tx.subType == "OPENING_BALANCE"
        val accName = if (isOpening) {
            "পূর্বের জের"
        } else {
            accountMap[if (isOut) tx.payAccountId else tx.receiveAccountId]?.displayName ?: "-"
        }
        val amt = if (isOut) tx.payAmountPaisa else tx.receiveAmountPaisa
        val typeText = when {
            isOpening && isOut -> "পূর্বের জের (পাওনা)"
            isOpening && !isOut -> "পূর্বের জের (দেনা)"
            isOut -> "টাকা দিলাম"
            else -> "গ্রহণ করলাম"
        }
        AlertDialog(
            onDismissRequest = { actionTargetTx = null },
            title = { Text("এন্ট্রি পরিচালনা", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${partner.name} • $typeText", fontWeight = FontWeight.SemiBold)
                    Text("তারিখ: ${MoneyUtils.formatDateDmy(tx.businessDateMillis)} | মাধ্যম: $accName")
                    Text("টাকার পরিমাণ: ${MoneyUtils.formatBdtFixedDecimals(amt)}", fontWeight = FontWeight.Bold)
                    if (!isOut && tx.commissionExpensePaisa > 0L) {
                        Text("একক কমিশন: ${MoneyUtils.formatBdtFixedDecimals(tx.commissionExpensePaisa)}", color = ProfitGreen)
                    }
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
                    if (!isOpening) {
                        Button(
                            onClick = {
                                editingTx = tx
                                actionTargetTx = null
                            },
                            modifier = Modifier.testTag("partner_ledger_edit_btn")
                        ) { Text("সম্পাদনা") }
                    }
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

    settlementReceiptSnapshot?.let { snapshot ->
        PartnerSettlementReceiptDialog(
            snapshot = snapshot,
            accountMap = accountMap,
            generatedPdfFileName = autoGeneratedPdfName,
            onDismiss = {
                settlementReceiptSnapshot = null
                autoGeneratedPdfName = null
            },
            onNotify = onNotify
        )
    }
}

@Composable
private fun PartnerMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

private fun ledgerPaisaToInputString(paisa: Long): String {
    if (paisa <= 0L) return ""
    val whole = paisa / 100L
    val rem = paisa % 100L
    return if (rem == 0L) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
}
