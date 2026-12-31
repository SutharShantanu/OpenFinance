@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.activity

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.security.DecryptedReceipt
import com.example.core.security.ReceiptCryptoManager
import com.example.core.util.DateUtils
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.appButtonShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EncryptedReceiptAndWarrantyBlock(
    receiptUri: String?,
    warrantyUntilMillis: Long?
) {
    val context = LocalContext.current
    var decrypted by remember(receiptUri) { mutableStateOf<DecryptedReceipt?>(null) }

    LaunchedEffect(receiptUri) {
        val currentUri = receiptUri
        decrypted = if (currentUri != null && ReceiptCryptoManager.isEncryptedReceiptUri(currentUri)) {
            withContext(Dispatchers.IO) { ReceiptCryptoManager.loadDecryptedPreview(context, currentUri) }
        } else {
            null
        }
    }

    if (receiptUri.isNullOrBlank() && warrantyUntilMillis == null) return

    Card(
        shape = ExpressiveShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!receiptUri.isNullOrBlank()) {
                val preview = decrypted
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (preview != null && !preview.meta.mimeType.contains("pdf", true)) {
                        AsyncImage(
                            model = preview.previewFile,
                            contentDescription = "Encrypted receipt thumbnail",
                            modifier = Modifier.size(56.dp).clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    } else if (!ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) {
                        AsyncImage(
                            model = receiptUri,
                            contentDescription = "Receipt thumbnail",
                            modifier = Modifier.size(56.dp).clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        ExpressiveShapeSeat(
                            seed = receiptUri,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = 44.dp
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preview?.meta?.displayName ?: "Encrypted receipt",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) {
                                "Stored encrypted on device"
                            } else {
                                "Receipt attachment"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (preview != null) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    val shareUri = ReceiptCryptoManager.shareableUriForPreviewFile(context, preview.previewFile)
                                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(shareUri, preview.meta.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(viewIntent)
                                }
                            },
                            shapes = appButtonShapes()
                        ) {
                            Text("Open")
                        }
                    }
                }
            }
            if (warrantyUntilMillis != null) {
                val daysLeft = DateUtils.daysUntil(warrantyUntilMillis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = if (daysLeft < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (daysLeft < 0) {
                            "Warranty expired ${DateUtils.formatShortDate(warrantyUntilMillis)}"
                        } else {
                            "Warranty until ${DateUtils.formatShortDate(warrantyUntilMillis)} ($daysLeft days left)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (daysLeft in 0..14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
