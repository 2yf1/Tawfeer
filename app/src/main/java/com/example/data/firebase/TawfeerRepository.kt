package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AccountType
import com.example.data.model.AuditAction
import com.example.data.model.Budget
import com.example.data.model.DebtPayment
import com.example.data.model.DebtRecord
import com.example.data.model.DebtStatus
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.JamiyaRecord
import com.example.data.model.JamiyaStatus
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerEntryKind
import com.example.data.model.LedgerReason
import com.example.data.model.ParserRule
import com.example.data.model.PreciousAsset
import com.example.data.model.SavingsGoal
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import com.example.data.model.SyncState
import com.example.data.model.TransactionAuditLog
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.YerRegion
import com.example.data.model.safeEnum
import com.example.domain.ledger.AccountIntegrityResult
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

class TawfeerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    val migrationManager: LedgerMigrationManager by lazy {
        LedgerMigrationManager(db)
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google قبل الوصول إلى البيانات.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private inline fun <reified T> observeSubcollection(
        uid: String,
        collectionName: String,
        crossinline queryTransform: (Query) -> Query = { it }
    ): Flow<List<T>> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid) { "تبدل الحساب النشط" }
        val path = "users/$uid/$collectionName"
        val baseQuery = queryTransform(userDoc(uid).collection(collectionName))
        emitAll(
            baseQuery.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        T::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(uid: String): Flow<List<FinancialAccount>> =
        observeSubcollection(uid, "accounts")

    fun observeTransactions(uid: String): Flow<List<FinancialTransaction>> =
        observeSubcollection(uid, "transactions") {
            it.orderBy("occurredAtMillis", Query.Direction.DESCENDING)
        }

    fun observeLedgerEntries(uid: String): Flow<List<LedgerEntry>> =
        observeSubcollection(uid, "ledger_entries") {
            it.orderBy("occurredAtMillis", Query.Direction.DESCENDING)
        }

    fun observeAuditLogs(uid: String): Flow<List<TransactionAuditLog>> =
        observeSubcollection(uid, "transaction_audit_logs")

    fun observeBudgets(uid: String): Flow<List<Budget>> =
        observeSubcollection(uid, "budgets")

    fun observeGoals(uid: String): Flow<List<SavingsGoal>> =
        observeSubcollection(uid, "goals")

    fun observeDebts(uid: String): Flow<List<DebtRecord>> =
        observeSubcollection(uid, "debts")

    fun observeJamiyas(uid: String): Flow<List<JamiyaRecord>> =
        observeSubcollection(uid, "jamiyas")

    fun observeAssets(uid: String): Flow<List<PreciousAsset>> =
        observeSubcollection(uid, "assets")

    fun observeCustomParsers(uid: String): Flow<List<ParserRule>> =
        observeSubcollection(uid, "custom_parsers")

    suspend fun ensureUserProfileAndStarterAccounts(
        displayName: String,
        email: String?,
        countryCode: String = "YE",
        defaultCurrency: String = "YER",
        yerRegion: YerRegion = YerRegion.SANAA
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val profile = UserProfile(
                    userId = uid,
                    displayName = displayName.ifBlank { "مستخدم توفير" }.take(80),
                    email = email?.takeIf { it.isNotBlank() }?.take(120),
                    countryCode = countryCode,
                    defaultCurrency = defaultCurrency,
                    yerRegion = yerRegion.name,
                    onboardingCompleted = true,
                    biometricEnabled = false
                )
                ref.set(profile.toCreateMap()).await()
            }

            val existingAccounts = ref.collection("accounts").limit(1).get().await()
            if (existingAccounts.isEmpty) {
                val batch = db.batch()
                val cashAcc = FinancialAccount(
                    userId = uid,
                    name = "النقدي (الكاش)",
                    type = AccountType.CASH.name,
                    provider = "CASH",
                    currency = "YER",
                    balance = 0.0,
                    balanceMinor = 0L,
                    openingBalanceMinor = 0L,
                    ledgerVersion = 0L,
                    schemaVersion = 2
                )
                val jaibAcc = FinancialAccount(
                    userId = uid,
                    name = "محفظة جيب",
                    type = AccountType.EWALLET.name,
                    provider = "JAIB",
                    currency = "YER",
                    balance = 0.0,
                    balanceMinor = 0L,
                    openingBalanceMinor = 0L,
                    ledgerVersion = 0L,
                    schemaVersion = 2
                )
                val oneCashAcc = FinancialAccount(
                    userId = uid,
                    name = "ون كاش",
                    type = AccountType.EWALLET.name,
                    provider = "ONECASH",
                    currency = "YER",
                    balance = 0.0,
                    balanceMinor = 0L,
                    openingBalanceMinor = 0L,
                    ledgerVersion = 0L,
                    schemaVersion = 2
                )
                val kuraimiAcc = FinancialAccount(
                    userId = uid,
                    name = "بنك الكريمي (حاسب)",
                    type = AccountType.BANK.name,
                    provider = "KURAIMI",
                    currency = "SAR",
                    balance = 0.0,
                    balanceMinor = 0L,
                    openingBalanceMinor = 0L,
                    ledgerVersion = 0L,
                    schemaVersion = 2
                )
                listOf(cashAcc, jaibAcc, oneCashAcc, kuraimiAcc).forEach { acc ->
                    val doc = ref.collection("accounts").document()
                    batch.set(doc, acc.toCreateMap())
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        countryCode: String? = null,
        defaultCurrency: String? = null,
        yerRegion: YerRegion? = null,
        biometricEnabled: Boolean? = null
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            countryCode?.let { updates["countryCode"] = it.take(5) }
            defaultCurrency?.let { updates["defaultCurrency"] = it.take(5) }
            yerRegion?.let { updates["yerRegion"] = it.name }
            biometricEnabled?.let { updates["biometricEnabled"] = it }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addAccount(account: FinancialAccount): Result<String> {
        var docPath = "users/accounts"
        return try {
            val uid = requireUserId()
            require(account.name.isNotBlank()) { "يرجى إدخال اسم الحساب" }
            val userRef = userDoc(uid)
            val accRef = userRef.collection("accounts").document()
            docPath = accRef.path
            val initialMinor = account.effectiveBalanceMinor()

            val batch = db.batch()
            val newAccount = account.copy(
                userId = uid,
                balance = MoneyMath.minorUnitsToDouble(initialMinor, account.currency),
                balanceMinor = initialMinor,
                openingBalanceMinor = initialMinor,
                ledgerVersion = if (initialMinor != 0L) 1L else 0L,
                schemaVersion = 2
            )
            batch.set(accRef, newAccount.toCreateMap())

            // Record opening balance ledger entry so account balances match ledger sum from day zero
            if (initialMinor != 0L) {
                val openEntry = LedgerEntry(
                    userId = uid,
                    transactionId = "opening_${accRef.id}",
                    accountId = accRef.id,
                    currency = account.currency,
                    entryKind = if (initialMinor >= 0L) LedgerEntryKind.CREDIT.name else LedgerEntryKind.DEBIT.name,
                    signedDeltaMinor = initialMinor,
                    balanceBeforeMinor = 0L,
                    balanceAfterMinor = initialMinor,
                    reason = LedgerReason.MIGRATION_OPENING.name,
                    idempotencyKey = "opening_${accRef.id}",
                    occurredAtMillis = System.currentTimeMillis()
                )
                batch.set(userRef.collection("ledger_entries").document(), openEntry.toCreateMap())
            }

            batch.commit().await()
            Result.success(accRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> {
        var docPath = "users/accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank())
            val ref = userDoc(uid).collection("accounts").document(accountId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getTransactionById(transactionId: String): FinancialTransaction? {
        if (transactionId.isBlank()) return null
        return runCatching {
            val uid = requireUserId()
            userDoc(uid).collection("transactions").document(transactionId).get().await()
                .toObject(FinancialTransaction::class.java)
        }.getOrNull()
    }

    /**
     * Atomically posts a financial transaction with idempotency lock, frozen historical rate,
     * immutable double-entry ledger postings, exact minor-unit account balance update, and audit log.
     */
    suspend fun postLedgerTransaction(
        tx: FinancialTransaction,
        rates: ExchangeRatesState,
        displayCurrency: String
    ): Result<String> {
        var docPath = "users/transactions"
        return try {
            val uid = requireUserId()
            val userRef = userDoc(uid)
            val idemKey = tx.idempotencyKey.ifBlank { UUID.randomUUID().toString() }.take(128)
            val lockDocId = MoneyMath.idempotencyLockDocId(idemKey)
            val lockRef = userRef.collection("idempotency_locks").document(lockDocId)
            val txRef = userRef.collection("transactions").document()
            docPath = txRef.path

            val txType = safeEnum(tx.type, TransactionType.EXPENSE)
            val amountMinor = tx.effectiveAmountMinor()
            val baseCurrency = tx.baseCurrencyAtTime.ifBlank { displayCurrency }
            val rateScaled = if (tx.exchangeRateToBaseScaled > 1L) {
                tx.exchangeRateToBaseScaled
            } else {
                MoneyMath.exchangeRateScaled(tx.currency, baseCurrency, rates)
            }
            val baseAmountMinor = if (tx.baseAmountMinorAtTime > 0L) {
                tx.baseAmountMinorAtTime
            } else {
                MoneyMath.convertMinorWithScaledRate(amountMinor, tx.currency, baseCurrency, rateScaled)
            }

            val txId = db.runTransaction { transaction ->
                // 1. All reads MUST occur before any writes
                val lockSnap = transaction.get(lockRef)
                if (lockSnap.exists()) {
                    return@runTransaction lockSnap.getString("transactionId") ?: ""
                }

                val srcAccRef = userRef.collection("accounts").document(tx.accountId)
                val srcSnap = transaction.get(srcAccRef)
                val srcAccount = srcSnap.toObject(FinancialAccount::class.java)?.copy(id = srcSnap.id)

                val tgtId = tx.targetAccountId?.takeIf { it.isNotBlank() }
                val tgtAccRef = if (txType == TransactionType.TRANSFER && tgtId != null) {
                    userRef.collection("accounts").document(tgtId)
                } else null
                val tgtSnap = tgtAccRef?.let { transaction.get(it) }
                val tgtAccount = tgtSnap?.toObject(FinancialAccount::class.java)?.copy(id = tgtSnap.id)

                val computedTargetMinor = if (txType == TransactionType.TRANSFER && tgtAccount != null) {
                    tx.targetAmountMinor ?: MoneyMath.convertMinorUnits(
                        amountMinor = amountMinor,
                        fromCurrency = tx.currency,
                        toCurrency = tgtAccount.currency,
                        rates = rates
                    )
                } else tx.targetAmountMinor

                val enrichedTx = tx.copy(
                    id = txRef.id,
                    userId = uid,
                    status = TransactionStatus.POSTED.name,
                    amount = MoneyMath.minorUnitsToDouble(amountMinor, tx.currency),
                    amountMinor = amountMinor,
                    targetAmountMinor = computedTargetMinor,
                    targetCurrency = tgtAccount?.currency ?: tx.targetCurrency,
                    baseCurrencyAtTime = baseCurrency,
                    yerRegionAtTime = tx.yerRegionAtTime.ifBlank { rates.yerRegion.name },
                    exchangeRateToBaseScaled = rateScaled,
                    baseAmountMinorAtTime = baseAmountMinor,
                    syncState = SyncState.SYNCED.name,
                    idempotencyKey = idemKey,
                    schemaVersion = 2,
                    recordedAtMillis = System.currentTimeMillis()
                )

                LedgerCalculator.validateNewTransaction(enrichedTx, srcAccount, tgtAccount)
                val validSrc = requireNotNull(srcAccount)
                val postings = LedgerCalculator.planPostEntries(enrichedTx, validSrc, tgtAccount)

                // 2. Atomic writes
                transaction.set(txRef, enrichedTx.toCreateMap())
                transaction.set(
                    lockRef,
                    mapOf(
                        "userId" to uid,
                        "transactionId" to txRef.id,
                        "idempotencyKey" to idemKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val accountsById = buildMap {
                    put(validSrc.id, validSrc to srcAccRef)
                    if (tgtAccount != null) {
                        put(tgtAccount.id, tgtAccount to requireNotNull(tgtAccRef))
                    }
                }

                postings.forEach { p ->
                    val entryRef = userRef.collection("ledger_entries").document()
                    val entry = LedgerEntry(
                        userId = uid,
                        transactionId = txRef.id,
                        accountId = p.accountId,
                        currency = p.currency,
                        entryKind = p.kind.name,
                        signedDeltaMinor = p.signedDeltaMinor,
                        balanceBeforeMinor = p.balanceBeforeMinor,
                        balanceAfterMinor = p.balanceAfterMinor,
                        reason = p.reason.name,
                        idempotencyKey = idemKey,
                        occurredAtMillis = enrichedTx.occurredAtMillis
                    )
                    transaction.set(entryRef, entry.toCreateMap())

                    val pair = accountsById[p.accountId]
                    if (pair != null) {
                        val (acc, accRef) = pair
                        transaction.update(
                            accRef,
                            mapOf(
                                "balance" to MoneyMath.minorUnitsToDouble(p.balanceAfterMinor, acc.currency),
                                "balanceMinor" to p.balanceAfterMinor,
                                "ledgerVersion" to (acc.ledgerVersion + 1L),
                                "schemaVersion" to 2,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                val auditLog = TransactionAuditLog(
                    userId = uid,
                    transactionId = txRef.id,
                    action = AuditAction.CREATE.name,
                    summaryBefore = "",
                    summaryAfter = "${txType.labelAr} ${MoneyMath.formatMinorUnits(amountMinor, tx.currency)} • ${enrichedTx.category}",
                    reason = enrichedTx.note.ifBlank { safeEnum(enrichedTx.source, com.example.data.model.TransactionSource.MANUAL).labelAr },
                    actorUid = uid
                )
                transaction.set(userRef.collection("transaction_audit_logs").document(), auditLog.toCreateMap())

                txRef.id
            }.await()

            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Voids a posted transaction cleanly by appending VOID_REVERSAL ledger entries for EVERY affected
     * account (both source and target in a Transfer) instead of hard-deleting historical records.
     */
    suspend fun voidTransaction(
        tx: FinancialTransaction,
        reason: String = "إلغاء يدوي من السجل"
    ): Result<Unit> {
        var docPath = "users/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            require(tx.id.isNotBlank()) { "معرف العملية غير صالح" }
            val userRef = userDoc(uid)
            val txRef = userRef.collection("transactions").document(tx.id)
            docPath = txRef.path

            val origEntriesSnap = userRef.collection("ledger_entries")
                .whereEqualTo("transactionId", tx.id)
                .get()
                .await()
            val entryRefs = origEntriesSnap.documents.map { it.reference }

            db.runTransaction { transaction ->
                val freshTxSnap = transaction.get(txRef)
                val freshTx = freshTxSnap.toObject(FinancialTransaction::class.java)?.copy(id = freshTxSnap.id)
                    ?: throw IllegalStateException("العملية غير موجودة")

                if (safeEnum(freshTx.status, TransactionStatus.POSTED) == TransactionStatus.VOIDED) {
                    return@runTransaction
                }

                val freshEntries = entryRefs.mapNotNull { ref ->
                    val s = transaction.get(ref)
                    s.toObject(LedgerEntry::class.java)?.copy(id = s.id)
                }.filter {
                    safeEnum(it.reason, LedgerReason.POST) != LedgerReason.VOID_REVERSAL
                }

                val involvedAccountIds = linkedSetOf<String>().apply {
                    freshEntries.forEach { add(it.accountId) }
                    if (isEmpty() && freshTx.accountId.isNotBlank()) {
                        add(freshTx.accountId)
                        freshTx.targetAccountId?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }

                val accountRefs = involvedAccountIds.associateWith { userRef.collection("accounts").document(it) }
                val accountsById = accountRefs.mapValues { (accId, ref) ->
                    val snap = transaction.get(ref)
                    snap.toObject(FinancialAccount::class.java)?.copy(id = accId)
                }

                // Fallback synthetic entries only if legacy transaction had zero ledger entries
                val entriesToReverse = freshEntries.ifEmpty {
                    val srcAcc = accountsById[freshTx.accountId]
                    val tgtAcc = freshTx.targetAccountId?.let { accountsById[it] }
                    if (srcAcc != null) {
                        LedgerCalculator.planPostEntries(freshTx, srcAcc, tgtAcc).mapIndexed { i, p ->
                            LedgerEntry(
                                id = "synthetic_$i",
                                userId = uid,
                                transactionId = freshTx.id,
                                accountId = p.accountId,
                                currency = p.currency,
                                entryKind = p.kind.name,
                                signedDeltaMinor = p.signedDeltaMinor,
                                balanceBeforeMinor = p.balanceBeforeMinor,
                                balanceAfterMinor = p.balanceAfterMinor,
                                reason = p.reason.name,
                                idempotencyKey = freshTx.idempotencyKey
                            )
                        }
                    } else emptyList()
                }

                val currentBalances = accountsById.mapValues { (_, acc) -> acc?.effectiveBalanceMinor() ?: 0L }
                val reversals = LedgerCalculator.planVoidReversalEntries(entriesToReverse, currentBalances)

                val runningBalances = currentBalances.toMutableMap()
                reversals.forEachIndexed { idx, rev ->
                    runningBalances[rev.accountId] = rev.balanceAfterMinor
                    val revEntry = LedgerEntry(
                        userId = uid,
                        transactionId = freshTx.id,
                        accountId = rev.accountId,
                        currency = rev.currency,
                        entryKind = rev.kind.name,
                        signedDeltaMinor = rev.signedDeltaMinor,
                        balanceBeforeMinor = rev.balanceBeforeMinor,
                        balanceAfterMinor = rev.balanceAfterMinor,
                        reason = LedgerReason.VOID_REVERSAL.name,
                        idempotencyKey = "void_${freshTx.id}_${freshTx.revision}_$idx".take(128),
                        occurredAtMillis = System.currentTimeMillis()
                    )
                    transaction.set(userRef.collection("ledger_entries").document(), revEntry.toCreateMap())
                }

                accountsById.forEach { (accId, acc) ->
                    val ref = accountRefs[accId]
                    val finalBal = runningBalances[accId]
                    if (acc != null && ref != null && finalBal != null && finalBal != acc.effectiveBalanceMinor()) {
                        transaction.update(
                            ref,
                            mapOf(
                                "balance" to MoneyMath.minorUnitsToDouble(finalBal, acc.currency),
                                "balanceMinor" to finalBal,
                                "ledgerVersion" to (acc.ledgerVersion + 1L),
                                "schemaVersion" to 2,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                transaction.update(
                    txRef,
                    mapOf(
                        "status" to TransactionStatus.VOIDED.name,
                        "revision" to (freshTx.revision + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditLog = TransactionAuditLog(
                    userId = uid,
                    transactionId = freshTx.id,
                    action = AuditAction.VOID.name,
                    summaryBefore = "${safeEnum(freshTx.type, TransactionType.EXPENSE).labelAr} ${MoneyMath.formatMinorUnits(freshTx.effectiveAmountMinor(), freshTx.currency)}",
                    summaryAfter = "VOIDED (قيد عكسي)",
                    reason = reason.take(200),
                    actorUid = uid
                )
                transaction.set(userRef.collection("transaction_audit_logs").document(), auditLog.toCreateMap())
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Records a partial or full refund against an existing transaction, crediting the account
     * and offsetting net category expense in reports without erasing history.
     */
    suspend fun refundTransaction(
        originalTx: FinancialTransaction,
        refundAmountMinor: Long,
        rates: ExchangeRatesState,
        displayCurrency: String,
        reason: String = "استرداد مبلغ"
    ): Result<String> {
        var docPath = "users/transactions/${originalTx.id}"
        return try {
            val uid = requireUserId()
            require(originalTx.id.isNotBlank())
            require(safeEnum(originalTx.status, TransactionStatus.POSTED) != TransactionStatus.VOIDED) {
                "لا يمكن استرداد عملية ملغاة"
            }
            val origMinor = originalTx.effectiveAmountMinor()
            require(refundAmountMinor in 1L..origMinor) {
                "مبلغ الاسترداد يجب أن يكون بين 1 و ${MoneyMath.formatMinorUnits(origMinor, originalTx.currency)}"
            }

            val userRef = userDoc(uid)
            val origRef = userRef.collection("transactions").document(originalTx.id)
            val refundTxRef = userRef.collection("transactions").document()
            docPath = refundTxRef.path

            val idemKey = "refund_${originalTx.id}_${System.currentTimeMillis()}".take(128)
            val lockRef = userRef.collection("idempotency_locks").document(MoneyMath.idempotencyLockDocId(idemKey))
            val accRef = userRef.collection("accounts").document(originalTx.accountId)

            val baseCurrency = displayCurrency.ifBlank { originalTx.baseCurrencyAtTime }
            val rateScaled = MoneyMath.exchangeRateScaled(originalTx.currency, baseCurrency, rates)
            val baseMinor = MoneyMath.convertMinorWithScaledRate(refundAmountMinor, originalTx.currency, baseCurrency, rateScaled)

            val createdId = db.runTransaction { transaction ->
                val freshOrigSnap = transaction.get(origRef)
                val freshOrig = freshOrigSnap.toObject(FinancialTransaction::class.java)?.copy(id = freshOrigSnap.id)
                    ?: throw IllegalStateException("العملية الأصلية غير موجودة")
                val accSnap = transaction.get(accRef)
                val account = accSnap.toObject(FinancialAccount::class.java)?.copy(id = accSnap.id)
                    ?: throw IllegalStateException("الحساب المرتبط غير موجود")

                val refundTx = FinancialTransaction(
                    id = refundTxRef.id,
                    userId = uid,
                    accountId = originalTx.accountId,
                    type = TransactionType.REFUND.name,
                    status = TransactionStatus.POSTED.name,
                    amount = MoneyMath.minorUnitsToDouble(refundAmountMinor, originalTx.currency),
                    amountMinor = refundAmountMinor,
                    currency = originalTx.currency,
                    baseCurrencyAtTime = baseCurrency,
                    yerRegionAtTime = rates.yerRegion.name,
                    exchangeRateToBaseScaled = rateScaled,
                    baseAmountMinorAtTime = baseMinor,
                    category = originalTx.category,
                    merchant = originalTx.merchant,
                    note = reason.ifBlank { "استرداد لعملية ${originalTx.merchant.ifBlank { originalTx.category }}" },
                    source = originalTx.source,
                    providerName = originalTx.providerName,
                    idempotencyKey = idemKey,
                    parentTransactionId = originalTx.id,
                    revision = 1,
                    schemaVersion = 2,
                    occurredAtMillis = System.currentTimeMillis(),
                    recordedAtMillis = System.currentTimeMillis()
                )

                val postings = LedgerCalculator.planPostEntries(refundTx, account, null)
                val p = postings.single()

                transaction.set(refundTxRef, refundTx.toCreateMap())
                transaction.set(
                    lockRef,
                    mapOf(
                        "userId" to uid,
                        "transactionId" to refundTxRef.id,
                        "idempotencyKey" to idemKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val entry = LedgerEntry(
                    userId = uid,
                    transactionId = refundTxRef.id,
                    accountId = p.accountId,
                    currency = p.currency,
                    entryKind = p.kind.name,
                    signedDeltaMinor = p.signedDeltaMinor,
                    balanceBeforeMinor = p.balanceBeforeMinor,
                    balanceAfterMinor = p.balanceAfterMinor,
                    reason = LedgerReason.REFUND.name,
                    idempotencyKey = idemKey,
                    occurredAtMillis = refundTx.occurredAtMillis
                )
                transaction.set(userRef.collection("ledger_entries").document(), entry.toCreateMap())

                transaction.update(
                    accRef,
                    mapOf(
                        "balance" to MoneyMath.minorUnitsToDouble(p.balanceAfterMinor, account.currency),
                        "balanceMinor" to p.balanceAfterMinor,
                        "ledgerVersion" to (account.ledgerVersion + 1L),
                        "schemaVersion" to 2,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (refundAmountMinor == origMinor) {
                    transaction.update(
                        origRef,
                        mapOf(
                            "status" to TransactionStatus.REFUNDED.name,
                            "revision" to (freshOrig.revision + 1),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val auditLog = TransactionAuditLog(
                    userId = uid,
                    transactionId = refundTxRef.id,
                    action = AuditAction.REFUND.name,
                    summaryBefore = "أصل: ${MoneyMath.formatMinorUnits(origMinor, originalTx.currency)}",
                    summaryAfter = "استرداد: ${MoneyMath.formatMinorUnits(refundAmountMinor, originalTx.currency)}",
                    reason = reason.take(200),
                    actorUid = uid
                )
                transaction.set(userRef.collection("transaction_audit_logs").document(), auditLog.toCreateMap())

                refundTxRef.id
            }.await()

            Result.success(createdId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Atomically edits an existing transaction by reversing its previous ledger entries,
     * marking the prior revision VOIDED, and posting a new revision linked via parentTransactionId
     * while preserving historical occurredAtMillis.
     */
    suspend fun editTransaction(
        originalTxId: String,
        updatedTx: FinancialTransaction,
        rates: ExchangeRatesState,
        displayCurrency: String,
        reason: String = "تعديل بيانات العملية"
    ): Result<String> {
        var docPath = "users/transactions/$originalTxId"
        return try {
            val uid = requireUserId()
            require(originalTxId.isNotBlank())
            val userRef = userDoc(uid)
            val oldTxRef = userRef.collection("transactions").document(originalTxId)
            val newTxRef = userRef.collection("transactions").document()
            docPath = newTxRef.path

            val origEntriesSnap = userRef.collection("ledger_entries")
                .whereEqualTo("transactionId", originalTxId)
                .get()
                .await()
            val oldEntryRefs = origEntriesSnap.documents.map { it.reference }

            val newIdemKey = "edit_${originalTxId}_${System.currentTimeMillis()}".take(128)
            val lockRef = userRef.collection("idempotency_locks").document(MoneyMath.idempotencyLockDocId(newIdemKey))

            val newTxId = db.runTransaction { transaction ->
                // Read old transaction & entries
                val oldTxSnap = transaction.get(oldTxRef)
                val oldTx = oldTxSnap.toObject(FinancialTransaction::class.java)?.copy(id = oldTxSnap.id)
                    ?: throw IllegalStateException("العملية الأصلية غير موجودة")
                check(safeEnum(oldTx.status, TransactionStatus.POSTED) != TransactionStatus.VOIDED) {
                    "لا يمكن تعديل عملية ملغاة مسبقاً"
                }

                val oldEntries = oldEntryRefs.mapNotNull { ref ->
                    val s = transaction.get(ref)
                    s.toObject(LedgerEntry::class.java)?.copy(id = s.id)
                }.filter {
                    safeEnum(it.reason, LedgerReason.POST) != LedgerReason.VOID_REVERSAL
                }

                // Collect every distinct account ID involved in old or new postings
                val allAccountIds = linkedSetOf<String>().apply {
                    oldEntries.forEach { add(it.accountId) }
                    if (oldTx.accountId.isNotBlank()) add(oldTx.accountId)
                    oldTx.targetAccountId?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (updatedTx.accountId.isNotBlank()) add(updatedTx.accountId)
                    updatedTx.targetAccountId?.takeIf { it.isNotBlank() }?.let { add(it) }
                }

                val accountRefs = allAccountIds.associateWith { userRef.collection("accounts").document(it) }
                val accountsById = accountRefs.mapValues { (accId, ref) ->
                    val s = transaction.get(ref)
                    s.toObject(FinancialAccount::class.java)?.copy(id = accId)
                }

                val entriesToReverse = oldEntries.ifEmpty {
                    val oSrc = accountsById[oldTx.accountId]
                    val oTgt = oldTx.targetAccountId?.let { accountsById[it] }
                    if (oSrc != null) {
                        LedgerCalculator.planPostEntries(oldTx, oSrc, oTgt).mapIndexed { i, p ->
                            LedgerEntry(
                                id = "syn_$i",
                                userId = uid,
                                transactionId = oldTx.id,
                                accountId = p.accountId,
                                currency = p.currency,
                                entryKind = p.kind.name,
                                signedDeltaMinor = p.signedDeltaMinor,
                                balanceBeforeMinor = p.balanceBeforeMinor,
                                balanceAfterMinor = p.balanceAfterMinor,
                                reason = p.reason.name,
                                idempotencyKey = oldTx.idempotencyKey
                            )
                        }
                    } else emptyList()
                }

                val runningBalances = accountsById.mapValues { (_, acc) ->
                    acc?.effectiveBalanceMinor() ?: 0L
                }.toMutableMap()

                // Step 1: plan reversals
                val reversals = LedgerCalculator.planVoidReversalEntries(entriesToReverse, runningBalances)
                reversals.forEach { rev -> runningBalances[rev.accountId] = rev.balanceAfterMinor }

                // Step 2: enrich & plan new revision against post-reversal running balances
                val newAmountMinor = updatedTx.effectiveAmountMinor()
                val newType = safeEnum(updatedTx.type, TransactionType.EXPENSE)
                val newSrcAcc = accountsById[updatedTx.accountId]
                val newTgtAcc = updatedTx.targetAccountId?.let { accountsById[it] }

                val baseCurrency = updatedTx.baseCurrencyAtTime.ifBlank { displayCurrency }
                val rateScaled = MoneyMath.exchangeRateScaled(updatedTx.currency, baseCurrency, rates)
                val baseMinor = MoneyMath.convertMinorWithScaledRate(newAmountMinor, updatedTx.currency, baseCurrency, rateScaled)

                val computedTargetMinor = if (newType == TransactionType.TRANSFER && newTgtAcc != null) {
                    updatedTx.targetAmountMinor ?: MoneyMath.convertMinorUnits(
                        amountMinor = newAmountMinor,
                        fromCurrency = updatedTx.currency,
                        toCurrency = newTgtAcc.currency,
                        rates = rates
                    )
                } else updatedTx.targetAmountMinor

                val revisedTx = updatedTx.copy(
                    id = newTxRef.id,
                    userId = uid,
                    status = TransactionStatus.POSTED.name,
                    amount = MoneyMath.minorUnitsToDouble(newAmountMinor, updatedTx.currency),
                    amountMinor = newAmountMinor,
                    targetAmountMinor = computedTargetMinor,
                    targetCurrency = newTgtAcc?.currency ?: updatedTx.targetCurrency,
                    baseCurrencyAtTime = baseCurrency,
                    yerRegionAtTime = rates.yerRegion.name,
                    exchangeRateToBaseScaled = rateScaled,
                    baseAmountMinorAtTime = baseMinor,
                    syncState = SyncState.SYNCED.name,
                    idempotencyKey = newIdemKey,
                    parentTransactionId = oldTx.id,
                    revision = oldTx.revision + 1,
                    schemaVersion = 2,
                    occurredAtMillis = updatedTx.occurredAtMillis.takeIf { it > 0L } ?: oldTx.occurredAtMillis,
                    recordedAtMillis = System.currentTimeMillis()
                )

                val srcAfterReversal = newSrcAcc?.copy(balanceMinor = runningBalances[newSrcAcc.id])
                val tgtAfterReversal = newTgtAcc?.copy(balanceMinor = runningBalances[newTgtAcc.id])
                LedgerCalculator.validateNewTransaction(revisedTx, srcAfterReversal, tgtAfterReversal)

                val newPostings = LedgerCalculator.planPostEntries(
                    revisedTx,
                    requireNotNull(srcAfterReversal),
                    tgtAfterReversal
                )
                newPostings.forEach { p -> runningBalances[p.accountId] = p.balanceAfterMinor }

                // Step 3: atomic Firestore writes
                transaction.update(
                    oldTxRef,
                    mapOf(
                        "status" to TransactionStatus.VOIDED.name,
                        "revision" to (oldTx.revision + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(newTxRef, revisedTx.toCreateMap())
                transaction.set(
                    lockRef,
                    mapOf(
                        "userId" to uid,
                        "transactionId" to newTxRef.id,
                        "idempotencyKey" to newIdemKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                reversals.forEachIndexed { idx, rev ->
                    val entry = LedgerEntry(
                        userId = uid,
                        transactionId = oldTx.id,
                        accountId = rev.accountId,
                        currency = rev.currency,
                        entryKind = rev.kind.name,
                        signedDeltaMinor = rev.signedDeltaMinor,
                        balanceBeforeMinor = rev.balanceBeforeMinor,
                        balanceAfterMinor = rev.balanceAfterMinor,
                        reason = LedgerReason.VOID_REVERSAL.name,
                        idempotencyKey = "${newIdemKey}_rev_$idx".take(128),
                        occurredAtMillis = System.currentTimeMillis()
                    )
                    transaction.set(userRef.collection("ledger_entries").document(), entry.toCreateMap())
                }

                newPostings.forEach { p ->
                    val entry = LedgerEntry(
                        userId = uid,
                        transactionId = newTxRef.id,
                        accountId = p.accountId,
                        currency = p.currency,
                        entryKind = p.kind.name,
                        signedDeltaMinor = p.signedDeltaMinor,
                        balanceBeforeMinor = p.balanceBeforeMinor,
                        balanceAfterMinor = p.balanceAfterMinor,
                        reason = p.reason.name,
                        idempotencyKey = newIdemKey,
                        occurredAtMillis = revisedTx.occurredAtMillis
                    )
                    transaction.set(userRef.collection("ledger_entries").document(), entry.toCreateMap())
                }

                // Update each distinct account once with final net balance
                accountsById.forEach { (accId, acc) ->
                    val ref = accountRefs[accId]
                    val finalBal = runningBalances[accId]
                    if (acc != null && ref != null && finalBal != null) {
                        val didReversalOrPost = reversals.any { it.accountId == accId } ||
                            newPostings.any { it.accountId == accId }
                        if (didReversalOrPost) {
                            transaction.update(
                                ref,
                                mapOf(
                                    "balance" to MoneyMath.minorUnitsToDouble(finalBal, acc.currency),
                                    "balanceMinor" to finalBal,
                                    "ledgerVersion" to (acc.ledgerVersion + 1L),
                                    "schemaVersion" to 2,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                val auditLog = TransactionAuditLog(
                    userId = uid,
                    transactionId = newTxRef.id,
                    action = AuditAction.EDIT.name,
                    summaryBefore = "${safeEnum(oldTx.type, TransactionType.EXPENSE).labelAr} ${MoneyMath.formatMinorUnits(oldTx.effectiveAmountMinor(), oldTx.currency)} (${oldTx.category})",
                    summaryAfter = "${newType.labelAr} ${MoneyMath.formatMinorUnits(newAmountMinor, revisedTx.currency)} (${revisedTx.category})",
                    reason = reason.take(200),
                    actorUid = uid
                )
                transaction.set(userRef.collection("transaction_audit_logs").document(), auditLog.toCreateMap())

                newTxRef.id
            }.await()

            Result.success(newTxId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Adjusts an account's stored balance to match physical cash / bank reality using an immutable
     * ADJUSTMENT transaction and BALANCE_ADJUSTMENT ledger entry.
     */
    suspend fun adjustAccountBalance(
        account: FinancialAccount,
        targetBalanceMinor: Long,
        reason: String,
        rates: ExchangeRatesState,
        displayCurrency: String
    ): Result<String> {
        val currentMinor = account.effectiveBalanceMinor()
        val deltaMinor = targetBalanceMinor - currentMinor
        if (deltaMinor == 0L) {
            return Result.failure(IllegalArgumentException("الرصيد الفعلي مطابق للرصيد المسجل بالفعل"))
        }
        val uid = requireUserId()
        val absMinor = abs(deltaMinor)
        val adjTx = FinancialTransaction(
            userId = uid,
            accountId = account.id,
            type = TransactionType.ADJUSTMENT.name,
            amount = MoneyMath.minorUnitsToDouble(absMinor, account.currency),
            amountMinor = absMinor,
            adjustmentSignedMinor = deltaMinor,
            currency = account.currency,
            category = "تسوية رصيد",
            merchant = account.name,
            note = reason.ifBlank { "تسوية يدوية للرصيد" },
            providerName = account.name,
            idempotencyKey = "adj_${account.id}_${System.currentTimeMillis()}",
            occurredAtMillis = System.currentTimeMillis()
        )
        return postLedgerTransaction(adjTx, rates, displayCurrency)
    }

    suspend fun verifyAllAccountsIntegrity(): Result<List<AccountIntegrityResult>> {
        var docPath = "users/ledger_entries"
        return try {
            val uid = requireUserId()
            val userRef = userDoc(uid)
            docPath = "${userRef.path}/ledger_entries"
            val accounts = userRef.collection("accounts").get().await()
                .toObjects(FinancialAccount::class.java)
            val entries = userRef.collection("ledger_entries").get().await()
                .toObjects(LedgerEntry::class.java)
            Result.success(LedgerMigrationManager.computeIntegrity(accounts, entries))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    suspend fun addBudget(budget: Budget): Result<Unit> {
        var docPath = "users/budgets"
        return try {
            val uid = requireUserId()
            require(budget.category.isNotBlank() && budget.limitAmount > 0.0)
            val ref = userDoc(uid).collection("budgets").document()
            docPath = ref.path
            ref.set(budget.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> {
        var docPath = "users/budgets/$budgetId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("budgets").document(budgetId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addGoal(goal: SavingsGoal): Result<Unit> {
        var docPath = "users/goals"
        return try {
            val uid = requireUserId()
            require(goal.title.isNotBlank() && goal.targetAmount > 0.0)
            val ref = userDoc(uid).collection("goals").document()
            docPath = ref.path
            ref.set(goal.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun contributeToGoal(goalId: String, amountToAdd: Double): Result<Unit> {
        var docPath = "users/goals/$goalId"
        return try {
            val uid = requireUserId()
            require(amountToAdd > 0.0)
            val ref = userDoc(uid).collection("goals").document(goalId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "currentAmount" to FieldValue.increment(amountToAdd),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> {
        var docPath = "users/goals/$goalId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("goals").document(goalId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addDebt(debt: DebtRecord): Result<Unit> {
        var docPath = "users/debts"
        return try {
            val uid = requireUserId()
            require(debt.personName.isNotBlank() && debt.amount > 0.0)
            val ref = userDoc(uid).collection("debts").document()
            docPath = ref.path
            ref.set(debt.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordDebtPayment(debt: DebtRecord, payment: Double): Result<Unit> {
        var docPath = "users/debts/${debt.id}"
        return try {
            val uid = requireUserId()
            require(debt.id.isNotBlank() && payment > 0.0)
            val newPaid = (debt.paidAmount + payment).coerceAtMost(debt.amount)
            val newStatus = if (newPaid >= debt.amount) DebtStatus.SETTLED.name else DebtStatus.ACTIVE.name
            val ref = userDoc(uid).collection("debts").document(debt.id)
            docPath = ref.path
            val paidNow = (newPaid - debt.paidAmount).coerceAtLeast(0.0)
            db.runBatch { batch ->
                batch.update(
                    ref,
                    mapOf(
                        "paidAmount" to newPaid,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (paidNow > 0.0) {
                    val paymentRef = ref.collection("payments").document()
                    batch.set(
                        paymentRef,
                        DebtPayment(
                            debtId = debt.id,
                            userId = uid,
                            amount = paidNow,
                            currency = debt.currency,
                            note = "سداد مسجل من التطبيق"
                        ).toCreateMap() + mapOf("createdAt" to FieldValue.serverTimestamp())
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /** سجل دفعات دين معيّن، يُستخدم في كشف حساب الشخص PDF. */
    suspend fun getDebtPayments(debtId: String): Result<List<DebtPayment>> {
        val docPath = "users/debts/$debtId/payments"
        return try {
            val uid = requireUserId()
            val snapshot = userDoc(uid).collection("debts").document(debtId)
                .collection("payments")
                .orderBy("paidAtMillis", Query.Direction.ASCENDING)
                .get()
                .await()
            val payments = snapshot.documents.mapNotNull { doc ->
                doc.toObject(DebtPayment::class.java)?.copy(id = doc.id)
            }
            Result.success(payments)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDebt(debtId: String): Result<Unit> {
        var docPath = "users/debts/$debtId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("debts").document(debtId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addJamiya(jamiya: JamiyaRecord): Result<Unit> {
        var docPath = "users/jamiyas"
        return try {
            val uid = requireUserId()
            require(jamiya.title.isNotBlank() && jamiya.monthlyShare > 0.0)
            val ref = userDoc(uid).collection("jamiyas").document()
            docPath = ref.path
            ref.set(jamiya.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun advanceJamiyaMonth(jamiya: JamiyaRecord, markPayoutReceived: Boolean? = null): Result<Unit> {
        var docPath = "users/jamiyas/${jamiya.id}"
        return try {
            val uid = requireUserId()
            val nextPaid = (jamiya.paidMonths + 1).coerceAtMost(jamiya.totalMembers)
            val payout = markPayoutReceived ?: jamiya.receivedPayout
            val nextStatus = if (nextPaid >= jamiya.totalMembers) JamiyaStatus.COMPLETED.name else JamiyaStatus.ACTIVE.name
            val ref = userDoc(uid).collection("jamiyas").document(jamiya.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "paidMonths" to nextPaid,
                    "receivedPayout" to payout,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteJamiya(jamiyaId: String): Result<Unit> {
        var docPath = "users/jamiyas/$jamiyaId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("jamiyas").document(jamiyaId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // الجمعيات المشتركة بين المستخدمين (تظهر للجميع ويشاهد الجميع تحليلها)
    // ─────────────────────────────────────────────────────────────────────

    private fun currentEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase().orEmpty()

    fun observeSharedJamiyas(email: String): Flow<List<SharedJamiya>> {
        val normalized = email.trim().lowercase()
        if (normalized.isBlank()) return flowOf(emptyList())
        return db.collection("shared_jamiyas")
            .whereArrayContains("memberEmails", normalized)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SharedJamiya::class.java)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error -> throw error }
    }

    fun observeSharedJamiyaMembers(jamiyaId: String): Flow<List<SharedJamiyaMember>> {
        val email = currentEmail()
        if (jamiyaId.isBlank() || email.isBlank()) return flowOf(emptyList())
        return db.collection("shared_jamiyas").document(jamiyaId)
            .collection("members")
            .whereArrayContains("accessEmails", email)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SharedJamiyaMember::class.java)
                    .sortedBy { it.turnOrder }
            }
            .catch { error -> throw error }
    }

    suspend fun createSharedJamiya(
        jamiya: SharedJamiya,
        members: List<SharedJamiyaMember>
    ): Result<String> {
        var docPath = "shared_jamiyas"
        return try {
            val uid = requireUserId()
            val email = currentEmail()
            require(email.isNotBlank()) { "يتطلب حساب Google يحتوي بريداً إلكترونياً لدعوة الأعضاء." }
            require(jamiya.title.isNotBlank() && jamiya.monthlyShare > 0.0)
            val ref = db.collection("shared_jamiyas").document()
            docPath = ref.path
            val normalizedEmails = (listOf(email) + jamiya.memberEmails + members.map { it.email })
                .map { it.trim().lowercase() }
                .filter { it.contains('@') }
                .distinct()
                .take(60)
            require(normalizedEmails.size >= 2) { "أضف عضواً واحداً على الأقل غيرك (بريدين إجمالاً)." }
            val cleanMembers = members
                .map { it.copy(email = it.email.lowercase(), accessEmails = normalizedEmails, ownerUid = uid) }
                .filter { it.email.contains('@') && it.email in normalizedEmails }
                .distinctBy { it.email }
            require(cleanMembers.any { it.email == email }) { "يجب أن تكون أنت أحد أعضاء الجمعية." }

            // المرحلة 1: إنشاء وثيقة الجمعية (حتى تتحقق قواعد الأمان من الملكية).
            ref.set(
                jamiya.copy(
                    ownerUid = uid,
                    memberEmails = normalizedEmails,
                    totalMembers = normalizedEmails.size.coerceAtLeast(jamiya.totalMembers),
                    createdAt = null,
                    updatedAt = null
                ).toCreateMap()
            ).await()

            // المرحلة 2: إضافة الأعضاء؛ وعند الفشل تُحذف الجمعية لتفادي بقائها بلا أعضاء.
            try {
                db.runBatch { batch ->
                    cleanMembers.forEach { member ->
                        val memberRef = ref.collection("members").document()
                        batch.set(
                            memberRef,
                            member.copy(jamiyaId = ref.id).toCreateMap()
                        )
                    }
                }.await()
            } catch (memberError: Exception) {
                runCatching { ref.delete().await() }
                throw memberError
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addSharedJamiyaMember(
        jamiyaId: String,
        member: SharedJamiyaMember
    ): Result<Unit> {
        var docPath = "shared_jamiyas/$jamiyaId/members"
        return try {
            requireUserId()
            val email = member.email.trim().lowercase()
            require(email.contains('@')) { "أدخل بريداً إلكترونياً صحيحاً للعضو." }
            val jamiyaRef = db.collection("shared_jamiyas").document(jamiyaId)
            val memberRef = jamiyaRef.collection("members").document()
            docPath = memberRef.path
            val existingMembers = jamiyaRef.collection("members")
                .whereArrayContains("accessEmails", currentEmail())
                .get().await()
            val existingObjects = existingMembers.documents.mapNotNull {
                it.toObject(SharedJamiyaMember::class.java)
            }
            val existingEmails = existingObjects.map { it.email.lowercase() }
            require(email !in existingEmails) { "هذا البريد مضاف مسبقاً إلى الجمعية." }
            val nextTurn = ((existingObjects.maxOfOrNull { it.turnOrder } ?: 0) + 1).coerceAtMost(60)
            val allEmails = (existingEmails + email).distinct()
            val newTotal = allEmails.size.coerceIn(2, 60)
            db.runBatch { batch ->
                batch.update(
                    jamiyaRef,
                    mapOf(
                        "memberEmails" to FieldValue.arrayUnion(email),
                        "totalMembers" to newTotal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                existingMembers.documents.forEach { doc ->
                    batch.update(doc.reference, "accessEmails", FieldValue.arrayUnion(email))
                }
                batch.set(
                    memberRef,
                    member.copy(
                        jamiyaId = jamiyaId,
                        email = email,
                        turnOrder = nextTurn,
                        accessEmails = allEmails,
                        ownerUid = requireUserId()
                    ).toCreateMap()
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeSharedJamiyaMember(
        jamiyaId: String,
        member: SharedJamiyaMember
    ): Result<Unit> {
        var docPath = "shared_jamiyas/$jamiyaId/members/${member.id}"
        return try {
            requireUserId()
            require(member.id.isNotBlank()) { "العضو غير محدد" }
            val jamiyaRef = db.collection("shared_jamiyas").document(jamiyaId)
            docPath = jamiyaRef.collection("members").document(member.id).path
            val remaining = jamiyaRef.collection("members")
                .whereArrayContains("accessEmails", currentEmail())
                .get().await()
                .documents
                .filter { it.id != member.id }
            require(remaining.size >= 2) { "لا يمكن حذف عضو: يجب أن يبقى عضوان على الأقل." }
            require(!member.email.equals(currentEmail(), ignoreCase = true)) { "لا يمكنك حذف نفسك من الجمعية." }
            db.runBatch { batch ->
                batch.update(
                    jamiyaRef,
                    mapOf(
                        "memberEmails" to FieldValue.arrayRemove(member.email.lowercase()),
                        "totalMembers" to remaining.size.coerceIn(2, 60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                remaining.forEach { doc ->
                    batch.update(doc.reference, "accessEmails", FieldValue.arrayRemove(member.email.lowercase()))
                }
                batch.delete(jamiyaRef.collection("members").document(member.id))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markSharedJamiyaMemberPaid(
        jamiyaId: String,
        member: SharedJamiyaMember,
        markPayoutReceived: Boolean? = null
    ): Result<Unit> {
        val docPath = "shared_jamiyas/$jamiyaId/members/${member.id}"
        return try {
            requireUserId()
            val update = mutableMapOf<String, Any>(
                "paidMonths" to (member.paidMonths + 1).coerceAtLeast(0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            markPayoutReceived?.let { update["payoutReceived"] = it }
            db.collection("shared_jamiyas").document(jamiyaId)
                .collection("members").document(member.id)
                .update(update)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setSharedJamiyaPayoutReceived(
        jamiyaId: String,
        member: SharedJamiyaMember,
        received: Boolean
    ): Result<Unit> {
        val docPath = "shared_jamiyas/$jamiyaId/members/${member.id}"
        return try {
            requireUserId()
            db.collection("shared_jamiyas").document(jamiyaId)
                .collection("members").document(member.id)
                .update(
                    mapOf(
                        "payoutReceived" to received,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSharedJamiya(jamiyaId: String): Result<Unit> {
        val docPath = "shared_jamiyas/$jamiyaId"
        return try {
            requireUserId()
            val jamiyaRef = db.collection("shared_jamiyas").document(jamiyaId)
            val members = jamiyaRef.collection("members")
                .whereArrayContains("accessEmails", currentEmail())
                .get().await()
                .documents
            db.runBatch { batch ->
                members.forEach { batch.delete(it.reference) }
                batch.delete(jamiyaRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addAsset(asset: PreciousAsset): Result<Unit> {
        var docPath = "users/assets"
        return try {
            val uid = requireUserId()
            require(asset.grams > 0.0)
            val ref = userDoc(uid).collection("assets").document()
            docPath = ref.path
            ref.set(asset.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAsset(assetId: String): Result<Unit> {
        var docPath = "users/assets/$assetId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("assets").document(assetId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addParserRule(rule: ParserRule): Result<Unit> {
        var docPath = "users/custom_parsers"
        return try {
            val uid = requireUserId()
            require(rule.providerName.isNotBlank() && rule.regexPattern.isNotBlank())
            val ref = userDoc(uid).collection("custom_parsers").document()
            docPath = ref.path
            ref.set(rule.copy(userId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleParserRule(ruleId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/custom_parsers/$ruleId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("custom_parsers").document(ruleId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteParserRule(ruleId: String): Result<Unit> {
        var docPath = "users/custom_parsers/$ruleId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("custom_parsers").document(ruleId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "TawfeerRepo"

        fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
            val dbId = appContext.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(dbId)
            try {
                instance.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(persistentCacheSettings {})
                }
            } catch (e: Exception) {
                Log.d(TAG, "Firestore settings already initialized: ${e.message}")
            }
            return instance
        }
    }
}
