package com.example

import com.example.data.firebase.LedgerMigrationManager
import com.example.data.model.AccountType
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerEntryKind
import com.example.data.model.LedgerReason
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.YerRegion
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyMathAndLedgerTest {

    @Test
    fun `parses Arabic numerals and avoids binary floating point drift`() {
        val a = MoneyMath.parseToMinorUnits("0.1", "USD")!!
        val b = MoneyMath.parseToMinorUnits("0.2", "USD")!!
        assertEquals(30L, a + b)
        assertEquals("0.3 $", MoneyMath.formatMinorUnits(a + b, "USD"))

        val arabicYer = MoneyMath.parseToMinorUnits("٣٬٥٠٠٫٥٠", "YER")!!
        assertEquals(350050L, arabicYer)
        assertEquals("3,500.5 ر.ي", MoneyMath.formatMinorUnits(arabicYer, "YER"))
    }

    @Test
    fun `plans exact transfer postings across two accounts and reverses both on void`() {
        val src = FinancialAccount(
            id = "acc_jaib",
            name = "جيب",
            type = AccountType.EWALLET.name,
            currency = "YER",
            balanceMinor = 100_000_00L // 100,000 YER
        )
        val dst = FinancialAccount(
            id = "acc_kuraimi",
            name = "الكريمي",
            type = AccountType.BANK.name,
            currency = "SAR",
            balanceMinor = 50_00L // 50 SAR
        )
        val transferTx = FinancialTransaction(
            id = "tx_tr_1",
            accountId = src.id,
            targetAccountId = dst.id,
            type = TransactionType.TRANSFER.name,
            amountMinor = 53_500_00L, // 53,500 YER
            targetAmountMinor = 375_00L, // 375 SAR
            currency = "YER",
            targetCurrency = "SAR",
            idempotencyKey = "idem_tr_1"
        )

        LedgerCalculator.validateNewTransaction(transferTx, src, dst)
        val postings = LedgerCalculator.planPostEntries(transferTx, src, dst)
        assertEquals(2, postings.size)
        assertEquals(-53_500_00L, postings[0].signedDeltaMinor)
        assertEquals(46_500_00L, postings[0].balanceAfterMinor)
        assertEquals(375_00L, postings[1].signedDeltaMinor)
        assertEquals(425_00L, postings[1].balanceAfterMinor)

        val entries = postings.mapIndexed { idx, p ->
            LedgerEntry(
                id = "e_$idx",
                transactionId = transferTx.id,
                accountId = p.accountId,
                currency = p.currency,
                entryKind = p.kind.name,
                signedDeltaMinor = p.signedDeltaMinor,
                balanceBeforeMinor = p.balanceBeforeMinor,
                balanceAfterMinor = p.balanceAfterMinor
            )
        }
        val reversals = LedgerCalculator.planVoidReversalEntries(
            originalEntries = entries,
            currentBalancesByAccount = mapOf(src.id to 46_500_00L, dst.id to 425_00L)
        )
        assertEquals(100_000_00L, reversals[0].balanceAfterMinor)
        assertEquals(50_00L, reversals[1].balanceAfterMinor)
    }

    @Test
    fun `reports exclude internal transfers voided items and adjustments while subtracting refunds`() {
        val rates = ExchangeRatesState()
        val txs = listOf(
            FinancialTransaction(
                id = "t1",
                type = TransactionType.INCOME.name,
                status = TransactionStatus.POSTED.name,
                amountMinor = 100_000_00L,
                currency = "YER"
            ),
            FinancialTransaction(
                id = "t2",
                type = TransactionType.PURCHASE.name,
                status = TransactionStatus.POSTED.name,
                amountMinor = 25_000_00L,
                currency = "YER",
                category = "تسوق"
            ),
            FinancialTransaction(
                id = "t3",
                type = TransactionType.REFUND.name,
                status = TransactionStatus.POSTED.name,
                amountMinor = 5_000_00L,
                currency = "YER",
                category = "تسوق"
            ),
            FinancialTransaction(
                id = "t4",
                type = TransactionType.TRANSFER.name,
                status = TransactionStatus.POSTED.name,
                amountMinor = 40_000_00L,
                currency = "YER"
            ),
            FinancialTransaction(
                id = "t5",
                type = TransactionType.EXPENSE.name,
                status = TransactionStatus.VOIDED.name,
                amountMinor = 99_000_00L,
                currency = "YER",
                category = "تسوق"
            ),
            FinancialTransaction(
                id = "t6",
                type = TransactionType.ADJUSTMENT.name,
                status = TransactionStatus.POSTED.name,
                amountMinor = 10_000_00L,
                adjustmentSignedMinor = 10_000_00L,
                currency = "YER"
            )
        )

        val summary = LedgerCalculator.summarizeForReports(txs, "YER", rates)
        assertEquals(100_000_00L, summary.incomeMinor)
        assertEquals(25_000_00L, summary.grossExpenseMinor)
        assertEquals(5_000_00L, summary.refundMinor)
        assertEquals(20_000_00L, summary.netExpenseMinor)
        assertEquals(80_000_00L, summary.netCashFlowMinor)
        assertEquals(40_000_00L, summary.transfersVolumeMinor)
        assertEquals(20_000_00L, summary.categoryNetExpensesMinor["تسوق"])
    }

    @Test
    fun `frozen historical exchange rate prevents modern rate changes from altering historical reports`() {
        val oldRates = ExchangeRatesState(yerRegion = YerRegion.SANAA, usdToYerSanaa = 535.0)
        val frozenBaseMinor = MoneyMath.convertMinorUnits(100_00L, "USD", "YER", oldRates)
        assertEquals(53_500_00L, frozenBaseMinor)

        val historicalTx = FinancialTransaction(
            id = "tx_hist",
            type = TransactionType.EXPENSE.name,
            status = TransactionStatus.POSTED.name,
            amountMinor = 100_00L, // $100
            currency = "USD",
            baseCurrencyAtTime = "YER",
            yerRegionAtTime = YerRegion.SANAA.name,
            exchangeRateToBaseScaled = MoneyMath.exchangeRateScaled("USD", "YER", oldRates),
            baseAmountMinorAtTime = frozenBaseMinor
        )

        val newRates = ExchangeRatesState(yerRegion = YerRegion.ADEN, usdToYerAden = 2050.0)
        val resolvedHistorical = LedgerCalculator.resolveDisplayAmountMinor(historicalTx, "YER", newRates)
        assertEquals(53_500_00L, resolvedHistorical)
    }

    @Test
    fun `verifies ledger balance integrity and safe idempotency lock doc ids`() {
        val acc = FinancialAccount(id = "a1", name = "كاش", currency = "YER", balanceMinor = 15_000_00L)
        val entries = listOf(
            LedgerEntry(id = "1", accountId = "a1", entryKind = LedgerEntryKind.CREDIT.name, signedDeltaMinor = 20_000_00L),
            LedgerEntry(id = "2", accountId = "a1", entryKind = LedgerEntryKind.DEBIT.name, signedDeltaMinor = -5_000_00L)
        )
        val ok = LedgerCalculator.checkAccountIntegrity(acc, entries)
        assertTrue(ok.isBalanced)
        assertEquals(0L, ok.discrepancyMinor)

        val tampered = acc.copy(balanceMinor = 18_000_00L)
        val mismatch = LedgerCalculator.checkAccountIntegrity(tampered, entries)
        assertFalse(mismatch.isBalanced)
        assertEquals(3_000_00L, mismatch.discrepancyMinor)

        val docId = MoneyMath.idempotencyLockDocId("jaib:123/456?amt=5000")
        assertTrue(docId.matches(Regex("^[a-zA-Z0-9_\\-]+$")))
        assertEquals(docId, MoneyMath.idempotencyLockDocId("jaib:123/456?amt=5000"))
    }

    @Test
    fun `plans debt and adjustment ledger postings accurately and rejects invalid transfers`() {
        val acc = FinancialAccount(id = "cash", name = "نقدي", currency = "YER", balanceMinor = 50_000_00L)

        // DEBT_RECEIVABLE (lending out) decreases cash
        val lentTx = FinancialTransaction(
            id = "d1",
            accountId = "cash",
            type = TransactionType.DEBT_RECEIVABLE.name,
            amountMinor = 10_000_00L,
            currency = "YER",
            idempotencyKey = "idem_d1"
        )
        val lentPosting = LedgerCalculator.planPostEntries(lentTx, acc, null).single()
        assertEquals(-10_000_00L, lentPosting.signedDeltaMinor)
        assertEquals(40_000_00L, lentPosting.balanceAfterMinor)

        // Positive BALANCE_ADJUSTMENT reconciles upwards
        val adjTx = FinancialTransaction(
            id = "adj1",
            accountId = "cash",
            type = TransactionType.ADJUSTMENT.name,
            amountMinor = 2_500_00L,
            adjustmentSignedMinor = 2_500_00L,
            currency = "YER",
            idempotencyKey = "idem_adj1"
        )
        val adjPosting = LedgerCalculator.planPostEntries(adjTx, acc, null).single()
        assertEquals(LedgerReason.BALANCE_ADJUSTMENT, adjPosting.reason)
        assertEquals(52_500_00L, adjPosting.balanceAfterMinor)

        // Self-transfer throws validation error
        val selfTransfer = FinancialTransaction(
            id = "bad_tr",
            accountId = "cash",
            targetAccountId = "cash",
            type = TransactionType.TRANSFER.name,
            amountMinor = 1_000_00L,
            currency = "YER",
            idempotencyKey = "idem_bad"
        )
        var failed = false
        try {
            LedgerCalculator.validateNewTransaction(selfTransfer, acc, acc)
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun `v1 to v2 migration planner reconciles historical opening balances with zero discrepancy`() {
        val v1Account = FinancialAccount(
            id = "acc_cash",
            name = "كاش",
            currency = "YER",
            balance = 25000.0,
            balanceMinor = null,
            schemaVersion = 1
        )
        val v1Tx = FinancialTransaction(
            id = "tx_legacy_1",
            accountId = "acc_cash",
            type = TransactionType.EXPENSE.name,
            amount = 5000.0,
            amountMinor = null,
            currency = "YER",
            schemaVersion = 1,
            occurredAtMillis = 1_700_000_000_000L
        )

        assertTrue(LedgerMigrationManager.needsMigration(listOf(v1Account), listOf(v1Tx), emptyList()))

        val plan = LedgerMigrationManager.planMigrationWork(
            uid = "u1",
            accounts = listOf(v1Account),
            transactions = listOf(v1Tx),
            existingEntries = emptyList(),
            currentRates = ExchangeRatesState(),
            displayCurrency = "YER",
            batchId = "batch_test"
        )

        // Legacy account had 25,000 YER despite only one -5,000 YER tx -> must synthesize +30,000 YER MIGRATION_OPENING
        assertEquals(25_000_00L, plan.preBalancesMinor["acc_cash"])
        val openingEntry = plan.newLedgerEntries.firstOrNull { it.reason == LedgerReason.MIGRATION_OPENING.name }
        assertTrue(openingEntry != null)
        assertEquals(30_000_00L, openingEntry!!.signedDeltaMinor)

        // Every migrated account must have 0 discrepancy
        assertTrue(plan.integrityResults.all { it.isBalanced && it.discrepancyMinor == 0L })

        // Migrated snapshot is no longer flagged for re-migration
        val migratedAcc = v1Account.copy(balanceMinor = 25_000_00L, schemaVersion = 2)
        val migratedTx = v1Tx.copy(amountMinor = 5_000_00L, schemaVersion = 2)
        assertFalse(LedgerMigrationManager.needsMigration(listOf(migratedAcc), listOf(migratedTx), plan.newLedgerEntries))
    }
}
