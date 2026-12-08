package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.Account
import com.example.domain.MoneyUtils
import com.example.ui.theme.AvatarPastels
import com.example.ui.theme.BankBlue
import com.example.ui.theme.BkashPink
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedgerIndigo
import com.example.ui.theme.LedgerNavy
import com.example.ui.theme.NagadOrange
import com.example.ui.theme.PastelAmberBgDark
import com.example.ui.theme.PastelAmberBgLight
import com.example.ui.theme.PastelAmberBorderLight
import com.example.ui.theme.PastelAmberTextDark
import com.example.ui.theme.PastelAmberTextLight
import com.example.ui.theme.PastelCoralBgDark
import com.example.ui.theme.PastelCoralBgLight
import com.example.ui.theme.PastelCoralBorderLight
import com.example.ui.theme.PastelCoralTextDark
import com.example.ui.theme.PastelCoralTextLight
import com.example.ui.theme.PastelIndigoBgDark
import com.example.ui.theme.PastelIndigoBgLight
import com.example.ui.theme.PastelIndigoBorderLight
import com.example.ui.theme.PastelIndigoTextDark
import com.example.ui.theme.PastelIndigoTextLight
import com.example.ui.theme.PastelMintBgDark
import com.example.ui.theme.PastelMintBgLight
import com.example.ui.theme.PastelMintBorderLight
import com.example.ui.theme.PastelMintTextDark
import com.example.ui.theme.PastelMintTextLight
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.RechargeTeal
import com.example.ui.theme.RocketPurple
import com.example.ui.theme.UpayAmber
import java.util.Locale
import kotlin.math.abs

fun accountAccentColor(category: String): Color = when (category) {
    "BKASH" -> BkashPink
    "NAGAD" -> NagadOrange
    "ROCKET" -> RocketPurple
    "UPAY" -> UpayAmber
    "BANK" -> BankBlue
    "RECHARGE" -> RechargeTeal
    else -> ProfitGreen
}

fun accountIcon(category: String): ImageVector = when (category) {
    "BANK" -> Icons.Filled.AccountBalance
    "RECHARGE" -> Icons.Filled.PhoneAndroid
    "CASH" -> Icons.Filled.Payments
    else -> Icons.Filled.AccountBalanceWallet
}

fun paymentMethodBadgeColors(category: String, darkTheme: Boolean): Pair<Color, Color> {
    return when (category.uppercase(Locale.ENGLISH)) {
        "BKASH" -> if (darkTheme) Color(0xFF4A132D) to Color(0xFFF9A8D4) else Color(0xFFFCE7F3) to Color(0xFF9D174D)
        "NAGAD" -> if (darkTheme) Color(0xFF451D0A) to Color(0xFFFDBA74) else Color(0xFFFFEDD5) to Color(0xFF9A3412)
        "UPAY" -> if (darkTheme) Color(0xFF3E3108) to Color(0xFFFDE047) else Color(0xFFFEF9C3) to Color(0xFF854D0E)
        "CASH" -> if (darkTheme) Color(0xFF0E3426) to Color(0xFF6EE7B7) else Color(0xFFDCFCE7) to Color(0xFF166534)
        "BANK" -> if (darkTheme) Color(0xFF172B4D) to Color(0xFF93C5FD) else Color(0xFFDBEAFE) to Color(0xFF1E40AF)
        "ROCKET" -> if (darkTheme) Color(0xFF2E1A4A) to Color(0xFFD8B4FE) else Color(0xFFF3E8FF) to Color(0xFF6B21A8)
        "RECHARGE" -> if (darkTheme) Color(0xFF0E3634) to Color(0xFF5EEAD4) else Color(0xFFCCFBF1) to Color(0xFF115E59)
        "OPENING" -> if (darkTheme) Color(0xFF3F2B06) to Color(0xFFFCD34D) else Color(0xFFFEF3C7) to Color(0xFF92400E)
        else -> if (darkTheme) Color(0xFF1E293B) to Color(0xFFCBD5E1) else Color(0xFFF1F5F9) to Color(0xFF334155)
    }
}

@Composable
fun PaymentMethodBadge(
    category: String,
    label: String = MoneyUtils.methodLabelBn(category),
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val (bg, fg) = paymentMethodBadgeColors(category, isDark)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun PersonInitialAvatar(
    name: String,
    photoBitmap: ImageBitmap? = null,
    size: Dp = 44.dp,
    onClick: (() -> Unit)? = null,
    showCameraBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val paletteIdx = abs(name.trim().lowercase(Locale.ENGLISH).hashCode()) % AvatarPastels.size
    val (bgColor, fgColor) = AvatarPastels[paletteIdx]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(
        modifier = modifier
            .size(size)
            .let { base ->
                if (onClick != null) base.clickable(onClick = onClick) else base
            }
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(bgColor)
                    .border(1.dp, fgColor.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fgColor
                )
            }
        }
        if (showCameraBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = "ছবি পরিবর্তন",
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

@Composable
fun QuotaWarningBanner(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "সতর্কবার্তা",
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Firebase Spark ফ্রি কোটা সীমা পূর্ণ হয়েছে। আগামীকাল কোটা রিসেট হবে। কোনো Paid Billing চালু করা হয়নি।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
fun BdtAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    testTag: String = "amount_input",
    supportingText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            val filtered = next.filter { it in '0'..'9' || it in '০'..'৯' || it == '.' }
            onValueChange(filtered)
        },
        label = { Text(label) },
        prefix = { Text("৳ ", fontWeight = FontWeight.Bold) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = supportingText?.let { { Text(it) } },
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun AccountPickerField(
    label: String,
    accounts: List<Account>,
    selectedAccountId: String,
    onAccountSelected: (Account) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "account_picker",
    showBalance: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.id == selectedAccountId }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (selected != null) {
                if (showBalance) "${selected.displayName} (${MoneyUtils.formatBdt(selected.balancePaisa)})"
                else selected.displayName
            } else "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "অ্যাকাউন্ট নির্বাচন")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .minimumInteractiveComponentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            accounts.forEach { acc ->
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = acc.displayName,
                                fontWeight = FontWeight.Medium
                            )
                            if (showBalance) {
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = MoneyUtils.formatBdt(acc.balancePaisa),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    onClick = {
                        onAccountSelected(acc)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    dateMillis: Long,
    onDateSelected: (Long) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "date_picker"
) {
    var showDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = MoneyUtils.formatDateBn(dateMillis),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.CalendarMonth, contentDescription = "তারিখ নির্বাচন")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .minimumInteractiveComponentSize()
                .clickable { showDialog = true }
        )
    }

    if (showDialog) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let(onDateSelected)
                        showDialog = false
                    }
                ) { Text("নির্বাচন") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("বাতিল") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun ConfirmTransactionDialog(
    title: String,
    summaryLines: List<Pair<String, String>>,
    confirmText: String = "নিশ্চিত করুন",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summaryLines.forEach { (k, v) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = k,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = v,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_dialog_button")
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun AccountMiniCard(
    account: Account,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    masked: Boolean = false
) {
    val accent = accountAccentColor(account.category)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("account_card_${account.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = accountIcon(account.category),
                    contentDescription = account.name,
                    tint = accent,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (account.lastFourDigits.isNotBlank()) {
                    Text(
                        text = "শেষ ৪ ডিজিট: ${account.lastFourDigits}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = account.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = MoneyUtils.maskOrFormatBdt(account.balancePaisa, masked = masked),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (account.balancePaisa >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun StatusChip(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun pendingStatusColor(status: String): Color = when (status) {
    "APPROVED" -> ProfitGreen
    "REJECTED" -> Color(0xFFDC2626)
    else -> PendingAmber
}

enum class LedgerTone {
    OUTGOING_CORAL,
    INCOMING_MINT,
    NET_INDIGO,
    WARNING_AMBER
}

data class LedgerSummaryBoxModel(
    val label: String,
    val amountText: String,
    val statusSubtitle: String = "",
    val tone: LedgerTone
)

data class LedgerTableEntry(
    val id: String,
    val dateMillis: Long,
    val methodCategory: String,
    val methodLabel: String,
    val txTypeLabel: String,
    val isOutgoing: Boolean,
    val amountPaisa: Long,
    val note: String,
    val editableHint: Boolean = false
)

@Composable
fun LedgerStatementView(
    bannerTitle: String,
    bannerSubtitle: String,
    avatarName: String,
    summaryBoxes: List<LedgerSummaryBoxModel>,
    methodOptions: List<String>,
    selectedMethod: String?,
    onSelectMethod: (String?) -> Unit,
    typeOptions: List<String>,
    selectedType: String?,
    onSelectType: (String?) -> Unit,
    entries: List<LedgerTableEntry>,
    canAddEntry: Boolean,
    onAddEntryClick: () -> Unit,
    onSharePdf: () -> Unit,
    onExportPdf: () -> Unit,
    onPrint: () -> Unit,
    onEntryClick: (LedgerTableEntry) -> Unit = {},
    headerExtraContent: (@Composable () -> Unit)? = null,
    avatarBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    onAvatarClick: (() -> Unit)? = null,
    showAvatarCameraBadge: Boolean = false,
    avatarTestTag: String? = null
) {
    val isDark = isSystemInDarkTheme()
    val tableScrollState = rememberScrollState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Deep Navy/Indigo Header Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(LedgerNavy, LedgerIndigo)))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PersonInitialAvatar(
                        name = avatarName,
                        photoBitmap = avatarBitmap,
                        size = 52.dp,
                        onClick = onAvatarClick,
                        showCameraBadge = showAvatarCameraBadge,
                        modifier = if (avatarTestTag != null) Modifier.testTag(avatarTestTag) else Modifier
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bannerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = bannerSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }

        // 2. Quick Actions Bar (+ নতুন এন্ট্রি, Share PDF, Save PDF, Print)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canAddEntry) {
                        Button(
                            onClick = onAddEntryClick,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("ledger_add_entry_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("নতুন এন্ট্রি")
                        }
                    }
                    OutlinedButton(
                        onClick = onSharePdf,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ledger_share_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("শেয়ার PDF")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportPdf,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ledger_save_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF সেভ")
                    }
                    OutlinedButton(
                        onClick = onPrint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ledger_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print")
                    }
                }
            }
        }

        // 3. Soft Pastel Summary Boxes (2x2 Grid for 4 boxes, or 2+1 for 3 boxes)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (summaryBoxes.size >= 4) {
                    summaryBoxes.take(4).chunked(2).forEach { rowBoxes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PastelSummaryBox(rowBoxes[0], isDark, Modifier.weight(1f))
                            if (rowBoxes.size > 1) {
                                PastelSummaryBox(rowBoxes[1], isDark, Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    if (summaryBoxes.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PastelSummaryBox(summaryBoxes[0], isDark, Modifier.weight(1f))
                            PastelSummaryBox(summaryBoxes[1], isDark, Modifier.weight(1f))
                        }
                    }
                    if (summaryBoxes.size >= 3) {
                        PastelSummaryBox(summaryBoxes[2], isDark, Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (headerExtraContent != null) {
            item { headerExtraContent() }
        }

        // 4. Filter Chips ("মাধ্যম" & "লেনদেনের ধরন")
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "মাধ্যম অনুযায়ী ফিল্টার",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedMethod == null,
                        onClick = { onSelectMethod(null) },
                        label = { Text("সব মাধ্যম") }
                    )
                    methodOptions.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { onSelectMethod(if (selectedMethod == method) null else method) },
                            label = { Text(method) }
                        )
                    }
                }

                Text(
                    text = "লেনদেনের ধরন অনুযায়ী ফিল্টার",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { onSelectType(null) },
                        label = { Text("সব ধরন") }
                    )
                    typeOptions.forEach { txType ->
                        FilterChip(
                            selected = selectedType == txType,
                            onClick = { onSelectType(if (selectedType == txType) null else txType) },
                            label = { Text(txType) }
                        )
                    }
                }
            }
        }

        // 5. 5-Column Accounting Table Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.horizontalScroll(tableScrollState)) {
                    // Header Row
                    Row(
                        modifier = Modifier
                            .background(LedgerIndigo)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableHeaderCell("তারিখ", 96.dp)
                        TableHeaderCell("মাধ্যম", 88.dp)
                        TableHeaderCell("লেনদেনের ধরন", 122.dp)
                        TableHeaderCell("টাকার পরিমাণ", 118.dp, TextAlign.End)
                        TableHeaderCell("মন্তব্য", 170.dp)
                    }

                    if (entries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .width(594.dp)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "নির্বাচিত ফিল্টারে কোনো লেনদেন পাওয়া যায়নি।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (entries.isNotEmpty()) {
            itemsIndexed(entries, key = { _, e -> e.id }) { idx, entry ->
                val zebraBg = if (idx % 2 == 0) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                }
                val typeBg = if (entry.isOutgoing) {
                    if (isDark) PastelCoralBgDark else PastelCoralBgLight
                } else {
                    if (isDark) PastelMintBgDark else PastelMintBgLight
                }
                val typeFg = if (entry.isOutgoing) {
                    if (isDark) PastelCoralTextDark else PastelCoralTextLight
                } else {
                    if (isDark) PastelMintTextDark else PastelMintTextLight
                }

                Surface(
                    color = zebraBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ledger_row_${entry.id}")
                        .clickable { onEntryClick(entry) }
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(tableScrollState)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Col 1: তারিখ (DD-MM-YYYY)
                        Text(
                            text = MoneyUtils.formatDateDmy(entry.dateMillis),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily,
                            modifier = Modifier.width(96.dp)
                        )
                        // Col 2: মাধ্যম
                        Box(modifier = Modifier.width(88.dp)) {
                            PaymentMethodBadge(
                                category = entry.methodCategory,
                                label = entry.methodLabel
                            )
                        }
                        // Col 3: লেনদেনের ধরন
                        Box(modifier = Modifier.width(122.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = typeBg
                            ) {
                                Text(
                                    text = entry.txTypeLabel,
                                    color = typeFg,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        // Col 4: টাকার পরিমাণ
                        Text(
                            text = MoneyUtils.formatBdtFixedDecimals(entry.amountPaisa),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = typeFg,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(118.dp)
                                .padding(end = 8.dp)
                        )
                        // Col 5: মন্তব্য + Edit hint
                        Row(
                            modifier = Modifier.width(170.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = entry.note.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (entry.editableHint) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "সংশোধন / বাতিল",
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    textAlign: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        textAlign = textAlign,
        modifier = Modifier
            .width(width)
            .padding(end = if (textAlign == TextAlign.End) 8.dp else 4.dp)
    )
}

@Composable
private fun PastelSummaryBox(
    model: LedgerSummaryBoxModel,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val (bg, border, fg) = when (model.tone) {
        LedgerTone.OUTGOING_CORAL -> Triple(
            if (isDark) PastelCoralBgDark else PastelCoralBgLight,
            if (isDark) PastelCoralTextDark.copy(alpha = 0.35f) else PastelCoralBorderLight,
            if (isDark) PastelCoralTextDark else PastelCoralTextLight
        )
        LedgerTone.INCOMING_MINT -> Triple(
            if (isDark) PastelMintBgDark else PastelMintBgLight,
            if (isDark) PastelMintTextDark.copy(alpha = 0.35f) else PastelMintBorderLight,
            if (isDark) PastelMintTextDark else PastelMintTextLight
        )
        LedgerTone.NET_INDIGO -> Triple(
            if (isDark) PastelIndigoBgDark else PastelIndigoBgLight,
            if (isDark) PastelIndigoTextDark.copy(alpha = 0.35f) else PastelIndigoBorderLight,
            if (isDark) PastelIndigoTextDark else PastelIndigoTextLight
        )
        LedgerTone.WARNING_AMBER -> Triple(
            if (isDark) PastelAmberBgDark else PastelAmberBgLight,
            if (isDark) PastelAmberTextDark.copy(alpha = 0.35f) else PastelAmberBorderLight,
            if (isDark) PastelAmberTextDark else PastelAmberTextLight
        )
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = model.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.85f),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = model.amountText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            if (model.statusSubtitle.isNotBlank()) {
                Text(
                    text = model.statusSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
