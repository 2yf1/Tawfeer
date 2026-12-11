package com.example.parser

import com.example.data.model.WalletSource

/**
 * قرار التقاط إشعار.
 * القاعدة الذهبية: لا يُقرأ أي إشعار إلا من مصدر اختاره المستخدم بنفسه،
 * ومع وجود مبلغ + صيغة عملية مالية + خلو النص من مؤشرات الإعلانات أو رموز التحقق.
 */
data class CaptureDecision(
    val capture: Boolean,
    val reason: String,
    val matchedSource: WalletSource? = null
)

data class WalletCatalogEntry(
    val displayName: String,
    val packageName: String,
    val keywords: String
)

object NotificationCapturePolicy {

    /** اقتراحات محافظ وبنوك شائعة تُضاف بنقرة واحدة من شاشة المصادر. */
    val walletCatalog = listOf(
        WalletCatalogEntry("جيب | Jaib", "com.jaib", "جيب,jaib"),
        WalletCatalogEntry("ون كاش | OneCash", "com.onecash", "ون كاش,onecash,one cash"),
        WalletCatalogEntry("الكريمي / حاسب", "com.kuraimi", "الكريمي,حاسب,kuraimi,hasib,ام فلوس"),
        WalletCatalogEntry("محفظتي | Mahfazati", "com.mahfazati", "محفظتي,mahfazati"),
        WalletCatalogEntry("فلوسك | Floosak", "com.floosak", "فلوسك,floosak"),
        WalletCatalogEntry("التضامن | Tadhamon", "com.tadhamon", "التضامن,tadhamon"),
        WalletCatalogEntry("الراجحي | AlRajhi", "com.alrajhi", "الراجحي,alrajhi"),
        WalletCatalogEntry("STC Pay", "com.stcpay", "stc pay,stcpay"),
        WalletCatalogEntry("رسائل SMS", "com.google.android.apps.messaging", "بنك,محفظة,حوالة,خصم,ايداع"),
        WalletCatalogEntry("كاش | Cash", "", "كاش,cash")
    )

    private val financialVerbs = listOf(
        "خصم", "تم خصم", "سحب", "شراء", "دفع", "سداد", "صرفت", "دفعت", "مشتريات",
        "إيداع", "ايداع", "استلام", "استلمت", "تم استلام", "حوالة", "تحويل", "ارسال",
        "أضيف", "اضيف", "أضيفت", "راتب", "مكافأة", "استرداد", "مرتجع",
        "debited", "credited", "purchase", "payment", "transfer", "received", "deposit", "spent", "refund"
    )

    private val promotionalWords = listOf(
        "عرض", "عروض", "خصم خاص", "تخفيضات", "كوبون", "هدية", "مجاناً", "مجانا", "مسابقة",
        "اربح", "جائزة", "اشترك", "حمّل", "حمل التطبيق", "تحديث التطبيق", "سجل الآن", "تسجيل جديد",
        "نسبة خصم", "وفّر أكثر", "وفر اكثر", "%", "promo", "offer", "discount", "coupon", "win",
        "prize", "subscribe", "download", "install", "update now"
    )

    private val secretOrAccessWords = listOf(
        "رمز التحقق", "كود التحقق", "رمز التأكيد", "كلمة المرور", "كلمة السر", "otp",
        "verification code", "verification", "login code", "تسجيل الدخول", "دخول جديد", "تم تفعيل"
    )

    private val strongTransactionPhrases = listOf(
        "تم خصم", "تم سحب", "تم دفع", "تم شراء", "تم تحويل", "تم استلام", "تم إيداع",
        "تم سداد", "تم إضافة", "تم اضافه", "حوالة بمبلغ", "دفع بمبلغ", "شراء بمبلغ",
        "debited", "credited", "you spent", "payment of", "transfer of", "purchase at"
    )

    private val cancelledWords = listOf(
        "تم إلغاء العملية", "تم الغاء العملية", "عملية ملغاة", "فشلت العملية", "تم رفض العملية",
        "cancelled", "failed", "declined"
    )

    private val amountRegexes = listOf(
        Regex("(?:مبلغ|بمبلغ|قيمة|بقيمة|amount|amt|total)\\s*[:：]?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE),
        Regex("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:ريال|ر\\.ي|ر\\.س|دولار|جنيه|درهم|YER|SAR|USD|EGP|AED)", RegexOption.IGNORE_CASE),
        Regex("(?:YER|SAR|USD|EGP|AED|\\$)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE)
    )

    fun hasAmount(text: String): Boolean {
        val normalized = BankSmsParserEngine.normalizeDigits(text)
        return amountRegexes.any { it.containsMatchIn(normalized) }
    }

    fun matchSource(
        packageName: String,
        title: String,
        body: String,
        sources: List<WalletSource>
    ): WalletSource? {
        val pkg = packageName.lowercase()
        val text = "${BankSmsParserEngine.normalizeDigits("$title $body")}".lowercase()
        return sources.firstOrNull { source ->
            if (!source.enabled) return@firstOrNull false
            val packageHit = source.packageName.isNotBlank() && (
                pkg == source.packageName.lowercase() ||
                    pkg.contains(source.packageName.lowercase()) ||
                    source.packageName.lowercase().contains(pkg)
                )
            // الكلمات المفتاحية لا تُستخدم وحدها إلا لمصدر بلا اسم حزمة محدد،
            // حتى لا تُقرأ إشعارات تطبيقات عشوائية تطابق كلمة عامة مثل «خصم» أو «بنك».
            val keywordHit = source.packageName.isBlank() &&
                source.keywordList().any { it.length >= 3 && text.contains(it.lowercase()) }
            val nameHit = source.displayName.isNotBlank() &&
                source.displayName.substringBefore("|").trim().length >= 4 &&
                text.contains(source.displayName.lowercase().substringBefore("|").trim())
            packageHit || nameHit || keywordHit
        }
    }

    fun decide(
        packageName: String,
        title: String,
        body: String,
        category: String? = null,
        isGroupSummary: Boolean = false,
        isOngoing: Boolean = false,
        sources: List<WalletSource>,
        captureEnabled: Boolean
    ): CaptureDecision {
        if (!captureEnabled) return CaptureDecision(false, "الرصد التلقائي متوقف من الإعدادات")
        if (isGroupSummary) return CaptureDecision(false, "إشعار تجميعي مكرر")
        if (isOngoing) return CaptureDecision(false, "إشعار مستمر وليس عملية مالية")
        val activeSources = sources.filter { it.enabled }
        if (activeSources.isEmpty()) {
            return CaptureDecision(false, "لم تُحدد أي محفظة أو مصدر موثوق في الإعدادات")
        }

        val combined = "${BankSmsParserEngine.normalizeDigits("$title $body")}".lowercase()
        if (combined.isBlank()) return CaptureDecision(false, "نص فارغ")

        val matched = matchSource(packageName, title, body, activeSources)
            ?: return CaptureDecision(false, "تطبيق غير مُدرج في مصادرك الموثوقة")

        if (secretOrAccessWords.any { combined.contains(it) }) {
            return CaptureDecision(false, "رمز تحقق أو رسالة دخول وليست عملية مالية", matched)
        }
        if (cancelledWords.any { combined.contains(it) }) {
            return CaptureDecision(false, "العملية ملغاة أو فاشلة", matched)
        }
        if (!hasAmount(combined)) {
            return CaptureDecision(false, "لا يوجد مبلغ واضح", matched)
        }
        val hasTransactionVerb = financialVerbs.any { combined.contains(it) }
        val transactionCategory = category?.equals("transaction", ignoreCase = true) == true ||
            category?.equals("android.intent.category.TRANSACTION", ignoreCase = true) == true
        if (!hasTransactionVerb && !transactionCategory) {
            return CaptureDecision(false, "لا توجد صيغة عملية مالية", matched)
        }
        val hasStrongTransaction = strongTransactionPhrases.any { combined.contains(it) }
        if (promotionalWords.any { combined.contains(it) } && !hasStrongTransaction) {
            return CaptureDecision(false, "رسالة إعلانية/ترويجية", matched)
        }

        return CaptureDecision(true, "إشعار مالي من مصدر موثوق", matched)
    }
}
