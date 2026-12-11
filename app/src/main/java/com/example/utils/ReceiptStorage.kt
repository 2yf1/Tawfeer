package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

/**
 * أرشيف صور الفواتير داخل ذاكرة التطبيق الخاصة.
 * الصورة تبقى كمرجع دائم يمكن فتحه من سجل العمليات أو أرشيف الفواتير،
 * حتى لو حُذفت الصورة الأصلية من المعرض.
 */
object ReceiptStorage {

    private const val FOLDER = "receipts"

    /** فاصل مسارات الصور المتعددة داخل مرجع واحد (لا يظهر في مسارات الملفات). */
    private const val SEPARATOR = "|"

    /** يفك مرجع الفاتورة إلى كل الصور المرتبطة بالعملية. */
    fun refs(reference: String?): List<String> =
        reference.orEmpty()
            .split(SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    /** يضيف صورة جديدة إلى مرجع العملية دون فقدان الصور السابقة. */
    fun appendRef(existing: String?, newPath: String): String {
        if (newPath.isBlank()) return existing.orEmpty()
        return (refs(existing) + newPath).distinct().takeLast(10).joinToString(SEPARATOR)
    }

    fun primary(reference: String?): String? = refs(reference).firstOrNull()

    fun receiptsDir(context: Context): File =
        File(context.filesDir, FOLDER).apply { if (!exists()) mkdirs() }

    fun saveReceipt(context: Context, bitmap: Bitmap): String? {
        return runCatching {
            val file = File(receiptsDir(context), "receipt_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            file.absolutePath
        }.getOrNull()
    }

    fun saveFromPath(context: Context, sourcePath: String): String? {
        return runCatching {
            val source = File(sourcePath)
            if (!source.exists()) return@runCatching null
            val target = File(receiptsDir(context), "receipt_${System.currentTimeMillis()}.jpg")
            source.copyTo(target, overwrite = true)
            target.absolutePath
        }.getOrNull()
    }

    fun resolve(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val direct = File(path)
        if (direct.exists()) return direct
        return null
    }

    fun listAll(context: Context): List<File> =
        receiptsDir(context).listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
}
