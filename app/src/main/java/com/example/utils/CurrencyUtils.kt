package com.example.utils

import com.example.data.model.ExchangeRatesState
import com.example.data.model.MetalType
import com.example.data.model.PreciousAsset
import com.example.data.model.safeEnum
import com.example.domain.money.MoneyMath
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CurrencyUtils {

    val supportedCurrencies = listOf("YER", "SAR", "USD", "EGP", "AED")

    fun currencySymbol(code: String): String = MoneyMath.currencySymbol(code)

    fun currencyNameAr(code: String): String = when (code.uppercase()) {
        "YER" -> "ريال يمني"
        "SAR" -> "ريال سعودي"
        "USD" -> "دولار أمريكي"
        "EGP" -> "جنيه مصري"
        "AED" -> "درهم إماراتي"
        else -> code
    }

    fun formatMinor(minor: Long, currency: String, includeSymbol: Boolean = true): String =
        MoneyMath.formatMinorUnits(minor, currency, includeSymbol)

    fun formatAmount(amount: Double, currency: String, includeSymbol: Boolean = true): String {
        val minor = MoneyMath.doubleToMinorUnits(amount, currency)
        return MoneyMath.formatMinorUnits(minor, currency, includeSymbol)
    }

    fun convert(
        amount: Double,
        fromCurrency: String,
        toCurrency: String,
        rates: ExchangeRatesState
    ): Double {
        if (fromCurrency.equals(toCurrency, ignoreCase = true)) return amount
        val fromMinor = MoneyMath.doubleToMinorUnits(amount, fromCurrency)
        val toMinor = MoneyMath.convertMinorUnits(fromMinor, fromCurrency, toCurrency, rates)
        return MoneyMath.minorUnitsToDouble(toMinor, toCurrency)
    }

    fun toUsd(amount: Double, currency: String, rates: ExchangeRatesState): Double {
        val rateToUsd = MoneyMath.rateToUsd(currency, rates)
        return BigDecimal.valueOf(amount)
            .multiply(rateToUsd)
            .setScale(4, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun fromUsd(usdAmount: Double, targetCurrency: String, rates: ExchangeRatesState): Double {
        val usdMinor = MoneyMath.doubleToMinorUnits(usdAmount, "USD")
        val targetMinor = MoneyMath.convertMinorUnits(usdMinor, "USD", targetCurrency, rates)
        return MoneyMath.minorUnitsToDouble(targetMinor, targetCurrency)
    }

    fun assetValueUsd(asset: PreciousAsset, rates: ExchangeRatesState): Double {
        val metal = safeEnum(asset.metalType, MetalType.GOLD_21K)
        return when (metal) {
            MetalType.SILVER -> asset.grams * rates.silverPerGramUsd
            else -> asset.grams * metal.purityFactor * rates.gold24PerGramUsd
        }
    }

    /**
     * Islamic Zakat Nisab = 85 grams of pure 24K Gold.
     * Returns (totalWealthInDisplayCurrency, nisabThresholdInDisplayCurrency, zakatDueInDisplayCurrency).
     */
    fun calculateZakatSummary(
        cashAndAccountsUsd: Double,
        assets: List<PreciousAsset>,
        rates: ExchangeRatesState,
        displayCurrency: String
    ): Triple<Double, Double, Double> {
        val metalsUsd = assets.sumOf { assetValueUsd(it, rates) }
        val totalWealthUsd = (cashAndAccountsUsd + metalsUsd).coerceAtLeast(0.0)
        val nisabUsd = 85.0 * rates.gold24PerGramUsd
        val zakatUsd = if (totalWealthUsd >= nisabUsd) totalWealthUsd * 0.025 else 0.0
        return Triple(
            fromUsd(totalWealthUsd, displayCurrency, rates),
            fromUsd(nisabUsd, displayCurrency, rates),
            fromUsd(zakatUsd, displayCurrency, rates)
        )
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM • hh:mm a", Locale.forLanguageTag("ar"))
        return sdf.format(Date(millis))
    }

    fun formatDateShort(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        return sdf.format(Date(millis))
    }
}
