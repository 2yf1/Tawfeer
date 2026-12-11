package com.example.domain.ai

/**
 * حارس نطاق مساعد توفير:
 * يضمن ألا يجيب المساعد إلا عن بيانات المستخدم داخل التطبيق أو عن طريقة استخدام توفير،
 * ويرفض أي سؤال خارج النطاق المالي/التطبيقي بشكل ثابت وواضح.
 */
enum class CopilotScope {
    FINANCIAL,
    GREETING,
    OUT_OF_SCOPE
}

object CopilotScopeGuard {

    const val REFUSAL_MESSAGE =
        "أعتذر، أنا مساعد «توفير» المالي فقط. أستطيع مساعدتك في رصيدك، مصاريفك، ميزانياتك، " +
            "أهدافك، ديونك، الجمعيات، الذهب والزكاة، أو في طريقة تسجيل عملية داخل التطبيق."

    private val financialKeywords = listOf(
        "رصيد", "ارصده", "أرصدة", "حساب", "حسابي", "محفظة", "محافظ", "بنك", "مصرف",
        "مصروف", "مصاريف", "صرفت", "صرف", "دخل", "راتب", "ايداع", "إيداع", "سحب", "خصم",
        "تحويل", "حوالة", "استرداد", "ميزانية", "ميزانيات", "ادخار", "هدف", "أهداف", "توفير",
        "دين", "ديون", "سلفة", "سلف", "جمعية", "جمعيات", "زكاة", "ذهب", "فضة", "نصاب",
        "فاتورة", "فواتير", "تقرير", "تقارير", "شهر", "شهري", "أسبوع", "اليوم", "سعر الصرف",
        "دولار", "ريال", "سعودي", "يمني", "عملة", "عملات", "تصدير", "pdf", "كشف", "دفعت",
        "اشتريت", "شراء", "مشتريات", "قرض", "سداد", "قسط", "أقساط", "قبض", "استلام",
        "balance", "expense", "income", "budget", "debt", "savings", "zakat", "transfer"
    )

    private val appKeywords = listOf(
        "توفير", "تطبيق", "التطبيق", "تسجيل", "أسجل", "اسجل", "أضيف", "اضيف", "إضافة", "اضافة",
        "كيف", "طريقة", "شرح", "مساعدة", "ساعدني", "إشعارات", "اشعارات", "رصد", "تلقائي",
        "محفظتي", "جيب", "ون كاش", "الكريمي", "فلوسك", "التضامن", "الراجحي", "stc pay",
        "انجليزي", "english", "help", "how", "app", "notification"
    )

    private val greetingWords = listOf(
        "السلام عليكم", "سلام", "مرحبا", "مرحباً", "أهلاً", "اهلا", "هاي", "هلا", "صباح الخير", "مساء الخير"
    )

    private val outOfScopeIndicators = listOf(
        "قصيدة", "شعر", "نكتة", "ضحكة", "كورة", "مباراة", "لاعب", "فيلم", "مسلسل", "أغنية", "اغنية",
        "سياسة", "رئيس", "ملك", "حرب", "طقس", "برمجة", "كود بايثون", "وصفة", "طبخ", "سفر", "فندق",
        "ترجمة", "اكتب لي", "من هو", "ما هي عاصمة", "تاريخ", "دين اسلامي", "فتوى", "حديث", "قرآن",
        "doctor", "recipe", "football", "movie", "poem", "politics", "weather"
    )

    fun classify(query: String): CopilotScope {
        val text = query.trim().lowercase()
        if (text.isBlank()) return CopilotScope.OUT_OF_SCOPE

        val hasOutOfScope = outOfScopeIndicators.any { text.contains(it) }
        val hasFinancial = financialKeywords.any { text.contains(it) }
        val hasApp = appKeywords.any { text.contains(it) }
        val hasCurrencyOrNumber = Regex("\\d").containsMatchIn(text) ||
            listOf("ريال", "دولار", "سعودي", "yer", "sar", "usd").any { text.contains(it) }

        // الأسئلة الصريحة خارج النطاق تُرفض حتى لو احتوت كلمة مالية عرضية
        if (hasOutOfScope && !hasFinancial) return CopilotScope.OUT_OF_SCOPE

        if (hasFinancial || (hasApp && hasCurrencyOrNumber)) return CopilotScope.FINANCIAL

        val isShortGreeting = text.length <= 25 && greetingWords.any { text.contains(it) }
        if (isShortGreeting) return CopilotScope.GREETING

        if (hasApp) return CopilotScope.FINANCIAL

        return CopilotScope.OUT_OF_SCOPE
    }

    fun greetingResponse(): String =
        "أهلاً بك في مساعد «توفير»! 👋\n" +
            "يمكنني إخبارك برصيدك الحالي، تحليل مصاريفك، حالة ميزانياتك وديونك وجمعياتك، " +
            "أو مساعدتك في تسجيل عملية جديدة. اسألني مثلاً: «كم صرفت هذا الشهر؟» أو «ما أعلى فئة إنفاق عندي؟»"
}
