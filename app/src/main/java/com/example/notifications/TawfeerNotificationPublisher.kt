package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.StoredNotification
import com.example.utils.CurrencyUtils

/**
 * ينشر إشعاراً داخل شريط إشعارات الهاتف عند رصد عملية مالية،
 * والنقر عليه يفتح «مركز الإشعارات» داخل توفير حيث تبقى العملية محفوظة للموافقة أو الرفض.
 */
object TawfeerNotificationPublisher {

    const val CHANNEL_CAPTURE = "tawfeer_capture_v1"
    const val EXTRA_OPEN_NOTIFICATIONS = "com.example.extra.OPEN_NOTIFICATIONS"
    const val EXTRA_NOTIFICATION_ID = "com.example.extra.NOTIFICATION_ID"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val captureChannel = NotificationChannel(
            CHANNEL_CAPTURE,
            "العمليات المرصودة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات المحافظ والبنوك التي التقطها توفير وتنتظر موافقتك أو رفضك"
            enableVibration(true)
        }
        manager.createNotificationChannel(captureChannel)
        val alertsChannel = NotificationChannel(
            "tawfeer_alerts_v1",
            "تنبيهات الميزانية والجمعية",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "تنبيهات تجاوز الميزانية وأقساط الجمعية"
        }
        manager.createNotificationChannel(alertsChannel)
    }

    fun canPostNotifications(context: Context): Boolean {
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        return permissionGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun publishCaptured(
        context: Context,
        item: StoredNotification,
        autoPosted: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val openInbox = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            openInbox,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amountText = CurrencyUtils.formatAmount(item.amount, item.currency)
        val sourceLabel = item.appLabel.ifBlank { item.providerName.ifBlank { "محفظة" } }
        val title = if (autoPosted) {
            "توفير • سُجّلت تلقائياً من $sourceLabel"
        } else {
            "توفير • عملية مرصودة من $sourceLabel"
        }
        val body = "${item.typeEnum().labelAr} $amountText — ${item.merchant.ifBlank { item.category }}"

        val notification = NotificationCompat.Builder(context, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat_tawfeer)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    if (autoPosted) {
                        "$body\n\nتمت إضافتها إلى دفترك في الحساب المرتبط بهذا المصدر. اضغط للاطلاع أو تعديل القرار."
                    } else {
                        "$body\n\n${item.body.take(140)}\n\nاضغط للموافقة أو الرفض داخل مركز الإشعارات."
                    }
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory("transaction")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(item.id.hashCode(), notification)
        }
    }

    fun cancel(context: Context, notificationId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId.hashCode())
        }
    }
}
