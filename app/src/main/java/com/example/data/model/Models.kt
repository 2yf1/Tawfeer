package com.example.data.model

import androidx.annotation.Keep
import com.example.domain.money.MoneyMath
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.UUID

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

enum class YerRegion(val labelAr: String) {
    SANAA("صنعاء (الريال القديم)"),
    ADEN("عدن (الريال الجديد)")
}

enum class AccountType(val labelAr: String) {
    CASH("نقدي"),
    BANK("حساب بنكي"),
    EWALLET("محفظة إلكترونية"),
    CREDIT_CARD("بطاقة ائتمان"),
    SAVINGS("حساب ادخار"),
    CUSTOM("حساب مخصص")
}

enum class TransactionType(val labelAr: String) {
    EXPENSE("مصروف"),
    PURCHASE("شراء"),
    INCOME("دخل"),
    TRANSFER("تحويل"),
    REFUND("استرداد"),
    ADJUSTMENT("تسوية رصيد"),
    DEBT_RECEIVABLE("دين مستحق لي"),
    DEBT_PAYABLE("دين مستحق عليّ"),
    DEBT_PAYMENT("سداد دين")
}

enum class TransactionStatus(val labelAr: String) {
    POSTED("معتمدة"),
    VOIDED("ملغاة"),
    REFUNDED("مستردة")
}

enum class TransactionSource(val labelAr: String) {
    MANUAL("إدخال يدوي"),
    AUTO_NOTIFICATION("رصد تلقائي"),
    VOICE("إدخال صوتي"),
    OCR("مسح فاتورة"),
    AI_CHAT("اسأل توفير"),
    CLIPBOARD("لصق رسالة")
}

enum class SyncState(val labelAr: String) {
    SYNCED("متزامن"),
    PENDING("بانتظار المزامنة"),
    FAILED("فشلت المزامنة")
}

enum class LedgerEntryKind {
    DEBIT,
    CREDIT
}

enum class LedgerReason(val labelAr: String) {
    POST("قيد عملية"),
    TRANSFER_OUT("صادر تحويل"),
    TRANSFER_IN("وارد تحويل"),
    VOID_REVERSAL("قيد عكسي للإلغاء"),
    REFUND("قيد استرداد"),
    BALANCE_ADJUSTMENT("تسوية رصيد"),
    MIGRATION_OPENING("رصيد افتتاحي مرحّل")
}

enum class AuditAction(val labelAr: String) {
    CREATE("إنشاء"),
    EDIT("تعديل"),
    VOID("إلغاء"),
    REFUND("استرداد"),
    ADJUSTMENT("تسوية"),
    MIGRATION_V1_TO_V2("ترحيل للدفتر المحاسبي"),
    MIGRATION_ROLLBACK("تراجع عن الترحيل")
}

enum class BudgetPeriod(val labelAr: String) {
    MONTHLY("شهري"),
    WEEKLY("أسبوعي")
}

enum class DebtDirection(val labelAr: String) {
    LENT("لنا (مستحق لي)"),
    BORROWED("علينا (مستحق عليّ)")
}

enum class DebtStatus(val labelAr: String) {
    ACTIVE("نشط"),
    SETTLED("تم السداد")
}

enum class JamiyaStatus(val labelAr: String) {
    ACTIVE("جارية"),
    COMPLETED("مكتملة")
}

enum class MetalType(val labelAr: String, val purityFactor: Double) {
    GOLD_24K("ذهب عيار 24", 1.0),
    GOLD_21K("ذهب عيار 21", 21.0 / 24.0),
    GOLD_18K("ذهب عيار 18", 18.0 / 24.0),
    SILVER("فضة عيار 999", 1.0)
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val countryCode: String = "YE",
    val defaultCurrency: String = "YER",
    val yerRegion: String = YerRegion.SANAA.name,
    val onboardingCompleted: Boolean = false,
    val biometricEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.take(80).ifBlank { "مستخدم توفير" },
        "email" to email?.take(120),
        "phoneNumber" to phoneNumber?.take(30),
        "countryCode" to countryCode.take(5).ifBlank { "YE" },
        "defaultCurrency" to defaultCurrency.take(5).ifBlank { "YER" },
        "yerRegion" to safeEnum(yerRegion, YerRegion.SANAA).name,
        "onboardingCompleted" to onboardingCompleted,
        "biometricEnabled" to biometricEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class FinancialAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = AccountType.CASH.name,
    val provider: String = "CASH",
    val currency: String = "YER",
    val balance: Double = 0.0,
    val balanceMinor: Long? = null,
    val openingBalanceMinor: Long = 0L,
    val ledgerVersion: Long = 0L,
    val schemaVersion: Int = 2,
    val creditLimit: Double? = null,
    val dueDateDay: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveBalanceMinor(): Long =
        balanceMinor ?: MoneyMath.doubleToMinorUnits(balance, currency)

    fun effectiveBalanceDouble(): Double =
        MoneyMath.minorUnitsToDouble(effectiveBalanceMinor(), currency)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> {
        val minor = effectiveBalanceMinor()
        return mapOf(
            "userId" to userId,
            "name" to name.take(60),
            "type" to safeEnum(type, AccountType.CASH).name,
            "provider" to provider.take(40).ifBlank { "OTHER" },
            "currency" to currency.take(5).ifBlank { "YER" },
            "balance" to MoneyMath.minorUnitsToDouble(minor, currency),
            "balanceMinor" to minor,
            "openingBalanceMinor" to openingBalanceMinor,
            "ledgerVersion" to ledgerVersion.coerceAtLeast(0L),
            "schemaVersion" to 2,
            "creditLimit" to creditLimit?.coerceAtLeast(0.0),
            "dueDateDay" to dueDateDay?.coerceIn(1, 31),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class FinancialTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val targetAccountId: String? = null,
    val type: String = TransactionType.EXPENSE.name,
    val status: String = TransactionStatus.POSTED.name,
    val amount: Double = 0.0,
    val amountMinor: Long? = null,
    val adjustmentSignedMinor: Long = 0L,
    val targetAmountMinor: Long? = null,
    val targetCurrency: String? = null,
    val currency: String = "YER",
    val baseCurrencyAtTime: String = "YER",
    val yerRegionAtTime: String = YerRegion.SANAA.name,
    val exchangeRateToBaseScaled: Long = MoneyMath.RATE_SCALE,
    val baseAmountMinorAtTime: Long = 0L,
    val category: String = "عام",
    val subcategory: String = "",
    val description: String = "",
    val merchant: String = "",
    val note: String = "",
    val source: String = TransactionSource.MANUAL.name,
    val providerName: String = "",
    val attachmentRef: String? = null,
    val syncState: String = SyncState.SYNCED.name,
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val parentTransactionId: String? = null,
    val revision: Int = 1,
    val recurring: Boolean = false,
    val schemaVersion: Int = 2,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val recordedAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveAmountMinor(): Long =
        amountMinor ?: MoneyMath.doubleToMinorUnits(amount, currency)

    fun effectiveAmountDouble(): Double =
        MoneyMath.minorUnitsToDouble(effectiveAmountMinor(), currency)

    fun effectiveTargetAmountMinor(): Long =
        targetAmountMinor ?: effectiveAmountMinor()

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> {
        val minor = effectiveAmountMinor()
        val safeIdemKey = idempotencyKey.ifBlank { UUID.randomUUID().toString() }.take(128)
        return mapOf(
            "userId" to userId,
            "accountId" to accountId,
            "targetAccountId" to targetAccountId?.takeIf { it.isNotBlank() }?.take(128),
            "type" to safeEnum(type, TransactionType.EXPENSE).name,
            "status" to safeEnum(status, TransactionStatus.POSTED).name,
            "amount" to MoneyMath.minorUnitsToDouble(minor, currency),
            "amountMinor" to minor,
            "adjustmentSignedMinor" to adjustmentSignedMinor,
            "targetAmountMinor" to targetAmountMinor,
            "targetCurrency" to targetCurrency?.takeIf { it.isNotBlank() }?.take(5),
            "currency" to currency.take(5).ifBlank { "YER" },
            "baseCurrencyAtTime" to baseCurrencyAtTime.take(5).ifBlank { "YER" },
            "yerRegionAtTime" to safeEnum(yerRegionAtTime, YerRegion.SANAA).name,
            "exchangeRateToBaseScaled" to exchangeRateToBaseScaled.coerceAtLeast(1L),
            "baseAmountMinorAtTime" to baseAmountMinorAtTime.coerceAtLeast(0L),
            "category" to category.take(50).ifBlank { "عام" },
            "subcategory" to subcategory.take(50),
            "description" to description.take(200),
            "merchant" to merchant.take(100),
            "note" to note.take(300),
            "source" to safeEnum(source, TransactionSource.MANUAL).name,
            "providerName" to providerName.take(50),
            "attachmentRef" to attachmentRef?.takeIf { it.isNotBlank() }?.take(250),
            "syncState" to safeEnum(syncState, SyncState.SYNCED).name,
            "idempotencyKey" to safeIdemKey,
            "parentTransactionId" to parentTransactionId?.takeIf { it.isNotBlank() }?.take(128),
            "revision" to revision.coerceAtLeast(1),
            "recurring" to recurring,
            "schemaVersion" to 2,
            "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
            "recordedAtMillis" to recordedAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionId: String = "",
    val accountId: String = "",
    val currency: String = "YER",
    val entryKind: String = LedgerEntryKind.DEBIT.name,
    val signedDeltaMinor: Long = 0L,
    val balanceBeforeMinor: Long = 0L,
    val balanceAfterMinor: Long = 0L,
    val reason: String = LedgerReason.POST.name,
    val idempotencyKey: String = "",
    val migrationBatchId: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "transactionId" to transactionId.take(128),
        "accountId" to accountId.take(128),
        "currency" to currency.take(5).ifBlank { "YER" },
        "entryKind" to safeEnum(entryKind, LedgerEntryKind.DEBIT).name,
        "signedDeltaMinor" to signedDeltaMinor,
        "balanceBeforeMinor" to balanceBeforeMinor,
        "balanceAfterMinor" to balanceAfterMinor,
        "reason" to safeEnum(reason, LedgerReason.POST).name,
        "idempotencyKey" to idempotencyKey.take(128),
        "migrationBatchId" to migrationBatchId?.takeIf { it.isNotBlank() }?.take(80),
        "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class TransactionAuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionId: String = "",
    val action: String = AuditAction.CREATE.name,
    val summaryBefore: String = "",
    val summaryAfter: String = "",
    val reason: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "transactionId" to transactionId.take(128),
        "action" to safeEnum(action, AuditAction.CREATE).name,
        "summaryBefore" to summaryBefore.take(500),
        "summaryAfter" to summaryAfter.take(500),
        "reason" to reason.take(200),
        "actorUid" to actorUid.take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class MigrationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetVersion: Int = 2,
    val status: String = "COMPLETED",
    val migrationBatchId: String = "",
    val migratedAccountCount: Int = 0,
    val migratedTxCount: Int = 0,
    val preBalancesJson: String = "{}",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "targetVersion" to targetVersion,
        "status" to status.take(32),
        "migrationBatchId" to migrationBatchId.take(80),
        "migratedAccountCount" to migratedAccountCount,
        "migratedTxCount" to migratedTxCount,
        "preBalancesJson" to preBalancesJson.take(4000),
        "errorMessage" to errorMessage.take(400),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class Budget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val limitAmount: Double = 0.0,
    val currency: String = "YER",
    val period: String = BudgetPeriod.MONTHLY.name,
    val alert80Sent: Boolean = false,
    val alert100Sent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "category" to category.take(50),
        "limitAmount" to limitAmount,
        "currency" to currency.take(5).ifBlank { "YER" },
        "period" to safeEnum(period, BudgetPeriod.MONTHLY).name,
        "alert80Sent" to alert80Sent,
        "alert100Sent" to alert100Sent,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val currency: String = "YER",
    val iconName: String = "savings",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "title" to title.take(80),
        "targetAmount" to targetAmount,
        "currentAmount" to currentAmount.coerceAtLeast(0.0),
        "currency" to currency.take(5).ifBlank { "YER" },
        "iconName" to iconName.take(40).ifBlank { "savings" },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class DebtRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personName: String = "",
    val personPhone: String = "",
    val direction: String = DebtDirection.LENT.name,
    val amount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val currency: String = "YER",
    val dueDateMillis: Long? = null,
    val status: String = DebtStatus.ACTIVE.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "personName" to personName.take(80),
        "personPhone" to personPhone.take(30),
        "direction" to safeEnum(direction, DebtDirection.LENT).name,
        "amount" to amount,
        "paidAmount" to paidAmount.coerceAtLeast(0.0),
        "currency" to currency.take(5).ifBlank { "YER" },
        "dueDateMillis" to dueDateMillis?.coerceAtLeast(0L),
        "status" to safeEnum(status, DebtStatus.ACTIVE).name,
        "note" to note.take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class JamiyaRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val monthlyShare: Double = 0.0,
    val currency: String = "SAR",
    val totalMembers: Int = 6,
    val myTurnOrder: Int = 1,
    val paidMonths: Int = 0,
    val receivedPayout: Boolean = false,
    val membersList: List<String> = emptyList(),
    val status: String = JamiyaStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "title" to title.take(80),
        "monthlyShare" to monthlyShare,
        "currency" to currency.take(5).ifBlank { "SAR" },
        "totalMembers" to totalMembers.coerceIn(2, 60),
        "myTurnOrder" to myTurnOrder.coerceIn(1, 60),
        "paidMonths" to paidMonths.coerceIn(0, 60),
        "receivedPayout" to receivedPayout,
        "membersList" to membersList.take(60),
        "status" to safeEnum(status, JamiyaStatus.ACTIVE).name,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class PreciousAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val metalType: String = MetalType.GOLD_21K.name,
    val grams: Double = 0.0,
    val purchasePricePerGram: Double = 0.0,
    val currency: String = "USD",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "metalType" to safeEnum(metalType, MetalType.GOLD_21K).name,
        "grams" to grams,
        "purchasePricePerGram" to purchasePricePerGram.coerceAtLeast(0.0),
        "currency" to currency.take(5).ifBlank { "USD" },
        "note" to note.take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ParserRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val providerName: String = "",
    val countryCode: String = "YE",
    val packageName: String = "",
    val regexPattern: String = "",
    val defaultType: String = "AUTO",
    val defaultCurrency: String = "YER",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "providerName" to providerName.take(60),
        "countryCode" to countryCode.take(5).ifBlank { "YE" },
        "packageName" to packageName.take(120),
        "regexPattern" to regexPattern.take(400),
        "defaultType" to defaultType.take(16).ifBlank { "AUTO" },
        "defaultCurrency" to defaultCurrency.take(5).ifBlank { "YER" },
        "enabled" to enabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class ParsedTransactionCandidate(
    val amount: Double,
    val currency: String,
    val type: TransactionType,
    val providerName: String,
    val merchant: String,
    val categoryGuess: String,
    val rawText: String,
    val source: TransactionSource,
    val confidenceLabel: String = "مطابقة محلية فورية"
)

data class DetectedNotificationEvent(
    val eventId: String,
    val packageName: String,
    val title: String,
    val body: String,
    val timestampMillis: Long,
    val parsed: ParsedTransactionCandidate
)

data class ExchangeRatesState(
    val yerRegion: YerRegion = YerRegion.SANAA,
    val usdToYerSanaa: Double = 535.0,
    val sarToYerSanaa: Double = 141.0,
    val usdToYerAden: Double = 2050.0,
    val sarToYerAden: Double = 538.0,
    val usdToSar: Double = 3.75,
    val usdToEgp: Double = 49.5,
    val usdToAed: Double = 3.67,
    val gold24PerGramUsd: Double = 85.0,
    val silverPerGramUsd: Double = 1.05
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val suggestedTransaction: ParsedTransactionCandidate? = null
)
