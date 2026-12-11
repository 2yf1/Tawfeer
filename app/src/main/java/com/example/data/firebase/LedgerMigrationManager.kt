package com.example.data.firebase

import android.util.Log
import com.example.data.model.AuditAction
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerEntryKind
import com.example.data.model.LedgerReason
import com.example.data.model.MigrationRecord
import com.example.data.model.TransactionAuditLog
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.ledger.AccountIntegrityResult
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

data class MigrationOutcome(
    val migrated: Boolean,
    val status: String,
    val migratedAccounts: Int = 0,
    val migratedTransactions: Int = 0,
    val integrityResults: List<AccountIntegrityResult> = emptyList()
)

data class PlannedMigrationWork(
    val accountBackfills: Map<String, Map<String, Any>>,
    val transactionBackfills: Map<String, Map<String, Any>>,
    val newLedgerEntries: List<LedgerEntry>,
    val preBalancesMinor: Map<String, Long>,
    val integrityResults: List<AccountIntegrityResult>
)

/**
 * Safely migrates v1 accounts & transactions to the v2 double-entry Financial Ledger
 * without losing historical transactions or altering existing account balances.
 * Includes checkpointing (`migrations/v2_ledger_migration`) and automatic rollback on failure.
 */
class LedgerMigrationManager(
    private val db: FirebaseFirestore
) {
    suspend fun migrateUserToV2LedgerIfNeeded(
        uid: String,
        currentRates: ExchangeRatesState,
        displayCurrency: String
    ): Result<MigrationOutcome> {
        return try {
            val userRef = db.collection("users").document(uid)
            val migrationRef = userRef.collection("migrations").document(MIGRATION_DOC_ID)

            val migrationSnap = migrationRef.get().await()
            val accountsSnap = userRef.collection("accounts").get().await()
            val txSnap = userRef.collection("transactions").get().await()
            val ledgerSnap = userRef.collection("ledger_entries").get().await()

            val accounts = accountsSnap.toObjects(FinancialAccount::class.java)
            val transactions = txSnap.toObjects(FinancialTransaction::class.java)
            val existingEntries = ledgerSnap.toObjects(LedgerEntry::class.java)

            if (!needsMigration(accounts, transactions, existingEntries)) {
                val integrity = computeIntegrity(accounts, existingEntries)
                return Result.success(
                    MigrationOutcome(
                        migrated = false,
                        status = if (migrationSnap.exists()) "ALREADY_COMPLETED" else "UP_TO_DATE",
                        integrityResults = integrity
                    )
                )
            }

            val batchId = "v2_mig_${System.currentTimeMillis()}"
            val plan = planMigrationWork(
                uid = uid,
                accounts = accounts,
                transactions = transactions,
                existingEntries = existingEntries,
                currentRates = currentRates,
                displayCurrency = displayCurrency,
                batchId = batchId
            )

            val preBalancesJson = JSONObject().apply {
                plan.preBalancesMinor.forEach { (accId, bal) -> put(accId, bal) }
            }.toString()

            // Save IN_PROGRESS checkpoint first
            val inProgressRecord = MigrationRecord(
                id = MIGRATION_DOC_ID,
                userId = uid,
                targetVersion = 2,
                status = "IN_PROGRESS",
                migrationBatchId = batchId,
                migratedAccountCount = plan.accountBackfills.size,
                migratedTxCount = plan.transactionBackfills.size,
                preBalancesJson = preBalancesJson,
                errorMessage = ""
            )
            if (migrationSnap.exists()) {
                migrationRef.update(
                    mapOf(
                        "targetVersion" to 2,
                        "status" to "IN_PROGRESS",
                        "migrationBatchId" to batchId,
                        "migratedAccountCount" to plan.accountBackfills.size,
                        "migratedTxCount" to plan.transactionBackfills.size,
                        "preBalancesJson" to preBalancesJson.take(4000),
                        "errorMessage" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                migrationRef.set(inProgressRecord.toCreateMap()).await()
            }

            try {
                // Verify all accounts balance mathematically before writing
                val unbalanced = plan.integrityResults.filter { !it.isBalanced }
                check(unbalanced.isEmpty()) {
                    "فشل التحقق المحاسبي قبل الترحيل للحسابات: ${unbalanced.joinToString { it.accountName }}"
                }

                // Collect chunked write operations (<= 350 ops per batch)
                val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

                plan.newLedgerEntries.forEach { entry ->
                    val entryRef = userRef.collection("ledger_entries").document(entry.id)
                    ops += { b -> b.set(entryRef, entry.toCreateMap()) }
                }

                plan.transactionBackfills.forEach { (txId, updates) ->
                    val txRef = userRef.collection("transactions").document(txId)
                    ops += { b -> b.update(txRef, updates) }
                }

                plan.accountBackfills.forEach { (accId, updates) ->
                    val accRef = userRef.collection("accounts").document(accId)
                    ops += { b -> b.update(accRef, updates) }
                }

                val auditLog = TransactionAuditLog(
                    userId = uid,
                    transactionId = batchId,
                    action = AuditAction.MIGRATION_V1_TO_V2.name,
                    summaryBefore = "v1 accounts=${accounts.size}, txs=${transactions.size}",
                    summaryAfter = "v2 migratedAccounts=${plan.accountBackfills.size}, migratedTxs=${plan.transactionBackfills.size}, ledgerEntries=${plan.newLedgerEntries.size}",
                    reason = "ترحيل آمن تلقائي إلى نظام الدفتر المحاسبي المزدوج",
                    actorUid = uid
                )
                val auditRef = userRef.collection("transaction_audit_logs").document()
                ops += { b -> b.set(auditRef, auditLog.toCreateMap()) }

                ops.chunked(350).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { applyOp -> applyOp(batch) }
                    batch.commit().await()
                }

                migrationRef.update(
                    mapOf(
                        "status" to "COMPLETED",
                        "migratedAccountCount" to plan.accountBackfills.size,
                        "migratedTxCount" to plan.transactionBackfills.size,
                        "errorMessage" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                Result.success(
                    MigrationOutcome(
                        migrated = true,
                        status = "COMPLETED",
                        migratedAccounts = plan.accountBackfills.size,
                        migratedTransactions = plan.transactionBackfills.size,
                        integrityResults = plan.integrityResults
                    )
                )
            } catch (migrationError: Exception) {
                if (migrationError is CancellationException) throw migrationError
                Log.e(TAG, "Migration failed, initiating rollback for batch=$batchId", migrationError)
                rollbackV2Migration(
                    uid = uid,
                    batchId = batchId,
                    preBalancesMinor = plan.preBalancesMinor,
                    accounts = accounts,
                    errorMessage = migrationError.message ?: "Unknown migration error"
                )
                Result.failure(migrationError)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Migration orchestration error", e)
            Result.failure(e)
        }
    }

    private suspend fun rollbackV2Migration(
        uid: String,
        batchId: String,
        preBalancesMinor: Map<String, Long>,
        accounts: List<FinancialAccount>,
        errorMessage: String
    ) {
        runCatching {
            val userRef = db.collection("users").document(uid)
            val migrationEntries = userRef.collection("ledger_entries")
                .whereEqualTo("migrationBatchId", batchId)
                .get()
                .await()

            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            migrationEntries.documents.forEach { doc ->
                ops += { b -> b.delete(doc.reference) }
            }

            accounts.forEach { acc ->
                val prevMinor = preBalancesMinor[acc.id] ?: return@forEach
                ops += { b ->
                    b.update(
                        userRef.collection("accounts").document(acc.id),
                        mapOf(
                            "balance" to MoneyMath.minorUnitsToDouble(prevMinor, acc.currency),
                            "balanceMinor" to prevMinor,
                            "schemaVersion" to 1,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val rollbackAudit = TransactionAuditLog(
                userId = uid,
                transactionId = batchId,
                action = AuditAction.MIGRATION_ROLLBACK.name,
                summaryBefore = "FAILED batch=$batchId",
                summaryAfter = "Rolled back ${migrationEntries.size()} entries and restored ${accounts.size} account balances",
                reason = errorMessage.take(180),
                actorUid = uid
            )
            ops += { b ->
                b.set(userRef.collection("transaction_audit_logs").document(), rollbackAudit.toCreateMap())
            }

            ops.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }

            userRef.collection("migrations").document(MIGRATION_DOC_ID).update(
                mapOf(
                    "status" to "ROLLED_BACK",
                    "errorMessage" to errorMessage.take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { rbErr ->
            Log.e(TAG, "Rollback encountered secondary error", rbErr)
        }
    }

    companion object {
        private const val TAG = "LedgerMigrationMgr"
        const val MIGRATION_DOC_ID = "v2_ledger_migration"

        fun needsMigration(
            accounts: List<FinancialAccount>,
            transactions: List<FinancialTransaction>,
            existingEntries: List<LedgerEntry>
        ): Boolean {
            val entriesByTx = existingEntries.groupBy { it.transactionId }
            val hasV1Account = accounts.any { it.schemaVersion < 2 || it.balanceMinor == null }
            val hasV1Tx = transactions.any { tx ->
                tx.schemaVersion < 2 || tx.amountMinor == null ||
                    (safeEnum(tx.status, TransactionStatus.POSTED) != TransactionStatus.VOIDED &&
                        entriesByTx[tx.id].isNullOrEmpty())
            }
            return hasV1Account || hasV1Tx
        }

        fun computeIntegrity(
            accounts: List<FinancialAccount>,
            entries: List<LedgerEntry>
        ): List<AccountIntegrityResult> {
            val byAccount = entries.groupBy { it.accountId }
            return accounts.map { acc ->
                LedgerCalculator.checkAccountIntegrity(acc, byAccount[acc.id].orEmpty())
            }
        }

        /**
         * Pure deterministic migration planner (shared with unit tests).
         * Preserves every existing account balance via MIGRATION_OPENING reconciliation entries
         * when legacy transactions are missing or partially deleted.
         */
        fun planMigrationWork(
            uid: String,
            accounts: List<FinancialAccount>,
            transactions: List<FinancialTransaction>,
            existingEntries: List<LedgerEntry>,
            currentRates: ExchangeRatesState,
            displayCurrency: String,
            batchId: String
        ): PlannedMigrationWork {
            val accountMap = accounts.associateBy { it.id }
            val preBalancesMinor = accounts.associate { it.id to it.effectiveBalanceMinor() }
            val entriesByTx = existingEntries.groupBy { it.transactionId }

            val txBackfills = linkedMapOf<String, Map<String, Any>>()
            val newEntries = mutableListOf<LedgerEntry>()
            val existingEntryIds = existingEntries.map { it.id }.toMutableSet()

            val runningByAccount = accounts.associate { it.id to 0L }.toMutableMap()
            // Account for already-posted ledger entries first
            existingEntries.forEach { entry ->
                runningByAccount[entry.accountId] =
                    (runningByAccount[entry.accountId] ?: 0L) + entry.signedDeltaMinor
            }

            // Sort transactions chronologically so balanceBefore/After snapshots are sequential
            val sortedTxs = transactions.sortedBy { it.occurredAtMillis }
            for (tx in sortedTxs) {
                val amountMinor = tx.effectiveAmountMinor()
                val baseCur = tx.baseCurrencyAtTime.ifBlank { displayCurrency }
                val rateScaled = if (tx.exchangeRateToBaseScaled > 1L) {
                    tx.exchangeRateToBaseScaled
                } else {
                    MoneyMath.exchangeRateScaled(tx.currency, baseCur, currentRates)
                }
                val baseMinor = if (tx.baseAmountMinorAtTime > 0L) {
                    tx.baseAmountMinorAtTime
                } else {
                    MoneyMath.convertMinorWithScaledRate(amountMinor, tx.currency, baseCur, rateScaled)
                }
                val type = safeEnum(tx.type, TransactionType.EXPENSE)
                val targetAcc = tx.targetAccountId?.let { accountMap[it] }
                val targetMinor = if (type == TransactionType.TRANSFER && targetAcc != null) {
                    tx.targetAmountMinor ?: MoneyMath.convertMinorUnits(
                        amountMinor = amountMinor,
                        fromCurrency = tx.currency,
                        toCurrency = targetAcc.currency,
                        rates = currentRates
                    )
                } else tx.targetAmountMinor

                val idemKey = tx.idempotencyKey.ifBlank { "legacy_${tx.id}" }.take(128)
                val status = safeEnum(tx.status, TransactionStatus.POSTED)

                if (tx.schemaVersion < 2 || tx.amountMinor == null || tx.baseAmountMinorAtTime == 0L) {
                    val map = mutableMapOf<String, Any>(
                        "status" to status.name,
                        "amount" to MoneyMath.minorUnitsToDouble(amountMinor, tx.currency),
                        "amountMinor" to amountMinor,
                        "baseCurrencyAtTime" to baseCur.take(5),
                        "yerRegionAtTime" to tx.yerRegionAtTime.ifBlank { currentRates.yerRegion.name },
                        "exchangeRateToBaseScaled" to rateScaled.coerceAtLeast(1L),
                        "baseAmountMinorAtTime" to baseMinor.coerceAtLeast(0L),
                        "idempotencyKey" to idemKey,
                        "syncState" to tx.syncState.ifBlank { "SYNCED" },
                        "schemaVersion" to 2,
                        "recordedAtMillis" to (tx.recordedAtMillis.takeIf { it > 0L } ?: tx.occurredAtMillis),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (targetMinor != null) map["targetAmountMinor"] = targetMinor
                    if (targetAcc != null) map["targetCurrency"] = targetAcc.currency
                    txBackfills[tx.id] = map
                }

                // Backfill ledger entries for posted legacy transactions without ledger entries
                if (status != TransactionStatus.VOIDED && entriesByTx[tx.id].isNullOrEmpty()) {
                    val srcAcc = accountMap[tx.accountId]
                    val enrichedTx = tx.copy(
                        amountMinor = amountMinor,
                        targetAmountMinor = targetMinor,
                        idempotencyKey = idemKey
                    )
                    if (srcAcc != null && (amountMinor > 0L || enrichedTx.adjustmentSignedMinor != 0L)) {
                        val srcCurBal = runningByAccount[srcAcc.id] ?: 0L
                        val tgtCurBal = targetAcc?.let { runningByAccount[it.id] ?: 0L }
                        val planned = LedgerCalculator.planPostEntries(
                            tx = enrichedTx,
                            sourceAccount = srcAcc.copy(balanceMinor = srcCurBal),
                            targetAccount = targetAcc?.copy(balanceMinor = tgtCurBal ?: 0L)
                        )
                        planned.forEachIndexed { idx, p ->
                            val suffix = if (idx == 0) "src" else "dst"
                            val safeTxId = tx.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                            val entryId = "leg_mig_${safeTxId}_$suffix".take(120)
                            if (entryId !in existingEntryIds) {
                                existingEntryIds += entryId
                                runningByAccount[p.accountId] =
                                    (runningByAccount[p.accountId] ?: 0L) + p.signedDeltaMinor
                                newEntries += LedgerEntry(
                                    id = entryId,
                                    userId = uid,
                                    transactionId = tx.id,
                                    accountId = p.accountId,
                                    currency = p.currency,
                                    entryKind = p.kind.name,
                                    signedDeltaMinor = p.signedDeltaMinor,
                                    balanceBeforeMinor = p.balanceBeforeMinor,
                                    balanceAfterMinor = p.balanceAfterMinor,
                                    reason = p.reason.name,
                                    idempotencyKey = idemKey,
                                    migrationBatchId = batchId,
                                    occurredAtMillis = tx.occurredAtMillis.coerceAtLeast(1L)
                                )
                            }
                        }
                    }
                }
            }

            // Reconcile historical opening balances so stored balance === sum(ledger_entries)
            val accountBackfills = linkedMapOf<String, Map<String, Any>>()
            for (acc in accounts) {
                val preMinor = preBalancesMinor[acc.id] ?: 0L
                val postedSum = runningByAccount[acc.id] ?: 0L
                val openingDelta = preMinor - postedSum
                if (openingDelta != 0L) {
                    val safeAccId = acc.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    val openId = "leg_mig_open_${safeAccId}".take(120)
                    if (openId !in existingEntryIds) {
                        existingEntryIds += openId
                        runningByAccount[acc.id] = postedSum + openingDelta
                        newEntries += LedgerEntry(
                            id = openId,
                            userId = uid,
                            transactionId = "opening_${acc.id}",
                            accountId = acc.id,
                            currency = acc.currency,
                            entryKind = if (openingDelta >= 0L) LedgerEntryKind.CREDIT.name else LedgerEntryKind.DEBIT.name,
                            signedDeltaMinor = openingDelta,
                            balanceBeforeMinor = 0L,
                            balanceAfterMinor = openingDelta,
                            reason = LedgerReason.MIGRATION_OPENING.name,
                            idempotencyKey = "opening_${acc.id}",
                            migrationBatchId = batchId,
                            occurredAtMillis = System.currentTimeMillis()
                        )
                    }
                }

                if (acc.schemaVersion < 2 || acc.balanceMinor == null || openingDelta != 0L) {
                    accountBackfills[acc.id] = mapOf(
                        "balance" to MoneyMath.minorUnitsToDouble(preMinor, acc.currency),
                        "balanceMinor" to preMinor,
                        "openingBalanceMinor" to (if (acc.openingBalanceMinor != 0L) acc.openingBalanceMinor else openingDelta),
                        "ledgerVersion" to acc.ledgerVersion.coerceAtLeast(1L),
                        "schemaVersion" to 2,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
            }

            val allEntriesAfter = existingEntries + newEntries
            val updatedAccounts = accounts.map { acc ->
                val preMinor = preBalancesMinor[acc.id] ?: 0L
                acc.copy(balanceMinor = preMinor, schemaVersion = 2)
            }
            val integrity = computeIntegrity(updatedAccounts, allEntriesAfter)

            return PlannedMigrationWork(
                accountBackfills = accountBackfills,
                transactionBackfills = txBackfills,
                newLedgerEntries = newEntries,
                preBalancesMinor = preBalancesMinor,
                integrityResults = integrity
            )
        }
    }
}
