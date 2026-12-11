package com.example.domain.ledger

import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerEntryKind
import com.example.data.model.LedgerReason
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.money.MoneyMath

data class ReportTotalsMinor(
    val incomeMinor: Long,
    val grossExpenseMinor: Long,
    val refundMinor: Long,
    val netExpenseMinor: Long,
    val netCashFlowMinor: Long,
    val transfersVolumeMinor: Long,
    val categoryNetExpensesMinor: Map<String, Long>
)

data class AccountIntegrityResult(
    val accountId: String,
    val accountName: String,
    val currency: String,
    val storedBalanceMinor: Long,
    val ledgerSumMinor: Long,
    val discrepancyMinor: Long,
    val isBalanced: Boolean
)

data class PlannedPosting(
    val accountId: String,
    val currency: String,
    val kind: LedgerEntryKind,
    val signedDeltaMinor: Long,
    val balanceBeforeMinor: Long,
    val balanceAfterMinor: Long,
    val reason: LedgerReason
)

/**
 * Pure double-entry/posting financial ledger rules and validations.
 * Single source of truth used by both repository transactions and verification unit tests.
 */
object LedgerCalculator {

    fun validateNewTransaction(
        tx: FinancialTransaction,
        sourceAccount: FinancialAccount?,
        targetAccount: FinancialAccount?
    ) {
        val type = safeEnum(tx.type, TransactionType.EXPENSE)
        val amountMinor = tx.effectiveAmountMinor()
        require(tx.accountId.isNotBlank()) { "يرجى تحديد الحساب المرتبط" }
        require(sourceAccount != null) { "الحساب المحدد غير موجود" }
        require(tx.idempotencyKey.isNotBlank()) { "معرف منع التكرار مطلوب" }

        if (type == TransactionType.ADJUSTMENT) {
            require(tx.adjustmentSignedMinor != 0L) { "قيمة التسوية يجب أن لا تساوي صفراً" }
        } else {
            require(amountMinor > 0L) { "يجب أن يكون مبلغ العملية أكبر من صفر" }
        }

        if (type == TransactionType.TRANSFER) {
            val targetId = tx.targetAccountId
            require(!targetId.isNullOrBlank()) { "يرجى تحديد الحساب المستلم للتحويل" }
            require(targetId != tx.accountId) { "لا يمكن التحويل إلى نفس الحساب" }
            require(targetAccount != null) { "الحساب المستلم غير موجود" }
            val targetMinor = tx.effectiveTargetAmountMinor()
            require(targetMinor > 0L) { "المبلغ المستلم للتحويل يجب أن يكون أكبر من صفر" }
        }
    }

    fun planPostEntries(
        tx: FinancialTransaction,
        sourceAccount: FinancialAccount,
        targetAccount: FinancialAccount?
    ): List<PlannedPosting> {
        val type = safeEnum(tx.type, TransactionType.EXPENSE)
        val amountMinor = tx.effectiveAmountMinor()
        val srcBefore = sourceAccount.effectiveBalanceMinor()

        return when (type) {
            TransactionType.INCOME,
            TransactionType.REFUND,
            TransactionType.DEBT_PAYABLE -> {
                val reason = if (type == TransactionType.REFUND) LedgerReason.REFUND else LedgerReason.POST
                listOf(
                    PlannedPosting(
                        accountId = sourceAccount.id,
                        currency = sourceAccount.currency,
                        kind = LedgerEntryKind.CREDIT,
                        signedDeltaMinor = amountMinor,
                        balanceBeforeMinor = srcBefore,
                        balanceAfterMinor = srcBefore + amountMinor,
                        reason = reason
                    )
                )
            }

            TransactionType.EXPENSE,
            TransactionType.PURCHASE,
            TransactionType.DEBT_RECEIVABLE,
            TransactionType.DEBT_PAYMENT -> {
                listOf(
                    PlannedPosting(
                        accountId = sourceAccount.id,
                        currency = sourceAccount.currency,
                        kind = LedgerEntryKind.DEBIT,
                        signedDeltaMinor = -amountMinor,
                        balanceBeforeMinor = srcBefore,
                        balanceAfterMinor = srcBefore - amountMinor,
                        reason = LedgerReason.POST
                    )
                )
            }

            TransactionType.ADJUSTMENT -> {
                val delta = if (tx.adjustmentSignedMinor != 0L) tx.adjustmentSignedMinor else amountMinor
                val kind = if (delta >= 0L) LedgerEntryKind.CREDIT else LedgerEntryKind.DEBIT
                listOf(
                    PlannedPosting(
                        accountId = sourceAccount.id,
                        currency = sourceAccount.currency,
                        kind = kind,
                        signedDeltaMinor = delta,
                        balanceBeforeMinor = srcBefore,
                        balanceAfterMinor = srcBefore + delta,
                        reason = LedgerReason.BALANCE_ADJUSTMENT
                    )
                )
            }

            TransactionType.TRANSFER -> {
                val target = requireNotNull(targetAccount) { "الحساب المستلم مطلوب للتحويل" }
                val tgtBefore = target.effectiveBalanceMinor()
                val tgtDelta = tx.effectiveTargetAmountMinor()
                listOf(
                    PlannedPosting(
                        accountId = sourceAccount.id,
                        currency = sourceAccount.currency,
                        kind = LedgerEntryKind.DEBIT,
                        signedDeltaMinor = -amountMinor,
                        balanceBeforeMinor = srcBefore,
                        balanceAfterMinor = srcBefore - amountMinor,
                        reason = LedgerReason.TRANSFER_OUT
                    ),
                    PlannedPosting(
                        accountId = target.id,
                        currency = target.currency,
                        kind = LedgerEntryKind.CREDIT,
                        signedDeltaMinor = tgtDelta,
                        balanceBeforeMinor = tgtBefore,
                        balanceAfterMinor = tgtBefore + tgtDelta,
                        reason = LedgerReason.TRANSFER_IN
                    )
                )
            }
        }
    }

    fun planVoidReversalEntries(
        originalEntries: List<LedgerEntry>,
        currentBalancesByAccount: Map<String, Long>
    ): List<PlannedPosting> {
        val runningBalances = currentBalancesByAccount.toMutableMap()
        return originalEntries.map { orig ->
            val before = runningBalances[orig.accountId] ?: 0L
            val reversedDelta = -orig.signedDeltaMinor
            val after = before + reversedDelta
            runningBalances[orig.accountId] = after
            PlannedPosting(
                accountId = orig.accountId,
                currency = orig.currency,
                kind = if (reversedDelta >= 0L) LedgerEntryKind.CREDIT else LedgerEntryKind.DEBIT,
                signedDeltaMinor = reversedDelta,
                balanceBeforeMinor = before,
                balanceAfterMinor = after,
                reason = LedgerReason.VOID_REVERSAL
            )
        }
    }

    /**
     * Resolves transaction value in [displayCurrency] respecting the frozen historical rate
     * when the base currency matches, so modern exchange rate changes do not distort history.
     */
    fun resolveDisplayAmountMinor(
        tx: FinancialTransaction,
        displayCurrency: String,
        currentRates: ExchangeRatesState
    ): Long {
        val amountMinor = tx.effectiveAmountMinor()
        if (tx.currency.equals(displayCurrency, ignoreCase = true)) {
            return amountMinor
        }
        // If frozen historical base amount matches the requested displayCurrency, return it untouched!
        if (tx.baseAmountMinorAtTime > 0L && tx.baseCurrencyAtTime.equals(displayCurrency, ignoreCase = true)) {
            return tx.baseAmountMinorAtTime
        }
        // If transaction was frozen against USD or baseCurrency, convert from frozen base when possible
        if (tx.baseAmountMinorAtTime > 0L && tx.baseCurrencyAtTime.isNotBlank()) {
            return MoneyMath.convertMinorUnits(
                amountMinor = tx.baseAmountMinorAtTime,
                fromCurrency = tx.baseCurrencyAtTime,
                toCurrency = displayCurrency,
                rates = currentRates
            )
        }
        return MoneyMath.convertMinorUnits(
            amountMinor = amountMinor,
            fromCurrency = tx.currency,
            toCurrency = displayCurrency,
            rates = currentRates
        )
    }

    /**
     * Summarizes financial totals strictly excluding VOIDED, TRANSFER, and ADJUSTMENT from income/expense.
     * Refunds offset gross expenses so net spending stays accurate.
     */
    fun summarizeForReports(
        transactions: List<FinancialTransaction>,
        displayCurrency: String,
        currentRates: ExchangeRatesState
    ): ReportTotalsMinor {
        var income = 0L
        var grossExpense = 0L
        var refunds = 0L
        var transfers = 0L
        val categoryMap = linkedMapOf<String, Long>()

        for (tx in transactions) {
            val status = safeEnum(tx.status, TransactionStatus.POSTED)
            if (status == TransactionStatus.VOIDED) continue

            val type = safeEnum(tx.type, TransactionType.EXPENSE)
            val valMinor = resolveDisplayAmountMinor(tx, displayCurrency, currentRates)

            when (type) {
                TransactionType.INCOME -> {
                    income += valMinor
                }
                TransactionType.EXPENSE, TransactionType.PURCHASE -> {
                    grossExpense += valMinor
                    categoryMap[tx.category] = (categoryMap[tx.category] ?: 0L) + valMinor
                }
                TransactionType.REFUND -> {
                    refunds += valMinor
                    val currentCat = categoryMap[tx.category] ?: 0L
                    categoryMap[tx.category] = (currentCat - valMinor).coerceAtLeast(0L)
                }
                TransactionType.TRANSFER -> {
                    transfers += valMinor
                }
                TransactionType.ADJUSTMENT,
                TransactionType.DEBT_RECEIVABLE,
                TransactionType.DEBT_PAYABLE,
                TransactionType.DEBT_PAYMENT -> Unit
            }
        }

        val netExpense = (grossExpense - refunds).coerceAtLeast(0L)
        return ReportTotalsMinor(
            incomeMinor = income,
            grossExpenseMinor = grossExpense,
            refundMinor = refunds,
            netExpenseMinor = netExpense,
            netCashFlowMinor = income - netExpense,
            transfersVolumeMinor = transfers,
            categoryNetExpensesMinor = categoryMap.filterValues { it > 0L }
        )
    }

    fun checkAccountIntegrity(
        account: FinancialAccount,
        accountEntries: List<LedgerEntry>
    ): AccountIntegrityResult {
        val ledgerSum = accountEntries.sumOf { it.signedDeltaMinor }
        val stored = account.effectiveBalanceMinor()
        val discrepancy = stored - ledgerSum
        return AccountIntegrityResult(
            accountId = account.id,
            accountName = account.name,
            currency = account.currency,
            storedBalanceMinor = stored,
            ledgerSumMinor = ledgerSum,
            discrepancyMinor = discrepancy,
            isBalanced = discrepancy == 0L
        )
    }
}
