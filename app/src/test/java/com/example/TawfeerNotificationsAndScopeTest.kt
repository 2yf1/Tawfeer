package com.example

import com.example.data.model.WalletSource
import com.example.domain.ai.CopilotScope
import com.example.domain.ai.CopilotScopeGuard
import com.example.parser.NotificationCapturePolicy
import com.example.utils.ReceiptStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TawfeerNotificationsAndScopeTest {

    private fun source(
        packageName: String = "com.jaib",
        displayName: String = "جيب",
        keywords: String = "جيب,jaib"
    ) = WalletSource(
        packageName = packageName,
        displayName = displayName,
        keywords = keywords
    )

    @Test
    fun `copilot refuses questions outside the app`() {
        assertEquals(CopilotScope.OUT_OF_SCOPE, CopilotScopeGuard.classify("من هو ملك إنجلترا؟"))
        assertEquals(CopilotScope.OUT_OF_SCOPE, CopilotScopeGuard.classify("اكتب لي قصيدة عن البحر"))
        assertEquals(CopilotScope.OUT_OF_SCOPE, CopilotScopeGuard.classify("ما هي عاصمة اليابان"))
    }

    @Test
    fun `copilot answers financial and app questions`() {
        assertEquals(CopilotScope.FINANCIAL, CopilotScopeGuard.classify("كم رصيدي الحالي؟"))
        assertEquals(CopilotScope.FINANCIAL, CopilotScopeGuard.classify("كم صرفت هذا الشهر على المطاعم؟"))
        assertEquals(CopilotScope.FINANCIAL, CopilotScopeGuard.classify("كيف أسجل مصروف جديد؟"))
        assertEquals(CopilotScope.FINANCIAL, CopilotScopeGuard.classify("صرفت 3500 ريال غداء"))
    }

    @Test
    fun `copilot greets briefly`() {
        assertEquals(CopilotScope.GREETING, CopilotScopeGuard.classify("السلام عليكم"))
        assertEquals(CopilotScope.GREETING, CopilotScopeGuard.classify("مرحبا"))
    }

    @Test
    fun `notification from unlisted app is ignored`() {
        val decision = NotificationCapturePolicy.decide(
            packageName = "com.random.game",
            title = "عرض خاص",
            body = "اربح 5000 ريال الآن",
            sources = listOf(source()),
            captureEnabled = true
        )
        assertFalse(decision.capture)
    }

    @Test
    fun `notification is ignored when no trusted source configured`() {
        val decision = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "جيب",
            body = "تم خصم مبلغ 5,500 ريال يمني من محفظة جيب",
            sources = emptyList(),
            captureEnabled = true
        )
        assertFalse(decision.capture)
        assertTrue(decision.reason.contains("محفظة") || decision.reason.contains("مصدر"))
    }

    @Test
    fun `notification is ignored when capture disabled`() {
        val decision = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "جيب",
            body = "تم خصم مبلغ 5,500 ريال يمني",
            sources = listOf(source()),
            captureEnabled = false
        )
        assertFalse(decision.capture)
    }

    @Test
    fun `valid wallet notification is captured`() {
        val decision = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "إشعار جيب",
            body = "تم خصم مبلغ 5,500 ريال يمني من محفظتك لدى مطعم الشيباني",
            sources = listOf(source()),
            captureEnabled = true
        )
        assertTrue(decision.reason, decision.capture)
        assertNotNull(decision.matchedSource)
    }

    @Test
    fun `verification and promotional messages are rejected`() {
        val otp = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "رمز التحقق",
            body = "رمز التحقق الخاص بك هو 445566",
            sources = listOf(source()),
            captureEnabled = true
        )
        assertFalse(otp.capture)

        val promo = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "جيب",
            body = "عرض خاص: خصم 20% عند الشراء اليوم",
            sources = listOf(source()),
            captureEnabled = true
        )
        assertFalse(promo.capture)
    }

    @Test
    fun `multiple receipt references stay linked and deduplicated`() {
        val joined = ReceiptStorage.appendRef("a.jpg|b.jpg", "a.jpg")
        assertEquals(listOf("a.jpg", "b.jpg"), ReceiptStorage.refs(joined))
        val many = (1..15).fold("") { acc, index -> ReceiptStorage.appendRef(acc, "r$index.jpg") }
        assertEquals(10, ReceiptStorage.refs(many).size)
        assertEquals("r15.jpg", ReceiptStorage.refs(many).last())
    }

    @Test
    fun `group summaries and ongoing notifications are skipped`() {
        val group = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "جيب",
            body = "تم خصم مبلغ 5,500 ريال يمني",
            isGroupSummary = true,
            sources = listOf(source()),
            captureEnabled = true
        )
        assertFalse(group.capture)

        val ongoing = NotificationCapturePolicy.decide(
            packageName = "com.jaib",
            title = "جيب",
            body = "تم خصم مبلغ 5,500 ريال يمني",
            isOngoing = true,
            sources = listOf(source()),
            captureEnabled = true
        )
        assertFalse(ongoing.capture)
    }
}
