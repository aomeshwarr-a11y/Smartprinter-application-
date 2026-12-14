package com.example.model

import android.graphics.Bitmap
import kotlin.math.ceil

enum class PrintColorMode(val label: String) {
    BLACK_WHITE("Black & White"),
    COLOR("Full Color")
}

enum class PrintSidesMode(val label: String) {
    SINGLE_SIDED("Single-Sided"),
    DOUBLE_SIDED("Double-Sided")
}

enum class PaperSize(val label: String, val multiplier: Double) {
    A4("A4 Standard", 1.0),
    A3("A3 Large", 2.0)
}

enum class DocumentKind(val label: String) {
    PDF("PDF"),
    IMAGE("Image"),
    DOCX("DOCX"),
    OTHER("Document")
}

data class PrintConfig(
    val colorMode: PrintColorMode = PrintColorMode.BLACK_WHITE,
    val sidesMode: PrintSidesMode = PrintSidesMode.SINGLE_SIDED,
    val paperSize: PaperSize = PaperSize.A4,
    val copies: Int = 1
)

data class PreparedDocument(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val kind: DocumentKind,
    val previewBitmaps: List<Bitmap> = emptyList()
)

data class PrintEstimate(
    val totalPagesPerCopy: Int,
    val totalPagesAllCopies: Int,
    val physicalSheets: Int,
    val ratePerPageInr: Double,
    val totalInr: Double,
    val duplexSheetsSaved: Int
)

data class RecentKiosk(
    val label: String,
    val url: String
)

object SmartPrinterLogic {
    const val BASE_URL = "https://smartprinter.in"
    const val SUPPORT_EMAIL = "support@smartprinter.in"
    const val ADMIN_EMAIL = "admin@smartprinter.in"

    private val externalSchemes = setOf(
        "upi", "tez", "phonepe", "paytmmp", "bhim", "credpay", "amazonpay",
        "intent", "mailto", "tel", "sms", "whatsapp"
    )

    fun calculateEstimate(pageCount: Int, config: PrintConfig): PrintEstimate {
        val safePages = pageCount.coerceAtLeast(1)
        val safeCopies = config.copies.coerceIn(1, 100)

        val baseRate = when (config.colorMode) {
            PrintColorMode.BLACK_WHITE -> 2.0
            PrintColorMode.COLOR -> 10.0
        }
        val sizeAdjustedRate = baseRate * config.paperSize.multiplier
        val effectiveRate = if (config.sidesMode == PrintSidesMode.DOUBLE_SIDED && safePages > 1) {
            sizeAdjustedRate * 0.85
        } else {
            sizeAdjustedRate
        }

        val totalImpressions = safePages * safeCopies
        val singleSidedSheets = totalImpressions
        val physicalSheets = when (config.sidesMode) {
            PrintSidesMode.SINGLE_SIDED -> singleSidedSheets
            PrintSidesMode.DOUBLE_SIDED -> ceil(safePages / 2.0).toInt() * safeCopies
        }
        val savedSheets = (singleSidedSheets - physicalSheets).coerceAtLeast(0)
        val totalCost = totalImpressions * effectiveRate

        return PrintEstimate(
            totalPagesPerCopy = safePages,
            totalPagesAllCopies = totalImpressions,
            physicalSheets = physicalSheets,
            ratePerPageInr = effectiveRate,
            totalInr = totalCost,
            duplexSheetsSaved = savedSheets
        )
    }

    fun resolveKioskUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("data:")) {
            return null
        }

        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return if (lower.startsWith("http://")) {
                "https://" + trimmed.substring("http://".length)
            } else {
                trimmed
            }
        }

        if (lower.startsWith("smartprinter.in") || lower.startsWith("www.smartprinter.in")) {
            return "https://$trimmed"
        }

        val sanitizedCode = trimmed.replace(Regex("[^A-Za-z0-9_-]"), "")
        if (sanitizedCode.isEmpty()) return null
        return "$BASE_URL/?kiosk=$sanitizedCode"
    }

    fun isExternalScheme(scheme: String?): Boolean {
        if (scheme.isNullOrBlank()) return false
        return scheme.lowercase() in externalSchemes
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    fun formatInr(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            "₹${amount.toInt()}"
        } else {
            String.format("₹%.2f", amount)
        }
    }
}
