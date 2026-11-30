package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppLockGuard
import com.example.data.OwnerProfileStorage
import com.example.domain.Account
import com.example.domain.DashboardSummary
import com.example.domain.LoanRecord
import com.example.domain.MoneyUtils
import com.example.domain.PendingTransaction
import com.example.ui.components.AccountMiniCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.BankBlue
import com.example.ui.theme.BkashPink
import com.example.ui.theme.LossRed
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
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.RechargeTeal
import com.example.ui.theme.RocketPurple
import com.example.ui.theme.UpayAmber
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    accounts: List<Account>,
    pendingTransactions: List<PendingTransaction>,
    loans: List<LoanRecord> = emptyList(),
    isOwner: Boolean,
    ownerEmail: String = "",
    isPrivacyMasked: Boolean = false,
    onTogglePrivacyMask: () -> Unit = {},
    onOpenBalanceAdd: () -> Unit,
    onOpenBalanceWithdraw: () -> Unit,
    onOpenCustomerTx: () -> Unit,
    onOpenQuickTransfer: () -> Unit = {},
    onOpenPendingQueue: () -> Unit,
    onOpenAccountDetail: (Account) -> Unit,
    onOpenLoans: () -> Unit = {},
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val pendingCount = pendingTransactions.count { it.status == "PENDING" }
    val nowMillis = System.currentTimeMillis()
    val dueLoans = remember(loans, nowMillis) {
        loans.filter { loan ->
            loan.status != "PAID" &&
                loan.status != "CANCELLED" &&
                loan.totalRemainingPaisa > 0L &&
                MoneyUtils.daysBetweenStartOfDays(nowMillis, loan.dueDateMillis) <= 3L
        }.sortedBy { it.dueDateMillis }
    }
    val urgentDueLoansCount = remember(dueLoans, nowMillis) {
        dueLoans.count { MoneyUtils.daysBetweenStartOfDays(nowMillis, it.dueDateMillis) <= 0L }
    }

    var ownerBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(photoVersion) {
        ownerBitmap = OwnerProfileStorage.loadOwnerPhoto(context)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = OwnerProfileStorage.saveOwnerPhotoFromUri(context, uri)
                if (res.isSuccess) {
                    photoVersion++
                    onNotify("প্রোফাইল ছবি সফলভাবে সংরক্ষিত হয়েছে।")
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
        // 0. Owner / Brand Header Card with Circular Profile Photo, Pro Badge & Privacy Toggle
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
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
                            .size(56.dp)
                            .testTag("owner_photo_picker")
                            .clickable(enabled = isOwner) {
                                AppLockGuard.suppressNextLock()
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                    ) {
                        val bmp = ownerBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Owner প্রোফাইল ছবি",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Owner ছবি নির্বাচন করুন",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        if (isOwner) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 2.dp, y = 2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = "ছবি পরিবর্তন",
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Business Manager",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "Pro",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (ownerEmail.isNotBlank()) "Owner • $ownerEmail" else "দোকান ও অ্যাকাউন্ট ড্যাশবোর্ড",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onTogglePrivacyMask,
                        modifier = Modifier.testTag("dashboard_privacy_toggle")
                    ) {
                        Icon(
                            imageVector = if (isPrivacyMasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (isPrivacyMasked) "টাকার পরিমাণ দেখান" else "টাকার পরিমাণ লুকান",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 1. Today's Summary Hero Strip
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "মোট অ্যাকাউন্ট ব্যালেন্স",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = MoneyUtils.maskOrFormatBdt(summary.totalAccountBalancePaisa, masked = isPrivacyMasked),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.testTag("dashboard_total_balance")
                            )
                        }
                        if (pendingCount > 0) {
                            Surface(
                                onClick = onOpenPendingQueue,
                                shape = RoundedCornerShape(999.dp),
                                color = PendingAmber
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Approval,
                                        contentDescription = "Pending",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${MoneyUtils.toBengaliDigits(pendingCount.toString())} Pending",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Today's 4 metrics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TodayMetricPill(
                            label = "আজকের লেনদেন",
                            value = MoneyUtils.maskOrFormatBdt(summary.todayVolumePaisa, masked = isPrivacyMasked),
                            modifier = Modifier.weight(1f)
                        )
                        TodayMetricPill(
                            label = "আজকের কমিশন",
                            value = MoneyUtils.maskOrFormatBdt(summary.todayCommissionPaisa, masked = isPrivacyMasked),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TodayMetricPill(
                            label = "আজকের খরচ",
                            value = MoneyUtils.maskOrFormatBdt(summary.todayExpensePaisa, masked = isPrivacyMasked),
                            modifier = Modifier.weight(1f)
                        )
                        TodayMetricPill(
                            label = "আজকের লাভ/ক্ষতি",
                            value = MoneyUtils.maskOrFormatBdt(summary.todayNetProfitLossPaisa, masked = isPrivacyMasked, showSign = true),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Owner Quick Action Buttons (Balance Add, Balance Withdraw, Customer Tx & Quick Transfer)
        if (isOwner) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenBalanceAdd,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_balance_add_btn")
                        ) {
                            Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Balance Add")
                        }
                        OutlinedButton(
                            onClick = onOpenBalanceWithdraw,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_balance_withdraw_btn")
                        ) {
                            Icon(Icons.Filled.RemoveCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Balance Withdraw")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenCustomerTx,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_new_tx_btn")
                        ) {
                            Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("নতুন লেনদেন")
                        }
                        FilledTonalButton(
                            onClick = onOpenQuickTransfer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_quick_transfer_btn")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("দ্রুত ট্রান্সফার")
                        }
                    }
                }
            }
        }

        // 2.5 Due Date & Reminder Center Alert Card
        if (isOwner && dueLoans.isNotEmpty()) {
            item {
                val hasUrgent = urgentDueLoansCount > 0
                val cardBg = if (hasUrgent) {
                    if (isDark) PastelCoralBgDark else PastelCoralBgLight
                } else {
                    if (isDark) PastelAmberBgDark else PastelAmberBgLight
                }
                val cardFg = if (hasUrgent) {
                    if (isDark) PastelCoralTextDark else PastelCoralTextLight
                } else {
                    if (isDark) PastelAmberTextDark else PastelAmberTextLight
                }
                val cardBorder = if (hasUrgent) {
                    if (isDark) PastelCoralTextDark.copy(alpha = 0.35f) else PastelCoralBorderLight
                } else {
                    if (isDark) PastelAmberTextDark.copy(alpha = 0.35f) else PastelAmberBorderLight
                }

                Card(
                    onClick = onOpenLoans,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_due_reminder_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "রিমাইন্ডার",
                            tint = cardFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "বকেয়া লোনের রিমাইন্ডার (${MoneyUtils.toBengaliDigits(dueLoans.size.toString())}টি)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cardFg
                            )
                            Text(
                                text = if (hasUrgent) {
                                    "আজ বা মেয়াদোত্তীর্ণ ${MoneyUtils.toBengaliDigits(urgentDueLoansCount.toString())}টি লোন — ট্যাপ করে রিমাইন্ডার দেখুন"
                                } else {
                                    "আগামী ৩ দিনের মধ্যে পরিশোধের তারিখ রয়েছে — ট্যাপ করুন"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cardFg.copy(alpha = 0.9f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = cardFg
                        )
                    }
                }
            }
        }

        // 3. Required Financial Summary Grid
        item {
            Text(
                text = "ব্যবসার আর্থিক সারসংক্ষেপ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        title = "Cash Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.cashBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.Payments,
                        iconTint = ProfitGreen,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "Total bKash Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.totalBkashBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.AccountBalanceWallet,
                        iconTint = BkashPink,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        title = "Nagad Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.nagadBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.AccountBalanceWallet,
                        iconTint = NagadOrange,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "Rocket Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.rocketBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.AccountBalanceWallet,
                        iconTint = RocketPurple,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        title = "Upay Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.upayBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.AccountBalanceWallet,
                        iconTint = UpayAmber,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "UCB Bank Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.ucbBankBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.AccountBalance,
                        iconTint = BankBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        title = "Easy Recharge Balance",
                        amount = MoneyUtils.maskOrFormatBdt(summary.easyRechargeBalancePaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.PhoneAndroid,
                        iconTint = RechargeTeal,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "Total Capital (মূলধন)",
                        amount = MoneyUtils.maskOrFormatBdt(summary.totalCapitalPaisa, masked = isPrivacyMasked),
                        icon = Icons.Filled.Savings,
                        iconTint = MaterialTheme.colorScheme.primary,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }

                SummaryMetricCard(
                    title = "Total Expense (দোকান খরচ)",
                    amount = MoneyUtils.maskOrFormatBdt(summary.totalExpensePaisa, masked = isPrivacyMasked),
                    icon = Icons.Filled.ReceiptLong,
                    iconTint = LossRed,
                    accentColor = LossRed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_total_expense")
                )

                // Loan Receivable & Payable Summary Boxes
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(
                        onClick = onOpenLoans,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_loan_receivable"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = ProfitGreen.copy(alpha = 0.1f)),
                        border = BorderStroke(1.dp, ProfitGreen.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(ProfitGreen.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.CallReceived,
                                        contentDescription = null,
                                        tint = ProfitGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "মোট লোন পাওনা",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ProfitGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = MoneyUtils.maskOrFormatBdt(summary.totalLoanReceivablePaisa, masked = isPrivacyMasked),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ProfitGreen
                            )
                        }
                    }
                    Card(
                        onClick = onOpenLoans,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_loan_payable"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = LossRed.copy(alpha = 0.1f)),
                        border = BorderStroke(1.dp, LossRed.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(LossRed.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.CallMade,
                                        contentDescription = null,
                                        tint = LossRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "মোট লোন দেনা",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LossRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = MoneyUtils.maskOrFormatBdt(summary.totalLoanPayablePaisa, masked = isPrivacyMasked),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = LossRed
                            )
                        }
                    }
                }

                // Separate Interest Income / Expense card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("ঋণের সুদ আয় (আলাদা হিসাব)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MoneyUtils.maskOrFormatBdt(summary.interestIncomePaisa, masked = isPrivacyMasked),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ProfitGreen
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ঋণের সুদ ব্যয় (আলাদা হিসাব)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MoneyUtils.maskOrFormatBdt(summary.interestExpensePaisa, masked = isPrivacyMasked),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = LossRed
                            )
                        }
                    }
                }
            }
        }

        // 4. All 11 Accounts Balance Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "১১টি অ্যাকাউন্টের ব্যালেন্স",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                StatusChip(
                    label = "${MoneyUtils.toBengaliDigits(accounts.size.toString())}টি অ্যাকাউন্ট",
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        items(accounts, key = { it.id }) { account ->
            AccountMiniCard(
                account = account,
                masked = isPrivacyMasked,
                onClick = { onOpenAccountDetail(account) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun TodayMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    amount: String,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, iconTint.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}
