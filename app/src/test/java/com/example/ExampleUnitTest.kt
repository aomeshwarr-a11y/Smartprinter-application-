package com.example

import com.example.model.PaperSize
import com.example.model.PrintColorMode
import com.example.model.PrintConfig
import com.example.model.PrintSidesMode
import com.example.model.SmartPrinterLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `resolveKioskUrl handles codes, bare domains, and rejects unsafe schemes`() {
        assertEquals(
            "https://smartprinter.in/?kiosk=KIOSK-104",
            SmartPrinterLogic.resolveKioskUrl("KIOSK-104")
        )
        assertEquals(
            "https://smartprinter.in/kiosk/42",
            SmartPrinterLogic.resolveKioskUrl("smartprinter.in/kiosk/42")
        )
        assertEquals(
            "https://smartprinter.in/upload",
            SmartPrinterLogic.resolveKioskUrl("http://smartprinter.in/upload")
        )
        assertNull(SmartPrinterLogic.resolveKioskUrl("javascript:alert(1)"))
        assertNull(SmartPrinterLogic.resolveKioskUrl("   "))
    }

    @Test
    fun `calculateEstimate computes sheets and duplex savings accurately`() {
        val estimate = SmartPrinterLogic.calculateEstimate(
            pageCount = 10,
            config = PrintConfig(
                colorMode = PrintColorMode.BLACK_WHITE,
                sidesMode = PrintSidesMode.DOUBLE_SIDED,
                paperSize = PaperSize.A4,
                copies = 2
            )
        )
        assertEquals(20, estimate.totalPagesAllCopies)
        assertEquals(10, estimate.physicalSheets)
        assertEquals(10, estimate.duplexSheetsSaved)
        assertEquals(34.0, estimate.totalInr, 0.01)
    }

    @Test
    fun `isExternalScheme identifies UPI and mail schemes`() {
        assertTrue(SmartPrinterLogic.isExternalScheme("upi"))
        assertTrue(SmartPrinterLogic.isExternalScheme("phonepe"))
        assertTrue(SmartPrinterLogic.isExternalScheme("mailto"))
        assertFalse(SmartPrinterLogic.isExternalScheme("https"))
    }
}
