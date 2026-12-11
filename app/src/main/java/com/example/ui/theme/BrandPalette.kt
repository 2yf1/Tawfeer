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

    // ── ألوان دلالية (ثابتة عبر الأوضاع) ─────────────────────────
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val gold: Color,
    val warning: Color,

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
        lightBackground = Color(0xFFF4F7FB),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFEDF2F8),
        lightBorder = Color(0xFFD3DEEA),
        lightPrimary = Color(0xFF0B3B6F),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFF0F766E),
        lightMuted = Color(0xFF9DB2C8),
        lightSoft = Color(0xFF5E7893),
        lightTextPrimary = Color(0xFF0F1B2D),
        lightTextSecondary = Color(0xFF4A5B70),
        darkBackground = Color(0xFF0A1220),
        darkSurface = Color(0xFF111C2E),
        darkSurfaceVariant = Color(0xFF17253B),
        darkBorder = Color(0xFF24344C),
        darkPrimary = Color(0xFF8FBDEA),
        darkOnPrimary = Color(0xFF06121F),
        darkSecondary = Color(0xFF5ED3C7),
        darkMuted = Color(0xFF33465F),
        darkTextPrimary = Color(0xFFEAF1F8),
        darkTextSecondary = Color(0xFFA7B8CA),
        income = Color(0xFF1B7F4B),
        expense = Color(0xFFC0392B),
        transfer = Color(0xFF1E6FA8),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB36B00),
        heroGradientStart = Color(0xFF071C33),
        heroGradientMid = Color(0xFF0B3B6F),
        heroGradientEnd = Color(0xFF14618F),
        heroContent = Color(0xFFFFFFFF),
        heroMuted = Color(0xFFD6E4F2)
    )

    /** أخضر مالي: مناسب لمن يفضّل لون النمو والادخار. */
    val EMERALD_TRUST = BrandPalette(
        id = TawfeerPaletteId.EMERALD_TRUST,
        displayName = "أخضر مالي",
        lightBackground = Color(0xFFF2F8F4),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFE8F2EC),
        lightBorder = Color(0xFFCADFD2),
        lightPrimary = Color(0xFF0E5C43),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFF2F7D62),
        lightMuted = Color(0xFF9BB8A9),
        lightSoft = Color(0xFF5B7C6B),
        lightTextPrimary = Color(0xFF10221A),
        lightTextSecondary = Color(0xFF455E51),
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
        income = Color(0xFF1B7F4B),
        expense = Color(0xFFC0392B),
        transfer = Color(0xFF1E6FA8),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB36B00),
        heroGradientStart = Color(0xFF062219),
        heroGradientMid = Color(0xFF0E5C43),
        heroGradientEnd = Color(0xFF2F8A61),
        heroContent = Color(0xFFFFFFFF),
        heroMuted = Color(0xFFD8EEE2)
    )

    /** كحلي وذهبي: هوية فاخرة للمحافظ والذهب. */
    val ROYAL_GOLD = BrandPalette(
        id = TawfeerPaletteId.ROYAL_GOLD,
        displayName = "كحلي وذهبي",
        lightBackground = Color(0xFFFAF7F0),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceVariant = Color(0xFFF4EEE1),
        lightBorder = Color(0xFFE4D7BA),
        lightPrimary = Color(0xFF1C2B4A),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightSecondary = Color(0xFF9A7B2F),
        lightMuted = Color(0xFFC3B48D),
        lightSoft = Color(0xFF7A6A45),
        lightTextPrimary = Color(0xFF1A1C24),
        lightTextSecondary = Color(0xFF5C5646),
        darkBackground = Color(0xFF0E1018),
        darkSurface = Color(0xFF171A25),
        darkSurfaceVariant = Color(0xFF202433),
        darkBorder = Color(0xFF353A4E),
        darkPrimary = Color(0xFFE3C778),
        darkOnPrimary = Color(0xFF161203),
        darkSecondary = Color(0xFFBFA35B),
        darkMuted = Color(0xFF3C4157),
        darkTextPrimary = Color(0xFFF4F0E4),
        darkTextSecondary = Color(0xFFC2B99F),
        income = Color(0xFF1B7F4B),
        expense = Color(0xFFC0392B),
        transfer = Color(0xFF1E6FA8),
        gold = Color(0xFFC8A24A),
        warning = Color(0xFFB36B00),
        heroGradientStart = Color(0xFF10131F),
        heroGradientMid = Color(0xFF1C2B4A),
        heroGradientEnd = Color(0xFF6B5726),
        heroContent = Color(0xFFFFF8E7),
        heroMuted = Color(0xFFE7D9B5)
    )

    val all: List<BrandPalette> = listOf(BANKING_NAVY, EMERALD_TRUST, ROYAL_GOLD)

    fun of(id: TawfeerPaletteId): BrandPalette =
        all.firstOrNull { it.id == id } ?: BANKING_NAVY
}
