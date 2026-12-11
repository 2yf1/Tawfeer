package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * ═══════════════════════════════════════════════════════════════════════
 *  ملف الهوية البصرية الوحيد لتطبيق توفير  |  TAWFEER BRAND PALETTE
 * ═══════════════════════════════════════════════════════════════════════
 *
 *  عدّل الألوان من هذا الملف فقط، وستتغيّر كل شاشات التطبيق تلقائياً:
 *  الأزرار، البطاقات، الخلفيات، الأيقونات، الرسوم البيانية، شريط الرصيد.
 *
 *  الألوان الحالية مستوحاة من لوحات مصرفية هادئة:
 *  كحلي عميق + أخضر مالي + ذهبي مصرفي.
 *
 *  لإضافة هوية جديدة: انسخ إحدى المجموعات أدناه وعدّل القيم، ثم أضفها
 *  إلى TawfeerPalettes وTawfeerPaletteId، وستظهر تلقائياً في الإعدادات.
 */
enum class TawfeerPaletteId(val labelAr: String) {
    BANKING_NAVY("كحلي مصرفي"),
    EMERALD_TRUST("أخضر مالي"),
    ROYAL_GOLD("كحلي وذهبي")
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
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val gold: Color,
    val warning: Color,
    // نسخ عالية التباين للوضع الداكن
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

    /** الافتراضي: كحلي مصرفي هادئ + لمسات ذهبية. */
    val BANKING_NAVY = BrandPalette(
        id = TawfeerPaletteId.BANKING_NAVY,
        displayName = "كحلي مصرفي",
        lightBackground = Color(0xFFF6F8FB),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFEEF2F7),
        lightBorder = Color(0xFFD2DCE8),
        lightPrimary = Color(0xFF0B3B6F),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFF0F766E),
        lightMuted = Color(0xFF9AAEC4),
        lightSoft = Color(0xFF5E7893),
        lightTextPrimary = Color(0xFF0F172A),
        lightTextSecondary = Color(0xFF475467),
        darkBackground = Color(0xFF0A101C),
        darkSurface = Color(0xFF111827),
        darkSurfaceVariant = Color(0xFF1A2438),
        darkBorder = Color(0xFF273449),
        darkPrimary = Color(0xFF8AB6EA),
        darkOnPrimary = Color(0xFF06121F),
        darkSecondary = Color(0xFF5EA8F7),
        darkMuted = Color(0xFF33465F),
        darkTextPrimary = Color(0xFFE6EDF7),
        darkTextSecondary = Color(0xFF98A9BD),
        income = Color(0xFF12805C),
        expense = Color(0xFFD92D20),
        transfer = Color(0xFF175CD3),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB54708),
        incomeDark = Color(0xFF4ADE80),
        expenseDark = Color(0xFFF97066),
        transferDark = Color(0xFF84ADFF),
        goldDark = Color(0xFFE3C778),
        warningDark = Color(0xFFFDB022),
        heroGradientStart = Color(0xFF071A2F),
        heroGradientMid = Color(0xFF0B3B6F),
        heroGradientEnd = Color(0xFF1D4ED8),
        heroContent = Color(0xFFFFFFFF),
        heroMuted = Color(0xFFCBD9EA)
    )

    /** أخضر مالي: مناسب لمن يفضّل لون النمو والادخار. */
    val EMERALD_TRUST = BrandPalette(
        id = TawfeerPaletteId.EMERALD_TRUST,
        displayName = "أخضر مالي",
        lightBackground = Color(0xFFF4F9F6),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFE8F2EC),
        lightBorder = Color(0xFFC9DED3),
        lightPrimary = Color(0xFF0E5C43),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFF2F7D62),
        lightMuted = Color(0xFF9BB8A9),
        lightSoft = Color(0xFF5B7C6B),
        lightTextPrimary = Color(0xFF0B1F16),
        lightTextSecondary = Color(0xFF415A4D),
        darkBackground = Color(0xFF0B1511),
        darkSurface = Color(0xFF12201A),
        darkSurfaceVariant = Color(0xFF192B23),
        darkBorder = Color(0xFF284034),
        darkPrimary = Color(0xFF7FD6B5),
        darkOnPrimary = Color(0xFF05130D),
        darkSecondary = Color(0xFF9BD8BF),
        darkMuted = Color(0xFF2F4A3D),
        darkTextPrimary = Color(0xFFE9F5EE),
        darkTextSecondary = Color(0xFFA8C2B3),
        income = Color(0xFF12805C),
        expense = Color(0xFFD92D20),
        transfer = Color(0xFF175CD3),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB54708),
        incomeDark = Color(0xFF4ADE80),
        expenseDark = Color(0xFFF97066),
        transferDark = Color(0xFF84ADFF),
        goldDark = Color(0xFFE3C778),
        warningDark = Color(0xFFFDB022),
        heroGradientStart = Color(0xFF052A1D),
        heroGradientMid = Color(0xFF065F46),
        heroGradientEnd = Color(0xFF0E9384),
        heroContent = Color(0xFFFFFFFF),
        heroMuted = Color(0xFFD8EEE2)
    )

    /** كحلي وذهبي: هوية فاخرة للمحافظ والذهب. */
    val ROYAL_GOLD = BrandPalette(
        id = TawfeerPaletteId.ROYAL_GOLD,
        displayName = "كحلي وذهبي",
        lightBackground = Color(0xFFFAF8F3),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFF4EEE1),
        lightBorder = Color(0xFFE4D7BA),
        lightPrimary = Color(0xFF1E2A4A),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFFB7791F),
        lightMuted = Color(0xFFC3B48D),
        lightSoft = Color(0xFF7A6A45),
        lightTextPrimary = Color(0xFF1A1C24),
        lightTextSecondary = Color(0xFF5C5646),
        darkBackground = Color(0xFF0C0F17),
        darkSurface = Color(0xFF151925),
        darkSurfaceVariant = Color(0xFF202433),
        darkBorder = Color(0xFF353A4E),
        darkPrimary = Color(0xFFE3C778),
        darkOnPrimary = Color(0xFF161203),
        darkSecondary = Color(0xFFBFA35B),
        darkMuted = Color(0xFF3C4157),
        darkTextPrimary = Color(0xFFF4F0E4),
        darkTextSecondary = Color(0xFFC2B99F),
        income = Color(0xFF12805C),
        expense = Color(0xFFD92D20),
        transfer = Color(0xFF175CD3),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB54708),
        incomeDark = Color(0xFF4ADE80),
        expenseDark = Color(0xFFF97066),
        transferDark = Color(0xFF84ADFF),
        goldDark = Color(0xFFE3C778),
        warningDark = Color(0xFFFDB022),
        heroGradientStart = Color(0xFF10131F),
        heroGradientMid = Color(0xFF1E2A4A),
        heroGradientEnd = Color(0xFF8A6A1F),
        heroContent = Color(0xFFFFF8E7),
        heroMuted = Color(0xFFE7D9B5)
    )

    val all: List<BrandPalette> = listOf(BANKING_NAVY, EMERALD_TRUST, ROYAL_GOLD)

    fun of(id: TawfeerPaletteId): BrandPalette =
        all.firstOrNull { it.id == id } ?: BANKING_NAVY
}
