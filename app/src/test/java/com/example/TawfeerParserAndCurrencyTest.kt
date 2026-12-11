package com.example

import com.example.data.model.ExchangeRatesState
import com.example.data.model.MetalType
import com.example.data.model.ParserRule
import com.example.data.model.PreciousAsset
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.YerRegion
import com.example.parser.BankSmsParserEngine
import com.example.utils.CurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TawfeerParserAndCurrencyTest {

    @Test
    fun `parses Jaib expense notification with Arabic digits`() {
        val sms = "تم خصم مبلغ ٥٬٥٠٠ ريال يمني من محفظة جيب لدى مطعم الشيباني"
        val parsed = BankSmsParserEngine.parseText(sms, packageName = "com.jaib.app")
        assertNotNull(parsed)
        assertEquals(5500.0, parsed!!.amount, 0.01)
        assertEquals("YER", parsed.currency)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertTrue(parsed.providerName.contains("جيب"))
        assertEquals("مطاعم وكافيهات", parsed.categoryGuess)
    }

    @Test
    fun `parses OneCash SAR remittance as income or transfer`() {
        val sms = "تم استلام حوالة بمبلغ 250 ريال سعودي عبر ون كاش من محمد علي"
        val parsed = BankSmsParserEngine.parseText(sms, source = TransactionSource.AUTO_NOTIFICATION)
        assertNotNull(parsed)
        assertEquals(250.0, parsed!!.amount, 0.01)
        assertEquals("SAR", parsed.currency)
        assertEquals(TransactionType.INCOME, parsed.type)
        assertTrue(parsed.providerName.contains("ون كاش"))
    }

    @Test
    fun `parses custom regex parser rule`() {
        val customRule = ParserRule(
            id = "rule_1",
            providerName = "بنك اليمن الدولي",
            packageName = "com.iby.app",
            regexPattern = "قيمة\\s+([0-9,.]+)",
            defaultType = "EXPENSE",
            defaultCurrency = "USD",
            enabled = true
        )
        val sms = "شراء عبر بنك اليمن الدولي قيمة 42.50 في المطار"
        val parsed = BankSmsParserEngine.parseText(
            rawText = sms,
            packageName = "com.iby.app",
            customRules = listOf(customRule)
        )
        assertNotNull(parsed)
        assertEquals(42.50, parsed!!.amount, 0.01)
        assertEquals("USD", parsed.currency)
        assertEquals("بنك اليمن الدولي", parsed.providerName)
    }

    @Test
    fun `converts YER between Sanaa and Aden rates accurately`() {
        val sanaaRates = ExchangeRatesState(
            yerRegion = YerRegion.SANAA,
            usdToYerSanaa = 535.0,
            usdToYerAden = 2050.0
        )
        val adenRates = sanaaRates.copy(yerRegion = YerRegion.ADEN)

        val sanaaYer = CurrencyUtils.convert(100.0, "USD", "YER", sanaaRates)
        val adenYer = CurrencyUtils.convert(100.0, "USD", "YER", adenRates)

        assertEquals(53500.0, sanaaYer, 0.01)
        assertEquals(205000.0, adenYer, 0.01)
    }

    @Test
    fun `calculates Zakat Nisab threshold and 2_5 percent due`() {
        val rates = ExchangeRatesState(gold24PerGramUsd = 100.0)
        val goldAssets = listOf(
            PreciousAsset(metalType = MetalType.GOLD_24K.name, grams = 90.0)
        )
        val (totalWealth, nisab, zakat) = CurrencyUtils.calculateZakatSummary(
            cashAndAccountsUsd = 1000.0,
            assets = goldAssets,
            rates = rates,
            displayCurrency = "USD"
        )
        assertEquals(10000.0, totalWealth, 0.01)
        assertEquals(8500.0, nisab, 0.01)
        assertEquals(250.0, zakat, 0.01)
    }
}
