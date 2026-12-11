package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.NotificationInboxStore
import com.example.data.local.NotificationSettingsStore
import com.example.data.model.FinancialTransaction
import com.example.data.model.NotificationReviewStatus
import com.example.data.model.StoredNotification
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.firebase.TawfeerRepository
import com.example.data.prefs.TawfeerPreferences
import com.example.domain.money.MoneyMath
import com.example.notifications.TawfeerNotificationPublisher
import com.example.parser.BankSmsParserEngine
import com.example.parser.NotificationCapturePolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * يقرأ الإشعارات الواردة فقط من المصادر التي اختارها المستخدم بنفسه،
 * ويحفظ كل عملية مرصودة في مركز الإشعارات مع إشعار على الهاتف للموافقة أو الرفض لاحقاً.
 */
class TawfeerNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val accountKey: String
        get() = runCatching {
            Firebase.auth.currentUser?.uid.orEmpty()
        }.getOrDefault("")

    private val inboxStore: NotificationInboxStore
        get() = NotificationInboxStore(applicationContext, accountKey)

    private val settingsStore: NotificationSettingsStore
        get() = NotificationSettingsStore(applicationContext, accountKey)

    override fun onListenerConnected() {
        super.onListenerConnected()
        TawfeerNotificationPublisher.ensureChannels(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        // تجاهل إشعارات توفير نفسها
        if (pkg == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { text }
        if (title.isBlank() && body.isBlank()) return

        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0

        serviceScope.launch {
            runCatching {
                val captureEnabled = settingsStore.snapshotEnabled()
                val sources = settingsStore.snapshotSources()
                val decision = NotificationCapturePolicy.decide(
                    packageName = pkg,
                    title = title,
                    body = body,
                    category = notification.category,
                    isGroupSummary = isGroupSummary,
                    isOngoing = isOngoing,
                    sources = sources,
                    captureEnabled = captureEnabled
                )
                if (!decision.capture) {
                    Log.d(TAG, "Ignored from $pkg: ${decision.reason}")
                    return@runCatching
                }

                val combined = listOf(title, body)
                    .filter { it.isNotBlank() }
                    .joinToString(" - ")
                val parsed = BankSmsParserEngine.parseText(
                    rawText = combined,
                    packageName = pkg,
                    source = TransactionSource.AUTO_NOTIFICATION
                ) ?: return@runCatching
                if (parsed.amount <= 0.0) return@runCatching

                val appLabel = runCatching {
                    val appInfo = packageManager.getApplicationInfo(pkg, 0)
                    packageManager.getApplicationLabel(appInfo).toString()
                }.getOrDefault(pkg)

                // إشعارات الحوالات بين الأشخاص ليست تحويلاً بين حسابات المستخدم،
                // لذلك تُصنّف وارداً أو صادراً حتى تُعتمد في حساب واحد دون طلب حساب مستلم.
                val effectiveType = if (parsed.type == TransactionType.TRANSFER) {
                    val incomingWords = listOf(
                        "تم استلام", "استلمت", "استلام", "أضيف", "اضيف", "إيداع", "ايداع",
                        "credited", "received", "deposit"
                    )
                    if (incomingWords.any { combined.contains(it) }) TransactionType.INCOME
                    else TransactionType.EXPENSE
                } else parsed.type

                val matchedSource = decision.matchedSource
                val linkedAccountId = matchedSource?.linkedAccountId.orEmpty()
                val autoPost = matchedSource?.autoPost == true && linkedAccountId.isNotBlank()

                val item = StoredNotification(
                    id = "${pkg}_${sbn.postTime}_${parsed.amount.toLong()}",
                    accountId = linkedAccountId,
                    packageName = pkg,
                    appLabel = appLabel,
                    title = title,
                    body = body,
                    rawText = combined,
                    postedAtMillis = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
                    amount = parsed.amount,
                    currency = parsed.currency,
                    type = effectiveType.name,
                    category = parsed.categoryGuess,
                    merchant = parsed.merchant,
                    providerName = parsed.providerName
                )

                val added = inboxStore.addIfNew(item)
                if (added) {
                    val posted = if (autoPost) {
                        autoPostNotification(item, linkedAccountId)
                    } else false
                    TawfeerNotificationPublisher.publishCaptured(
                        context = applicationContext,
                        item = item,
                        autoPosted = posted
                    )
                    Log.d(
                        TAG,
                        "Captured financial notification from $pkg: ${parsed.amount} ${parsed.currency} " +
                            "autoPosted=$posted account=$linkedAccountId"
                    )
                }
            }.onFailure { error ->
                Log.w(TAG, "Failed to process notification from $pkg", error)
            }
        }
    }

    /**
     * تسجيل تلقائي لعملية من مصدر ربطه المستخدم بحساب وفعّل له «تسجيل تلقائي».
     * عند أي فشل يبقى الإشعار في «بانتظار المراجعة» حتى يعتمده المستخدم يدوياً.
     */
    private suspend fun autoPostNotification(item: StoredNotification, accountId: String): Boolean {
        if (accountId.isBlank() || Firebase.auth.currentUser == null) return false
        return runCatching {
            val prefs = TawfeerPreferences(applicationContext)
            val rates = prefs.exchangeRates.first()
            val displayCurrency = prefs.displayCurrency.first()
            val repository = TawfeerRepository(applicationContext)
            val tx = FinancialTransaction(
                accountId = accountId,
                type = item.type,
                amount = item.amount,
                amountMinor = MoneyMath.doubleToMinorUnits(item.amount, item.currency),
                currency = item.currency,
                category = item.category,
                merchant = item.merchant,
                note = item.body.take(200),
                source = TransactionSource.AUTO_NOTIFICATION.name,
                providerName = item.providerName,
                idempotencyKey = "notif_${item.id}",
                occurredAtMillis = item.postedAtMillis
            )
            repository.postLedgerTransaction(tx, rates, displayCurrency)
                .onSuccess { transactionId ->
                    inboxStore.updateStatus(
                        id = item.id,
                        status = NotificationReviewStatus.APPROVED,
                        accountId = accountId,
                        transactionId = transactionId
                    )
                }
                .isSuccess
        }.getOrElse { error ->
            Log.w(TAG, "Auto-post failed for ${item.id}", error)
            false
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "TawfeerNotifListener"
    }
}
