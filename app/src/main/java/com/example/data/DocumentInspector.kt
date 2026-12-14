package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.DocumentKind
import com.example.model.PreparedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DocumentInspector {

    suspend fun inspect(context: Context, uri: Uri): PreparedDocument = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"

        var displayName = "Document"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) {
                        displayName = cursor.getString(nameIndex) ?: displayName
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex)
                    }
                }
            }

        val kind = when {
            mimeType.equals("application/pdf", ignoreCase = true) ||
                displayName.endsWith(".pdf", ignoreCase = true) -> DocumentKind.PDF
            mimeType.startsWith("image/") -> DocumentKind.IMAGE
            mimeType.contains("wordprocessingml") ||
                displayName.endsWith(".docx", ignoreCase = true) ||
                displayName.endsWith(".doc", ignoreCase = true) -> DocumentKind.DOCX
            else -> DocumentKind.OTHER
        }

        var pageCount = 1
        val previews = mutableListOf<Bitmap>()

        if (kind == DocumentKind.PDF) {
            runCatching {
                resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount.coerceAtLeast(1)
                        val maxPreviewPages = minOf(pageCount, 4)
                        for (index in 0 until maxPreviewPages) {
                            renderer.openPage(index).use { page ->
                                val targetWidth = 420
                                val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                                val targetHeight = (targetWidth * ratio).toInt().coerceIn(220, 700)
                                val bitmap = Bitmap.createBitmap(
                                    targetWidth,
                                    targetHeight,
                                    Bitmap.Config.ARGB_8888
                                )
                                bitmap.eraseColor(Color.WHITE)
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                previews.add(bitmap)
                            }
                        }
                    }
                }
            }
        }

        PreparedDocument(
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            pageCount = pageCount,
            kind = kind,
            previewBitmaps = previews
        )
    }
}
