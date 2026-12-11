package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * ═══════════════════════════════════════════════════════════════════════
 *  ملف الهوية البصرية الوحيد لتطبيق توفير  |  TAWFEER BRAND PALETTE
 * ═══════════════════════════════════════════════════════════════════════
 *
 *  الهوية الحالية: Monochromatic Cool
 *  لوحة رمادية باردة موحدة للوضعين الفاتح والداكن، مبنية على ست درجات:
 *
 *    #06141B  الخلفيات الداكنة والعناوين والأزرار الرئيسية
 *    #11212D  البطاقات والأسطح الثانوية
 *    #253745  الحدود والعناصر الفرعية
 *    #4A5C6A  Accent Color والعناصر النشطة
 *    #9BA8AB  النصوص الثانوية والأسطح الخفيفة
 *    #CCD0CF  الخلفيات الفاتحة والنصوص في الوضع الداكن
 *
 *  كل واجهات التطبيق تقرأ ألوانها من هنا فقط. عدّل القيم أدناه وستتغيّر
 *  الأزرار والبطاقات والخلفيات والأيقونات والرسوم وشريط الرصيد تلقائياً.
 */
enum class TawfeerPaletteId(val labelAr: String) {
    BANKING_NAVY("رمادي بارد موحد")
}

data class BrandPalette(
    val id: TawfeerPaletteId,
    val displayName: String,

    // ── الوضع الفاتح ──────────────────────────────────────────────
    val lightBackground: Color,
    val lightSurface: Color,
    val lightSurfaceVariant: Color,
    val lightBorder: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightSecondary: Color,
    val lightMuted: Color,
    val lightSoft: Color,
    val lightTextPrimary: Color,
    val lightTextSecondary: Color,

    // ── الوضع الداكن ──────────────────────────────────────────────
    val darkBackground: Color,
    val darkSurface: Color,
    val darkSurfaceVariant: Color,
    val darkBorder: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkSecondary: Color,
    val darkMuted: Color,
    val darkTextPrimary: Color,
    val darkTextSecondary: Color,

    // ── ألوان دلالية: نسخة للوضع الفاتح ونسخة عالية التباين للداكن ──
    // داخل الهوية أحادية اللون نستخدم تدرجات الرمادي البارد للتمييز،
    // مع الاعتماد على الأيقونات والإشارات (+/−) في توضيح الدخل والمصروف.
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val gold: Color,
    val warning: Color,
    val incomeDark: Color,
    val expenseDark: Color,
    val transferDark: Color,
    val goldDark: Color,
    val warningDark: Color,

    // ── تدرّج بطاقة الرصيد الرئيسية ───────────────────────────────
    val heroGradientStart: Color,
    val heroGradientMid: Color,
    val heroGradientEnd: Color,
    val heroContent: Color,
    val heroMuted: Color
)

object TawfeerPalettes {

    private val DEEPEST = Color(0xFF06141B)
    private val DARK_SURFACE = Color(0xFF11212D)
    private val BORDER_TONE = Color(0xFF253745)
    private val ACCENT = Color(0xFF4A5C6A)
    private val MUTED_TONE = Color(0xFF9BA8AB)
    private val LIGHT_TONE = Color(0xFFCCD0CF)

    /**
     * اللوحة الموحدة المعتمدة:
     * خلفية فاتحة #CCD0CF، بطاقات أفتح قليلاً، نصوص #06141B،
     * ووضع داكن بخلفية #06141B وبطاقات #11212D و#253745 ونصوص #CCD0CF.
     */
    val COOL_MONOCHROME = BrandPalette(
        id = TawfeerPaletteId.BANKING_NAVY,
        displayName = "رمادي بارد موحد",

        // الوضع الفاتح
        lightBackground = LIGHT_TONE,
        lightSurface = Color(0xFFF1F3F3),
        lightSurfaceVariant = Color(0xFFDDE1E1),
        lightBorder = MUTED_TONE,
        lightPrimary = DEEPEST,
        lightOnPrimary = LIGHT_TONE,
        lightSecondary = ACCENT,
        lightMuted = MUTED_TONE,
        lightSoft = BORDER_TONE,
        lightTextPrimary = DEEPEST,
        lightTextSecondary = BORDER_TONE,

        // الوضع الداكن
        darkBackground = DEEPEST,
        darkSurface = DARK_SURFACE,
        darkSurfaceVariant = BORDER_TONE,
        darkBorder = ACCENT,
        darkPrimary = LIGHT_TONE,
        darkOnPrimary = DEEPEST,
        darkSecondary = MUTED_TONE,
        darkMuted = ACCENT,
        darkTextPrimary = LIGHT_TONE,
        darkTextSecondary = MUTED_TONE,

        // ألوان دلالية — تدرجات باردة من نفس اللوحة
        income = ACCENT,
        expense = DEEPEST,
        transfer = BORDER_TONE,
        gold = MUTED_TONE,
        warning = ACCENT,
        incomeDark = LIGHT_TONE,
        expenseDark = MUTED_TONE,
        transferDark = MUTED_TONE,
        goldDark = MUTED_TONE,
        warningDark = LIGHT_TONE,

        // التدرّج الرئيسي
        heroGradientStart = DEEPEST,
        heroGradientMid = DARK_SURFACE,
        heroGradientEnd = BORDER_TONE,
        heroContent = LIGHT_TONE,
        heroMuted = MUTED_TONE
    )

    /** الاسم السابق محفوظ كمرجع حتى لا يتأثر أي كود قديم. */
    val BANKING_NAVY: BrandPalette = COOL_MONOCHROME

    val all: List<BrandPalette> = listOf(COOL_MONOCHROME)

    fun of(id: TawfeerPaletteId): BrandPalette = COOL_MONOCHROME
}
