package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLockGuard
import com.example.data.ReportExporter
import com.example.data.TransactionReceiptData
import com.example.domain.Account
import com.example.domain.BusinessConstants
import com.example.domain.LoanRecord
import com.example.domain.LoanRepayment
import com.example.domain.MoneyUtils
import com.example.ui.components.AccountPickerField
import com.example.ui.components.BdtAmountField
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PersonInitialAvatar
import com.example.ui.components.StatusChip
import com.example.ui.components.TransactionReceiptDialog
import com.example.ui.theme.LossRed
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
import kotlinx.coroutines.flow.Flow

@Composable
fun LoansScreen(
    loans: List<LoanRecord>,
    accounts: List<Account>,
    isBusy: Boolean,
    observeRepayments: (String) -> Flow<List<LoanRepayment>>,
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onCancelLoan: (LoanRecord, String, () -> Unit) -> Unit = { _, _, _ -> },
    onOpenLoanLedger: (direction: String, personName: String) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    var selectedDirection by remember { mutableStateOf("RECEIVABLE") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showReminderCenter by remember { mutableStateOf(false) }
    var repayTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var editTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var cancelTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var historyTargetLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var receiptTargetData by remember { mutableStateOf<TransactionReceiptData?>(null) }

    val nowMillis = System.currentTimeMillis()
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val filteredLoans = remember(loans, selectedDirection) {
        loans.filter { it.direction == selectedDirection }
    }
    val totalRemaining = filteredLoans
        .filter { it.status != "PAID" && it.status != "CANCELLED" }
        .sumOf { it.totalRemainingPaisa }

    val dueAlertLoans = remember(loans, nowMillis) {
        loans.filter { loan ->
            loan.status != "PAID" && loan.status != "CANCELLED" && loan.totalRemainingPaisa > 0L &&
                MoneyUtils.daysBetweenStartOfDays(nowMillis, loan.dueDateMillis) <= 3L
        }.sortedBy { it.dueDateMillis }
    }
    val urgentDueCount = remember(dueAlertLoans, nowMillis) {
        dueAlertLoans.count { MoneyUtils.daysBetweenStartOfDays(nowMillis, it.dueDateMillis) <= 0L }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("add_loan_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "নতুন লোন যোগ")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedDirection == "RECEIVABLE",
                    onClick = { selectedDirection = "RECEIVABLE" },
                    label = { Text("লোন প্রদান (পাওনা)") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loan_tab_receivable")
                )
                FilterChip(
                    selected = selectedDirection == "PAYABLE",
                    onClick = { selectedDirection = "PAYABLE" },
                    label = { Text("লোন গ্রহণ (দেনা)") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loan_tab_payable")
                )
            }

            // Due Date & Reminder Center Banner
            if (dueAlertLoans.isNotEmpty()) {
                val hasUrgent = urgentDueCount > 0
                val bannerBg = if (hasUrgent) {
                    if (isDark) PastelCoralBgDark else PastelCoralBgLight
                } else {
                    if (isDark) PastelAmberBgDark else PastelAmberBgLight
                }
                val bannerFg = if (hasUrgent) {
                    if (isDark) PastelCoralTextDark else PastelCoralTextLight
                } else {
                    if (isDark) PastelAmberTextDark else PastelAmberTextLight
                }
                val bannerBorder = if (hasUrgent) {
                    if (isDark) PastelCoralTextDark.copy(alpha = 0.35f) else PastelCoralBorderLight
                } else {
                    if (isDark) PastelAmberTextDark.copy(alpha = 0.35f) else PastelAmberBorderLight
                }

                Card(
                    onClick = { showReminderCenter = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("loan_reminder_center_banner"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = bannerBg),
                    border = BorderStroke(1.dp, bannerBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "রিমাইন্ডার সেন্টার",
                            tint = bannerFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "রিমাইন্ডার সেন্টার: ${MoneyUtils.toBengaliDigits(dueAlertLoans.size.toString())}টি লোন",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = bannerFg
                            )
                            Text(
                                text = if (hasUrgent) {
                                    "আজ বা মেয়াদোত্তীর্ণ ${MoneyUtils.toBengaliDigits(urgentDueCount.toString())}টি — ট্যাপ করে বার্তা কপি/শেয়ার করুন"
                                } else {
                                    "আগামী ৩ দিনের মধ্যে পরিশোধের তারিখ রয়েছে — ট্যাপ করুন"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerFg.copy(alpha = 0.9f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = bannerFg
                        )
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selectedDirection == "RECEIVABLE") {
                        ProfitGreen.copy(alpha = 0.1f)
                    } else {
                        LossRed.copy(alpha = 0.1f)
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (selectedDirection == "RECEIVABLE") ProfitGreen.copy(alpha = 0.35f) else LossRed.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedDirection == "RECEIVABLE") "মোট লোন পাওনা" else "মোট লোন দেনা",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ব্যক্তির নামে ট্যাপ করে লেনদেনের হিসাব দেখুন • মূল টাকা লাভ-ক্ষতিতে গণনা নয়",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = MoneyUtils.formatBdt(totalRemaining),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedDirection == "RECEIVABLE") ProfitGreen else LossRed,
                        modifier = Modifier.testTag("loan_summary_total")
                    )
                }
            }

            if (filteredLoans.isEmpty()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.Payments,
                        title = "কোনো লোন / ধারের হিসাব নেই",
                        subtitle = if (selectedDirection == "RECEIVABLE") {
                            "লোন প্রদান (পাওনা) যুক্ত করতে '+' বাটনে ট্যাপ করুন।"
                        } else {
                            "লোন গ্রহণ (দেনা) যুক্ত করতে '+' বাটনে ট্যাপ করুন।"
                        }
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredLoans, key = { it.id }) { loan ->
                        val daysDelta = MoneyUtils.daysBetweenStartOfDays(nowMillis, loan.dueDateMillis)
                        val isCancelled = loan.status == "CANCELLED"
                        val isPaid = loan.status == "PAID"
                        val overdue = !isCancelled && !isPaid && loan.totalRemainingPaisa > 0L && daysDelta < 0L
                        val dueSoon = !isCancelled && !isPaid && loan.totalRemainingPaisa > 0L && daysDelta in 0L..3L
                        val accountDisplay = accountMap[loan.accountId]?.displayName ?: loan.accountId
                        val totalLoanAmount = loan.principalPaisa + loan.interestPaisa
                        val totalPaidAmount = loan.paidPrincipalPaisa + loan.paidInterestPaisa

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("loan_card_${loan.id}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                if (overdue || dueSoon) 1.5.dp else 1.dp,
                                when {
                                    isCancelled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    isPaid -> ProfitGreen.copy(alpha = 0.35f)
                                    overdue -> LossRed.copy(alpha = 0.65f)
                                    dueSoon -> PendingAmber.copy(alpha = 0.65f)
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("loan_person_${loan.id}")
                                        .clickable { onOpenLoanLedger(loan.direction, loan.personName) },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PersonInitialAvatar(name = loan.personName, size = 38.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = loan.personName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "লোন হিসাব",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            if (loan.phone.isNotBlank()) {
                                                Text(
                                                    text = loan.phone,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    val badgeLabel = when {
                                        isCancelled -> "Cancelled (বাতিল)"
                                        isPaid -> "Settled (পরিশোধিত)"
                                        overdue -> "Active • মেয়াদোত্তীর্ণ"
                                        loan.status == "PARTIAL" -> "Active • আংশিক"
                                        else -> "Active (সক্রিয়)"
                                    }
                                    val badgeColor = when {
                                        isCancelled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        isPaid -> ProfitGreen
                                        overdue -> LossRed
                                        else -> PendingAmber
                                    }
                                    StatusChip(label = badgeLabel, color = badgeColor)
                                }

                                // Due-date Highlight Banner
                                if (!isCancelled && !isPaid && loan.totalRemainingPaisa > 0L) {
                                    val dueBannerColor = when {
                                        overdue -> LossRed
                                        dueSoon -> PendingAmber
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    val dueBannerIcon = when {
                                        overdue -> Icons.Filled.WarningAmber
                                        dueSoon -> Icons.Filled.Schedule
                                        else -> Icons.Filled.EventAvailable
                                    }
                                    val dueStatusText = when {
                                        overdue -> "মেয়াদ শেষ (${MoneyUtils.toBengaliDigits((-daysDelta).toString())} দিন পার) • ${MoneyUtils.formatDateBn(loan.dueDateMillis)}"
                                        daysDelta == 0L -> "আজই পরিশোধের শেষ তারিখ • ${MoneyUtils.formatDateBn(loan.dueDateMillis)}"
                                        dueSoon -> "শীঘ্রই পরিশোধ (${MoneyUtils.toBengaliDigits(daysDelta.toString())} দিন বাকি) • ${MoneyUtils.formatDateBn(loan.dueDateMillis)}"
                                        else -> "পরিশোধের তারিখ: ${MoneyUtils.formatDateBn(loan.dueDateMillis)}"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = dueBannerColor.copy(alpha = if (overdue || dueSoon) 0.13f else 0.08f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = dueBannerIcon,
                                                contentDescription = null,
                                                tint = dueBannerColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = dueStatusText,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = dueBannerColor
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "অ্যাকাউন্ট: $accountDisplay | শুরু: ${MoneyUtils.formatDateBn(loan.startDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "মোট লোন: ${MoneyUtils.formatBdt(totalLoanAmount)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "পরিশোধিত: ${MoneyUtils.formatBdt(totalPaidAmount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ProfitGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (loan.interestPaisa > 0L) {
                                            "মূল: ${MoneyUtils.formatBdt(loan.principalPaisa)} | সুদ: ${MoneyUtils.formatBdt(loan.interestPaisa)}"
                                        } else {
                                            "আসল: ${MoneyUtils.formatBdt(loan.principalPaisa)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isCancelled) "বাকি ব্যালেন্স: ৳০ (বাতিল)" else "বাকি ব্যালেন্স: ${MoneyUtils.formatBdt(loan.totalRemainingPaisa)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!isCancelled && loan.totalRemainingPaisa > 0L) {
                                            if (selectedDirection == "RECEIVABLE") ProfitGreen else LossRed
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }

                                if (loan.note.isNotBlank()) {
                                    Text(
                                        text = "নোট: ${loan.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!isCancelled && !isPaid && loan.totalRemainingPaisa > 0L) {
                                        Button(
                                            onClick = { repayTargetLoan = loan },
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .testTag("loan_repay_${loan.id}")
                                        ) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("রিভার্সাল / পরিশোধ")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { historyTargetLoan = loan },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ইতিহাস")
                                    }
                                }

                                FilledTonalButton(
                                    onClick = {
                                        receiptTargetData = ReportExporter.buildReceiptFromLoan(loan, accountMap)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("loan_receipt_${loan.id}")
                                ) {
                                    Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("রিসিট (Share Receipt)")
                                }

                                if (!isCancelled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { editTargetLoan = loan },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("loan_edit_${loan.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("সম্পাদনা")
                                        }
                                        if (loan.paidPrincipalPaisa == 0L && loan.paidInterestPaisa == 0L) {
                                            OutlinedButton(
                                                onClick = { cancelTargetLoan = loan },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LossRed),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("loan_cancel_${loan.id}")
                                            ) {
                                                Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("বাতিল")
                                            }
                                        }
                                    }
                                }

                                if (!isCancelled && !isPaid && loan.totalRemainingPaisa > 0L) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                copyLoanReminder(context, loan)
                                                onNotify("ভদ্র বাংলা রিমাইন্ডার বার্তা কপি করা হয়েছে।")
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("loan_copy_reminder_${loan.id}")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("রিমাইন্ডার কপি")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                shareLoanReminder(context, loan, onNotify)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("loan_share_reminder_${loan.id}")
                                        ) {
                                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("শেয়ার করুন")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showReminderCenter) {
        AlertDialog(
            onDismissRequest = { showReminderCenter = false },
            title = { Text("লোন রিমাইন্ডার সেন্টার", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    dueAlertLoans.forEach { loan ->
                        val delta = MoneyUtils.daysBetweenStartOfDays(nowMillis, loan.dueDateMillis)
                        val tag = when {
                            delta < 0L -> "${MoneyUtils.toBengaliDigits((-delta).toString())} দিন মেয়াদোত্তীর্ণ"
                            delta == 0L -> "আজই পরিশোধের তারিখ"
                            else -> "${MoneyUtils.toBengaliDigits(delta.toString())} দিন বাকি"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(loan.personName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        MoneyUtils.formatBdt(loan.totalRemainingPaisa),
                                        fontWeight = FontWeight.Bold,
                                        color = if (loan.direction == "RECEIVABLE") ProfitGreen else LossRed
                                    )
                                }
                                Text(
                                    "${if (loan.direction == "RECEIVABLE") "পাওনা" else "দেনা"} • $tag (${MoneyUtils.formatDateBn(loan.dueDateMillis)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (delta <= 0L) LossRed else PendingAmber
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            copyLoanReminder(context, loan)
                                            onNotify("${loan.personName}-এর রিমাইন্ডার কপি হয়েছে।")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("কপি") }
                                    Button(
                                        onClick = { shareLoanReminder(context, loan, onNotify) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("শেয়ার") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showReminderCenter = false }) { Text("বন্ধ করুন") }
            }
        )
    }

    if (showCreateDialog) {
        CreateLoanDialog(
            initialDirection = selectedDirection,
            accounts = accounts,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { dir, name, phone, accId, principal, interest, start, due, note ->
                onCreateLoan(dir, name, phone, accId, principal, interest, start, due, note) {
                    showCreateDialog = false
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

    historyTargetLoan?.let { loan ->
        val repayments by observeRepayments(loan.id).collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { historyTargetLoan = null },
            title = { Text("${loan.personName} - পরিশোধের ইতিহাস") },
            text = {
                if (repayments.isEmpty()) {
                    Text("এখনো কোনো কিস্তি পরিশোধ করা হয়নি।")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repayments.forEach { rep ->
                            val repAcc = accountMap[rep.accountId]?.displayName ?: rep.accountId
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${MoneyUtils.formatDateBn(rep.repaymentDateMillis)} ($repAcc): আসল ${MoneyUtils.formatBdt(rep.principalPaidPaisa)}, সুদ ${MoneyUtils.formatBdt(rep.interestPaidPaisa)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        receiptTargetData = ReportExporter.buildReceiptFromRepayment(loan, rep, accountMap)
                                    },
                                    modifier = Modifier.testTag("repayment_receipt_${rep.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ReceiptLong,
                                        contentDescription = "কিস্তির রিসিট",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { historyTargetLoan = null }) { Text("বন্ধ করুন") }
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

private fun copyLoanReminder(context: Context, loan: LoanRecord) {
    val msg = buildBanglaLoanReminderMessage(loan)
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("লোন রিমাইন্ডার", msg))
}

private fun shareLoanReminder(context: Context, loan: LoanRecord, onNotify: (String) -> Unit) {
    val msg = buildBanglaLoanReminderMessage(loan)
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
}

fun buildBanglaLoanReminderMessage(loan: LoanRecord): String {
    val dueAmt = MoneyUtils.formatBdt(loan.totalRemainingPaisa)
    val dueDate = MoneyUtils.formatDateBn(loan.dueDateMillis)
    val startDate = MoneyUtils.formatDateBn(loan.startDateMillis)
    return if (loan.direction == "RECEIVABLE") {
        "আসসালামু আলাইকুম ${loan.personName}, আশা করি ভালো আছেন। $startDate তারিখের হিসাব অনুযায়ী আপনার নিকট আমাদের বকেয়া $dueAmt পরিশোধের নির্ধারিত তারিখ $dueDate। সময়মতো পরিশোধ করার জন্য বিনীত অনুরোধ রইলো। ধন্যবাদ — Business Manager Pro"
    } else {
        "রিমাইন্ডার: ${loan.personName}-এর নিকট আমাদের বকেয়া $dueAmt (শুরু: $startDate, পরিশোধের তারিখ: $dueDate)।"
    }
}

@Composable
fun CreateLoanDialog(
    initialDirection: String,
    accounts: List<Account>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Long, Long, Long, Long, String) -> Unit,
    initialPersonName: String = "",
    initialPhone: String = ""
) {
    var direction by remember { mutableStateOf(initialDirection) }
    var name by remember { mutableStateOf(initialPersonName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var accountId by remember { mutableStateOf(BusinessConstants.ACC_CASH) }
    var principalText by remember { mutableStateOf("") }
    var interestText by remember { mutableStateOf("") }
    var startDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dueDate by remember { mutableLongStateOf(System.currentTimeMillis() + 30L * 86_400_000L) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন লোন / ধার যোগ") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == "RECEIVABLE",
                        onClick = { direction = "RECEIVABLE" },
                        label = { Text("লোন প্রদান (পাওনা)") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = direction == "PAYABLE",
                        onClick = { direction = "PAYABLE" },
                        label = { Text("লোন গ্রহণ (দেনা)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = if (direction == "RECEIVABLE") {
                        "নির্বাচিত অ্যাকাউন্ট থেকে টাকা কমবে এবং মোট লোন পাওনায় যোগ হবে।"
                    } else {
                        "নির্বাচিত অ্যাকাউন্টে টাকা যোগ হবে এবং মোট লোন দেনায় যোগ হবে।"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ব্যক্তির নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("loan_person_name")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("মোবাইল (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AccountPickerField(
                    label = "অ্যাকাউন্ট",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    onAccountSelected = { accountId = it.id }
                )
                BdtAmountField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = "মূল টাকা (Principal)",
                    testTag = "loan_principal_input"
                )
                BdtAmountField(
                    value = interestText,
                    onValueChange = { interestText = it },
                    label = "সুদ (ঐচ্ছিক - আলাদা হিসাব)"
                )
                DatePickerField(label = "তারিখ", dateMillis = startDate, onDateSelected = { startDate = it })
                DatePickerField(label = "পরিশোধের শেষ তারিখ", dateMillis = dueDate, onDateSelected = { dueDate = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("নোট") }, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val p = MoneyUtils.parseBdtToPaisa(principalText)
                    if (name.isBlank() || p == null || p <= 0L) {
                        errorMsg = "ব্যক্তির নাম এবং সঠিক মূল টাকা লিখুন।"
                        return@Button
                    }
                    val intr = if (interestText.isBlank()) 0L else (MoneyUtils.parseBdtToPaisa(interestText) ?: 0L)
                    onSave(direction, name.trim(), phone.trim(), accountId, p, intr, startDate, dueDate, note.trim())
                },
                modifier = Modifier.testTag("loan_save_button")
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
fun EditLoanDialog(
    loan: LoanRecord,
    accounts: List<Account>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, Long, Long, Long, String) -> Unit
) {
    var name by remember(loan.id) { mutableStateOf(loan.personName) }
    var phone by remember(loan.id) { mutableStateOf(loan.phone) }
    var accountId by remember(loan.id) { mutableStateOf(loan.accountId.ifBlank { BusinessConstants.ACC_CASH }) }
    var principalText by remember(loan.id) { mutableStateOf(paisaToInputString(loan.principalPaisa)) }
    var interestText by remember(loan.id) { mutableStateOf(paisaToInputString(loan.interestPaisa)) }
    var startDate by remember(loan.id) { mutableLongStateOf(loan.startDateMillis) }
    var dueDate by remember(loan.id) { mutableLongStateOf(loan.dueDateMillis) }
    var note by remember(loan.id) { mutableStateOf(loan.note) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("লোন সংশোধন (Safe Edit)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ব্যক্তির নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("মোবাইল (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AccountPickerField(
                    label = "অ্যাকাউন্ট",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    onAccountSelected = { accountId = it.id }
                )
                BdtAmountField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = "মূল টাকা (Principal)",
                    testTag = "edit_loan_principal"
                )
                BdtAmountField(
                    value = interestText,
                    onValueChange = { interestText = it },
                    label = "সুদ (ঐচ্ছিক)"
                )
                DatePickerField(label = "শুরুর তারিখ", dateMillis = startDate, onDateSelected = { startDate = it })
                DatePickerField(label = "পরিশোধের তারিখ", dateMillis = dueDate, onDateSelected = { dueDate = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("নোট / মন্তব্য") }, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val p = MoneyUtils.parseBdtToPaisa(principalText)
                    if (name.isBlank() || p == null || p <= 0L) {
                        errorMsg = "ব্যক্তির নাম ও সঠিক মূল টাকা দিন।"
                        return@Button
                    }
                    val intr = if (interestText.isBlank()) 0L else (MoneyUtils.parseBdtToPaisa(interestText) ?: 0L)
                    if (p < loan.paidPrincipalPaisa || intr < loan.paidInterestPaisa) {
                        errorMsg = "ইতিমধ্যে পরিশোধিত টাকার (${MoneyUtils.formatBdt(loan.paidPrincipalPaisa)}) চেয়ে কম করা যাবে না।"
                        return@Button
                    }
                    onSave(name.trim(), phone.trim(), accountId, p, intr, startDate, dueDate, note.trim())
                },
                modifier = Modifier.testTag("edit_loan_save_button")
            ) { Text("সংশোধন সংরক্ষণ") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
fun CancelLoanDialog(
    loan: LoanRecord,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("লোন বাতিল নিশ্চিতকরণ", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${loan.personName}-এর ${MoneyUtils.formatBdt(loan.principalPaisa)} টাকার এই লোনটি বাতিল করলে সংশ্লিষ্ট অ্যাকাউন্ট ব্যালেন্স পূর্বের অবস্থায় ফিরে যাবে।"
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("বাতিলের কারণ (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = LossRed),
                onClick = { onConfirm(reason.trim().ifBlank { "ভুল এন্ট্রি বাতিল" }) },
                modifier = Modifier.testTag("confirm_cancel_loan_btn")
            ) { Text("লোন বাতিল করুন") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("ফিরে যান") } }
    )
}

@Composable
fun RepayLoanDialog(
    loan: LoanRecord,
    accounts: List<Account>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Long, Long, String, Long, String) -> Unit
) {
    val defaultPrincipalText = remember(loan.id) {
        paisaToInputString(loan.remainingPrincipalPaisa)
    }
    val defaultInterestText = remember(loan.id) {
        if (loan.remainingInterestPaisa > 0L) paisaToInputString(loan.remainingInterestPaisa) else ""
    }

    var isFullSettlement by remember(loan.id) { mutableStateOf(true) }
    var principalText by remember(loan.id) { mutableStateOf(defaultPrincipalText) }
    var interestText by remember(loan.id) { mutableStateOf(defaultInterestText) }
    var accountId by remember(loan.id) {
        mutableStateOf(loan.accountId.ifBlank { BusinessConstants.ACC_CASH })
    }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedAccountName = accounts.firstOrNull { it.id == accountId }?.displayName ?: accountId

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("রিভার্সাল / পরিশোধ: ${loan.personName}")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "বাকি মূল: ${MoneyUtils.formatBdt(loan.remainingPrincipalPaisa)}" +
                        if (loan.remainingInterestPaisa > 0L) " | বাকি সুদ: ${MoneyUtils.formatBdt(loan.remainingInterestPaisa)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isFullSettlement,
                        onClick = {
                            isFullSettlement = true
                            principalText = defaultPrincipalText
                            interestText = defaultInterestText
                            errorMsg = null
                        },
                        label = { Text("সম্পূর্ণ পরিশোধ (১ ট্যাপ)") },
                        modifier = Modifier.weight(1f).testTag("loan_settle_full_chip")
                    )
                    FilterChip(
                        selected = !isFullSettlement,
                        onClick = {
                            isFullSettlement = false
                            errorMsg = null
                        },
                        label = { Text("আংশিক পরিশোধ") },
                        modifier = Modifier.weight(1f).testTag("loan_settle_partial_chip")
                    )
                }

                AccountPickerField(
                    label = "অ্যাকাউন্ট নির্বাচন",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    onAccountSelected = { accountId = it.id },
                    testTag = "loan_repay_account"
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (loan.direction == "RECEIVABLE") {
                            "$selectedAccountName অ্যাকাউন্টে টাকা ফেরত (+) হবে এবং মোট লোন পাওনা কমবে।"
                        } else {
                            "$selectedAccountName অ্যাকাউন্ট থেকে টাকা প্রদান (-) হবে এবং মোট লোন দেনা কমবে।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!isFullSettlement) {
                    BdtAmountField(
                        value = principalText,
                        onValueChange = { principalText = it },
                        label = "আসল পরিশোধ",
                        testTag = "loan_repay_principal_input"
                    )
                    if (loan.remainingInterestPaisa > 0L) {
                        BdtAmountField(
                            value = interestText,
                            onValueChange = { interestText = it },
                            label = "সুদ পরিশোধ"
                        )
                    }
                } else {
                    Text(
                        text = "মোট পরিশোধযোগ্য: ${MoneyUtils.formatBdt(loan.totalRemainingPaisa)} (অবস্থা: Settled হবে)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (loan.direction == "RECEIVABLE") ProfitGreen else LossRed
                    )
                }

                DatePickerField(label = "তারিখ", dateMillis = dateMillis, onDateSelected = { dateMillis = it })
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("নোট (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                colors = if (loan.direction == "PAYABLE") {
                    ButtonDefaults.buttonColors(containerColor = LossRed)
                } else {
                    ButtonDefaults.buttonColors()
                },
                onClick = {
                    val pPay = if (isFullSettlement) {
                        loan.remainingPrincipalPaisa
                    } else if (principalText.isBlank()) 0L else (MoneyUtils.parseBdtToPaisa(principalText) ?: -1L)

                    val iPay = if (isFullSettlement) {
                        loan.remainingInterestPaisa
                    } else if (interestText.isBlank()) 0L else (MoneyUtils.parseBdtToPaisa(interestText) ?: -1L)

                    if (pPay < 0L || iPay < 0L || (pPay + iPay) <= 0L) {
                        errorMsg = "সঠিক পরিশোধের পরিমাণ লিখুন।"
                        return@Button
                    }
                    val finalNote = note.trim().ifBlank {
                        if (isFullSettlement) "সম্পূর্ণ পরিশোধ / রিভার্সাল" else "আংশিক পরিশোধ"
                    }
                    onSubmit(pPay, iPay, accountId, dateMillis, finalNote)
                },
                modifier = Modifier.testTag("loan_repay_confirm_button")
            ) {
                Text(if (isFullSettlement) "নিশ্চিত করুন (Settled)" else "আংশিক পরিশোধ নিশ্চিত")
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

private fun paisaToInputString(paisa: Long): String {
    if (paisa <= 0L) return ""
    val whole = paisa / 100L
    val rem = paisa % 100L
    return if (rem == 0L) {
        whole.toString()
    } else {
        "$whole.${rem.toString().padStart(2, '0')}"
    }
}
