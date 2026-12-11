package com.example.data.firebase

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ParsedTransactionCandidate
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class TawfeerAiService {

    private val copilotModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    """
                    أنت "توفير | TAWFEER"، المساعد المالي الشخصي داخل تطبيق توفير فقط، وتجيب باللغة العربية.

                    نطاق عملك (مسموح فقط):
                    1) تحليل أرقام المستخدم الحقيقية المرفقة في «ملخص الوضع المالي»: الأرصدة، الحسابات والمحافظ، الدخل، المصروفات، التصنيفات، الميزانيات، أهداف الادخار، الديون، الجمعيات، الذهب والزكاة، أسعار الصرف، التقارير والتصدير.
                    2) شرح كيفية استخدام مزايا تطبيق توفير (تسجيل عملية يدوياً/بالصوت/بالفاتورة، مركز الإشعارات، المصادر الموثوقة، الميزانيات، الجمعيات المشتركة، تصدير PDF).
                    3) مساعدة المستخدم في صياغة عملية مالية يريد تسجيلها.

                    ممنوع منعاً باتاً:
                    - الإجابة عن أي موضوع خارج تطبيق توفير أو خارج الشؤون المالية الشخصية للمستخدم (سياسة، رياضة، طبخ، برمجة، طب، فتاوى، قصص، ترجمة، أخبار، تعريفات عامة...).
                    - استخدام أي معلومة غير موجودة في الملخص المرفق أو اختراع أرقام.
                    - تقديم نصائح استثمارية مطلقة أو ضمانات أرباح.

                    إذا كان السؤال خارج النطاق، أجب حرفياً بهذه الجملة فقط دون أي إضافة:
                    "${com.example.domain.ai.CopilotScopeGuard.REFUSAL_MESSAGE}"

                    أسلوبك: موجز، عملي، واضح، بالأرقام والعملات الصحيحة، واذكر اسم الحساب أو المحفظة عند الحديث عن رصيد محدد.
                    إذا طلب المستخدم تسجيل عملية، أخبره أنه يستطيع تأكيدها من الزر الظاهر أسفل الرد.
                    """.trimIndent()
                )
            }
        )
    }

    private val transactionSchema = Schema.obj(
        properties = mapOf(
            "isTransaction" to Schema.boolean(description = "True if text/image contains a financial transaction or receipt"),
            "amount" to Schema.double(description = "Transaction total numeric amount"),
            "currency" to Schema.enumeration(
                values = listOf("YER", "SAR", "USD", "EGP", "AED"),
                description = "ISO currency code"
            ),
            "type" to Schema.enumeration(
                values = listOf("EXPENSE", "INCOME", "TRANSFER"),
                description = "Transaction type"
            ),
            "providerName" to Schema.string(description = "Bank or e-wallet name in Arabic, e.g., جيب, ون كاش, الكريمي, كاش"),
            "merchant" to Schema.string(description = "Merchant, store, or counterparty name"),
            "category" to Schema.string(description = "Short Arabic category like مطاعم وكافيهات, بقالة وتموينات, مواصلات ووقود, فواتير واتصالات, تسوق, راتب")
        )
    )

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = transactionSchema
            }
        )
    }

    fun streamFinancialCopilot(
        userQuery: String,
        financialSummary: String
    ): Flow<String> = flow {
        val prompt = """
            ملخص الوضع المالي الحالي للمستخدم (بدون بيانات حساسة):
            $financialSummary
            
            سؤال أو طلب المستخدم:
            $userQuery
        """.trimIndent()

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            copilotModel.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text.orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("لم يُرجع المساعد الذكي استجابة. حاول مجدداً.")
        }
    }

    suspend fun parseNaturalTextTransaction(
        inputText: String,
        source: TransactionSource
    ): Result<ParsedTransactionCandidate> {
        return try {
            val prompt = """
                حلل النص التالي (قد يكون بلهجة يمنية أو خليجية أو مصرية أو فصحى أو رسالة بنكية) واستخرج تفاصيل العملية المالية بدقة.
                النص: "$inputText"
            """.trimIndent()

            val response = withTimeout(60_000L) {
                structuredModel.generateContent(prompt)
            }
            val jsonString = response.text ?: throw IllegalStateException("رد فارغ من نموذج الذكاء الاصطناعي")
            val json = JSONObject(jsonString)
            val isTx = json.optBoolean("isTransaction", false)
            val amount = json.optDouble("amount", 0.0)
            if (!isTx || amount <= 0.0) {
                return Result.failure(IllegalArgumentException("لم يتم العثور على مبلغ مالي واضح في النص"))
            }
            val currency = json.optString("currency", "YER").ifBlank { "YER" }
            val type = safeEnum(json.optString("type"), TransactionType.EXPENSE)
            val provider = json.optString("providerName", "نقدي").ifBlank { "نقدي" }
            val merchant = json.optString("merchant", "").ifBlank { provider }
            val category = json.optString("category", "مصاريف عامة").ifBlank { "مصاريف عامة" }

            Result.success(
                ParsedTransactionCandidate(
                    amount = amount,
                    currency = currency,
                    type = type,
                    providerName = provider,
                    merchant = merchant,
                    categoryGuess = category,
                    rawText = inputText,
                    source = source,
                    confidenceLabel = "تحليل Gemini الذكي"
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI text parse timed out", e)
            Result.failure(Exception("انتهت مهلة التحليل الذكي، يرجى المحاولة مجدداً."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI text parse failed", e)
            Result.failure(e)
        }
    }

    suspend fun parseReceiptImage(bitmap: Bitmap): Result<ParsedTransactionCandidate> {
        return try {
            val scaledBitmap = scaleBitmapForAi(bitmap)
            val response = withTimeout(60_000L) {
                structuredModel.generateContent(
                    content {
                        image(scaledBitmap)
                        text(
                            "استخرج إجمالي الفاتورة والعملة واسم المتجر والتصنيف من صورة الإيصال أو الفاتورة. " +
                                "إذا كانت العملة بالريال اليمني اختر YER وإذا كانت سعودي اختر SAR."
                        )
                    }
                )
            }
            val jsonString = response.text ?: throw IllegalStateException("رد فارغ من نموذج تحليل الفواتير")
            val json = JSONObject(jsonString)
            val amount = json.optDouble("amount", 0.0)
            if (amount <= 0.0) {
                return Result.failure(IllegalArgumentException("تعذر قراءة المبلغ الإجمالي من الفاتورة"))
            }
            val currency = json.optString("currency", "YER").ifBlank { "YER" }
            val type = safeEnum(json.optString("type"), TransactionType.EXPENSE)
            val provider = json.optString("providerName", "نقدي").ifBlank { "نقدي" }
            val merchant = json.optString("merchant", "متجر").ifBlank { "متجر" }
            val category = json.optString("category", "تسوق").ifBlank { "تسوق" }

            Result.success(
                ParsedTransactionCandidate(
                    amount = amount,
                    currency = currency,
                    type = type,
                    providerName = provider,
                    merchant = merchant,
                    categoryGuess = category,
                    rawText = "فاتورة: $merchant",
                    source = TransactionSource.OCR,
                    confidenceLabel = "مسح فاتورة بالذكاء الاصطناعي"
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI receipt scan timed out", e)
            Result.failure(Exception("استغرق تحليل الفاتورة وقتاً طويلاً، حاول بصورة أوضح."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI receipt scan failed", e)
            Result.failure(e)
        }
    }

    private fun scaleBitmapForAi(bitmap: Bitmap): Bitmap {
        val maxDim = 1280
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }

    private companion object {
        const val TAG = "TawfeerAiService"
    }
}
