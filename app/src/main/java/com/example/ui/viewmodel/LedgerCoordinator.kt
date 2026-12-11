package com.example.ui.viewmodel

import android.util.Log
import com.example.data.firebase.MigrationOutcome
import com.example.data.firebase.TawfeerRepository
import com.example.data.model.DetectedNotificationEvent
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionSource
import com.example.domain.ledger.AccountIntegrityResult
import com.example.domain.money.MoneyMath
import com.example.parser.AutoTransactionBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates double-entry ledger operations, account balance adjustments,
 * v1->v2 migration execution, and accounting integrity verification.
 */
class LedgerCoordinator(
    private val repository: TawfeerRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope,
    private val onBanner: (String) -> Unit
) {
    private val _migrationOutcome = MutableStateFlow<MigrationOutcome?>(null)
    val migrationOutcome: StateFlow<MigrationOutcome?> = _migrationOutcome.asStateFlow()

    private val _integrityResults = MutableStateFlow<List<AccountIntegrityResult>>(emptyList())
    val integrityResults: StateFlow<List<AccountIntegrityResult>> = _integrityResults.asStateFlow()

    fun runStartupMigration(rates: ExchangeRatesState, displayCurrency: String) {
        scope.launch {
            repository.migrationManager.migrateUserToV2LedgerIfNeeded(
                uid = currentUserId,
                currentRates = rates,
                displayCurrency = displayCurrency
            ).onSuccess { outcome ->
                _migrationOutcome.value = outcome
                _integrityResults.value = outcome.integrityResults
                if (outcome.migrated) {
                    onBanner("تم ترحيل ${outcome.migratedTransactions} عملية إلى الدفتر المحاسبي بدقة 100%")
                }
            }.onFailure { err ->
                Log.w("LedgerCoord", "Migration notice: ${err.message}")
                onBanner("تعذر إكمال الترحيل التلقائي وتم التراجع الآمن: ${err.localizedMessage ?: "خطأ غير متوقع"}")
            }
        }
    }

    fun addAccount(account: FinancialAccount) {
        scope.launch {
            repository.addAccount(account)
                .onSuccess {
                    onBanner("تمت إضافة الحساب: ${account.name}")
                    verifyIntegrity(silent = true)
                }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إضافة الحساب") }
        }
    }

    fun deleteAccount(accountId: String) {
        scope.launch {
            repository.deleteAccount(accountId)
                .onSuccess { onBanner("تم حذف الحساب") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر حذف الحساب") }
        }
    }

    fun postTransaction(
        tx: FinancialTransaction,
        rates: ExchangeRatesState,
        displayCurrency: String
    ) {
        scope.launch {
            repository.postLedgerTransaction(tx, rates, displayCurrency)
                .onSuccess { onBanner("تم تسجيل القيد المالي بنجاح") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تسجيل العملية") }
        }
    }

    fun confirmDetectedNotification(
        event: DetectedNotificationEvent,
        accountId: String,
        rates: ExchangeRatesState,
        displayCurrency: String
    ) {
        scope.launch {
            val amountMinor = MoneyMath.doubleToMinorUnits(event.parsed.amount, event.parsed.currency)
            val tx = FinancialTransaction(
                userId = currentUserId,
                accountId = accountId,
                type = event.parsed.type.name,
                amount = event.parsed.amount,
                amountMinor = amountMinor,
                currency = event.parsed.currency,
                category = event.parsed.categoryGuess,
                merchant = event.parsed.merchant,
                note = event.body.take(180),
                source = TransactionSource.AUTO_NOTIFICATION.name,
                providerName = event.parsed.providerName,
                idempotencyKey = "notif_${event.eventId}".ifBlank { UUID.randomUUID().toString() },
                occurredAtMillis = event.timestampMillis
            )
            repository.postLedgerTransaction(tx, rates, displayCurrency)
                .onSuccess {
                    AutoTransactionBus.dismiss(event.eventId)
                    onBanner("تم اعتماد عملية ${event.parsed.providerName}")
                }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر اعتماد العملية") }
        }
    }

    fun voidTransaction(tx: FinancialTransaction, reason: String = "إلغاء يدوي") {
        scope.launch {
            repository.voidTransaction(tx, reason)
                .onSuccess { onBanner("تم إلغاء العملية بقيد عكسي وتحديث الأرصدة") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إلغاء العملية") }
        }
    }

    fun refundTransaction(
        originalTx: FinancialTransaction,
        refundAmountMinor: Long,
        rates: ExchangeRatesState,
        displayCurrency: String,
        reason: String = "استرداد مبلغ"
    ) {
        scope.launch {
            repository.refundTransaction(originalTx, refundAmountMinor, rates, displayCurrency, reason)
                .onSuccess { onBanner("تم تسجيل الاسترداد وإعادة المبلغ للحساب") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تسجيل الاسترداد") }
        }
    }

    fun editTransaction(
        originalTxId: String,
        updatedTx: FinancialTransaction,
        rates: ExchangeRatesState,
        displayCurrency: String,
        reason: String = "تعديل العملية"
    ) {
        scope.launch {
            repository.editTransaction(originalTxId, updatedTx, rates, displayCurrency, reason)
                .onSuccess { onBanner("تم تعديل العملية مع حفظ القيد التاريخي") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تعديل العملية") }
        }
    }

    fun adjustAccountBalance(
        account: FinancialAccount,
        targetBalanceMinor: Long,
        reason: String,
        rates: ExchangeRatesState,
        displayCurrency: String
    ) {
        scope.launch {
            repository.adjustAccountBalance(account, targetBalanceMinor, reason, rates, displayCurrency)
                .onSuccess {
                    onBanner("تمت تسوية رصيد ${account.name} بقيد محاسبي")
                    verifyIntegrity(silent = true)
                }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تسوية الرصيد") }
        }
    }

    fun verifyIntegrity(silent: Boolean = false) {
        scope.launch {
            repository.verifyAllAccountsIntegrity()
                .onSuccess { results ->
                    _integrityResults.value = results
                    if (!silent) {
                        val unbalancedCount = results.count { !it.isBalanced }
                        if (unbalancedCount == 0) {
                            onBanner("التحقق المحاسبي سليم: جميع الحسابات (${results.size}) متزنة 100%")
                        } else {
                            onBanner("تنبيه محاسبي: يوجد $unbalancedCount حساب به فرق عن قيود الدفتر")
                        }
                    }
                }
                .onFailure {
                    if (!silent) onBanner(it.localizedMessage ?: "تعذر إجراء التحقق المحاسبي")
                }
        }
    }
}
