package com.example.domain.money

import com.example.data.model.ExchangeRatesState
import com.example.data.model.YerRegion
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale

/**
 * Pure, deterministic financial arithmetic using Long minor units and BigDecimal.
 * Prevents binary floating-point rounding drift across balances, transfers, and reports.
 */
object MoneyMath {

    const val RATE_SCALE: Long = 1_000_000_000L // 10^9 precision for exchange rate snapshots
    private val RATE_SCALE_BD = BigDecimal(RATE_SCALE)
    private val MATH_CTX = MathContext(18, RoundingMode.HALF_UP)

    fun minorDigits(currency: String): Int = when (currency.uppercase()) {
        "KWD", "BHD", "OMR", "JOD" -> 3
        else -> 2
    }

    fun scaleFactor(currency: String): BigDecimal =
        BigDecimal.TEN.pow(minorDigits(currency))

    fun normalizeNumericInput(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٬', ',', ' ' -> Unit
                '٫' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseToMinorUnits(raw: String, currency: String): Long? {
        val normalized = normalizeNumericInput(raw)
        if (normalized.isBlank()) return null
        return runCatching {
            val bd = BigDecimal(normalized)
            bd.multiply(scaleFactor(currency))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    fun doubleToMinorUnits(amount: Double, currency: String): Long {
        if (!amount.isFinite()) return 0L
        return BigDecimal.valueOf(amount)
            .multiply(scaleFactor(currency))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun minorUnitsToBigDecimal(minor: Long, currency: String): BigDecimal {
        val digits = minorDigits(currency)
        return BigDecimal(minor).divide(scaleFactor(currency), digits, RoundingMode.HALF_UP)
    }

    fun minorUnitsToDouble(minor: Long, currency: String): Double =
        minorUnitsToBigDecimal(minor, currency).toDouble()

    fun formatMinorUnits(minor: Long, currency: String, includeSymbol: Boolean = true): String {
        val bd = minorUnitsToBigDecimal(minor, currency)
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            val hasFraction = bd.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0
            maximumFractionDigits = if (currency.equals("YER", ignoreCase = true) && !hasFraction) 0 else minorDigits(currency)
            minimumFractionDigits = 0
        }
        val formatted = nf.format(bd)
        return if (includeSymbol) "$formatted ${currencySymbol(currency)}" else formatted
    }

    fun currencySymbol(code: String): String = when (code.uppercase()) {
        "YER" -> "ر.ي"
        "SAR" -> "ر.س"
        "USD" -> "$"
        "EGP" -> "ج.م"
        "AED" -> "د.إ"
        else -> code
    }

    fun rateToUsd(currency: String, rates: ExchangeRatesState): BigDecimal {
        return when (currency.uppercase()) {
            "USD" -> BigDecimal.ONE
            "SAR" -> BigDecimal.ONE.divide(BigDecimal.valueOf(rates.usdToSar.coerceAtLeast(0.0001)), MATH_CTX)
            "EGP" -> BigDecimal.ONE.divide(BigDecimal.valueOf(rates.usdToEgp.coerceAtLeast(0.0001)), MATH_CTX)
            "AED" -> BigDecimal.ONE.divide(BigDecimal.valueOf(rates.usdToAed.coerceAtLeast(0.0001)), MATH_CTX)
            "YER" -> {
                val perUsd = if (rates.yerRegion == YerRegion.SANAA) rates.usdToYerSanaa else rates.usdToYerAden
                BigDecimal.ONE.divide(BigDecimal.valueOf(perUsd.coerceAtLeast(1.0)), MATH_CTX)
            }
            else -> BigDecimal.ONE
        }
    }

    /**
     * Exact BigDecimal multiplier: 1 major unit of [fromCurrency] = ratio major units of [toCurrency].
     */
    fun exchangeRateRatio(fromCurrency: String, toCurrency: String, rates: ExchangeRatesState): BigDecimal {
        if (fromCurrency.equals(toCurrency, ignoreCase = true)) return BigDecimal.ONE
        val fromUsd = rateToUsd(fromCurrency, rates)
        val toUsd = rateToUsd(toCurrency, rates)
        return fromUsd.divide(toUsd, MATH_CTX)
    }

    fun exchangeRateScaled(fromCurrency: String, toCurrency: String, rates: ExchangeRatesState): Long {
        val ratio = exchangeRateRatio(fromCurrency, toCurrency, rates)
        return ratio.multiply(RATE_SCALE_BD)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
            .coerceAtLeast(1L)
    }

    fun convertMinorUnits(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        rates: ExchangeRatesState
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true) || amountMinor == 0L) return amountMinor
        val majorFrom = minorUnitsToBigDecimal(amountMinor, fromCurrency)
        val majorTo = majorFrom.multiply(exchangeRateRatio(fromCurrency, toCurrency, rates), MATH_CTX)
        return majorTo.multiply(scaleFactor(toCurrency))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun convertMinorWithScaledRate(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        rateToTargetScaled: Long
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true) || amountMinor == 0L) return amountMinor
        val ratio = BigDecimal(rateToTargetScaled).divide(RATE_SCALE_BD, MATH_CTX)
        val majorFrom = minorUnitsToBigDecimal(amountMinor, fromCurrency)
        val majorTo = majorFrom.multiply(ratio, MATH_CTX)
        return majorTo.multiply(scaleFactor(toCurrency))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Produces a Firestore-safe, deterministic document ID for any idempotencyKey.
     * Matches ^[a-zA-Z0-9_\-]+$ and max length 64.
     */
    fun idempotencyLockDocId(rawKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
        return "lock_" + digest.joinToString("") { "%02x".format(it) }.take(48)
    }
}
