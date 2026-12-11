package com.example.data.model

import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * حالة مراجعة الإشعار الملتقط من محافظ/بنوك المستخدم.
 * PENDING = جديد بانتظار موافقة أو رفض.
 * APPROVED = تم اعتماده وتسجيله كعملية.
 * REJECTED = مستبعد، ويمكن إعادة اعتماده لاحقاً في أي وقت.
 */
enum class NotificationReviewStatus(val labelAr: String) {
    PENDING("بانتظار المراجعة"),
    APPROVED("تم الاعتماد"),
    REJECTED("مستبعد")
}

/**
 * إشعار مالي محفوظ داخل «مركز الإشعارات» في توفير.
 * يُحفظ محلياً على الجهاز حتى لو لم يفتح المستخدم الإشعار، ويبقى قابلاً للموافقة أو الرفض لاحقاً.
 */
@Keep
data class StoredNotification(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String = "",
    val appLabel: String = "",
    val title: String = "",
    val body: String = "",
    val rawText: String = "",
    val postedAtMillis: Long = System.currentTimeMillis(),
    val amount: Double = 0.0,
    val currency: String = "YER",
    val type: String = TransactionType.EXPENSE.name,
    val category: String = "مصاريف عامة",
    val merchant: String = "",
    val providerName: String = "",
    val status: String = NotificationReviewStatus.PENDING.name,
    val accountId: String = "",
    val transactionId: String = "",
    val reviewedAtMillis: Long? = null
) {
    fun statusEnum(): NotificationReviewStatus =
        safeEnum(status, NotificationReviewStatus.PENDING)

    fun typeEnum(): TransactionType = safeEnum(type, TransactionType.EXPENSE)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("appLabel", appLabel)
        put("title", title)
        put("body", body)
        put("rawText", rawText)
        put("postedAtMillis", postedAtMillis)
        put("amount", amount)
        put("currency", currency)
        put("type", type)
        put("category", category)
        put("merchant", merchant)
        put("providerName", providerName)
        put("status", status)
        put("accountId", accountId)
        put("transactionId", transactionId)
        reviewedAtMillis?.let { put("reviewedAtMillis", it) }
    }

    companion object {
        fun fromJson(json: JSONObject): StoredNotification = StoredNotification(
            id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
            packageName = json.optString("packageName"),
            appLabel = json.optString("appLabel"),
            title = json.optString("title"),
            body = json.optString("body"),
            rawText = json.optString("rawText"),
            postedAtMillis = json.optLong("postedAtMillis", System.currentTimeMillis()),
            amount = json.optDouble("amount", 0.0),
            currency = json.optString("currency", "YER").ifBlank { "YER" },
            type = json.optString("type", TransactionType.EXPENSE.name),
            category = json.optString("category", "مصاريف عامة").ifBlank { "مصاريف عامة" },
            merchant = json.optString("merchant"),
            providerName = json.optString("providerName"),
            status = json.optString("status", NotificationReviewStatus.PENDING.name),
            accountId = json.optString("accountId"),
            transactionId = json.optString("transactionId"),
            reviewedAtMillis = if (json.has("reviewedAtMillis")) json.optLong("reviewedAtMillis") else null
        )

        fun listFromJson(raw: String?): List<StoredNotification> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }

        fun listToJson(items: List<StoredNotification>): String {
            val array = JSONArray()
            items.forEach { array.put(it.toJson()) }
            return array.toString()
        }
    }
}

/**
 * مصدر موثوق يحدده المستخدم (محفظة، بنك، تطبيق رسائل...).
 * لا يتم التقاط أي إشعار لا ينتمي إلى هذه القائمة، وهذا هو درع الحماية ضد الإشعارات العشوائية.
 */
@Keep
data class WalletSource(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String = "",
    val displayName: String = "",
    val keywords: String = "",
    val enabled: Boolean = true,
    /** الحساب/المحفظة التي تُسجَّل عليها عمليات هذا المصدر تلقائياً. */
    val linkedAccountId: String = "",
    /** عند التفعيل: تُسجَّل العملية مباشرة في الدفتر دون انتظار مراجعة يدوية. */
    val autoPost: Boolean = false
) {
    fun keywordList(): List<String> = keywords
        .split(',', '،', '|')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("displayName", displayName)
        put("keywords", keywords)
        put("enabled", enabled)
        put("linkedAccountId", linkedAccountId)
        put("autoPost", autoPost)
    }

    companion object {
        fun fromJson(json: JSONObject): WalletSource = WalletSource(
            id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
            packageName = json.optString("packageName"),
            displayName = json.optString("displayName"),
            keywords = json.optString("keywords"),
            enabled = json.optBoolean("enabled", true),
            linkedAccountId = json.optString("linkedAccountId"),
            autoPost = json.optBoolean("autoPost", false)
        )

        fun listFromJson(raw: String?): List<WalletSource> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }

        fun listToJson(items: List<WalletSource>): String {
            val array = JSONArray()
            items.forEach { array.put(it.toJson()) }
            return array.toString()
        }
    }
}

/** مبلغ سداد مسجل على دين، يُستخدم في كشف حساب الشخص. */
@Keep
data class DebtPayment(
    val id: String = "",
    val debtId: String = "",
    val userId: String = "",
    val amount: Double = 0.0,
    val currency: String = "YER",
    val note: String = "",
    val paidAtMillis: Long = System.currentTimeMillis()
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "debtId" to debtId.take(128),
        "userId" to userId.take(128),
        "amount" to amount.coerceAtLeast(0.0),
        "currency" to currency.take(5).ifBlank { "YER" },
        "note" to note.take(200),
        "paidAtMillis" to paidAtMillis.coerceAtLeast(1L),
        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
    )
}

/**
 * جمعية مشتركة بين عدة مستخدمين عبر التطبيق.
 * كل عضو يرى تحليل الجميع (من دفع، من استلم، الدور القادم) بالإضافة إلى إجمالي ما جُمع.
 */
@Keep
data class SharedJamiya(
    @com.google.firebase.firestore.DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val title: String = "",
    val monthlyShare: Double = 0.0,
    val currency: String = "SAR",
    val totalMembers: Int = 2,
    val memberEmails: List<String> = emptyList(),
    val status: String = JamiyaStatus.ACTIVE.name,
    val note: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: com.google.firebase.Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: com.google.firebase.Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val normalizedEmails = memberEmails
            .map { it.trim().lowercase() }
            .filter { it.contains('@') }
            .distinct()
            .take(60)
        return mapOf(
            "ownerUid" to ownerUid.take(128),
            "ownerName" to ownerName.take(80).ifBlank { "عضو توفير" },
            "title" to title.take(80),
            "monthlyShare" to monthlyShare.coerceAtLeast(0.0),
            "currency" to currency.take(5).ifBlank { "SAR" },
            "totalMembers" to totalMembers.coerceIn(2, 60),
            "memberEmails" to normalizedEmails,
            "status" to safeEnum(status, JamiyaStatus.ACTIVE).name,
            "note" to note.take(200),
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
    }
}

/** عضو داخل جمعية مشتركة. مربوط بالبريد الإلكتروني الذي أضافه المنشئ. */
@Keep
data class SharedJamiyaMember(
    @com.google.firebase.firestore.DocumentId val id: String = "",
    val jamiyaId: String = "",
    val name: String = "",
    val email: String = "",
    val uid: String = "",
    val ownerUid: String = "",
    val turnOrder: Int = 1,
    val paidMonths: Int = 0,
    val payoutReceived: Boolean = false,
    val isOwner: Boolean = false,
    val accessEmails: List<String> = emptyList(),
    @com.google.firebase.firestore.ServerTimestamp val createdAt: com.google.firebase.Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: com.google.firebase.Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "jamiyaId" to jamiyaId.take(128),
        "name" to name.take(80),
        "email" to email.trim().lowercase().take(120),
        "uid" to uid.take(128),
        "ownerUid" to ownerUid.take(128),
        "turnOrder" to turnOrder.coerceIn(1, 60),
        "paidMonths" to paidMonths.coerceIn(0, 60),
        "payoutReceived" to payoutReceived,
        "isOwner" to isOwner,
        "accessEmails" to accessEmails.map { it.trim().lowercase() }.filter { it.contains('@') }.distinct().take(60),
        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
    )
}

/** نتيجة تحليل جمعية مشتركة تُعرض لكل الأعضاء. */
data class SharedJamiyaInsight(
    val totalExpected: Double,
    val totalCollected: Double,
    val remaining: Double,
    val paidMembers: Int,
    val nextTurnMember: SharedJamiyaMember?,
    val myMember: SharedJamiyaMember?
)
