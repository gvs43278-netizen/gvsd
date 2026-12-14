package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.OwnerProfileStorage
import com.example.data.ReportExporter
import com.example.domain.Account
import com.example.domain.AccountingEngine
import com.example.domain.BalanceAddSource
import com.example.domain.BalanceWithdrawReason
import com.example.domain.BusinessConstants
import com.example.domain.LedgerTransaction
import com.example.domain.LoanRecord
import com.example.domain.LoanRepayment
import com.example.domain.MoneyUtils
import com.example.domain.TxType
import com.example.ui.screens.buildBanglaLoanReminderMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BusinessAccountingTest {

    @Test
    fun `initial 11 accounts start at zero balance`() {
        val accounts = BusinessConstants.DEFAULT_ACCOUNTS
        assertEquals(11, accounts.size)
        assertTrue(accounts.all { it.balancePaisa == 0L })

        val summary = AccountingEngine.computeDashboardSummary(accounts, emptyList())
        assertEquals(0L, summary.totalAccountBalancePaisa)
        assertEquals(0L, summary.totalCapitalPaisa)
        assertEquals(0L, summary.netProfitLossPaisa)
        assertEquals(0L, summary.totalLoanReceivablePaisa)
        assertEquals(0L, summary.totalLoanPayablePaisa)
    }

    @Test
    fun `owner identity constants match requirement`() {
        assertEquals("ashrafmahmudsany2@gmail.com", BusinessConstants.OWNER_EMAIL)
        assertEquals("yRuPuAgCe2V2Y8avgK9U8n4sTgj1", BusinessConstants.LEGACY_SUPER_ADMIN_UID)
    }

    @Test
    fun `internal transfer and capital movements do not affect net profit`() {
        val accounts = BusinessConstants.DEFAULT_ACCOUNTS.map {
            when (it.id) {
                BusinessConstants.ACC_CASH -> it.copy(balancePaisa = 1_000_000L) // 10,000 BDT
                BusinessConstants.ACC_BKASH_1 -> it.copy(balancePaisa = 500_000L) // 5,000 BDT
                else -> it
            }
        }
        val now = System.currentTimeMillis()
        val txs = listOf(
            LedgerTransaction(
                id = "t1",
                type = TxType.BALANCE_ADD,
                subType = BalanceAddSource.CAPITAL,
                title = "Capital Add",
                receiveAccountId = BusinessConstants.ACC_CASH,
                receiveAmountPaisa = 1_000_000L,
                capitalDeltaPaisa = 1_000_000L,
                businessDateMillis = now
            ),
            LedgerTransaction(
                id = "t2",
                type = TxType.BALANCE_WITHDRAW,
                subType = BalanceWithdrawReason.CAPITAL_WITHDRAWAL,
                title = "Capital Withdraw",
                payAccountId = BusinessConstants.ACC_CASH,
                payAmountPaisa = 300_000L,
                capitalDeltaPaisa = -300_000L,
                businessDateMillis = now
            ),
            LedgerTransaction(
                id = "t3",
                type = TxType.INTERNAL_TRANSFER,
                title = "Internal Transfer",
                receiveAccountId = BusinessConstants.ACC_BKASH_1,
                receiveAmountPaisa = 200_000L,
                payAccountId = BusinessConstants.ACC_CASH,
                payAmountPaisa = 200_000L,
                businessDateMillis = now
            )
        )

        val summary = AccountingEngine.computeDashboardSummary(accounts, txs, nowMillis = now)
        assertEquals(1_000_000L, summary.cashBalancePaisa)
        assertEquals(500_000L, summary.totalBkashBalancePaisa)
        assertEquals(1_500_000L, summary.totalAccountBalancePaisa)
        assertEquals(700_000L, summary.totalCapitalPaisa)
        assertEquals(0L, summary.totalCommissionIncomePaisa)
        assertEquals(0L, summary.totalExpensePaisa)
        assertEquals(0L, summary.netProfitLossPaisa)
    }

    @Test
    fun `partner per-transaction commission charge is zero on individual sends and receives`() {
        val samad = BusinessConstants.DEFAULT_PARTNERS.first { it.id == BusinessConstants.PARTNER_SAMAD }
        val jahir = BusinessConstants.DEFAULT_PARTNERS.first { it.id == BusinessConstants.PARTNER_JAHIR }
        val ariful = BusinessConstants.DEFAULT_PARTNERS.first { it.id == BusinessConstants.PARTNER_ARIFUL }

        val bKashAcc = BusinessConstants.DEFAULT_ACCOUNTS.first { it.id == BusinessConstants.ACC_BKASH_1 }
        val cashAcc = BusinessConstants.DEFAULT_ACCOUNTS.first { it.id == BusinessConstants.ACC_CASH }

        // Neither sending nor receiving charges commission on individual entries
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(samad, bKashAcc, 1_000_000L, isSendingToPartner = true)
        )
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(jahir, bKashAcc, 1_000_000L, isSendingToPartner = true)
        )
        val legacySamad = samad.copy(commissionPerThousandPaisa = 500L, bKashOnlyCommission = true, canCustomizeCommission = false)
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(legacySamad, bKashAcc, 1_000_000L, isSendingToPartner = true)
        )
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(samad, cashAcc, 1_000_000L, isSendingToPartner = true)
        )
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(ariful, bKashAcc, 1_000_000L, isSendingToPartner = true)
        )
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(samad, cashAcc, 1_000_000L, isSendingToPartner = false)
        )
        assertEquals(
            0L,
            AccountingEngine.calculatePartnerCommissionExpense(ariful, bKashAcc, 1_000_000L, isSendingToPartner = false)
        )
    }

    @Test
    fun `loan receivable and payable totals update cleanly without affecting net profit`() {
        val now = System.currentTimeMillis()
        val receivableActive = LoanRecord(
            id = "l1",
            direction = "RECEIVABLE",
            personName = "Rahim",
            accountId = BusinessConstants.ACC_CASH,
            principalPaisa = 500_000L, // 5,000 BDT
            paidPrincipalPaisa = 0L,
            startDateMillis = now,
            dueDateMillis = now + 86_400_000L,
            status = "ACTIVE"
        )
        val payablePartial = LoanRecord(
            id = "l2",
            direction = "PAYABLE",
            personName = "Karim",
            accountId = BusinessConstants.ACC_UCB_BANK,
            principalPaisa = 800_000L, // 8,000 BDT
            paidPrincipalPaisa = 300_000L, // 3,000 BDT repaid
            startDateMillis = now,
            dueDateMillis = now + 86_400_000L,
            status = "PARTIAL"
        )
        val loanDisburseTx = LedgerTransaction(
            id = "tx_loan_1",
            type = TxType.LOAN_DISBURSE,
            subType = "RECEIVABLE",
            title = "ধার প্রদান: Rahim",
            payAccountId = BusinessConstants.ACC_CASH,
            payAmountPaisa = 500_000L,
            businessDateMillis = now
        )

        val summaryActive = AccountingEngine.computeDashboardSummary(
            accounts = BusinessConstants.DEFAULT_ACCOUNTS,
            transactions = listOf(loanDisburseTx),
            nowMillis = now,
            loans = listOf(receivableActive, payablePartial)
        )
        assertEquals(500_000L, summaryActive.totalLoanReceivablePaisa)
        assertEquals(500_000L, summaryActive.totalLoanPayablePaisa)
        assertEquals(0L, summaryActive.netProfitLossPaisa)
        assertEquals(0L, summaryActive.totalExpensePaisa)

        // One-tap full settlement clears remaining receivable/payable
        val settledLoans = listOf(
            receivableActive.copy(paidPrincipalPaisa = 500_000L, status = "PAID"),
            payablePartial.copy(paidPrincipalPaisa = 800_000L, status = "PAID")
        )
        val summarySettled = AccountingEngine.computeDashboardSummary(
            accounts = BusinessConstants.DEFAULT_ACCOUNTS,
            transactions = listOf(loanDisburseTx),
            nowMillis = now,
            loans = settledLoans
        )
        assertEquals(0L, summarySettled.totalLoanReceivablePaisa)
        assertEquals(0L, summarySettled.totalLoanPayablePaisa)
        assertEquals(0L, summarySettled.netProfitLossPaisa)
    }

    @Test
    fun `mobile recharge source accounts contain exact 9 allowed accounts`() {
        val expected = listOf(
            BusinessConstants.ACC_EASY_RECHARGE,
            BusinessConstants.ACC_BKASH_1,
            BusinessConstants.ACC_BKASH_2,
            BusinessConstants.ACC_BKASH_3,
            BusinessConstants.ACC_BKASH_4,
            BusinessConstants.ACC_BKASH_5,
            BusinessConstants.ACC_NAGAD,
            BusinessConstants.ACC_UPAY,
            BusinessConstants.ACC_ROCKET
        )
        assertEquals(expected, BusinessConstants.RECHARGE_SOURCE_ACCOUNT_IDS)
        assertFalse(BusinessConstants.ACC_CASH in BusinessConstants.RECHARGE_SOURCE_ACCOUNT_IDS)
        assertFalse(BusinessConstants.ACC_UCB_BANK in BusinessConstants.RECHARGE_SOURCE_ACCOUNT_IDS)
    }

    @Test
    fun `backup json builder and strict validator reject malformed and accept valid data`() {
        val validJson = BackupRestoreManager.buildBackupJson(
            accounts = BusinessConstants.DEFAULT_ACCOUNTS,
            partners = BusinessConstants.DEFAULT_PARTNERS,
            transactions = emptyList(),
            loans = emptyList(),
            employees = emptyList()
        )
        val parsed = BackupRestoreManager.validateAndParseBackupJson(validJson)
        assertTrue(parsed.isSuccess)
        assertEquals(11, parsed.getOrThrow().accounts.size)

        // Malformed JSON rejected
        assertTrue(BackupRestoreManager.validateAndParseBackupJson("{bad json").isFailure)

        // Wrong app tag rejected
        assertTrue(
            BackupRestoreManager.validateAndParseBackupJson(
                """{"app":"OtherApp","schemaVersion":1,"accounts":[],"partners":[],"transactions":[],"loans":[]}"""
            ).isFailure
        )
    }

    @Test
    fun `duplicate key builder normalizes externalTxId and currency parser supports Bengali digits`() {
        assertEquals("ext_CUSTOMER_TX_ABC123", AccountingEngine.buildDuplicateKey(TxType.CUSTOMER_TX, " abc123 ", "id1"))
        assertEquals(150_50L, MoneyUtils.parseBdtToPaisa("১৫০.৫০"))
        assertEquals("৳১,৫০০", MoneyUtils.formatBdt(150_000L))
        assertEquals("৳••••", MoneyUtils.maskOrFormatBdt(150_000L, masked = true))
        assertEquals("৳১,৫০০", MoneyUtils.maskOrFormatBdt(150_000L, masked = false))
    }

    @Test
    fun `loan reminder message and due date calculation work properly`() {
        val now = 1_700_000_000_000L
        val dueInTwoDays = now + 2L * 86_400_000L
        assertEquals(2L, MoneyUtils.daysBetweenStartOfDays(now, dueInTwoDays))
        val loan = LoanRecord(
            id = "loan_r1",
            direction = "RECEIVABLE",
            personName = "করিম",
            accountId = BusinessConstants.ACC_CASH,
            principalPaisa = 250_000L,
            startDateMillis = now,
            dueDateMillis = dueInTwoDays,
            status = "ACTIVE"
        )
        val reminder = buildBanglaLoanReminderMessage(loan)
        assertTrue(reminder.contains("করিম"))
        assertTrue(reminder.contains("৳২,৫০০"))
    }

    @Test
    fun `ledger formatting helpers and cancelled loan exclusion work cleanly`() {
        assertEquals("৳১৫,০০০.০০", MoneyUtils.formatBdtFixedDecimals(1_500_000L))
        assertEquals("৳১,২৩৪.৫০", MoneyUtils.formatBdtFixedDecimals(123_450L))
        assertEquals("বিকাশ", MoneyUtils.methodLabelBn("BKASH"))
        assertEquals("নগদ", MoneyUtils.methodLabelBn("NAGAD"))
        assertEquals("ক্যাশ", MoneyUtils.methodLabelBn("CASH"))
        assertEquals("উপায়", MoneyUtils.methodLabelBn("UPAY"))
        assertEquals("ব্যাংক", MoneyUtils.methodLabelBn("BANK"))

        val cancelledLoan = LoanRecord(
            id = "loan_cancelled",
            direction = "RECEIVABLE",
            personName = "বাদ দেওয়া",
            accountId = BusinessConstants.ACC_CASH,
            principalPaisa = 900_000L,
            startDateMillis = 1_700_000_000_000L,
            dueDateMillis = 1_700_100_000_000L,
            status = "CANCELLED"
        )
        assertFalse(cancelledLoan.isOverdue(nowMillis = 1_800_000_000_000L))
        val summary = AccountingEngine.computeDashboardSummary(
            accounts = BusinessConstants.DEFAULT_ACCOUNTS,
            transactions = emptyList(),
            loans = listOf(cancelledLoan)
        )
        assertEquals(0L, summary.totalLoanReceivablePaisa)
    }

    @Test
    fun `app lock salted sha256 pin verification and clear work cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        OwnerProfileStorage.clearAppLock(ctx)
        assertFalse(OwnerProfileStorage.isAppLockEnabled(ctx))

        OwnerProfileStorage.setAppPinAndEnable(ctx, "2580", biometricEnabled = true)
        assertTrue(OwnerProfileStorage.isAppLockEnabled(ctx))
        assertTrue(OwnerProfileStorage.verifyAppPin(ctx, "2580"))
        assertFalse(OwnerProfileStorage.verifyAppPin(ctx, "0000"))

        OwnerProfileStorage.clearAppLock(ctx)
        assertFalse(OwnerProfileStorage.isAppLockEnabled(ctx))
        assertFalse(OwnerProfileStorage.verifyAppPin(ctx, "2580"))
    }

    @Test
    fun `partner photo storage generates deterministic unique files per partner`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val samadFile = OwnerProfileStorage.getPartnerPhotoFile(ctx, BusinessConstants.PARTNER_SAMAD)
        val jahirFile = OwnerProfileStorage.getPartnerPhotoFile(ctx, BusinessConstants.PARTNER_JAHIR)
        val arifulFile = OwnerProfileStorage.getPartnerPhotoFile(ctx, BusinessConstants.PARTNER_ARIFUL)

        assertTrue(samadFile.name.startsWith("partner_"))
        assertTrue(samadFile.name.endsWith(".jpg"))
        assertEquals(samadFile.absolutePath, OwnerProfileStorage.getPartnerPhotoFile(ctx, "  SAMAD_BHAI ").absolutePath)
        assertFalse(samadFile.absolutePath == jahirFile.absolutePath)
        assertFalse(jahirFile.absolutePath == arifulFile.absolutePath)
    }

    @Test
    fun `receipt builders produce formatted data for partner, loan, repayment, and general transactions`() {
        val accountMap = BusinessConstants.DEFAULT_ACCOUNTS.associateBy { it.id }
        val now = 1_700_000_000_000L

        val partnerTx = LedgerTransaction(
            id = "tx_partner_123",
            type = TxType.PARTNER_SEND,
            title = "পার্টনার প্রেরণ: Samad Bhai",
            partyName = "Samad Bhai",
            payAccountId = BusinessConstants.ACC_BKASH_1,
            payAmountPaisa = 1_500_000L,
            externalTxId = "BKS998877",
            note = "দোকান হিসাব",
            businessDateMillis = now
        )
        val partnerReceipt = ReportExporter.buildReceiptFromTransaction(partnerTx, accountMap)
        assertEquals("RECEIPT", partnerReceipt.headerTag)
        assertEquals("Samad Bhai", partnerReceipt.partyName)
        assertEquals("৳১৫,০০০.০০", partnerReceipt.amountFormatted)
        assertEquals("BKS998877", partnerReceipt.referenceId)
        assertEquals("PAID", partnerReceipt.stampText)
        assertEquals("দোকান হিসাব", partnerReceipt.note)

        val loan = LoanRecord(
            id = "loan_987654",
            direction = "RECEIVABLE",
            personName = "রহিম মিয়া",
            phone = "01700000000",
            accountId = BusinessConstants.ACC_CASH,
            principalPaisa = 500_000L,
            interestPaisa = 0L,
            paidPrincipalPaisa = 200_000L,
            startDateMillis = now,
            dueDateMillis = now + 86_400_000L,
            status = "PARTIAL",
            note = "জরুরি ধার"
        )
        val loanReceipt = ReportExporter.buildReceiptFromLoan(loan, accountMap)
        assertEquals("রহিম মিয়া", loanReceipt.partyName)
        assertEquals("৳৫,০০০.০০", loanReceipt.amountFormatted)
        assertEquals("RECORDED", loanReceipt.stampText)

        val rep = LoanRepayment(
            id = "rep_112233",
            loanId = loan.id,
            principalPaidPaisa = 200_000L,
            interestPaidPaisa = 0L,
            accountId = BusinessConstants.ACC_NAGAD,
            repaymentDateMillis = now,
            note = "প্রথম কিস্তি",
            txId = "tx_rep_1"
        )
        val repReceipt = ReportExporter.buildReceiptFromRepayment(loan, rep, accountMap)
        assertEquals("৳২,০০০.০০", repReceipt.amountFormatted)
        assertEquals("PAID", repReceipt.stampText)
        assertTrue(repReceipt.paymentMethodLabel.contains("Nagad"))

        val openingTx = LedgerTransaction(
            id = "open_1",
            type = TxType.PARTNER_SEND,
            subType = "OPENING_BALANCE",
            title = "পূর্বের জের (ক্যারি-ফরওয়ার্ড): Samad Bhai",
            partyName = "Samad Bhai",
            payAccountId = "",
            payAmountPaisa = 9_573_000L,
            partnerId = BusinessConstants.PARTNER_SAMAD,
            businessDateMillis = now
        )
        val openingReceipt = ReportExporter.buildReceiptFromTransaction(openingTx, accountMap)
        assertEquals("Samad Bhai", openingReceipt.partyName)
        assertEquals("৳৯৫,৭৩০.০০", openingReceipt.amountFormatted)
        assertTrue(openingReceipt.paymentMethodLabel.contains("পূর্বের জের"))

        val settleCommTx = LedgerTransaction(
            id = "comm_settle_1",
            type = TxType.CUSTOMER_TX,
            subType = "PARTNER_SETTLEMENT_COMMISSION",
            title = "পার্টনার নিষ্পত্তি কমিশন - Samad Bhai",
            partyName = "Samad Bhai",
            commissionExpensePaisa = 50_000L,
            businessDateMillis = now
        )
        val commReceipt = ReportExporter.buildReceiptFromTransaction(settleCommTx, accountMap)
        assertEquals("৳৫০০.০০", commReceipt.amountFormatted)
        assertEquals("পার্টনার", commReceipt.partyLabel)
    }

    @Test
    fun `single mode clearing commission calculates 5 per 1000 on matched turnover and carries forward remaining balance`() {
        val accounts = BusinessConstants.DEFAULT_ACCOUNTS
        val samad = BusinessConstants.DEFAULT_PARTNERS.first { it.id == BusinessConstants.PARTNER_SAMAD }
        val now = 1_700_000_000_000L

        // Default clearing calculation: 5 BDT per 1,000 BDT (0.5%)
        assertEquals(50_000L, AccountingEngine.calculatePartnerClearingCommission(10_000_000L))
        assertEquals(47_865L, AccountingEngine.calculatePartnerClearingCommission(9_573_000L))

        // Cycle 1: Send 195,730 BDT and Receive 100,000 BDT (0 per-tx commission)
        val cycle1Txs = listOf(
            LedgerTransaction(
                id = "c1_send",
                type = TxType.PARTNER_SEND,
                partnerId = samad.id,
                payAccountId = BusinessConstants.ACC_BKASH_1,
                payAmountPaisa = 19_573_000L,
                commissionExpensePaisa = 0L,
                businessDateMillis = now
            ),
            LedgerTransaction(
                id = "c1_recv",
                type = TxType.PARTNER_RECEIVE,
                partnerId = samad.id,
                receiveAccountId = BusinessConstants.ACC_CASH,
                receiveAmountPaisa = 10_000_000L,
                commissionExpensePaisa = 0L,
                businessDateMillis = now + 1000L
            )
        )
        val m1 = AccountingEngine.computePartnerCycleMetrics(samad, cycle1Txs, accounts)
        assertEquals(19_573_000L, m1.totalGivenPaisa)
        assertEquals(10_000_000L, m1.totalReceivedPaisa)
        assertEquals(10_000_000L, m1.matchedTurnoverPaisa)
        assertEquals(50_000L, m1.partnerCommissionPaisa) // 500 BDT on matched 100,000 BDT
        assertEquals(9_573_000L, m1.netBalancePaisa)
        assertEquals(9_573_000L, m1.unsettledBalancePaisa)

        // Cycle 2: Carried-forward OPENING_BALANCE of 95,730 BDT starts with 0 matched & 0 commission
        val carryOpenTx = LedgerTransaction(
            id = "c2_open",
            type = TxType.PARTNER_SEND,
            subType = "OPENING_BALANCE",
            partnerId = samad.id,
            payAccountId = "",
            payAmountPaisa = m1.unsettledBalancePaisa,
            commissionExpensePaisa = 0L,
            businessDateMillis = now + 2000L
        )
        val m2Start = AccountingEngine.computePartnerCycleMetrics(samad, listOf(carryOpenTx), accounts)
        assertEquals(9_573_000L, m2Start.openingCarryForwardPaisa)
        assertEquals(0L, m2Start.matchedTurnoverPaisa)
        assertEquals(0L, m2Start.partnerCommissionPaisa)
        assertEquals(9_573_000L, m2Start.unsettledBalancePaisa)

        // Partner later repays the carried-forward 95,730 BDT -> matched turnover & commission apply cleanly
        val cycle2Settled = listOf(
            carryOpenTx,
            LedgerTransaction(
                id = "c2_recv",
                type = TxType.PARTNER_RECEIVE,
                partnerId = samad.id,
                receiveAccountId = BusinessConstants.ACC_CASH,
                receiveAmountPaisa = 9_573_000L,
                commissionExpensePaisa = 0L,
                businessDateMillis = now + 3000L
            )
        )
        val m2End = AccountingEngine.computePartnerCycleMetrics(samad, cycle2Settled, accounts)
        assertEquals(9_573_000L, m2End.matchedTurnoverPaisa)
        assertEquals(47_865L, m2End.partnerCommissionPaisa) // 478.65 BDT on 95,730 BDT
        assertEquals(0L, m2End.unsettledBalancePaisa)
        assertEquals(0L, m2End.netBalancePaisa)
    }

    @Test
    fun `commissionAccountId persists across receipt generation and backup json roundtrip with custom accounts`() {
        val customAccount = Account(
            id = "custom_dutch_bangla",
            name = "Dutch-Bangla",
            category = "BANK",
            lastFourDigits = "1122",
            balancePaisa = 250_000L,
            sortOrder = 51
        )
        val accounts = BusinessConstants.DEFAULT_ACCOUNTS + customAccount
        val accountMap = accounts.associateBy { it.id }

        val txWithCommTarget = LedgerTransaction(
            id = "tx_comm_target_1",
            type = TxType.CUSTOMER_TX,
            title = "গ্রাহক: করিম",
            partyName = "করিম",
            receiveAccountId = BusinessConstants.ACC_BKASH_1,
            receiveAmountPaisa = 100_000L,
            payAccountId = BusinessConstants.ACC_CASH,
            payAmountPaisa = 100_000L,
            commissionIncomePaisa = 2_000L,
            commissionAccountId = customAccount.id,
            businessDateMillis = 1_700_000_000_000L
        )

        val receipt = ReportExporter.buildReceiptFromTransaction(txWithCommTarget, accountMap)
        assertTrue(
            receipt.extraLines.any { (k, v) ->
                k == "কমিশন জমা অ্যাকাউন্ট" && v.contains("Dutch-Bangla")
            }
        )

        val backupJson = BackupRestoreManager.buildBackupJson(
            accounts = accounts,
            partners = BusinessConstants.DEFAULT_PARTNERS,
            transactions = listOf(txWithCommTarget),
            loans = emptyList(),
            employees = emptyList()
        )
        val parsed = BackupRestoreManager.validateAndParseBackupJson(backupJson).getOrThrow()
        assertEquals(12, parsed.accounts.size)
        assertEquals(customAccount.id, parsed.transactions.first().commissionAccountId)
    }
}
