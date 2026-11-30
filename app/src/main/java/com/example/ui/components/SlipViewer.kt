package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Full-screen view of a saved payslip PDF, rendered with the platform PdfRenderer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlipViewer(slip: com.example.platform.drive.SalarySlip, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val pages by androidx.compose.runtime.produceState<List<android.graphics.Bitmap>?>(null, slip.fileId) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val file = com.example.platform.drive.SalarySlips.pdfFile(context, slip.fileId) ?: return@runCatching emptyList()
                android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    android.graphics.pdf.PdfRenderer(fd).use { r ->
                        (0 until r.pageCount).map { i ->
                            r.openPage(i).use { page ->
                                val bmp = android.graphics.Bitmap.createBitmap(widthPx, widthPx * page.height / page.width, android.graphics.Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                TopAppBar(
                    title = { Text(slip.fileName.removeSuffix(".pdf"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { RoundBackButton(onClick = onDismiss) }
                )
                when {
                    pages == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                    pages!!.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("This slip isn't saved on the phone yet. Sync payslips in Settings → Salary, then open it again.", textAlign = TextAlign.Center)
                    }
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pages!!.size) { i ->
                            androidx.compose.foundation.Image(
                                bitmap = pages!![i].asImageBitmap(),
                                contentDescription = "Page ${i + 1} of ${slip.fileName}",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
                            )
                        }
                    }
                }
            }
        }
    }
}
