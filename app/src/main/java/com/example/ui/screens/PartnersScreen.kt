package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLockGuard
import com.example.data.OwnerProfileStorage
import com.example.domain.Account
import com.example.domain.AccountingEngine
import com.example.domain.BusinessConstants
import com.example.domain.LedgerTransaction
import com.example.domain.MoneyUtils
import com.example.domain.Partner
import com.example.domain.TxDraft
import com.example.domain.TxType
import com.example.ui.components.AccountPickerField
import com.example.ui.components.BdtAmountField
import com.example.ui.components.DatePickerField
import com.example.ui.components.PersonInitialAvatar
import com.example.ui.components.StatusChip
import com.example.ui.theme.LossRed
import com.example.ui.theme.ProfitGreen
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun PartnersScreen(
    partners: List<Partner>,
    accounts: List<Account>,
    isOwner: Boolean,
    isBusy: Boolean,
    onSubmitTx: (TxDraft, () -> Unit) -> Unit,
    onOpenPartnerLedger: (Partner) -> Unit = {},
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activePartner by remember { mutableStateOf<Partner?>(null) }
    var isSending by remember { mutableStateOf(true) }
    var photoTargetPartnerId by remember { mutableStateOf<String?>(null) }
    val partnerPhotoVersion by OwnerProfileStorage.partnerPhotoVersion.collectAsStateWithLifecycle()
    var partnerPhotos by remember { mutableStateOf<Map<String, ImageBitmap?>>(emptyMap()) }

    LaunchedEffect(partners, partnerPhotoVersion) {
        val loaded = mutableMapOf<String, ImageBitmap?>()
        partners.forEach { partner ->
            loaded[partner.id] = OwnerProfileStorage.loadPartnerPhoto(context, partner.id)
        }
        partnerPhotos = loaded
    }

    val partnerPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetId = photoTargetPartnerId
        photoTargetPartnerId = null
        if (uri != null && targetId != null) {
            scope.launch {
                val res = OwnerProfileStorage.savePartnerPhotoFromUri(context, targetId, uri)
                if (res.isSuccess) {
                    onNotify("পার্টনারের প্রোফাইল ছবি সংরক্ষিত হয়েছে।")
                } else {
                    onNotify(res.exceptionOrNull()?.localizedMessage ?: "ছবি সংরক্ষণ করা যায়নি।")
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("পার্টনার ম্যানেজমেন্ট", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "নামের ওপর ট্যাপ করে পূর্ণাঙ্গ হিসাব বিবরণী দেখুন এবং ছবিতে ট্যাপ করে প্রোফাইল ছবি যোগ বা পরিবর্তন করুন।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(partners, key = { it.id }) { partner ->
            Card(
                modifier = Modifier.fillMaxWidth().testTag("partner_card_${partner.id}"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PersonInitialAvatar(
                            name = partner.name,
                            photoBitmap = partnerPhotos[partner.id],
                            size = 48.dp,
                            showCameraBadge = true,
                            onClick = {
                                photoTargetPartnerId = partner.id
                                AppLockGuard.suppressNextLock()
                                partnerPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("partner_avatar_${partner.id}")
                        )
                        Spacer(Modifier.width(12.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("partner_name_${partner.id}")
                                .clickable { onOpenPartnerLedger(partner) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = partner.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "হিসাব বিবরণী",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusChip(
                            label = if (partner.netBalancePaisa >= 0) "পাওনা ${MoneyUtils.formatBdt(partner.netBalancePaisa)}"
                            else "দেনা ${MoneyUtils.formatBdt(-partner.netBalancePaisa)}",
                            color = if (partner.netBalancePaisa >= 0) ProfitGreen else LossRed
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "পাঠানো: ${MoneyUtils.formatBdt(partner.totalSentPaisa)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "গ্রহণ: ${MoneyUtils.formatBdt(partner.totalReceivedPaisa)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                activePartner = partner
                                isSending = true
                            },
                            modifier = Modifier.weight(1f).testTag("partner_send_${partner.id}")
                        ) { Text("টাকা পাঠান") }

                        OutlinedButton(
                            onClick = {
                                activePartner = partner
                                isSending = false
                            },
                            modifier = Modifier.weight(1f).testTag("partner_receive_${partner.id}")
                        ) { Text("টাকা গ্রহণ") }
                    }

                    OutlinedButton(
                        onClick = { onOpenPartnerLedger(partner) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_ledger_btn_${partner.id}")
                    ) {
                        Text("লেনদেনের হিসাব (Ledger)")
                    }
                }
            }
        }
    }

    activePartner?.let { partner ->
        PartnerTransactionDialog(
            partner = partner,
            accounts = accounts,
            isSending = isSending,
            isBusy = isBusy,
            onDismiss = { activePartner = null },
            onSubmit = { draft ->
                onSubmitTx(draft) { activePartner = null }
            }
        )
    }
}

@Composable
fun PartnerTransactionDialog(
    partner: Partner,
    accounts: List<Account>,
    isSending: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (TxDraft) -> Unit,
    editingTx: LedgerTransaction? = null,
    onSubmitEdit: ((TxDraft, String) -> Unit)? = null
) {
    val isEditing = editingTx != null
    val initialSendMode = if (editingTx != null) editingTx.type == TxType.PARTNER_SEND else isSending
    val initialAccount = when {
        editingTx != null && editingTx.type == TxType.PARTNER_SEND -> editingTx.payAccountId
        editingTx != null && editingTx.type == TxType.PARTNER_RECEIVE -> editingTx.receiveAccountId
        else -> BusinessConstants.ACC_BKASH_1
    }
    val initialAmountPaisa = when {
        editingTx != null && editingTx.type == TxType.PARTNER_SEND -> editingTx.payAmountPaisa
        editingTx != null && editingTx.type == TxType.PARTNER_RECEIVE -> editingTx.receiveAmountPaisa
        else -> 0L
    }

    var selectedAccountId by remember(editingTx?.id) {
        mutableStateOf(initialAccount.ifBlank { accounts.firstOrNull()?.id ?: BusinessConstants.ACC_BKASH_1 })
    }
    var amountText by remember(editingTx?.id) {
        mutableStateOf(if (initialAmountPaisa > 0L) partnerPaisaToInputString(initialAmountPaisa) else "")
    }
    var sendMode by remember(editingTx?.id) { mutableStateOf(initialSendMode) }
    var clearingCommText by remember(editingTx?.id) {
        mutableStateOf(
            if (editingTx != null && editingTx.type == TxType.PARTNER_RECEIVE && editingTx.commissionExpensePaisa > 0L) {
                partnerPaisaToInputString(editingTx.commissionExpensePaisa)
            } else if (!initialSendMode && initialAmountPaisa > 0L) {
                partnerPaisaToInputString(AccountingEngine.calculatePartnerClearingCommission(initialAmountPaisa))
            } else ""
        )
    }
    var commManuallyEdited by remember(editingTx?.id) {
        mutableStateOf(editingTx != null && editingTx.type == TxType.PARTNER_RECEIVE)
    }
    var externalTxId by remember(editingTx?.id) { mutableStateOf(editingTx?.externalTxId ?: "") }
    var note by remember(editingTx?.id) { mutableStateOf(editingTx?.note ?: "") }
    var editReason by remember(editingTx?.id) { mutableStateOf("") }
    var dateMillis by remember(editingTx?.id) { mutableLongStateOf(editingTx?.businessDateMillis ?: System.currentTimeMillis()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val amountPaisa = MoneyUtils.parseBdtToPaisa(amountText) ?: 0L
    val computedCommission = if (sendMode) {
        0L
    } else {
        (MoneyUtils.parseBdtToPaisa(clearingCommText) ?: 0L).coerceAtLeast(0L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEditing) "${partner.name} লেনদেন সংশোধন" else "${partner.name} লেনদেন",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sendMode,
                        onClick = { sendMode = true },
                        label = { Text("টাকা দিলাম") }
                    )
                    FilterChip(
                        selected = !sendMode,
                        onClick = {
                            sendMode = false
                            if (!commManuallyEdited) {
                                val defComm = AccountingEngine.calculatePartnerClearingCommission(amountPaisa)
                                clearingCommText = if (defComm > 0L) partnerPaisaToInputString(defComm) else ""
                            }
                        },
                        label = { Text("গ্রহণ / নিষ্পত্তি") }
                    )
                }
                AccountPickerField(
                    label = if (sendMode) "প্রদানের মাধ্যম / অ্যাকাউন্ট" else "গ্রহণের মাধ্যম / অ্যাকাউন্ট",
                    accounts = accounts,
                    selectedAccountId = selectedAccountId,
                    onAccountSelected = { selectedAccountId = it.id }
                )
                BdtAmountField(
                    value = amountText,
                    onValueChange = { nextText ->
                        amountText = nextText
                        if (!sendMode && !commManuallyEdited) {
                            val nextPaisa = MoneyUtils.parseBdtToPaisa(nextText) ?: 0L
                            val defComm = AccountingEngine.calculatePartnerClearingCommission(nextPaisa)
                            clearingCommText = if (defComm > 0L) partnerPaisaToInputString(defComm) else ""
                        }
                    },
                    label = if (sendMode) "প্রেরিত আসল টাকা" else "পরিশোধিত / নিষ্পত্তির পরিমাণ",
                    testTag = "partner_tx_amount"
                )
                if (!sendMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BdtAmountField(
                            value = clearingCommText,
                            onValueChange = { nextComm ->
                                clearingCommText = nextComm
                                commManuallyEdited = true
                            },
                            label = "কমিশন (ডিফল্ট ৫৳/১০০০৳)",
                            testTag = "partner_tx_commission",
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                commManuallyEdited = false
                                val defComm = AccountingEngine.calculatePartnerClearingCommission(amountPaisa)
                                clearingCommText = if (defComm > 0L) partnerPaisaToInputString(defComm) else ""
                            },
                            modifier = Modifier.testTag("partner_tx_calc_comm_btn")
                        ) {
                            Text("৫৳/১০০০৳")
                        }
                    }
                    Text(
                        text = "আসল গ্রহণ: ${MoneyUtils.formatBdtFixedDecimals(amountPaisa)} • কমিশন: ${MoneyUtils.formatBdtFixedDecimals(computedCommission)} (আসল ব্যালেন্স অপরিবর্তিত)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                DatePickerField(label = "তারিখ", dateMillis = dateMillis, onDateSelected = { dateMillis = it })
                OutlinedTextField(
                    value = externalTxId,
                    onValueChange = { externalTxId = it },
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
                if (isEditing) {
                    OutlinedTextField(
                        value = editReason,
                        onValueChange = { editReason = it },
                        label = { Text("সংশোধনের কারণ (ঐচ্ছিক)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    if (amountPaisa <= 0L) {
                        errorMsg = "সঠিক টাকার পরিমাণ লিখুন।"
                        return@Button
                    }
                    val draft = TxDraft(
                        type = if (sendMode) TxType.PARTNER_SEND else TxType.PARTNER_RECEIVE,
                        title = if (sendMode) "পার্টনার প্রেরণ: ${partner.name}" else "পার্টনার গ্রহণ: ${partner.name}",
                        partyName = partner.name,
                        receiveAccountId = if (!sendMode) selectedAccountId else "",
                        receiveAmountPaisa = if (!sendMode) amountPaisa else 0L,
                        payAccountId = if (sendMode) selectedAccountId else "",
                        payAmountPaisa = if (sendMode) amountPaisa else 0L,
                        commissionExpensePaisa = if (sendMode) 0L else computedCommission,
                        externalTxId = externalTxId.trim(),
                        idempotencyKey = UUID.randomUUID().toString(),
                        note = note.trim(),
                        businessDateMillis = dateMillis,
                        partnerId = partner.id
                    )
                    if (isEditing && onSubmitEdit != null) {
                        onSubmitEdit(draft, editReason.trim().ifBlank { "সংশোধিত" })
                    } else {
                        onSubmit(draft)
                    }
                },
                modifier = Modifier.testTag("partner_tx_confirm")
            ) { Text(if (isEditing) "সংশোধন সংরক্ষণ" else "নিশ্চিত করুন") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

private fun partnerPaisaToInputString(paisa: Long): String {
    if (paisa <= 0L) return ""
    val whole = paisa / 100L
    val rem = paisa % 100L
    return if (rem == 0L) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
}
