package com.example.parser

import com.example.data.model.ParsedTransactionCandidate
import com.example.data.model.ParserRule
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum

data class BuiltInProviderSpec(
    val providerName: String,
    val countryCode: String,
    val keywords: List<String>,
    val packageHints: List<String>,
    val sampleSms: String
)

object BankSmsParserEngine {

    val builtInProviders = listOf(
        BuiltInProviderSpec(
            providerName = "جيب | Jaib",
            countryCode = "YE",
            keywords = listOf("جيب", "jaib"),
            packageHints = listOf("com.jaib", "ye.jaib"),
            sampleSms = "تم خصم مبلغ 5,500 ريال يمني من محفظة جيب لدى مطعم الشيباني"
        ),
        BuiltInProviderSpec(
            providerName = "ون كاش | OneCash",
            countryCode = "YE",
            keywords = listOf("ون كاش", "onecash", "one cash"),
            packageHints = listOf("com.onecash", "ye.onecash"),
            sampleSms = "تم استلام حوالة بمبلغ 250 ريال سعودي عبر ون كاش من محمد علي"
        ),
        BuiltInProviderSpec(
            providerName = "الكريمي / حاسب",
            countryCode = "YE",
            keywords = listOf("الكريمي", "حاسب", "kuraimi", "hasib", "mfloos", "ام فلوس"),
            packageHints = listOf("com.kuraimi", "ye.kuraimi", "com.hasib"),
            sampleSms = "خصم من حسابك حاسب الكريمي مبلغ 12,000 ر.ي لدى سوبرماركت الهدى"
        ),
        BuiltInProviderSpec(
            providerName = "محفظتي | Mahfazati",
            countryCode = "YE",
            keywords = listOf("محفظتي", "mahfazati"),
            packageHints = listOf("com.mahfazati", "com.cacbank"),
            sampleSms = "تم سداد فاتورة كهرباء بمبلغ 8,000 ريال يمني عبر محفظتي"
        ),
        BuiltInProviderSpec(
            providerName = "فلوسك | Floosak",
            countryCode = "YE",
            keywords = listOf("فلوسك", "floosak"),
            packageHints = listOf("com.floosak", "ye.floosak"),
            sampleSms = "تم تحويل 100 دولار أمريكي عبر فلوسك إلى حساب التوفير"
        ),
        BuiltInProviderSpec(
            providerName = "التضامن | Tadhamon",
            countryCode = "YE",
            keywords = listOf("التضامن", "tadhamon"),
            packageHints = listOf("com.tadhamon"),
            sampleSms = "إيداع مبلغ 150,000 ريال يمني في حسابك ببنك التضامن"
        ),
        BuiltInProviderSpec(
            providerName = "مصرف الراجحي / STC Pay",
            countryCode = "SA",
            keywords = listOf("الراجحي", "alrajhi", "stcpay", "stc pay", "الأهلي", "alahli", "مدى", "mada"),
            packageHints = listOf("com.alrajhi", "com.stcpay", "com.alahli"),
            sampleSms = "شراء مدى بمبلغ 85.50 ر.س لدى متجر التميمي عبر الراجحي"
        )
    )

    private val financialTriggerWords = listOf(
        "مبلغ", "خصم", "سحب", "شراء", "دفع", "سداد", "إيداع", "ايداع",
        "استلام", "تحويل", "حوالة", "رصيد", "فاتورة", "حسابك", "محفظة",
        "debited", "credited", "purchase", "payment", "transfer", "received", "spent"
    )

    private val expenseWords = listOf(
        "خصم", "تم خصم", "سحب", "شراء", "دفع", "سداد", "دفعت", "صرفت", "صرف",
        "اشتريت", "فاتورة", "مشتريات", "debited", "spent", "purchase", "paid", "withdrawn"
    )

    private val incomeWords = listOf(
        "إيداع", "ايداع", "استلام", "استلمت", "تم استلام", "وصل", "راتب", "مكافأة",
        "أرباح", "إضافة لحسابك", "credited", "received", "deposit", "salary"
    )

    private val transferWords = listOf(
        "تحويل", "حوالة", "transfer", "sent to"
    )

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٬' -> sb.append(',')
                '٫' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun isRelevantFinancialNotification(packageName: String, title: String, body: String): Boolean {
        val combined = normalizeDigits("$title $body").lowercase()
        val pkgLower = packageName.lowercase()
        val matchesPackage = builtInProviders.any { spec ->
            spec.packageHints.any { hint -> pkgLower.contains(hint) }
        }
        val hasTrigger = financialTriggerWords.any { combined.contains(it) }
        val hasNumber = Regex("\\d+([.,]\\d+)?").containsMatchIn(combined)
        return (matchesPackage && hasNumber) || (hasTrigger && hasNumber)
    }

    fun parseText(
        rawText: String,
        packageName: String = "",
        customRules: List<ParserRule> = emptyList(),
        source: TransactionSource = TransactionSource.AUTO_NOTIFICATION
    ): ParsedTransactionCandidate? {
        val normalized = normalizeDigits(rawText).trim()
        if (normalized.isBlank()) return null

        // 1. Evaluate custom Firestore regex rules first
        for (rule in customRules.filter { it.enabled }) {
            val pkgMatch = rule.packageName.isBlank() ||
                packageName.contains(rule.packageName, ignoreCase = true)
            if (!pkgMatch && !normalized.contains(rule.providerName, ignoreCase = true)) continue
            val regex = runCatching { Regex(rule.regexPattern, RegexOption.IGNORE_CASE) }.getOrNull() ?: continue
            val match = regex.find(normalized)
            if (match != null) {
                val rawAmount = match.groupValues.drop(1).firstOrNull { it.any(Char::isDigit) }
                    ?: match.value
                val parsedAmt = extractNumericAmount(rawAmount)
                if (parsedAmt != null && parsedAmt > 0.0) {
                    val txType = if (rule.defaultType == "AUTO") {
                        detectType(normalized)
                    } else {
                        safeEnum(rule.defaultType, TransactionType.EXPENSE)
                    }
                    val currency = detectCurrency(normalized) ?: rule.defaultCurrency
                    val merchant = extractMerchant(normalized, rule.providerName)
                    return ParsedTransactionCandidate(
                        amount = parsedAmt,
                        currency = currency,
                        type = txType,
                        providerName = rule.providerName,
                        merchant = merchant,
                        categoryGuess = guessCategory(normalized, txType),
                        rawText = rawText,
                        source = source,
                        confidenceLabel = "قاعدة مخصصة (${rule.providerName})"
                    )
                }
            }
        }

        // 2. Built-in local regex + keyword extraction
        val amount = extractAmount(normalized) ?: return null
        if (amount <= 0.0) return null

        val provider = detectProvider(normalized, packageName)
        val type = detectType(normalized)
        val currency = detectCurrency(normalized) ?: defaultCurrencyForProvider(provider)
        val merchant = extractMerchant(normalized, provider)
        val category = guessCategory(normalized, type)

        return ParsedTransactionCandidate(
            amount = amount,
            currency = currency,
            type = type,
            providerName = provider,
            merchant = merchant,
            categoryGuess = category,
            rawText = rawText,
            source = source,
            confidenceLabel = "تحليل محلي ذكي"
        )
    }

    private fun extractAmount(text: String): Double? {
        val patterns = listOf(
            Regex("(?:مبلغ|بمبلغ|قيمة|بقيمة|amount|amt)[:\\s]*([0-9][0-9,]*(?:\\.[0-9]{1,3})?)", RegexOption.IGNORE_CASE),
            Regex("([0-9][0-9,]*(?:\\.[0-9]{1,3})?)\\s*(?:ريال|ر\\.ي|ر\\.س|دولار|جنيه|درهم|YER|SAR|USD|EGP|AED)", RegexOption.IGNORE_CASE),
            Regex("(?:YER|SAR|USD|EGP|AED|\\$)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,3})?)", RegexOption.IGNORE_CASE),
            Regex("([0-9][0-9,]*(?:\\.[0-9]{1,3})?)")
        )
        for (regex in patterns) {
            val match = regex.find(text)
            if (match != null) {
                val value = extractNumericAmount(match.groupValues.getOrElse(1) { match.value })
                if (value != null && value > 0.0) return value
            }
        }
        return null
    }

    private fun extractNumericAmount(raw: String): Double? {
        val cleaned = raw.replace(",", "").replace(" ", "").trim()
        return cleaned.toDoubleOrNull()
    }

    private fun detectProvider(text: String, packageName: String): String {
        val lower = text.lowercase()
        val pkgLower = packageName.lowercase()
        for (spec in builtInProviders) {
            if (spec.packageHints.any { pkgLower.contains(it) } ||
                spec.keywords.any { lower.contains(it.lowercase()) }
            ) {
                return spec.providerName
            }
        }
        return "محفظة / بنك"
    }

    private fun detectType(text: String): TransactionType {
        val lower = text.lowercase()
        if (expenseWords.any { lower.contains(it) }) return TransactionType.EXPENSE
        if (incomeWords.any { lower.contains(it) }) return TransactionType.INCOME
        if (transferWords.any { lower.contains(it) }) return TransactionType.TRANSFER
        return TransactionType.EXPENSE
    }

    private fun detectCurrency(text: String): String? {
        val lower = text.lowercase()
        return when {
            lower.contains("سعودي") || lower.contains("ر.س") || lower.contains("sar") -> "SAR"
            lower.contains("دولار") || lower.contains("usd") || lower.contains("$") -> "USD"
            lower.contains("جنيه") || lower.contains("مصري") || lower.contains("egp") -> "EGP"
            lower.contains("درهم") || lower.contains("إماراتي") || lower.contains("aed") -> "AED"
            lower.contains("يمني") || lower.contains("ر.ي") || lower.contains("yer") || lower.contains("ريال") -> "YER"
            else -> null
        }
    }

    private fun defaultCurrencyForProvider(provider: String): String =
        if (provider.contains("الراجحي")) "SAR" else "YER"

    private fun extractMerchant(text: String, provider: String): String {
        val merchantRegex = Regex("(?:لدى|من|إلى|الى|عند|at|to|from)\\s+([\\p{L}0-9\\s]{2,32})", RegexOption.IGNORE_CASE)
        val match = merchantRegex.find(text)
        val candidate = match?.groupValues?.getOrNull(1)?.trim()
            ?.replace(Regex("(?:عبر|من|في|بمبلغ).*"), "")
            ?.trim()
        return if (!candidate.isNullOrBlank() && candidate.length >= 2) candidate else provider
    }

    fun guessCategory(text: String, type: TransactionType): String {
        val lower = text.lowercase()
        if (type == TransactionType.INCOME) {
            return when {
                lower.contains("راتب") || lower.contains("salary") -> "راتب"
                lower.contains("حوالة") -> "حوالات واردة"
                else -> "دخل إضافي"
            }
        }
        if (type == TransactionType.TRANSFER) return "تحويلات"
        return when {
            lower.contains("مطعم") || lower.contains("غداء") || lower.contains("عشاء") ||
                lower.contains("فطور") || lower.contains("كافيه") || lower.contains("قهوة") -> "مطاعم وكافيهات"
            lower.contains("سوبرماركت") || lower.contains("بقالة") || lower.contains("تموينات") ||
                lower.contains("خضار") -> "بقالة وتموينات"
            lower.contains("كهرباء") || lower.contains("ماء") || lower.contains("نت") ||
                lower.contains("انترنت") || lower.contains("باقة") || lower.contains("اتصالات") ||
                lower.contains("يمن موبايل") || lower.contains("سبأفون") -> "فواتير واتصالات"
            lower.contains("بترول") || lower.contains("ديزل") || lower.contains("مواصلات") ||
                lower.contains("تاكسي") || lower.contains("اوبر") -> "مواصلات ووقود"
            lower.contains("صيدلية") || lower.contains("مستشفى") || lower.contains("دكتور") -> "صحة وعلاج"
            lower.contains("ملابس") || lower.contains("متجر") || lower.contains("تسوق") -> "تسوق"
            else -> "مصاريف عامة"
        }
    }
}
