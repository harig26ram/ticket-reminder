package com.ticketreminder

import android.content.Intent
import android.content.ClipData
import android.net.Uri
import com.ticketreminder.core.BookingConfirmation
import kotlinx.coroutines.CompletableDeferred
import org.robolectric.Shadows.shadowOf
import com.ticketreminder.core.BookingStatus
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookingShareTest {
    private fun share(text: String) = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }

    @Test fun plainTextShareExtractsOnlyTicketHintsAndConsumesTheInputOnce() {
        val intent = share("PNR:1234567890,Trn:20602,DOJ:21-03-27,Class:SL,P1-RAC/3")
        val result = takeBookingShare(intent)
        assertEquals(BookingStatus.RAC, result?.details?.status)
        assertEquals("20602", result?.details?.trainNumber)
        assertFalse(result?.details.toString().contains("1234567890"))
        assertFalse(intent.hasExtra(Intent.EXTRA_TEXT))
        assertNull(takeBookingShare(intent))
    }

    @Test fun unsupportedMessagesCanBeExplainedAndHistoryDoesNotReopenThem() {
        assertNotNull(takeBookingShare(share("Grocery list")))
        assertNull(takeBookingShare(share("Grocery list"))?.details)
        assertNull(takeBookingShare(share("Trn:20602,DOJ:21-03-27,CNF")
            .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertNull(takeBookingShare(Intent(Intent.ACTION_MAIN)))
        assertNull(takeBookingShare(share("test").setType("image/png"))?.details)
    }

    private val ticket = Uri.parse("content://fixture/document/ticket")
    private fun file(mime: String = "application/pdf", uri: Uri = ticket) =
        Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)

    @Test fun fileFromStreamOrClipIsConsumedOnceWithoutLeakingCaptions() {
        val clip = ClipData.newRawUri("ticket", ticket)
        for (intent in listOf(file(), file("image/jpeg").apply { clipData = clip },
            Intent(Intent.ACTION_SEND).setType("image/png").apply { clipData = clip })) {
            intent.putExtra(Intent.EXTRA_TEXT, "Trn:12345,DOJ:20-03-27,CNF")
            val share = takeBookingShare(intent)
            assertEquals(ticket, share?.document)
            assertNull(share?.details)
            assertNull(intent.clipData)
            assertNull(intent.extras)
            assertNull(intent.type)
            assertNull(takeBookingShare(intent))
        }
    }

    @Test fun invalidOrAmbiguousAttachmentsNeverReachTheReader() {
        val other = Uri.parse("content://fixture/document/other")
        for (intent in listOf(file(uri = Uri.parse("file:///private.pdf")),
            file(uri = Uri.parse("https://example.org/ticket.pdf")),
            file(uri = Uri.parse("content://com.ticketreminder.fileprovider/updates/test.pdf")),
            file().apply { clipData = ClipData.newRawUri("ticket", other) },
            file().apply { clipData = ClipData.newRawUri("ticket", ticket).apply { addItem(ClipData.Item(other)) } },
            file().apply { addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) })) {
            assertNull(takeBookingShare(intent)?.document)
            assertNull(intent.extras)
            assertNull(intent.clipData)
        }
    }

    @Test fun dismissOrNewInputDiscardsAnOlderScan() {
        val model = BookingShareModel()
        val late = CompletableDeferred<BookingConfirmation?>()
        model.open(BookingShare(null, ticket)) { late.await() }
        assertTrue(model.pending?.scanning == true)
        assertNull(model.pending?.document)
        model.clear()
        assertNull(model.pending)
        model.open(BookingShare(null, ticket)) { late.await() }
        val manual = BookingShare(BookingConfirmation("20602", null, BookingStatus.RAC))
        model.open(manual) { error("Text does not need OCR") }
        late.complete(null)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertSame(manual, model.pending)
    }

    @Test fun androidResolvesTextPdfsAndScreenshotsOnlyToTheExistingActivity() {
        val context = RuntimeEnvironment.getApplication()
        fun targets(mime: String) = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_SEND).setType(mime).setPackage(context.packageName),
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
        ).map { it.activityInfo.name }
        for (mime in listOf("text/plain","application/pdf","image/png","image/jpeg","image/webp")) {
            assertEquals(mime, listOf(MainActivity::class.java.name), targets(mime))
        }
        assertTrue(targets("video/mp4").isEmpty())
        assertTrue(targets("application/zip").isEmpty())
    }
}
