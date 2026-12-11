package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.NotificationReviewStatus
import com.example.data.model.StoredNotification
import com.example.data.model.WalletSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notificationInboxStore by preferencesDataStore(name = "tawfeer_notification_inbox")
private val Context.notificationSettingsStore by preferencesDataStore(name = "tawfeer_notification_settings")

/**
 * مخزن محلي دائم لكل الإشعارات الملتقطة من المحافظ والبنوك.
 * يحفظ الإشعارات حتى لو لم ينقرها المستخدم، ويسمح بتعديل قرار الموافقة/الرفض في أي وقت.
 */
class NotificationInboxStore(
    private val context: Context,
    accountKey: String = ""
) {

    private val suffix = accountKey.trim().lowercase()
        .replace(Regex("[^a-z0-9]"), "")
        .take(40)
        .ifBlank { "default" }

    private fun itemsKey() = stringPreferencesKey("notification_items_json_$suffix")

    val notifications: Flow<List<StoredNotification>> =
        context.notificationInboxStore.data.map { prefs ->
            StoredNotification.listFromJson(prefs[itemsKey()])
                .sortedByDescending { it.postedAtMillis }
        }

    suspend fun snapshot(): List<StoredNotification> =
        StoredNotification.listFromJson(context.notificationInboxStore.data.first()[itemsKey()])

    /**
     * يضيف إشعاراً جديداً مع منع التكرار (نفس الرسالة/نفس التطبيق خلال ساعتين، أو نفس المعرّف).
     * يعيد true إذا أُضيف فعلاً.
     */
    suspend fun addIfNew(item: StoredNotification): Boolean {
        var added = false
        context.notificationInboxStore.edit { prefs ->
            val current = StoredNotification.listFromJson(prefs[itemsKey()])
            val duplicate = current.any { existing ->
                existing.id == item.id ||
                    (existing.packageName == item.packageName &&
                        normalize(existing.body) == normalize(item.body) &&
                        existing.amount == item.amount &&
                        kotlin.math.abs(existing.postedAtMillis - item.postedAtMillis) < 2L * 60 * 60 * 1000)
            }
            if (!duplicate) {
                val merged = (listOf(item) + current)
                    .distinctBy { it.id }
                    .sortedByDescending { it.postedAtMillis }
                    .take(MAX_ITEMS)
                prefs[itemsKey()] = StoredNotification.listToJson(merged)
                added = true
            }
        }
        return added
    }

    suspend fun updateStatus(
        id: String,
        status: NotificationReviewStatus,
        accountId: String? = null,
        transactionId: String? = null,
        clearTransactionId: Boolean = false
    ) {
        context.notificationInboxStore.edit { prefs ->
            val current = StoredNotification.listFromJson(prefs[itemsKey()])
            val updated = current.map { item ->
                if (item.id != id) return@map item
                item.copy(
                    status = status.name,
                    accountId = accountId ?: item.accountId,
                    transactionId = when {
                        clearTransactionId -> ""
                        transactionId != null -> transactionId
                        else -> item.transactionId
                    },
                    reviewedAtMillis = if (status == NotificationReviewStatus.PENDING) null else System.currentTimeMillis()
                )
            }
            prefs[itemsKey()] = StoredNotification.listToJson(updated)
        }
    }

    suspend fun remove(id: String) {
        context.notificationInboxStore.edit { prefs ->
            val current = StoredNotification.listFromJson(prefs[itemsKey()])
            prefs[itemsKey()] = StoredNotification.listToJson(current.filterNot { it.id == id })
        }
    }

    suspend fun removeResolved() {
        context.notificationInboxStore.edit { prefs ->
            val current = StoredNotification.listFromJson(prefs[itemsKey()])
            prefs[itemsKey()] = StoredNotification.listToJson(
                current.filter { it.statusEnum() == NotificationReviewStatus.PENDING }
            )
        }
    }

    suspend fun clearAll() {
        context.notificationInboxStore.edit { prefs -> prefs[itemsKey()] = "[]" }
    }

    suspend fun findByTransactionId(transactionId: String): StoredNotification? {
        if (transactionId.isBlank()) return null
        return snapshot().firstOrNull { it.transactionId == transactionId }
    }

    private fun normalize(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().lowercase()

    private companion object {
        const val MAX_ITEMS = 300
    }
}

/**
 * إعدادات الرصد التلقائي: مفتاح التشغيل + قائمة المصادر الموثوقة التي حددها المستخدم.
 * لا يتم التقاط أي إشعار إلا إذا كان من مصدر ضمن هذه القائمة.
 */
class NotificationSettingsStore(
    private val context: Context,
    accountKey: String = ""
) {

    private val suffix = accountKey.trim().lowercase()
        .replace(Regex("[^a-z0-9]"), "")
        .take(40)
        .ifBlank { "default" }

    private fun enabledKey() = booleanPreferencesKey("capture_enabled_$suffix")
    private fun sourcesKey() = stringPreferencesKey("wallet_sources_json_$suffix")

    val enabled: Flow<Boolean> = context.notificationSettingsStore.data.map { it[enabledKey()] ?: true }

    val sources: Flow<List<WalletSource>> = context.notificationSettingsStore.data.map { prefs ->
        WalletSource.listFromJson(prefs[sourcesKey()])
    }

    suspend fun setEnabled(value: Boolean) {
        context.notificationSettingsStore.edit { it[enabledKey()] = value }
    }

    suspend fun snapshotEnabled(): Boolean =
        context.notificationSettingsStore.data.first()[enabledKey()] ?: true

    suspend fun snapshotSources(): List<WalletSource> =
        WalletSource.listFromJson(context.notificationSettingsStore.data.first()[sourcesKey()])

    suspend fun upsertSource(source: WalletSource) {
        context.notificationSettingsStore.edit { prefs ->
            val current = WalletSource.listFromJson(prefs[sourcesKey()])
            val exists = current.any {
                it.id == source.id ||
                    (source.packageName.isNotBlank() && it.packageName.equals(source.packageName, ignoreCase = true)) ||
                    (source.packageName.isBlank() && it.displayName.equals(source.displayName, ignoreCase = true))
            }
            val merged = if (exists) {
                current.map {
                    if (it.id == source.id ||
                        (source.packageName.isNotBlank() && it.packageName.equals(source.packageName, ignoreCase = true)) ||
                        (source.packageName.isBlank() && it.displayName.equals(source.displayName, ignoreCase = true))
                    ) {
                        source.copy(id = it.id)
                    } else it
                }
            } else {
                current + source
            }
            prefs[sourcesKey()] = WalletSource.listToJson(merged.distinctBy { it.id })
        }
    }

    suspend fun removeSource(id: String) {
        context.notificationSettingsStore.edit { prefs ->
            val current = WalletSource.listFromJson(prefs[sourcesKey()])
            prefs[sourcesKey()] = WalletSource.listToJson(current.filterNot { it.id == id })
        }
    }

    suspend fun toggleSource(id: String, enabledValue: Boolean) {
        context.notificationSettingsStore.edit { prefs ->
            val current = WalletSource.listFromJson(prefs[sourcesKey()])
            prefs[sourcesKey()] = WalletSource.listToJson(
                current.map { if (it.id == id) it.copy(enabled = enabledValue) else it }
            )
        }
    }
}
