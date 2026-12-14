package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppLockGuard
import com.example.data.ReportExporter
import com.example.data.TransactionReceiptData
import com.example.domain.Account
import com.example.domain.MoneyUtils
import com.example.domain.PartnerSettlementSnapshot
import com.example.domain.TxType

@Composable
fun TransactionReceiptDialog(
    receipt: TransactionReceiptData,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current

    val savePngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportExporter.writeReceiptImage(receipt, out, isJpeg = false)
                }
                onNotify("রিসিট ইমেজ (PNG) সফলভাবে সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                onNotify("ইমেজ সংরক্ষণ করা যায়নি: ${e.localizedMessage}")
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportExporter.writeReceiptPdf(receipt, out)
                }
                onNotify("রিসিট PDF সফলভাবে সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                onNotify("PDF সংরক্ষণ করা যায়নি: ${e.localizedMessage}")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("transaction_receipt_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "গ্রাহক ও পার্টনার রিসিট",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("receipt_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "বন্ধ করুন")
                    }
                }

                // Utility Payment Style Paper Receipt Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("receipt_paper_card"),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Branding Header (Sides) + Centered RECEIPT
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0F172A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "BMP",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column {
                                    Text(
                                        text = receipt.businessName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "রিসিট নং: ${receipt.receiptNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            PaymentMethodBadge(
                                category = receipt.methodCategory,
                                label = MoneyUtils.methodLabelBn(receipt.methodCategory)
                            )
                        }

                        Text(
                            text = receipt.headerTag,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 3.sp
                            ),
                            color = Color(0xFF0F172A)
                        )

                        ReceiptDashedDivider()

                        // Highlighted Amount Block
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = receipt.transactionTypeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF475569),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = receipt.amountFormatted,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (receipt.isCancelled) Color(0xFFB91C1C) else Color(0xFF065F46)
                            )
                        }

                        ReceiptDashedDivider()

                        // Two-Column Aligned Details
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReceiptRow(receipt.partyLabel, receipt.partyName)
                            if (receipt.phone.isNotBlank()) {
                                ReceiptRow("মোবাইল নম্বর", receipt.phone)
                            }
                            ReceiptRow("লেনদেনের ধরন", receipt.transactionTypeLabel)
                            ReceiptRow("তারিখ ও সময়", receipt.dateTimeText)
                            ReceiptRow("রেফারেন্স / TrxID", receipt.referenceId)
                            ReceiptRow("মাধ্যম / অ্যাকাউন্ট", receipt.paymentMethodLabel)
                            receipt.extraLines.forEach { (label, value) ->
                                ReceiptRow(label, value)
                            }
                            if (receipt.note.isNotBlank()) {
                                ReceiptRow("মন্তব্য", receipt.note)
                            }
                        }

                        ReceiptDashedDivider()

                        // Footer Note + Circular Stamp Badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = receipt.footerNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = "ধন্যবাদ • আবার আসবেন",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF475569)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            ReceiptCircularStamp(
                                text = receipt.stampText,
                                isCancelled = receipt.isCancelled
                            )
                        }
                    }
                }

                // Share & Download Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            ReportExporter.shareReceiptImage(context, receipt)
                                .onFailure { onNotify("ইমেজ শেয়ার করা যায়নি: ${it.localizedMessage}") }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_share_image_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46))
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ইমেজ শেয়ার")
                    }
                    OutlinedButton(
                        onClick = {
                            ReportExporter.shareReceiptPdf(context, receipt)
                                .onFailure { onNotify("PDF শেয়ার করা যায়নি: ${it.localizedMessage}") }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_share_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF শেয়ার")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            AppLockGuard.suppressNextLock()
                            savePngLauncher.launch("${receipt.receiptNumber}.png")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_save_png_btn")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("সেভ PNG")
                    }
                    OutlinedButton(
                        onClick = {
                            AppLockGuard.suppressNextLock()
                            savePdfLauncher.launch("${receipt.receiptNumber}.pdf")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_save_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("সেভ PDF")
                    }
                }

                OutlinedButton(
                    onClick = { ReportExporter.printReceipt(context, receipt) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("receipt_print_btn")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("প্রিন্ট রিসিট")
                }
            }
        }
    }
}

@Composable
private fun ReceiptDashedDivider() {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawLine(
            color = Color(0xFFCBD5E1),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF64748B),
            modifier = Modifier.weight(0.42f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun ReceiptCircularStamp(
    text: String,
    isCancelled: Boolean
) {
    val stampColor = when {
        isCancelled -> Color(0xFFDC2626)
        text == "PAID" -> Color(0xFF059669)
        else -> Color(0xFF3730A3)
    }
    Box(
        modifier = Modifier
            .size(64.dp)
            .rotate(-12f)
            .border(2.dp, stampColor, CircleShape)
            .padding(4.dp)
            .border(1.dp, stampColor.copy(alpha = 0.75f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = stampColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                fontSize = if (text.length > 6) 8.sp else 10.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
fun PartnerSettlementReceiptDialog(
    snapshot: PartnerSettlementSnapshot,
    accountMap: Map<String, Account>,
    generatedPdfFileName: String? = null,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val m = snapshot.metrics
    val netDirectionLabel = when {
        m.netBalancePaisa > 0L -> "পার্টনারের কাছে পাওনা"
        m.netBalancePaisa < 0L -> "পার্টনারকে দেনা"
        else -> "হিসাব সমান"
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportExporter.writePartnerSettlementPdf(snapshot, accountMap, out)
                }
                onNotify("নিষ্পত্তি রিসিপ্ট PDF সফলভাবে সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                onNotify("PDF সংরক্ষণ করা যায়নি: ${e.localizedMessage}")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("partner_settlement_receipt_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "হিসাব নিষ্পত্তি রিসিপ্ট",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settlement_receipt_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "বন্ধ করুন")
                    }
                }

                // White Paper Settlement Receipt Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0F172A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "BMP",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Business Manager Pro",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = "নং: ${snapshot.receiptId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            PaymentMethodBadge(category = "BKASH", label = "নিষ্পত্তি")
                        }

                        Text(
                            text = "SETTLEMENT RECEIPT",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 2.sp
                            ),
                            color = Color(0xFF0F172A)
                        )

                        ReceiptDashedDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReceiptRow("পার্টনার", snapshot.partnerName)
                            ReceiptRow("নিষ্পত্তির সময়", MoneyUtils.formatDateTimeBn(snapshot.settledAtMillis))
                            ReceiptRow("মোট ক্লিয়ার্ড লেনদেন", "${MoneyUtils.toBengaliDigits(snapshot.transactions.size.toString())}টি")
                        }

                        ReceiptDashedDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReceiptRow("মোট টাকা দিলাম (আসল)", MoneyUtils.formatBdtFixedDecimals(m.totalGivenPaisa))
                            ReceiptRow("মোট গ্রহণ করলাম (আসল)", MoneyUtils.formatBdtFixedDecimals(m.totalReceivedPaisa))
                            ReceiptRow("নিষ্পত্তিকৃত টার্নওভার (Matched)", MoneyUtils.formatBdtFixedDecimals(m.matchedTurnoverPaisa))
                            ReceiptRow("একক কমিশন (৫৳/১০০০৳ • ০.৫%)", MoneyUtils.formatBdtFixedDecimals(m.partnerCommissionPaisa))
                            ReceiptRow(
                                "ক্যারি-ফরওয়ার্ড বাকি (কমিশন ছাড়া)",
                                if (m.unsettledBalancePaisa == 0L) "${MoneyUtils.formatBdtFixedDecimals(0L)} (হিসাব সমান • কমিশন ছাড়া)"
                                else "${MoneyUtils.formatBdtFixedDecimals(m.unsettledBalancePaisa)} ($netDirectionLabel)"
                            )
                        }

                        ReceiptDashedDivider()

                        Text(
                            text = "ক্লিয়ারকৃত লেনদেনের তালিকা",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )

                        if (snapshot.transactions.isEmpty()) {
                            Text(
                                text = "কোনো পুরোনো লেনদেন ছিল না।",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                snapshot.transactions.forEachIndexed { idx, tx ->
                                    val isOut = tx.type == TxType.PARTNER_SEND
                                    val isOpening = tx.subType == "OPENING_BALANCE"
                                    val accId = if (isOut) tx.payAccountId else tx.receiveAccountId
                                    val methodLabel = if (isOpening) "পূর্বের জের" else MoneyUtils.methodLabelBn(accountMap[accId]?.category ?: "CASH")
                                    val amt = if (isOut) tx.payAmountPaisa else tx.receiveAmountPaisa
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (idx % 2 == 0) Color(0xFFF8FAFC) else Color.White,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${MoneyUtils.formatDateDmy(tx.businessDateMillis)} • $methodLabel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF475569)
                                            )
                                            Text(
                                                text = if (isOpening) "পূর্বের জের" else if (isOut) "টাকা দিলাম" else "গ্রহণ করলাম",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = MoneyUtils.formatBdtFixedDecimals(amt),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOut) Color(0xFFB91C1C) else Color(0xFF047857)
                                        )
                                    }
                                }
                            }
                        }

                        ReceiptDashedDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (m.unsettledBalancePaisa > 0L) {
                                        "নিষ্পত্তি সম্পন্ন • ${MoneyUtils.formatBdtFixedDecimals(m.unsettledBalancePaisa)} বাকি কমিশন ছাড়া ক্যারি-ফরওয়ার্ড হয়েছে"
                                    } else {
                                        "পার্টনার হিসাব ক্লিয়ার ও রিসেট সম্পন্ন (ব্যালেন্স ও কমিশন ৳০ করা হয়েছে)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF475569),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "ইলেকট্রনিক নিষ্পত্তি রিসিপ্ট • Business Manager Pro",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            ReceiptCircularStamp(text = "SETTLED", isCancelled = false)
                        }
                    }
                }

                if (!generatedPdfFileName.isNullOrBlank()) {
                    Text(
                        text = "স্বয়ংক্রিয় PDF রিসিপ্ট প্রস্তুত ($generatedPdfFileName) — নিচে সেভ বা শেয়ার করুন।",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF065F46),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Export Actions: PDF সেভ & শেয়ার PDF (+ Print)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            AppLockGuard.suppressNextLock()
                            savePdfLauncher.launch("settlement_${snapshot.partnerId}_${snapshot.receiptId}.pdf")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settlement_save_pdf_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46))
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF সেভ")
                    }
                    OutlinedButton(
                        onClick = {
                            ReportExporter.sharePartnerSettlementPdf(context, snapshot, accountMap)
                                .onFailure { onNotify("PDF শেয়ার করা যায়নি: ${it.localizedMessage}") }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settlement_share_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("শেয়ার PDF")
                    }
                }

                OutlinedButton(
                    onClick = { ReportExporter.printPartnerSettlement(context, snapshot, accountMap) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settlement_print_btn")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("প্রিন্ট নিষ্পত্তি রিসিপ্ট")
                }
            }
        }
    }
}
