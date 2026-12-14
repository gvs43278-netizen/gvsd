package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.Account
import com.example.domain.AccountingEngine
import com.example.domain.AuditLog
import com.example.domain.BalanceAddSource
import com.example.domain.BusinessConstants
import com.example.domain.EmployeeAccess
import com.example.domain.LedgerTransaction
import com.example.domain.LoanRecord
import com.example.domain.LoanRepayment
import com.example.domain.OwnerConfig
import com.example.domain.Partner
import com.example.domain.PartnerSettlementSnapshot
import com.example.domain.PendingTransaction
import com.example.domain.SafetyBackupRecord
import com.example.domain.TxDraft
import com.example.domain.TxType
import com.example.domain.UserRoleState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

class BusinessRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("লগইন ছাড়া Firestore অ্যাক্সেস করা যাবে না।")
    }

    private fun requireUserEmail(): String {
        return auth.currentUser?.email?.lowercase(Locale.ENGLISH)?.trim()
            ?: throw IllegalStateException("ব্যবহারকারীর ইমেইল পাওয়া যায়নি।")
    }

    /**
     * Strictly verifies Firebase Auth UID & email against /app_config/owner and /employee_access/{email}.
     * NEVER guesses or auto-grants Owner access if UID does not match /app_config/owner.ownerUid.
     */
    suspend fun resolveUserRole(): UserRoleState {
        val user = auth.currentUser ?: return UserRoleState.Unauthorized("", "", "সাইন ইন করা নেই")
        val uid = user.uid
        val email = (user.email ?: "").lowercase(Locale.ENGLISH).trim()
        val emailVerified = user.isEmailVerified

        if (!emailVerified || email.isBlank()) {
            return UserRoleState.Unauthorized(uid, email, "যাচাইকৃত Google ইমেইল পাওয়া যায়নি।")
        }

        if (email == BusinessConstants.OWNER_EMAIL) {
            return try {
                val snap = db.collection("app_config").document("owner").get().await()
                if (!snap.exists()) {
                    UserRoleState.OwnerNeedsUidVerification(
                        currentUid = uid,
                        email = email,
                        storedOwnerUid = BusinessConstants.LEGACY_SUPER_ADMIN_UID
                    )
                } else {
                    val config = snap.toObject(OwnerConfig::class.java)
                    if (config != null && config.ownerUid == uid && config.ownerEmail == BusinessConstants.OWNER_EMAIL) {
                        ensureBusinessDefaultsSeeded(uid)
                        UserRoleState.VerifiedOwner(uid = uid, email = email)
                    } else {
                        UserRoleState.OwnerNeedsUidVerification(
                            currentUid = uid,
                            email = email,
                            storedOwnerUid = config?.ownerUid ?: BusinessConstants.LEGACY_SUPER_ADMIN_UID
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "app_config/owner")
                UserRoleState.Unauthorized(uid, email, toBengaliFirestoreMessage(e))
            }
        }

        return try {
            val empSnap = db.collection("employee_access").document(email).get().await()
            if (empSnap.exists()) {
                val emp = empSnap.toObject(EmployeeAccess::class.java)
                if (emp != null && emp.active) {
                    UserRoleState.ActiveEmployee(uid = uid, email = email, name = emp.name.ifBlank { email })
                } else {
                    UserRoleState.Unauthorized(uid, email, "আপনার কর্মচারী অ্যাকাউন্টটি বর্তমানে নিষ্ক্রিয় আছে।")
                }
            } else {
                UserRoleState.Unauthorized(
                    uid = uid,
                    email = email,
                    reason = "এই Gmail ($email) এখনও Owner কর্তৃক অনুমোদিত নয়।"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "employee_access/$email")
            UserRoleState.Unauthorized(uid, email, toBengaliFirestoreMessage(e))
        }
    }

    /**
     * Safely binds verified Owner's real Firebase Auth UID into /app_config/owner,
     * initializes all 11 accounts at ৳0 and 3 partners if missing, and writes an Audit Log.
     */
    suspend fun verifyAndBindOwnerUid(): Result<Unit> {
        val docPath = "app_config/owner"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            require(email == BusinessConstants.OWNER_EMAIL && auth.currentUser?.isEmailVerified == true) {
                "শুধুমাত্র যাচাইকৃত Owner Gmail (${BusinessConstants.OWNER_EMAIL}) UID আপডেট করতে পারবেন।"
            }

            val payload = mapOf(
                "ownerEmail" to BusinessConstants.OWNER_EMAIL,
                "ownerUid" to uid,
                "legacySuperAdminUid" to BusinessConstants.LEGACY_SUPER_ADMIN_UID,
                "uidVerified" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_config").document("owner").set(payload).await()
            ensureBusinessDefaultsSeeded(uid)
            writeAuditLog(
                action = "OWNER_UID_VERIFIED",
                actorUid = uid,
                actorEmail = email,
                targetId = "owner",
                summary = "Owner UID নিরাপদভাবে যাচাই ও আপডেট করা হয়েছে: $uid"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Seeds all 11 accounts (initial balance ৳0) and 3 partners only if they do not exist yet.
     * Never overwrites existing balances or creates demo transactions.
     */
    private suspend fun ensureBusinessDefaultsSeeded(ownerUid: String) {
        val existingAccounts = db.collection("accounts").get().await()
        val existingAccIds = existingAccounts.documents.map { it.id }.toSet()

        val existingPartners = db.collection("partners").get().await()
        val existingPartnerIds = existingPartners.documents.map { it.id }.toSet()

        val missingAccounts = BusinessConstants.DEFAULT_ACCOUNTS.filter { it.id !in existingAccIds }
        val missingPartners = BusinessConstants.DEFAULT_PARTNERS.filter { it.id !in existingPartnerIds }

        if (missingAccounts.isEmpty() && missingPartners.isEmpty()) return

        val batch = db.batch()
        for (acc in missingAccounts) {
            val ref = db.collection("accounts").document(acc.id)
            batch.set(
                ref,
                mapOf(
                    "name" to acc.name,
                    "category" to acc.category,
                    "lastFourDigits" to acc.lastFourDigits,
                    "balancePaisa" to 0L,
                    "sortOrder" to acc.sortOrder,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        for (partner in missingPartners) {
            val ref = db.collection("partners").document(partner.id)
            batch.set(
                ref,
                mapOf(
                    "name" to partner.name,
                    "commissionPerThousandPaisa" to partner.commissionPerThousandPaisa,
                    "bKashOnlyCommission" to partner.bKashOnlyCommission,
                    "canCustomizeCommission" to partner.canCustomizeCommission,
                    "totalSentPaisa" to 0L,
                    "totalReceivedPaisa" to 0L,
                    "totalCommissionExpensePaisa" to 0L,
                    "balancePaisa" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    // --- REALTIME SNAPSHOT FLOWS ---

    fun observeAccounts(): Flow<List<Account>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("accounts")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(Account::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "accounts", uid); throw error }
        )
    }

    fun observePartners(): Flow<List<Partner>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("partners")
                .snapshots()
                .map { snap -> snap.toObjects(Partner::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "partners", uid); throw error }
        )
    }

    fun observeTransactions(): Flow<List<LedgerTransaction>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("transactions")
                .orderBy("businessDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(LedgerTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "transactions", uid); throw error }
        )
    }

    fun observeAllPendingTransactions(): Flow<List<PendingTransaction>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("pending_transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PendingTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.businessDateMillis }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "pending_transactions", uid); throw error }
        )
    }

    fun observeMyPendingTransactions(): Flow<List<PendingTransaction>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("pending_transactions")
                .whereEqualTo("submittedByUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PendingTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.businessDateMillis }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "pending_transactions", uid); throw error }
        )
    }

    fun observeLoans(): Flow<List<LoanRecord>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("loans")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LoanRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.startDateMillis }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "loans", uid); throw error }
        )
    }

    fun observeLoanRepayments(loanId: String): Flow<List<LoanRepayment>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("loans").document(loanId).collection("repayments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LoanRepayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.repaymentDateMillis }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "loans/$loanId/repayments", uid); throw error }
        )
    }

    fun observeEmployees(): Flow<List<EmployeeAccess>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("employee_access")
                .snapshots()
                .map { snap -> snap.toObjects(EmployeeAccess::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "employee_access", uid); throw error }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("audit_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "audit_logs", uid); throw error }
        )
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }

    // --- ATOMIC OWNER DIRECT TRANSACTION ---

    suspend fun executeOwnerDirectTransaction(
        draft: TxDraft,
        submitterName: String
    ): Result<String> {
        val path = "transactions"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val newTxId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val dedupKey = AccountingEngine.buildDuplicateKey(draft.type, draft.externalTxId, draft.idempotencyKey)

            db.runTransaction { transaction ->
                // 1. ALL READS FIRST
                val keyRef = db.collection("transaction_keys").document(dedupKey)
                if (transaction.get(keyRef).exists()) {
                    throw IllegalStateException("ডুপ্লিকেট লেনদেন প্রতিরোধ করা হয়েছে! এই Transaction ID বা অনুরোধ ইতিমধ্যে ব্যবহৃত হয়েছে।")
                }

                val commAccId = if (draft.commissionIncomePaisa > 0L) draft.commissionAccountId else ""
                val accountIds = listOf(draft.receiveAccountId, draft.payAccountId, commAccId)
                    .filter { it.isNotBlank() }
                    .distinct()

                val accSnaps = accountIds.associateWith { id ->
                    transaction.get(db.collection("accounts").document(id))
                }
                accSnaps.forEach { (id, snap) ->
                    if (!snap.exists()) {
                        throw IllegalStateException("অ্যাকাউন্ট ($id) পাওয়া যায়নি।")
                    }
                }

                val samePrincipalAccount = draft.receiveAccountId.isNotBlank() && draft.receiveAccountId == draft.payAccountId
                if (samePrincipalAccount && draft.type == TxType.INTERNAL_TRANSFER) {
                    throw IllegalStateException("প্রেরক ও প্রাপক অ্যাকাউন্ট একই হতে পারবে না।")
                }

                val accBalances = accSnaps.mapValues { (_, snap) -> snap.getLong("balancePaisa") ?: 0L }.toMutableMap()
                if (draft.payAccountId.isNotBlank() && draft.payAmountPaisa > 0L) {
                    accBalances[draft.payAccountId] = (accBalances[draft.payAccountId] ?: 0L) - draft.payAmountPaisa
                }
                if (draft.receiveAccountId.isNotBlank() && draft.receiveAmountPaisa > 0L) {
                    accBalances[draft.receiveAccountId] = (accBalances[draft.receiveAccountId] ?: 0L) + draft.receiveAmountPaisa
                }
                if (commAccId.isNotBlank() && draft.commissionIncomePaisa > 0L) {
                    accBalances[commAccId] = (accBalances[commAccId] ?: 0L) + draft.commissionIncomePaisa
                }

                accBalances.forEach { (id, newBal) ->
                    if (newBal < 0L) {
                        val name = accSnaps[id]?.getString("name") ?: id
                        throw IllegalStateException("$name অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স নেই।")
                    }
                }

                val partnerRef = if (draft.partnerId.isNotBlank()) {
                    db.collection("partners").document(draft.partnerId)
                } else null
                val partnerSnap = partnerRef?.let { transaction.get(it) }

                accBalances.forEach { (id, newBal) ->
                    val origBal = accSnaps[id]?.getLong("balancePaisa") ?: 0L
                    if (newBal != origBal) {
                        transaction.update(
                            db.collection("accounts").document(id),
                            mapOf("balancePaisa" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }

                // Partner ledger updates
                if (partnerRef != null && partnerSnap != null && partnerSnap.exists()) {
                    val sent = partnerSnap.getLong("totalSentPaisa") ?: 0L
                    val received = partnerSnap.getLong("totalReceivedPaisa") ?: 0L
                    val commExp = partnerSnap.getLong("totalCommissionExpensePaisa") ?: 0L
                    when (draft.type) {
                        TxType.PARTNER_SEND -> {
                            val nextSent = sent + draft.payAmountPaisa
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalSentPaisa" to nextSent,
                                    "balancePaisa" to (nextSent - received),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        TxType.PARTNER_RECEIVE -> {
                            val nextReceived = received + draft.receiveAmountPaisa
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalReceivedPaisa" to nextReceived,
                                    "totalCommissionExpensePaisa" to (commExp + draft.commissionExpensePaisa),
                                    "balancePaisa" to (sent - nextReceived),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                // Write duplicate-protection key
                transaction.set(
                    keyRef,
                    mapOf(
                        "key" to dedupKey,
                        "txId" to newTxId,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                // Write immutable ledger transaction
                val txRef = db.collection("transactions").document(newTxId)
                transaction.set(
                    txRef,
                    buildTransactionMap(
                        draft = draft,
                        idempotencyKey = dedupKey,
                        submittedByUid = uid,
                        submittedByName = submitterName,
                        approvedByUid = uid
                    )
                )

                // Write audit log
                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to draft.type,
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to newTxId,
                        "summary" to draft.title,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                newTxId
            }.await()

            Result.success(newTxId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- EMPLOYEE PENDING SUBMISSION ---

    suspend fun submitEmployeePendingTransaction(
        draft: TxDraft,
        submitterName: String
    ): Result<String> {
        val path = "pending_transactions"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val pendingId = "pend_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val dedupKey = AccountingEngine.buildDuplicateKey(draft.type, draft.externalTxId, draft.idempotencyKey)

            // Pre-check duplicate externalTxId key before submitting
            val keySnap = db.collection("transaction_keys").document(dedupKey).get().await()
            if (keySnap.exists()) {
                return Result.failure(
                    IllegalStateException("ডুপ্লিকেট লেনদেন প্রতিরোধ করা হয়েছে! এই Transaction ID ইতিমধ্যে অনুমোদিত লেনদেনে আছে।")
                )
            }

            val payload = mapOf(
                "status" to "PENDING",
                "type" to draft.type,
                "subType" to draft.subType,
                "title" to draft.title.take(160),
                "partyName" to draft.partyName.take(120),
                "phone" to draft.phone.take(30),
                "receiveAccountId" to draft.receiveAccountId,
                "receiveAmountPaisa" to draft.receiveAmountPaisa,
                "payAccountId" to draft.payAccountId,
                "payAmountPaisa" to draft.payAmountPaisa,
                "commissionIncomePaisa" to draft.commissionIncomePaisa,
                "commissionAccountId" to draft.commissionAccountId,
                "commissionExpensePaisa" to draft.commissionExpensePaisa,
                "expenseAmountPaisa" to draft.expenseAmountPaisa,
                "interestIncomePaisa" to draft.interestIncomePaisa,
                "interestExpensePaisa" to draft.interestExpensePaisa,
                "capitalDeltaPaisa" to draft.capitalDeltaPaisa,
                "externalTxId" to draft.externalTxId.take(100),
                "idempotencyKey" to dedupKey,
                "note" to draft.note.take(500),
                "businessDateMillis" to draft.businessDateMillis,
                "partnerId" to draft.partnerId,
                "loanId" to draft.loanId,
                "operatorName" to draft.operatorName.take(60),
                "submittedByUid" to uid,
                "submittedByEmail" to email,
                "submittedByName" to submitterName.take(120),
                "reviewedByUid" to "",
                "approvedTxId" to "",
                "rejectionReason" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("pending_transactions").document(pendingId).set(payload).await()
            writeAuditLog(
                action = "PENDING_SUBMITTED",
                actorUid = uid,
                actorEmail = email,
                targetId = pendingId,
                summary = "কর্মচারী Pending লেনদেন জমা দিয়েছেন: ${draft.title}"
            )
            Result.success(pendingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- OWNER APPROVAL / REJECTION OF PENDING TRANSACTIONS ---

    suspend fun approvePendingTransaction(pending: PendingTransaction): Result<String> {
        val path = "pending_transactions/${pending.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val newTxId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val dedupKey = AccountingEngine.buildDuplicateKey(pending.type, pending.externalTxId, pending.idempotencyKey)

            db.runTransaction { transaction ->
                val pendRef = db.collection("pending_transactions").document(pending.id)
                val pendSnap = transaction.get(pendRef)
                if (!pendSnap.exists() || pendSnap.getString("status") != "PENDING") {
                    throw IllegalStateException("এই লেনদেনটি ইতিমধ্যে অনুমোদিত বা বাতিল হয়েছে।")
                }

                val keyRef = db.collection("transaction_keys").document(dedupKey)
                if (transaction.get(keyRef).exists()) {
                    throw IllegalStateException("ডুপ্লিকেট লেনদেন প্রতিরোধ করা হয়েছে! এই Transaction ID ইতিমধ্যে ব্যবহৃত হয়েছে।")
                }

                val commAccId = if (pending.commissionIncomePaisa > 0L) pending.commissionAccountId else ""
                val accountIds = listOf(pending.receiveAccountId, pending.payAccountId, commAccId)
                    .filter { it.isNotBlank() }
                    .distinct()
                val accSnaps = accountIds.associateWith { id ->
                    transaction.get(db.collection("accounts").document(id))
                }
                accSnaps.forEach { (id, snap) ->
                    if (!snap.exists()) {
                        throw IllegalStateException("অ্যাকাউন্ট ($id) পাওয়া যায়নি।")
                    }
                }

                val partnerRef = if (pending.partnerId.isNotBlank()) {
                    db.collection("partners").document(pending.partnerId)
                } else null
                val partnerSnap = partnerRef?.let { transaction.get(it) }

                val accBalances = accSnaps.mapValues { (_, snap) -> snap.getLong("balancePaisa") ?: 0L }.toMutableMap()
                if (pending.payAccountId.isNotBlank() && pending.payAmountPaisa > 0L) {
                    accBalances[pending.payAccountId] = (accBalances[pending.payAccountId] ?: 0L) - pending.payAmountPaisa
                }
                if (pending.receiveAccountId.isNotBlank() && pending.receiveAmountPaisa > 0L) {
                    accBalances[pending.receiveAccountId] = (accBalances[pending.receiveAccountId] ?: 0L) + pending.receiveAmountPaisa
                }
                if (commAccId.isNotBlank() && pending.commissionIncomePaisa > 0L) {
                    accBalances[commAccId] = (accBalances[commAccId] ?: 0L) + pending.commissionIncomePaisa
                }

                accBalances.forEach { (id, newBal) ->
                    if (newBal < 0L) {
                        val name = accSnaps[id]?.getString("name") ?: id
                        throw IllegalStateException("$name অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স নেই।")
                    }
                }

                accBalances.forEach { (id, newBal) ->
                    val origBal = accSnaps[id]?.getLong("balancePaisa") ?: 0L
                    if (newBal != origBal) {
                        transaction.update(
                            db.collection("accounts").document(id),
                            mapOf("balancePaisa" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }

                if (partnerRef != null && partnerSnap != null && partnerSnap.exists()) {
                    val sent = partnerSnap.getLong("totalSentPaisa") ?: 0L
                    val received = partnerSnap.getLong("totalReceivedPaisa") ?: 0L
                    val commExp = partnerSnap.getLong("totalCommissionExpensePaisa") ?: 0L
                    when (pending.type) {
                        TxType.PARTNER_SEND -> {
                            val nextSent = sent + pending.payAmountPaisa
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalSentPaisa" to nextSent,
                                    "balancePaisa" to (nextSent - received),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        TxType.PARTNER_RECEIVE -> {
                            val nextReceived = received + pending.receiveAmountPaisa
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalReceivedPaisa" to nextReceived,
                                    "totalCommissionExpensePaisa" to (commExp + pending.commissionExpensePaisa),
                                    "balancePaisa" to (sent - nextReceived),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                transaction.set(
                    keyRef,
                    mapOf(
                        "key" to dedupKey,
                        "txId" to newTxId,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val draft = TxDraft(
                    type = pending.type,
                    subType = pending.subType,
                    title = pending.title,
                    partyName = pending.partyName,
                    phone = pending.phone,
                    receiveAccountId = pending.receiveAccountId,
                    receiveAmountPaisa = pending.receiveAmountPaisa,
                    payAccountId = pending.payAccountId,
                    payAmountPaisa = pending.payAmountPaisa,
                    commissionIncomePaisa = pending.commissionIncomePaisa,
                    commissionAccountId = pending.commissionAccountId,
                    commissionExpensePaisa = pending.commissionExpensePaisa,
                    expenseAmountPaisa = pending.expenseAmountPaisa,
                    interestIncomePaisa = pending.interestIncomePaisa,
                    interestExpensePaisa = pending.interestExpensePaisa,
                    capitalDeltaPaisa = pending.capitalDeltaPaisa,
                    externalTxId = pending.externalTxId,
                    idempotencyKey = dedupKey,
                    note = pending.note,
                    businessDateMillis = pending.businessDateMillis,
                    partnerId = pending.partnerId,
                    loanId = pending.loanId,
                    operatorName = pending.operatorName
                )

                transaction.set(
                    db.collection("transactions").document(newTxId),
                    buildTransactionMap(
                        draft = draft,
                        idempotencyKey = dedupKey,
                        submittedByUid = pending.submittedByUid,
                        submittedByName = pending.submittedByName,
                        approvedByUid = uid
                    )
                )

                transaction.update(
                    pendRef,
                    mapOf(
                        "status" to "APPROVED",
                        "reviewedByUid" to uid,
                        "approvedTxId" to newTxId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "TX_APPROVED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to newTxId,
                        "summary" to "Pending অনুমোদন: ${pending.title} (${pending.submittedByName})",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                newTxId
            }.await()

            Result.success(newTxId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectPendingTransaction(pendingId: String, reason: String): Result<Unit> {
        val path = "pending_transactions/$pendingId"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            db.collection("pending_transactions").document(pendingId).update(
                mapOf(
                    "status" to "REJECTED",
                    "reviewedByUid" to uid,
                    "rejectionReason" to reason.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                action = "TX_REJECTED",
                actorUid = uid,
                actorEmail = email,
                targetId = pendingId,
                summary = "Pending বাতিল: $reason"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- OWNER TRANSACTION REVERSAL & SAFE EDIT ---

    suspend fun reverseTransaction(tx: LedgerTransaction, reason: String): Result<String> {
        val path = "transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val revTxId = "rev_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            db.runTransaction { transaction ->
                val origRef = db.collection("transactions").document(tx.id)
                val origSnap = transaction.get(origRef)
                if (!origSnap.exists()) throw IllegalStateException("লেনদেন পাওয়া যায়নি।")
                if (origSnap.getBoolean("reversed") == true) {
                    throw IllegalStateException("এই লেনদেনটি ইতিমধ্যে Reversal করা হয়েছে।")
                }

                val commAccId = if (tx.commissionIncomePaisa > 0L) tx.commissionAccountId else ""
                val accountIds = listOf(tx.receiveAccountId, tx.payAccountId, commAccId)
                    .filter { it.isNotBlank() }
                    .distinct()
                val accSnaps = accountIds.associateWith { id ->
                    transaction.get(db.collection("accounts").document(id))
                }

                val partnerRef = if (tx.partnerId.isNotBlank()) db.collection("partners").document(tx.partnerId) else null
                val partnerSnap = partnerRef?.let { transaction.get(it) }

                val loanRef = if ((tx.type == TxType.LOAN_DISBURSE || tx.type == TxType.LOAN_REPAYMENT) && tx.loanId.isNotBlank()) {
                    db.collection("loans").document(tx.loanId)
                } else null
                val loanSnap = loanRef?.let { transaction.get(it) }

                val accBalances = accSnaps
                    .filter { (_, snap) -> snap.exists() }
                    .mapValues { (_, snap) -> snap.getLong("balancePaisa") ?: 0L }
                    .toMutableMap()
                if (tx.receiveAccountId.isNotBlank() && tx.receiveAmountPaisa > 0L && accBalances.containsKey(tx.receiveAccountId)) {
                    accBalances[tx.receiveAccountId] = (accBalances[tx.receiveAccountId] ?: 0L) - tx.receiveAmountPaisa
                }
                if (tx.payAccountId.isNotBlank() && tx.payAmountPaisa > 0L && accBalances.containsKey(tx.payAccountId)) {
                    accBalances[tx.payAccountId] = (accBalances[tx.payAccountId] ?: 0L) + tx.payAmountPaisa
                }
                if (commAccId.isNotBlank() && tx.commissionIncomePaisa > 0L && accBalances.containsKey(commAccId)) {
                    accBalances[commAccId] = (accBalances[commAccId] ?: 0L) - tx.commissionIncomePaisa
                }

                accBalances.forEach { (id, newBal) ->
                    val origBal = accSnaps[id]?.getLong("balancePaisa") ?: 0L
                    if (newBal != origBal) {
                        transaction.update(
                            db.collection("accounts").document(id),
                            mapOf("balancePaisa" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }

                if (partnerRef != null && partnerSnap != null && partnerSnap.exists()) {
                    val sent = partnerSnap.getLong("totalSentPaisa") ?: 0L
                    val received = partnerSnap.getLong("totalReceivedPaisa") ?: 0L
                    val commExp = partnerSnap.getLong("totalCommissionExpensePaisa") ?: 0L
                    when (tx.type) {
                        TxType.PARTNER_SEND -> {
                            val nextSent = (sent - tx.payAmountPaisa).coerceAtLeast(0L)
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalSentPaisa" to nextSent,
                                    "totalCommissionExpensePaisa" to (commExp - tx.commissionExpensePaisa).coerceAtLeast(0L),
                                    "balancePaisa" to (nextSent - received),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        TxType.PARTNER_RECEIVE -> {
                            val nextReceived = (received - tx.receiveAmountPaisa).coerceAtLeast(0L)
                            transaction.update(
                                partnerRef,
                                mapOf(
                                    "totalReceivedPaisa" to nextReceived,
                                    "totalCommissionExpensePaisa" to (commExp - tx.commissionExpensePaisa).coerceAtLeast(0L),
                                    "balancePaisa" to (sent - nextReceived),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                if (loanRef != null && loanSnap != null && loanSnap.exists()) {
                    val currentStatus = loanSnap.getString("status") ?: "ACTIVE"
                    val principalTotal = loanSnap.getLong("principalPaisa") ?: 0L
                    val interestTotal = loanSnap.getLong("interestPaisa") ?: 0L
                    val paidP = loanSnap.getLong("paidPrincipalPaisa") ?: 0L
                    val paidI = loanSnap.getLong("paidInterestPaisa") ?: 0L

                    if (tx.type == TxType.LOAN_DISBURSE && currentStatus != "CANCELLED") {
                        if (paidP > 0L || paidI > 0L) {
                            throw IllegalStateException("এই ঋণে ইতিমধ্যে কিস্তি পরিশোধ হয়েছে; আগে কিস্তির এন্ট্রি রিভার্স করুন।")
                        }
                        transaction.update(
                            loanRef,
                            mapOf(
                                "status" to "CANCELLED",
                                "note" to "${loanSnap.getString("note") ?: ""} [বাতিল: ${reason.take(80)}]".trim().take(500),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (tx.type == TxType.LOAN_REPAYMENT && currentStatus != "CANCELLED") {
                        val direction = loanSnap.getString("direction") ?: tx.subType
                        val totalRepaidInTx = if (direction == "RECEIVABLE") tx.receiveAmountPaisa else tx.payAmountPaisa
                        val interestInTx = if (direction == "RECEIVABLE") tx.interestIncomePaisa else tx.interestExpensePaisa
                        val principalInTx = (totalRepaidInTx - interestInTx).coerceAtLeast(0L)
                        val newPaidP = (paidP - principalInTx).coerceAtLeast(0L)
                        val newPaidI = (paidI - interestInTx).coerceAtLeast(0L)
                        val newStatus = when {
                            newPaidP == 0L && newPaidI == 0L -> "ACTIVE"
                            newPaidP >= principalTotal && newPaidI >= interestTotal -> "PAID"
                            else -> "PARTIAL"
                        }
                        transaction.update(
                            loanRef,
                            mapOf(
                                "paidPrincipalPaisa" to newPaidP,
                                "paidInterestPaisa" to newPaidI,
                                "status" to newStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                transaction.update(
                    origRef,
                    mapOf(
                        "reversed" to true,
                        "reversedByTxId" to revTxId,
                        "reversalReason" to reason.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val revPayload = mapOf(
                    "type" to TxType.REVERSAL,
                    "subType" to tx.type,
                    "title" to "রিভার্সাল: ${tx.title}".take(160),
                    "partyName" to tx.partyName,
                    "phone" to tx.phone,
                    "receiveAccountId" to tx.payAccountId,
                    "receiveAmountPaisa" to tx.payAmountPaisa,
                    "payAccountId" to tx.receiveAccountId,
                    "payAmountPaisa" to tx.receiveAmountPaisa,
                    "commissionIncomePaisa" to 0L,
                    "commissionAccountId" to tx.commissionAccountId,
                    "commissionExpensePaisa" to 0L,
                    "expenseAmountPaisa" to 0L,
                    "interestIncomePaisa" to 0L,
                    "interestExpensePaisa" to 0L,
                    "capitalDeltaPaisa" to (-tx.capitalDeltaPaisa),
                    "externalTxId" to "",
                    "idempotencyKey" to "rev_${tx.id}",
                    "note" to reason.take(500),
                    "businessDateMillis" to System.currentTimeMillis(),
                    "partnerId" to tx.partnerId,
                    "loanId" to tx.loanId,
                    "operatorName" to tx.operatorName,
                    "submittedByUid" to uid,
                    "submittedByName" to "Owner",
                    "approvedByUid" to uid,
                    "reversed" to false,
                    "reversedByTxId" to "",
                    "reversalOfTxId" to tx.id,
                    "reversalReason" to reason.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.set(db.collection("transactions").document(revTxId), revPayload)

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "TX_REVERSED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to tx.id,
                        "summary" to "লেনদেন রিভার্সাল (${tx.title}): $reason",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                revTxId
            }.await()

            Result.success(revTxId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun editTransaction(
        oldTx: LedgerTransaction,
        newDraft: TxDraft,
        reason: String
    ): Result<String> {
        val path = "transactions/${oldTx.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            require(!oldTx.reversed && oldTx.type != TxType.REVERSAL) {
                "রিভার্সাল করা বা বাতিল লেনদেন সম্পাদনা করা যাবে না।"
            }
            require(oldTx.type != TxType.LOAN_DISBURSE && oldTx.type != TxType.LOAN_REPAYMENT) {
                "লোন বা কিস্তির হিসাব লোন লেজার থেকে সম্পাদনা বা বাতিল করুন।"
            }
            if (newDraft.type == TxType.INTERNAL_TRANSFER &&
                newDraft.receiveAccountId.isNotBlank() &&
                newDraft.receiveAccountId == newDraft.payAccountId
            ) {
                return Result.failure(IllegalStateException("প্রেরক ও প্রাপক অ্যাকাউন্ট একই হতে পারবে না।"))
            }

            val newTxId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val cleanExtNew = newDraft.externalTxId.trim()
            val cleanExtOld = oldTx.externalTxId.trim()
            val needsNewExtKey = cleanExtNew.isNotEmpty() && !cleanExtNew.equals(cleanExtOld, ignoreCase = true)
            val newKeyDocId = if (needsNewExtKey) {
                AccountingEngine.buildDuplicateKey(newDraft.type, cleanExtNew, newTxId)
            } else {
                "edit_$newTxId"
            }

            db.runTransaction { transaction ->
                // 1. ALL READS FIRST
                val origRef = db.collection("transactions").document(oldTx.id)
                val origSnap = transaction.get(origRef)
                if (!origSnap.exists()) throw IllegalStateException("মূল লেনদেন পাওয়া যায়নি।")
                if (origSnap.getBoolean("reversed") == true) {
                    throw IllegalStateException("এই লেনদেনটি ইতিমধ্যে বাতিল বা সম্পাদিত হয়েছে।")
                }

                val newKeyRef = db.collection("transaction_keys").document(newKeyDocId)
                if (needsNewExtKey && transaction.get(newKeyRef).exists()) {
                    throw IllegalStateException("ডুপ্লিকেট Transaction ID! এই ID ইতিমধ্যে অন্য লেনদেনে ব্যবহৃত হয়েছে।")
                }

                val oldCommAccId = if (oldTx.commissionIncomePaisa > 0L) oldTx.commissionAccountId else ""
                val newCommAccId = if (newDraft.commissionIncomePaisa > 0L) newDraft.commissionAccountId else ""
                val accountIds = listOf(
                    oldTx.receiveAccountId,
                    oldTx.payAccountId,
                    oldCommAccId,
                    newDraft.receiveAccountId,
                    newDraft.payAccountId,
                    newCommAccId
                ).filter { it.isNotBlank() }.distinct()

                val accSnaps = accountIds.associateWith { id ->
                    transaction.get(db.collection("accounts").document(id))
                }
                accSnaps.forEach { (id, snap) ->
                    if (!snap.exists()) throw IllegalStateException("অ্যাকাউন্ট ($id) পাওয়া যায়নি।")
                }

                val partnerIds = listOf(oldTx.partnerId, newDraft.partnerId)
                    .filter { it.isNotBlank() }
                    .distinct()
                val partnerSnaps = partnerIds.associateWith { id ->
                    transaction.get(db.collection("partners").document(id))
                }

                // 2. COMPUTE EXACT NET ACCOUNT BALANCES
                val accBalances = accSnaps.mapValues { (_, snap) -> snap.getLong("balancePaisa") ?: 0L }.toMutableMap()
                if (oldTx.receiveAccountId.isNotBlank() && oldTx.receiveAmountPaisa > 0L) {
                    accBalances[oldTx.receiveAccountId] = (accBalances[oldTx.receiveAccountId] ?: 0L) - oldTx.receiveAmountPaisa
                }
                if (oldTx.payAccountId.isNotBlank() && oldTx.payAmountPaisa > 0L) {
                    accBalances[oldTx.payAccountId] = (accBalances[oldTx.payAccountId] ?: 0L) + oldTx.payAmountPaisa
                }
                if (oldCommAccId.isNotBlank() && oldTx.commissionIncomePaisa > 0L) {
                    accBalances[oldCommAccId] = (accBalances[oldCommAccId] ?: 0L) - oldTx.commissionIncomePaisa
                }
                if (newDraft.payAccountId.isNotBlank() && newDraft.payAmountPaisa > 0L) {
                    accBalances[newDraft.payAccountId] = (accBalances[newDraft.payAccountId] ?: 0L) - newDraft.payAmountPaisa
                }
                if (newDraft.receiveAccountId.isNotBlank() && newDraft.receiveAmountPaisa > 0L) {
                    accBalances[newDraft.receiveAccountId] = (accBalances[newDraft.receiveAccountId] ?: 0L) + newDraft.receiveAmountPaisa
                }
                if (newCommAccId.isNotBlank() && newDraft.commissionIncomePaisa > 0L) {
                    accBalances[newCommAccId] = (accBalances[newCommAccId] ?: 0L) + newDraft.commissionIncomePaisa
                }

                accBalances.forEach { (id, finalBal) ->
                    if (finalBal < 0L) {
                        val accName = accSnaps[id]?.getString("name") ?: id
                        throw IllegalStateException("$accName অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স থাকবে না, তাই সংশোধন সম্ভব নয়।")
                    }
                }

                // 3. COMPUTE PARTNER BALANCES
                val partnerStats = mutableMapOf<String, LongArray>()
                partnerSnaps.forEach { (id, snap) ->
                    if (snap.exists()) {
                        partnerStats[id] = longArrayOf(
                            snap.getLong("totalSentPaisa") ?: 0L,
                            snap.getLong("totalReceivedPaisa") ?: 0L,
                            snap.getLong("totalCommissionExpensePaisa") ?: 0L
                        )
                    }
                }
                if (oldTx.partnerId.isNotBlank()) {
                    partnerStats[oldTx.partnerId]?.let { st ->
                        if (oldTx.type == TxType.PARTNER_SEND) {
                            st[0] -= oldTx.payAmountPaisa
                            st[2] -= oldTx.commissionExpensePaisa
                        } else if (oldTx.type == TxType.PARTNER_RECEIVE) {
                            st[1] -= oldTx.receiveAmountPaisa
                            st[2] -= oldTx.commissionExpensePaisa
                        }
                    }
                }
                if (newDraft.partnerId.isNotBlank()) {
                    partnerStats[newDraft.partnerId]?.let { st ->
                        if (newDraft.type == TxType.PARTNER_SEND) {
                            st[0] += newDraft.payAmountPaisa
                            st[2] += newDraft.commissionExpensePaisa
                        } else if (newDraft.type == TxType.PARTNER_RECEIVE) {
                            st[1] += newDraft.receiveAmountPaisa
                            st[2] += newDraft.commissionExpensePaisa
                        }
                    }
                }

                // 4. ALL WRITES AFTER ALL READS
                accBalances.forEach { (id, finalBal) ->
                    val origBal = accSnaps[id]?.getLong("balancePaisa") ?: 0L
                    if (finalBal != origBal) {
                        transaction.update(
                            db.collection("accounts").document(id),
                            mapOf("balancePaisa" to finalBal, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }

                partnerStats.forEach { (id, st) ->
                    val nextSent = st[0].coerceAtLeast(0L)
                    val nextReceived = st[1].coerceAtLeast(0L)
                    transaction.update(
                        db.collection("partners").document(id),
                        mapOf(
                            "totalSentPaisa" to nextSent,
                            "totalReceivedPaisa" to nextReceived,
                            "totalCommissionExpensePaisa" to st[2].coerceAtLeast(0L),
                            "balancePaisa" to (nextSent - nextReceived),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (needsNewExtKey) {
                    transaction.set(
                        newKeyRef,
                        mapOf(
                            "key" to newKeyDocId,
                            "txId" to newTxId,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val editReasonText = "সম্পাদনা (Safe Edit): ${reason.ifBlank { "সংশোধিত এন্ট্রি" }}".take(300)
                transaction.update(
                    origRef,
                    mapOf(
                        "reversed" to true,
                        "reversedByTxId" to newTxId,
                        "reversalReason" to editReasonText,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("transactions").document(newTxId),
                    buildTransactionMap(
                        draft = newDraft,
                        idempotencyKey = newKeyDocId,
                        submittedByUid = oldTx.submittedByUid.ifBlank { uid },
                        submittedByName = oldTx.submittedByName.ifBlank { "Owner" },
                        approvedByUid = uid
                    )
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "TX_EDITED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to newTxId,
                        "summary" to "নিরাপদ সম্পাদনা (${oldTx.title} → ${newDraft.title}): ${reason.ifBlank { "সংশোধন" }}",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                newTxId
            }.await()

            Result.success(newTxId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LOANS & REPAYMENTS ---

    suspend fun createLoan(
        direction: String,
        personName: String,
        phone: String,
        accountId: String,
        principalPaisa: Long,
        interestPaisa: Long,
        startDateMillis: Long,
        dueDateMillis: Long,
        note: String
    ): Result<String> {
        val path = "loans"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val loanId = "loan_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val dedupKey = "req_$loanId"

            db.runTransaction { transaction ->
                val accRef = db.collection("accounts").document(accountId)
                val accSnap = transaction.get(accRef)
                if (!accSnap.exists()) throw IllegalStateException("অ্যাকাউন্ট পাওয়া যায়নি।")

                val currentBal = accSnap.getLong("balancePaisa") ?: 0L
                val nextBal = if (direction == "PAYABLE") {
                    currentBal + principalPaisa
                } else {
                    val after = currentBal - principalPaisa
                    if (after < 0L) throw IllegalStateException("ধার দেওয়ার জন্য পর্যাপ্ত ব্যালেন্স নেই।")
                    after
                }

                transaction.update(accRef, mapOf("balancePaisa" to nextBal, "updatedAt" to FieldValue.serverTimestamp()))

                transaction.set(
                    db.collection("loans").document(loanId),
                    mapOf(
                        "direction" to direction,
                        "personName" to personName.take(120),
                        "phone" to phone.take(30),
                        "accountId" to accountId,
                        "principalPaisa" to principalPaisa,
                        "interestPaisa" to interestPaisa,
                        "paidPrincipalPaisa" to 0L,
                        "paidInterestPaisa" to 0L,
                        "startDateMillis" to startDateMillis,
                        "dueDateMillis" to dueDateMillis,
                        "status" to "ACTIVE",
                        "note" to note.take(500),
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val title = if (direction == "PAYABLE") "ধার গ্রহণ: $personName" else "ধার প্রদান: $personName"
                val draft = TxDraft(
                    type = TxType.LOAN_DISBURSE,
                    subType = direction,
                    title = title,
                    partyName = personName,
                    phone = phone,
                    receiveAccountId = if (direction == "PAYABLE") accountId else "",
                    receiveAmountPaisa = if (direction == "PAYABLE") principalPaisa else 0L,
                    payAccountId = if (direction == "RECEIVABLE") accountId else "",
                    payAmountPaisa = if (direction == "RECEIVABLE") principalPaisa else 0L,
                    note = note,
                    businessDateMillis = startDateMillis,
                    loanId = loanId
                )

                transaction.set(
                    db.collection("transactions").document(txId),
                    buildTransactionMap(draft, dedupKey, uid, "Owner", uid)
                )

                transaction.set(
                    db.collection("transaction_keys").document(dedupKey),
                    mapOf("key" to dedupKey, "txId" to txId, "createdByUid" to uid, "createdAt" to FieldValue.serverTimestamp())
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "LOAN_CREATED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to loanId,
                        "summary" to title,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                loanId
            }.await()

            Result.success(loanId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun editLoan(
        loan: LoanRecord,
        personName: String,
        phone: String,
        accountId: String,
        principalPaisa: Long,
        interestPaisa: Long,
        startDateMillis: Long,
        dueDateMillis: Long,
        note: String
    ): Result<Unit> {
        val path = "loans/${loan.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            require(loan.status != "CANCELLED") { "বাতিল করা লোন সম্পাদনা করা যাবে না।" }
            require(personName.isNotBlank() && principalPaisa > 0L) { "ব্যক্তির নাম ও সঠিক মূল টাকা দিন।" }

            db.runTransaction { transaction ->
                val loanRef = db.collection("loans").document(loan.id)
                val loanSnap = transaction.get(loanRef)
                if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ড পাওয়া যায়নি।")
                if (loanSnap.getString("status") == "CANCELLED") {
                    throw IllegalStateException("বাতিল করা লোন সম্পাদনা করা যাবে না।")
                }

                val oldAccId = loanSnap.getString("accountId") ?: loan.accountId
                val oldPrincipal = loanSnap.getLong("principalPaisa") ?: loan.principalPaisa
                val paidP = loanSnap.getLong("paidPrincipalPaisa") ?: loan.paidPrincipalPaisa
                val paidI = loanSnap.getLong("paidInterestPaisa") ?: loan.paidInterestPaisa
                val direction = loanSnap.getString("direction") ?: loan.direction

                if (principalPaisa < paidP || interestPaisa < paidI) {
                    throw IllegalStateException("নতুন পরিমাণ ইতিমধ্যে পরিশোধিত টাকার চেয়ে কম হতে পারবে না।")
                }

                val accIds = listOf(oldAccId, accountId).filter { it.isNotBlank() }.distinct()
                val accSnaps = accIds.associateWith { id ->
                    transaction.get(db.collection("accounts").document(id))
                }
                accSnaps.forEach { (id, snap) ->
                    if (!snap.exists()) throw IllegalStateException("অ্যাকাউন্ট ($id) পাওয়া যায়নি।")
                }

                val balances = accSnaps.mapValues { (_, snap) -> snap.getLong("balancePaisa") ?: 0L }.toMutableMap()
                if (oldAccId.isNotBlank()) {
                    val cur = balances[oldAccId] ?: 0L
                    balances[oldAccId] = if (direction == "PAYABLE") cur - oldPrincipal else cur + oldPrincipal
                }
                if (accountId.isNotBlank()) {
                    val cur = balances[accountId] ?: 0L
                    balances[accountId] = if (direction == "PAYABLE") cur + principalPaisa else cur - principalPaisa
                }

                balances.forEach { (id, bal) ->
                    if (bal < 0L) {
                        val accName = accSnaps[id]?.getString("name") ?: id
                        throw IllegalStateException("$accName অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স না থাকায় লোন পরিবর্তন সম্ভব নয়।")
                    }
                }

                val newStatus = when {
                    paidP >= principalPaisa && paidI >= interestPaisa -> "PAID"
                    paidP > 0L || paidI > 0L -> "PARTIAL"
                    else -> "ACTIVE"
                }

                balances.forEach { (id, bal) ->
                    val orig = accSnaps[id]?.getLong("balancePaisa") ?: 0L
                    if (bal != orig) {
                        transaction.update(
                            db.collection("accounts").document(id),
                            mapOf("balancePaisa" to bal, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }

                transaction.update(
                    loanRef,
                    mapOf(
                        "personName" to personName.trim().take(120),
                        "phone" to phone.trim().take(30),
                        "accountId" to accountId,
                        "principalPaisa" to principalPaisa,
                        "interestPaisa" to interestPaisa,
                        "startDateMillis" to startDateMillis,
                        "dueDateMillis" to dueDateMillis,
                        "status" to newStatus,
                        "note" to note.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "LOAN_EDITED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to loan.id,
                        "summary" to "লোন সংশোধন: $personName (${principalPaisa / 100.0} টাকা)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelLoan(loan: LoanRecord, reason: String): Result<Unit> {
        val path = "loans/${loan.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            require(loan.status != "CANCELLED") { "এই লোনটি ইতিমধ্যে বাতিল করা হয়েছে।" }

            db.runTransaction { transaction ->
                val loanRef = db.collection("loans").document(loan.id)
                val loanSnap = transaction.get(loanRef)
                if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ড পাওয়া যায়নি।")
                if (loanSnap.getString("status") == "CANCELLED") {
                    throw IllegalStateException("এই লোনটি ইতিমধ্যে বাতিল করা হয়েছে।")
                }

                val paidP = loanSnap.getLong("paidPrincipalPaisa") ?: 0L
                val paidI = loanSnap.getLong("paidInterestPaisa") ?: 0L
                if (paidP > 0L || paidI > 0L) {
                    throw IllegalStateException("এই ঋণে ইতিমধ্যে কিস্তি পরিশোধ হয়েছে; আগে ইতিহাস থেকে কিস্তির লেনদেন রিভার্স করুন।")
                }

                val accId = loanSnap.getString("accountId") ?: loan.accountId
                val principal = loanSnap.getLong("principalPaisa") ?: loan.principalPaisa
                val direction = loanSnap.getString("direction") ?: loan.direction

                val accRef = db.collection("accounts").document(accId)
                val accSnap = transaction.get(accRef)
                if (!accSnap.exists()) throw IllegalStateException("অ্যাকাউন্ট পাওয়া যায়নি।")

                val curBal = accSnap.getLong("balancePaisa") ?: 0L
                val restoredBal = if (direction == "PAYABLE") curBal - principal else curBal + principal
                if (restoredBal < 0L) {
                    val accName = accSnap.getString("name") ?: accId
                    throw IllegalStateException("$accName অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স না থাকায় ধার বাতিল করা যাচ্ছে না।")
                }

                transaction.update(
                    accRef,
                    mapOf("balancePaisa" to restoredBal, "updatedAt" to FieldValue.serverTimestamp())
                )

                val existingNote = loanSnap.getString("note") ?: ""
                val cancelReason = reason.trim().ifBlank { "Owner কর্তৃক বাতিল" }
                val updatedNote = if (existingNote.isBlank()) {
                    "[বাতিল: $cancelReason]"
                } else {
                    "$existingNote | [বাতিল: $cancelReason]"
                }.take(500)

                transaction.update(
                    loanRef,
                    mapOf(
                        "status" to "CANCELLED",
                        "note" to updatedNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "LOAN_CANCELLED",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to loan.id,
                        "summary" to "লোন বাতিল (${loan.personName}): $cancelReason",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordLoanRepayment(
        loan: LoanRecord,
        principalPayPaisa: Long,
        interestPayPaisa: Long,
        accountId: String,
        repaymentDateMillis: Long,
        note: String
    ): Result<Unit> {
        val path = "loans/${loan.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val repId = "rep_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val dedupKey = "req_$repId"

            db.runTransaction { transaction ->
                val loanRef = db.collection("loans").document(loan.id)
                val loanSnap = transaction.get(loanRef)
                if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ড পাওয়া যায়নি।")

                val accRef = db.collection("accounts").document(accountId)
                val accSnap = transaction.get(accRef)
                if (!accSnap.exists()) throw IllegalStateException("অ্যাকাউন্ট পাওয়া যায়নি।")

                val principalTotal = loanSnap.getLong("principalPaisa") ?: 0L
                val interestTotal = loanSnap.getLong("interestPaisa") ?: 0L
                val paidP = loanSnap.getLong("paidPrincipalPaisa") ?: 0L
                val paidI = loanSnap.getLong("paidInterestPaisa") ?: 0L

                val newPaidP = paidP + principalPayPaisa
                val newPaidI = paidI + interestPayPaisa
                if (newPaidP > principalTotal || newPaidI > interestTotal) {
                    throw IllegalStateException("পরিশোধের পরিমাণ বাকি আসল বা সুদের চেয়ে বেশি হতে পারবে না।")
                }

                val totalOutOrIn = principalPayPaisa + interestPayPaisa
                val curBal = accSnap.getLong("balancePaisa") ?: 0L
                val nextBal = if (loan.direction == "PAYABLE") {
                    val after = curBal - totalOutOrIn
                    if (after < 0L) throw IllegalStateException("ঋণ পরিশোধের জন্য পর্যাপ্ত ব্যালেন্স নেই।")
                    after
                } else {
                    curBal + totalOutOrIn
                }

                val newStatus = if (newPaidP >= principalTotal && newPaidI >= interestTotal) "PAID" else "PARTIAL"

                transaction.update(accRef, mapOf("balancePaisa" to nextBal, "updatedAt" to FieldValue.serverTimestamp()))
                transaction.update(
                    loanRef,
                    mapOf(
                        "paidPrincipalPaisa" to newPaidP,
                        "paidInterestPaisa" to newPaidI,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    loanRef.collection("repayments").document(repId),
                    mapOf(
                        "loanId" to loan.id,
                        "principalPaidPaisa" to principalPayPaisa,
                        "interestPaidPaisa" to interestPayPaisa,
                        "accountId" to accountId,
                        "repaymentDateMillis" to repaymentDateMillis,
                        "note" to note.take(300),
                        "txId" to txId,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val title = if (loan.direction == "PAYABLE") "ঋণ পরিশোধ: ${loan.personName}" else "পাওনা আদায়: ${loan.personName}"
                val draft = TxDraft(
                    type = TxType.LOAN_REPAYMENT,
                    subType = loan.direction,
                    title = title,
                    partyName = loan.personName,
                    phone = loan.phone,
                    receiveAccountId = if (loan.direction == "RECEIVABLE") accountId else "",
                    receiveAmountPaisa = if (loan.direction == "RECEIVABLE") totalOutOrIn else 0L,
                    payAccountId = if (loan.direction == "PAYABLE") accountId else "",
                    payAmountPaisa = if (loan.direction == "PAYABLE") totalOutOrIn else 0L,
                    interestIncomePaisa = if (loan.direction == "RECEIVABLE") interestPayPaisa else 0L,
                    interestExpensePaisa = if (loan.direction == "PAYABLE") interestPayPaisa else 0L,
                    note = note,
                    businessDateMillis = repaymentDateMillis,
                    loanId = loan.id
                )

                transaction.set(
                    db.collection("transactions").document(txId),
                    buildTransactionMap(draft, dedupKey, uid, "Owner", uid)
                )
                transaction.set(
                    db.collection("transaction_keys").document(dedupKey),
                    mapOf("key" to dedupKey, "txId" to txId, "createdByUid" to uid, "createdAt" to FieldValue.serverTimestamp())
                )

                val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                transaction.set(
                    db.collection("audit_logs").document(auditId),
                    mapOf(
                        "action" to "LOAN_REPAYMENT",
                        "actorUid" to uid,
                        "actorEmail" to email,
                        "targetId" to loan.id,
                        "summary" to title,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PARTNER COMMISSION SETTINGS ---

    suspend fun updatePartnerCommissionRate(partnerId: String, perThousandPaisa: Long): Result<Unit> {
        val path = "partners/$partnerId"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            db.collection("partners").document(partnerId).update(
                mapOf(
                    "commissionPerThousandPaisa" to perThousandPaisa.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                action = "PARTNER_COMMISSION_UPDATED",
                actorUid = uid,
                actorEmail = email,
                targetId = partnerId,
                summary = "পার্টনার ($partnerId) কমিশন রেট আপডেট: প্রতি হাজারে ${perThousandPaisa / 100.0} টাকা"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Clears old transactions for a partner, carries forward any unsettled principal balance
     * (without commission) as a single OPENING_BALANCE entry, resets commissions to 0,
     * and records the single-mode settlement commission on Matched/Settled turnover.
     */
    suspend fun clearAndResetPartnerAccount(
        partner: Partner,
        snapshot: PartnerSettlementSnapshot
    ): Result<PartnerSettlementSnapshot> {
        val path = "partners/${partner.id}"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()

            val oldDocs = db.collection("transactions")
                .whereEqualTo("partnerId", partner.id)
                .get()
                .await()
                .documents

            // Delete excess docs in chunks of 400 if history exceeds single batch limit
            val preDeleteDocs = if (oldDocs.size > 450) oldDocs.dropLast(400) else emptyList()
            val finalDeleteDocs = if (oldDocs.size > 450) oldDocs.takeLast(400) else oldDocs

            preDeleteDocs.chunked(400).forEach { chunk ->
                val chunkBatch = db.batch()
                chunk.forEach { doc -> chunkBatch.delete(doc.reference) }
                chunkBatch.commit().await()
            }

            val batch = db.batch()
            finalDeleteDocs.forEach { doc -> batch.delete(doc.reference) }

            val net = snapshot.metrics.netBalancePaisa
            val unsettled = snapshot.metrics.unsettledBalancePaisa
            val newSent = if (net > 0L) unsettled else 0L
            val newReceived = if (net < 0L) unsettled else 0L

            batch.update(
                db.collection("partners").document(partner.id),
                mapOf(
                    "totalSentPaisa" to newSent,
                    "totalReceivedPaisa" to newReceived,
                    "totalCommissionExpensePaisa" to 0L,
                    "balancePaisa" to net,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (unsettled > 0L) {
                val carryTxId = "tx_open_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val carryKey = "open_${partner.id}_${snapshot.settledAtMillis}"
                val isReceivable = net > 0L
                val carryDraft = TxDraft(
                    type = if (isReceivable) TxType.PARTNER_SEND else TxType.PARTNER_RECEIVE,
                    subType = "OPENING_BALANCE",
                    title = "পূর্বের জের (ক্যারি-ফরওয়ার্ড): ${partner.name}",
                    partyName = partner.name,
                    receiveAccountId = "",
                    receiveAmountPaisa = if (!isReceivable) unsettled else 0L,
                    payAccountId = "",
                    payAmountPaisa = if (isReceivable) unsettled else 0L,
                    commissionExpensePaisa = 0L,
                    commissionIncomePaisa = 0L,
                    idempotencyKey = carryKey,
                    note = "নিষ্পত্তি (${snapshot.receiptId}) পরবর্তী ক্যারি-ফরওয়ার্ড বাকি (কমিশন ছাড়া)",
                    businessDateMillis = snapshot.settledAtMillis,
                    partnerId = partner.id
                )
                batch.set(
                    db.collection("transactions").document(carryTxId),
                    buildTransactionMap(carryDraft, carryKey, uid, "Owner", uid)
                )
            }

            if (snapshot.metrics.partnerCommissionPaisa > 0L) {
                val commTxId = "tx_pcomm_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val commKey = "pcomm_${partner.id}_${snapshot.settledAtMillis}"
                val commDraft = TxDraft(
                    type = TxType.CUSTOMER_TX,
                    subType = "PARTNER_SETTLEMENT_COMMISSION",
                    title = "পার্টনার নিষ্পত্তি কমিশন - ${partner.name}",
                    partyName = partner.name,
                    receiveAccountId = "",
                    receiveAmountPaisa = 0L,
                    payAccountId = "",
                    payAmountPaisa = 0L,
                    commissionExpensePaisa = snapshot.metrics.partnerCommissionPaisa,
                    commissionIncomePaisa = 0L,
                    idempotencyKey = commKey,
                    note = "নিষ্পত্তি রিসিপ্ট (${snapshot.receiptId}) • নিষ্পত্তিকৃত টার্নওভার: ${snapshot.metrics.matchedTurnoverPaisa / 100.0} টাকা",
                    businessDateMillis = snapshot.settledAtMillis,
                    partnerId = ""
                )
                batch.set(
                    db.collection("transactions").document(commTxId),
                    buildTransactionMap(commDraft, commKey, uid, "Owner", uid)
                )
            }

            val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            batch.set(
                db.collection("audit_logs").document(auditId),
                mapOf(
                    "action" to "PARTNER_SETTLED_RESET",
                    "actorUid" to uid,
                    "actorEmail" to email,
                    "targetId" to partner.id,
                    "summary" to "${partner.name} হিসাব ক্লিয়ার ও রিসেট (${snapshot.receiptId}): নিষ্পত্তিকৃত ${snapshot.metrics.matchedTurnoverPaisa / 100.0}৳, কমিশন ${snapshot.metrics.partnerCommissionPaisa / 100.0}৳, ক্যারি-ফরওয়ার্ড ${unsettled / 100.0}৳",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- EMPLOYEE MANAGEMENT ---

    suspend fun addEmployee(name: String, rawEmail: String): Result<Unit> {
        val emailClean = rawEmail.lowercase(Locale.ENGLISH).trim()
        val path = "employee_access/$emailClean"
        return try {
            val uid = requireUserId()
            val ownerEmail = requireUserEmail()
            require(emailClean != BusinessConstants.OWNER_EMAIL) { "Owner ইমেইলকে কর্মচারী হিসেবে যোগ করা যাবে না।" }
            require(emailClean.contains("@") && emailClean.contains(".")) { "সঠিক Gmail ঠিকানা লিখুন।" }

            db.collection("employee_access").document(emailClean).set(
                mapOf(
                    "email" to emailClean,
                    "name" to name.trim().take(100),
                    "role" to "EMPLOYEE",
                    "active" to true,
                    "linkedUid" to "",
                    "addedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeAuditLog(
                action = "EMPLOYEE_ADDED",
                actorUid = uid,
                actorEmail = ownerEmail,
                targetId = emailClean,
                summary = "নতুন কর্মচারী যুক্ত: $name ($emailClean)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleEmployeeActive(employee: EmployeeAccess): Result<Unit> {
        val path = "employee_access/${employee.email}"
        return try {
            val uid = requireUserId()
            val ownerEmail = requireUserEmail()
            val nextActive = !employee.active
            db.collection("employee_access").document(employee.email).update(
                mapOf(
                    "active" to nextActive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                action = "EMPLOYEE_UPDATED",
                actorUid = uid,
                actorEmail = ownerEmail,
                targetId = employee.email,
                summary = "${employee.name} অবস্থা পরিবর্তন: ${if (nextActive) "সক্রিয়" else "নিষ্ক্রিয়"}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeEmployee(employeeEmail: String): Result<Unit> {
        val path = "employee_access/$employeeEmail"
        return try {
            val uid = requireUserId()
            val ownerEmail = requireUserEmail()
            db.collection("employee_access").document(employeeEmail).delete().await()
            writeAuditLog(
                action = "EMPLOYEE_REMOVED",
                actorUid = uid,
                actorEmail = ownerEmail,
                targetId = employeeEmail,
                summary = "কর্মচারী বাদ দেওয়া হয়েছে: $employeeEmail"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun writeAuditLog(
        action: String,
        actorUid: String,
        actorEmail: String,
        targetId: String,
        summary: String
    ) {
        try {
            val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("audit_logs").document(logId).set(
                mapOf(
                    "action" to action.take(60),
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(128),
                    "targetId" to targetId.take(128),
                    "summary" to summary.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
        }
    }

    suspend fun createCustomAccount(
        name: String,
        category: String,
        lastFourDigits: String
    ): Result<String> {
        val path = "accounts"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val cleanName = name.trim()
            val cleanLast4 = lastFourDigits.trim().take(10)
            require(cleanName.isNotBlank()) { "অ্যাকাউন্টের নাম লিখুন।" }
            require(category in setOf("CASH", "BKASH", "NAGAD", "ROCKET", "UPAY", "BANK", "RECHARGE")) {
                "সঠিক অ্যাকাউন্ট ক্যাটাগরি নির্বাচন করুন।"
            }

            val existing = db.collection("accounts").get().await()
            val maxSort = existing.documents.maxOfOrNull { it.getLong("sortOrder") ?: 0L } ?: 11L
            val nextSort = maxSort + 1L
            require(nextSort <= 50L) { "সর্বোচ্চ ৫০টি অ্যাকাউন্টের সীমা পূর্ণ হয়েছে।" }

            val newId = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("accounts").document(newId).set(
                mapOf(
                    "name" to cleanName.take(60),
                    "category" to category,
                    "lastFourDigits" to cleanLast4,
                    "balancePaisa" to 0L,
                    "sortOrder" to nextSort,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeAuditLog(
                action = "ACCOUNT_CREATED",
                actorUid = uid,
                actorEmail = email,
                targetId = newId,
                summary = "নতুন কাস্টম অ্যাকাউন্ট যোগ: $cleanName ($category)"
            )
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun buildTransactionMap(
        draft: TxDraft,
        idempotencyKey: String,
        submittedByUid: String,
        submittedByName: String,
        approvedByUid: String
    ): Map<String, Any> = mapOf(
        "type" to draft.type,
        "subType" to draft.subType,
        "title" to draft.title.take(160),
        "partyName" to draft.partyName.take(120),
        "phone" to draft.phone.take(30),
        "receiveAccountId" to draft.receiveAccountId,
        "receiveAmountPaisa" to draft.receiveAmountPaisa,
        "payAccountId" to draft.payAccountId,
        "payAmountPaisa" to draft.payAmountPaisa,
        "commissionIncomePaisa" to draft.commissionIncomePaisa,
        "commissionAccountId" to draft.commissionAccountId,
        "commissionExpensePaisa" to draft.commissionExpensePaisa,
        "expenseAmountPaisa" to draft.expenseAmountPaisa,
        "interestIncomePaisa" to draft.interestIncomePaisa,
        "interestExpensePaisa" to draft.interestExpensePaisa,
        "capitalDeltaPaisa" to draft.capitalDeltaPaisa,
        "externalTxId" to draft.externalTxId.take(100),
        "idempotencyKey" to idempotencyKey.take(128),
        "note" to draft.note.take(500),
        "businessDateMillis" to draft.businessDateMillis,
        "partnerId" to draft.partnerId,
        "loanId" to draft.loanId,
        "operatorName" to draft.operatorName.take(60),
        "submittedByUid" to submittedByUid,
        "submittedByName" to submittedByName.take(120),
        "approvedByUid" to approvedByUid,
        "reversed" to false,
        "reversedByTxId" to "",
        "reversalOfTxId" to "",
        "reversalReason" to "",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
