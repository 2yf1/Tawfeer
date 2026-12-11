package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.FinancialTransaction
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.utils.CurrencyUtils
import com.example.utils.ReceiptStorage
import java.io.File

/**
 * أرشيف صور الفواتير: مرجع دائم لكل عملية مصورة،
 * يمكن فتح الصورة في أي وقت للتأكد من تفاصيل العملية.
 */
@Composable
fun ReceiptArchiveScreen(
    transactions: List<FinancialTransaction>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var previewPaths by remember { mutableStateOf<List<String>>(emptyList()) }

    val withReceipts = remember(transactions) {
        transactions.filter { ReceiptStorage.refs(it.attachmentRef).isNotEmpty() }
            .sortedByDescending { it.occurredAtMillis }
    }
    val allFiles = remember(transactions) {
        val linked = withReceipts.flatMap { ReceiptStorage.refs(it.attachmentRef) }.toSet()
        ReceiptStorage.listAll(context).filter { it.absolutePath !in linked }
    }

    if (previewPaths.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { previewPaths = emptyList() },
            title = { Text("صور الفاتورة (${previewPaths.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    previewPaths.forEachIndexed { index, path ->
                        AsyncImage(
                            model = File(path),
                            contentDescription = "صورة الفاتورة ${index + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { previewPaths = emptyList() }) { Text("إغلاق") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
            }
            Column {
                Text("أرشيف صور الفواتير", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "صور مرتبطة بـ ${withReceipts.size} عملية",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "كل صورة مرتبطة بالعملية تبقى داخل ذاكرة التطبيق على هذا الجهاز، ويمكن فتحها من سجل العمليات أو من هنا في أي وقت لاحق. احتفظ بنسخة احتياطية من الجهاز إن أردت نقلها.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (withReceipts.isEmpty() && allFiles.isEmpty()) {
                item {
                    TawfeerEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "لا توجد فواتير محفوظة",
                        subtitle = "عند تسجيل عملية عبر «فاتورة» أو اختيار صورة، يُحفظ أصل الصورة هنا كمرجع دائم يمكنك الرجوع إليه في أي وقت."
                    )
                }
            }

            items(withReceipts, key = { it.id }) { tx ->
                TawfeerCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val refs = ReceiptStorage.refs(tx.attachmentRef)
                        AsyncImage(
                            model = File(refs.firstOrNull().orEmpty()),
                            contentDescription = "فاتورة ${tx.merchant}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tx.merchant.ifBlank { tx.category },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                tx.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${CurrencyUtils.formatAmount(tx.effectiveAmountDouble(), tx.currency)} • ${CurrencyUtils.formatDateTime(tx.occurredAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { previewPaths = refs }) {
                                Text(if (refs.size > 1) "عرض الصور (${refs.size})" else "عرض الصورة")
                            }
                        }
                    }
                }
            }

            if (allFiles.isNotEmpty()) {
                item {
                    Text(
                        "صور غير مرتبطة بعملية (${allFiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "قد تكون صوراً التُقطت ولم تُحفظ العملية بعد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(allFiles, key = { it.absolutePath }) { file ->
                    TawfeerCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = "صورة فاتورة",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    CurrencyUtils.formatDateTime(file.lastModified()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { previewPaths = listOf(file.absolutePath) }) { Text("عرض") }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }
}
