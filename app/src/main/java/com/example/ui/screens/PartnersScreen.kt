package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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

    val activePartners = remember(partners) {
        partners.filter { it.netBalancePaisa != 0L }
            .sortedByDescending { kotlin.math.abs(it.netBalancePaisa) }
    }
    val settledPartners = remember(partners) {
        partners.filter { it.netBalancePaisa == 0L }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("পার্টনার ম্যানেজমেন্ট", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "নামের ওপর ট্যাপ করে পূর্ণাঙ্গ হিসাব বিবরণী দেখুন এবং ওপরের ডানদিকের ⋮ মেনু থেকে লেনদেন, ছবি বা শেয়ার পরিচালনা করুন।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (activePartners.isNotEmpty()) {
            item {
                Text(
                    text = "সক্রিয় / বকেয়া পার্টনার (${MoneyUtils.toBengaliDigits(activePartners.size.toString())})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(activePartners, key = { it.id }) { partner ->
                PartnerSummaryCard(
                    partner = partner,
                    photoBitmap = partnerPhotos[partner.id],
                    onPickPhoto = {
                        photoTargetPartnerId = partner.id
                        AppLockGuard.suppressNextLock()
                        partnerPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenLedger = { onOpenPartnerLedger(partner) },
                    onSendMoney = {
                        activePartner = partner
                        isSending = true
                    },
                    onReceiveMoney = {
                        activePartner = partner
                        isSending = false
                    },
                    onShareSummary = {
                        val statusText = when {
                            partner.netBalancePaisa > 0L -> "পাওনা ${MoneyUtils.formatBdt(partner.netBalancePaisa)}"
                            partner.netBalancePaisa < 0L -> "দেনা ${MoneyUtils.formatBdt(-partner.netBalancePaisa)}"
                            else -> "হিসাব সমান • ৳০"
                        }
                        val shareText = "${partner.name} - পার্টনার হিসাব\nমোট পাঠানো: ${MoneyUtils.formatBdt(partner.totalSentPaisa)}\nমোট গ্রহণ: ${MoneyUtils.formatBdt(partner.totalReceivedPaisa)}\nঅবস্থা: $statusText\n— Business Manager Pro"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        try {
                            AppLockGuard.suppressNextLock()
                            context.startActivity(Intent.createChooser(intent, "পার্টনার হিসাব শেয়ার করুন"))
                        } catch (_: Exception) {
                            onNotify("শেয়ার করার অ্যাপ পাওয়া যায়নি।")
                        }
                    }
                )
            }
        }

        if (settledPartners.isNotEmpty()) {
            item {
                Text(
                    text = "নিষ্পত্তিকৃত / সমান পার্টনার (${MoneyUtils.toBengaliDigits(settledPartners.size.toString())})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = if (activePartners.isNotEmpty()) 4.dp else 0.dp)
                )
            }
            items(settledPartners, key = { it.id }) { partner ->
                PartnerSummaryCard(
                    partner = partner,
                    photoBitmap = partnerPhotos[partner.id],
                    onPickPhoto = {
                        photoTargetPartnerId = partner.id
                        AppLockGuard.suppressNextLock()
                        partnerPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenLedger = { onOpenPartnerLedger(partner) },
                    onSendMoney = {
                        activePartner = partner
                        isSending = true
                    },
                    onReceiveMoney = {
                        activePartner = partner
                        isSending = false
                    },
                    onShareSummary = {
                        val shareText = "${partner.name} - পার্টনার হিসাব\nমোট পাঠানো: ${MoneyUtils.formatBdt(partner.totalSentPaisa)}\nমোট গ্রহণ: ${MoneyUtils.formatBdt(partner.totalReceivedPaisa)}\nঅবস্থা: হিসাব সমান • ৳০\n— Business Manager Pro"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        try {
                            AppLockGuard.suppressNextLock()
                            context.startActivity(Intent.createChooser(intent, "পার্টনার হিসাব শেয়ার করুন"))
                        } catch (_: Exception) {
                            onNotify("শেয়ার করার অ্যাপ পাওয়া যায়নি।")
                        }
                    }
                )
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
private fun PartnerSummaryCard(
    partner: Partner,
    photoBitmap: ImageBitmap?,
    onPickPhoto: () -> Unit,
    onOpenLedger: () -> Unit,
    onSendMoney: () -> Unit,
    onReceiveMoney: () -> Unit,
    onShareSummary: () -> Unit
) {
    var menuExpanded by remember(partner.id) { mutableStateOf(false) }
    val statusLabel = when {
        partner.netBalancePaisa > 0L -> "পাওনা ${MoneyUtils.formatBdt(partner.netBalancePaisa)}"
        partner.netBalancePaisa < 0L -> "দেনা ${MoneyUtils.formatBdt(-partner.netBalancePaisa)}"
        else -> "হিসাব সমান • ৳০"
    }
    val statusColor = when {
        partner.netBalancePaisa > 0L -> ProfitGreen
        partner.netBalancePaisa < 0L -> LossRed
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenLedger() }
            .testTag("partner_card_${partner.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PersonInitialAvatar(
                    name = partner.name,
                    photoBitmap = photoBitmap,
                    size = 48.dp,
                    showCameraBadge = true,
                    onClick = onPickPhoto,
                    modifier = Modifier.testTag("partner_avatar_${partner.id}")
                )
                Spacer(Modifier.width(12.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("partner_name_${partner.id}")
                        .clickable { onOpenLedger() }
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
                Spacer(Modifier.width(4.dp))
                StatusChip(label = statusLabel, color = statusColor)
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("partner_menu_${partner.id}")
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
                            text = { Text("টাকা পাঠান") },
                            leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null, tint = LossRed) },
                            onClick = {
                                menuExpanded = false
                                onSendMoney()
                            },
                            modifier = Modifier.testTag("partner_send_${partner.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("টাকা গ্রহণ") },
                            leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null, tint = ProfitGreen) },
                            onClick = {
                                menuExpanded = false
                                onReceiveMoney()
                            },
                            modifier = Modifier.testTag("partner_receive_${partner.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("লেনদেনের হিসাব (Ledger)") },
                            leadingIcon = { Icon(Icons.Filled.ReceiptLong, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenLedger()
                            },
                            modifier = Modifier.testTag("partner_ledger_btn_${partner.id}")
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("প্রোফাইল ছবি পরিবর্তন") },
                            leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPickPhoto()
                            },
                            modifier = Modifier.testTag("partner_change_photo_${partner.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("হিসাব শেয়ার করুন") },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onShareSummary()
                            },
                            modifier = Modifier.testTag("partner_share_${partner.id}")
                        )
                    }
                }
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
        }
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
    var externalTxId by remember(editingTx?.id) { mutableStateOf(editingTx?.externalTxId ?: "") }
    var note by remember(editingTx?.id) { mutableStateOf(editingTx?.note ?: "") }
    var editReason by remember(editingTx?.id) { mutableStateOf("") }
    var dateMillis by remember(editingTx?.id) { mutableLongStateOf(editingTx?.businessDateMillis ?: System.currentTimeMillis()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val amountPaisa = MoneyUtils.parseBdtToPaisa(amountText) ?: 0L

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
                        onClick = { sendMode = false },
                        label = { Text("টাকা গ্রহণ") }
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
                    onValueChange = { amountText = it },
                    label = if (sendMode) "প্রেরিত আসল টাকা" else "গৃহীত আসল টাকা",
                    testTag = "partner_tx_amount"
                )
                Text(
                    text = "তাৎক্ষণিক কোনো কমিশন চার্জ হবে না; Clear & Reset করার সময় নিষ্পত্তিকৃত টার্নওভারে একক কমিশন (৫৳/১০০০৳) হিসাব হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        commissionExpensePaisa = 0L,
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
