package com.ticketreminder

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.importing.TicketScanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TicketScanDeviceTest {
    private val scanner = TicketScanner(InstrumentationRegistry.getInstrumentation().targetContext)
    private val expected = BookingConfirmation("20602", LocalDate.of(2027, 3, 21), BookingStatus.RAC, "SL")

    @Test fun readsFirstPageOfPdf() = checkPdf(1)

    @Test fun readsTicketAfterCoverPage() = checkPdf(2)

    private fun checkPdf(ticketPage: Int) = runBlocking {
        val output = ByteArrayOutputStream()
        val document = PdfDocument()
        try {
            for (i in 1..ticketPage) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(540, 720, i).create())
                if (i == ticketPage) drawTicket(page.canvas) else page.canvas.drawColor(Color.WHITE)
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally {
            document.close()
        }
        assertEquals(expected, scanner.scan(output.toByteArray().inputStream()))
    }

    @Test fun readsPngScreenshot() = checkScreenshot(::drawTicket)

    @Test fun usesCurrentStatusFromPassengerTable() = checkScreenshot { canvas ->
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f }
        canvas.drawText("Train No: 20602", 32f, 60f, paint)
        canvas.drawText("Start Date: 21-03-2027", 32f, 110f, paint)
        canvas.drawText("Class: SL", 32f, 160f, paint)
        canvas.drawText("Booking Status", 100f, 240f, paint)
        canvas.drawText("Current Status", 320f, 240f, paint)
        canvas.drawText("1", 36f, 290f, paint)
        canvas.drawText("GNWL/23", 100f, 290f, paint)
        canvas.drawText("RAC/2", 320f, 290f, paint)
    }

    private fun checkScreenshot(draw: (Canvas) -> Unit) = runBlocking {
        val output = ByteArrayOutputStream()
        val bitmap = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(2f, 2f)
            draw(canvas)
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        } finally {
            bitmap.recycle()
        }
        assertEquals(expected, scanner.scan(output.toByteArray().inputStream()))
    }

    @Test fun rejectsUnsupportedInputEvenWithTicketText() = runBlocking {
        assertNull(scanner.scan("Train No: 20602, Date of Journey: 21-03-2027, RAC".byteInputStream()))
    }

    @Test fun rejectsOversizedAttachment() = runBlocking {
        assertNull(scanner.scan(ByteArray(16 * 1024 * 1024 + 1).inputStream()))
    }

    private fun drawTicket(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 26f
        }
        canvas.drawText("Train No: 20602", 36f, 80f, paint)
        canvas.drawText("Date of Journey: 21-03-2027", 36f, 130f, paint)
        canvas.drawText("Class: SL", 36f, 180f, paint)
        canvas.drawText("Current Status: RAC", 36f, 230f, paint)
    }
}
