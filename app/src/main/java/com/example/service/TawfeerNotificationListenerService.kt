package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.model.DetectedNotificationEvent
import com.example.data.model.TransactionSource
import com.example.parser.AutoTransactionBus
import com.example.parser.BankSmsParserEngine

class TawfeerNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        // Ignore our own app notifications
        if (pkg == applicationContext.packageName) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { text }

        if (body.isBlank()) return
        if (!BankSmsParserEngine.isRelevantFinancialNotification(pkg, title, body)) return

        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString(" - ")
        val parsed = BankSmsParserEngine.parseText(
            rawText = combined,
            packageName = pkg,
            source = TransactionSource.AUTO_NOTIFICATION
        ) ?: return

        val event = DetectedNotificationEvent(
            eventId = "${sbn.key}_${sbn.postTime}",
            packageName = pkg,
            title = title,
            body = body,
            timestampMillis = sbn.postTime,
            parsed = parsed
        )
        Log.d(TAG, "Captured financial notification from $pkg: ${parsed.amount} ${parsed.currency}")
        AutoTransactionBus.enqueue(event)
    }

    private companion object {
        const val TAG = "TawfeerNotifListener"
    }
}
