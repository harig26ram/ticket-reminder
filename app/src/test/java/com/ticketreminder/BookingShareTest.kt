package com.ticketreminder

import android.content.Intent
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
        assertNull(takeBookingShare(share("test").setType("image/png")))
    }

    @Test fun androidResolvesPlainTextOnlyToTheExistingActivity() {
        val context = RuntimeEnvironment.getApplication()
        fun targets(mime: String) = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_SEND).setType(mime).setPackage(context.packageName),
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
        ).map { it.activityInfo.name }
        assertEquals(listOf(MainActivity::class.java.name), targets("text/plain"))
        assertTrue(targets("application/pdf").isEmpty())
    }
}
