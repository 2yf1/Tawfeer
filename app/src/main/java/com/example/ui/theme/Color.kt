package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * ⚠️ لا تعدّل الألوان هنا.
 * ملف الهوية البصرية الرسمي هو: ui/theme/BrandPalette.kt
 *
 * هذه القيم aliases قديمة تُشتق تلقائياً من اللوحة الافتراضية «كحلي مصرفي»
 * للحفاظ على توافق أي كود قديم. كل الواجهات الجديدة تقرأ من MaterialTheme
 * أو LocalTawfeerColors المشتقة من BrandPalette.
 */
private val default = TawfeerPalettes.BANKING_NAVY

val TawfeerLightBg: Color = default.lightBackground
val TawfeerLightSurface: Color = default.lightSurface
val TawfeerLightSurfaceVariant: Color = default.lightSurfaceVariant
val TawfeerLightBorder: Color = default.lightBorder
val TawfeerLightPrimary: Color = default.lightPrimary
val TawfeerLightSecondary: Color = default.lightSecondary
val TawfeerLightMuted: Color = default.lightMuted
val TawfeerLightSoft: Color = default.lightSoft
val TawfeerLightTextPrimary: Color = default.lightTextPrimary
val TawfeerLightTextSecondary: Color = default.lightTextSecondary

val TawfeerDarkBg: Color = default.darkBackground
val TawfeerDarkSurface: Color = default.darkSurface
val TawfeerDarkSurfaceVariant: Color = default.darkSurfaceVariant
val TawfeerDarkBorder: Color = default.darkBorder
val TawfeerDarkPrimary: Color = default.darkPrimary
val TawfeerDarkSecondary: Color = default.darkSecondary
val TawfeerDarkMuted: Color = default.darkMuted
val TawfeerDarkTextPrimary: Color = default.darkTextPrimary
val TawfeerDarkTextSecondary: Color = default.darkTextSecondary

val IncomeLight: Color = default.income
val IncomeDark: Color = default.income
val ExpenseLight: Color = default.expense
val ExpenseDark: Color = default.expense
val TransferLight: Color = default.transfer
val TransferDark: Color = default.transfer
val GoldAccentLight: Color = default.gold
val GoldAccentDark: Color = default.gold
val WarningLight: Color = default.warning
val WarningDark: Color = default.warning
