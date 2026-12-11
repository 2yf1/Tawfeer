package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExchangeRatesState
import com.example.data.model.YerRegion
import com.example.data.model.safeEnum
import com.example.ui.theme.TawfeerPaletteId
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tawfeerDataStore: DataStore<Preferences> by preferencesDataStore(name = "tawfeer_prefs")

class TawfeerPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PALETTE_ID = stringPreferencesKey("brand_palette_id")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_CODE = stringPreferencesKey("pin_code")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val COACH_MARKS_SEEN = booleanPreferencesKey("coach_marks_seen")
        val YER_REGION = stringPreferencesKey("yer_region")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")
        val USD_TO_YER_SANAA = doublePreferencesKey("usd_to_yer_sanaa")
        val SAR_TO_YER_SANAA = doublePreferencesKey("sar_to_yer_sanaa")
        val USD_TO_YER_ADEN = doublePreferencesKey("usd_to_yer_aden")
        val SAR_TO_YER_ADEN = doublePreferencesKey("sar_to_yer_aden")
        val GOLD_24_USD = doublePreferencesKey("gold_24_usd")
        val SILVER_USD = doublePreferencesKey("silver_usd")
    }

    val themePreference: Flow<ThemePreference> = context.tawfeerDataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            ThemePreference.LIGHT.name -> ThemePreference.LIGHT
            ThemePreference.DARK.name -> ThemePreference.DARK
            else -> ThemePreference.SYSTEM
        }
    }

    val paletteId: Flow<TawfeerPaletteId> = context.tawfeerDataStore.data.map { prefs ->
        safeEnum(prefs[Keys.PALETTE_ID], TawfeerPaletteId.BANKING_NAVY)
    }

    val appLockEnabled: Flow<Boolean> = context.tawfeerDataStore.data.map { it[Keys.APP_LOCK_ENABLED] ?: false }
    val pinCode: Flow<String> = context.tawfeerDataStore.data.map { it[Keys.PIN_CODE] ?: "0000" }
    val onboardingSeen: Flow<Boolean> = context.tawfeerDataStore.data.map { it[Keys.ONBOARDING_SEEN] ?: false }
    val coachMarksSeen: Flow<Boolean> = context.tawfeerDataStore.data.map { it[Keys.COACH_MARKS_SEEN] ?: false }
    val displayCurrency: Flow<String> = context.tawfeerDataStore.data.map { it[Keys.DISPLAY_CURRENCY] ?: "YER" }

    val exchangeRates: Flow<ExchangeRatesState> = context.tawfeerDataStore.data.map { prefs ->
        val region = if (prefs[Keys.YER_REGION] == YerRegion.ADEN.name) YerRegion.ADEN else YerRegion.SANAA
        ExchangeRatesState(
            yerRegion = region,
            usdToYerSanaa = prefs[Keys.USD_TO_YER_SANAA] ?: 535.0,
            sarToYerSanaa = prefs[Keys.SAR_TO_YER_SANAA] ?: 141.0,
            usdToYerAden = prefs[Keys.USD_TO_YER_ADEN] ?: 2050.0,
            sarToYerAden = prefs[Keys.SAR_TO_YER_ADEN] ?: 538.0,
            gold24PerGramUsd = prefs[Keys.GOLD_24_USD] ?: 85.0,
            silverPerGramUsd = prefs[Keys.SILVER_USD] ?: 1.05
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.tawfeerDataStore.edit { it[Keys.THEME_MODE] = theme.name }
    }

    suspend fun setPaletteId(paletteId: TawfeerPaletteId) {
        context.tawfeerDataStore.edit { it[Keys.PALETTE_ID] = paletteId.name }
    }

    suspend fun setAppLock(enabled: Boolean, pin: String? = null) {
        context.tawfeerDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = enabled
            if (pin != null && pin.length == 4) {
                prefs[Keys.PIN_CODE] = pin
            }
        }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        context.tawfeerDataStore.edit { it[Keys.ONBOARDING_SEEN] = seen }
    }

    suspend fun setCoachMarksSeen(seen: Boolean) {
        context.tawfeerDataStore.edit { it[Keys.COACH_MARKS_SEEN] = seen }
    }

    suspend fun setDisplayCurrency(currency: String) {
        context.tawfeerDataStore.edit { it[Keys.DISPLAY_CURRENCY] = currency }
    }

    suspend fun updateRates(
        yerRegion: YerRegion,
        usdToYerSanaa: Double,
        sarToYerSanaa: Double,
        usdToYerAden: Double,
        sarToYerAden: Double,
        gold24Usd: Double,
        silverUsd: Double
    ) {
        context.tawfeerDataStore.edit { prefs ->
            prefs[Keys.YER_REGION] = yerRegion.name
            prefs[Keys.USD_TO_YER_SANAA] = usdToYerSanaa.coerceAtLeast(1.0)
            prefs[Keys.SAR_TO_YER_SANAA] = sarToYerSanaa.coerceAtLeast(1.0)
            prefs[Keys.USD_TO_YER_ADEN] = usdToYerAden.coerceAtLeast(1.0)
            prefs[Keys.SAR_TO_YER_ADEN] = sarToYerAden.coerceAtLeast(1.0)
            prefs[Keys.GOLD_24_USD] = gold24Usd.coerceAtLeast(1.0)
            prefs[Keys.SILVER_USD] = silverUsd.coerceAtLeast(0.1)
        }
    }
}
