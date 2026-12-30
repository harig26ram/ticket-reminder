package com.ticketreminder.datasource

import com.ticketreminder.core.BookingStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LokoPnrSourceTest {
    @Test
    fun readsPassengerAndJourneyDetailsWithoutUsingBoardingDateAsDepartureDate() {
        val response = parsePnrResponse(fixture, "1234567890") as PnrLookup.Success
        val details = response.details
        assertEquals("COROMANDEL EXP", details.trainName)
        assertEquals("Howrah Jn (HWH)", details.boardingStation?.label)
        assertEquals("Visakhapatnam (VSKP)", details.destinationStation?.label)
        assertEquals(true, details.chartPrepared)
        assertEquals(PnrPassenger(1, "GNWL 12", "CNF", "B2", "23", "Side Lower"), details.passengers.single())

        val booking = details.toBookingConfirmation()
        assertEquals("12841", booking.trainNumber)
        assertEquals("3A", booking.classCode)
        assertEquals(BookingStatus.CONFIRMED, booking.status)
        assertEquals(LocalDate.of(2026, 12, 25), booking.boardingDate)
        assertEquals("HWH", booking.boardingStationCode)
        assertEquals("VSKP", booking.destinationStationCode)
        assertNull(booking.journeyDate)
    }

    @Test
    fun leavesMixedCurrentStatusesForReview() {
        val mixed = fixture.replace(
            """"berth_type": "Side Lower"}""",
            """"berth_type": "Side Lower"}, {"number": 2, "booking_status": "GNWL 13", "current_status": "RAC/3"}""",
        )
        val details = (parsePnrResponse(mixed, "1234567890") as PnrLookup.Success).details
        assertEquals(2, details.passengers.size)
        assertNull(details.toBookingConfirmation().status)
    }

    @Test
    fun rejectsMismatchedPnrAndInvalidDate() {
        assertEquals(PnrLookup.Failure.ACCESS_DENIED, parsePnrResponse("Have a nice day!", "1234567890"))
        assertEquals(PnrLookup.Failure.INCOMPLETE, parsePnrResponse(fixture, "1234567891"))
        assertEquals(
            PnrLookup.Failure.INCOMPLETE,
            parsePnrResponse(fixture.replace("25-12-2026", "31-02-2026"), "1234567890"),
        )
    }

    @Test
    fun leavesMissingCurrentStatusForReview() {
        val partial = fixture.replace(""""current_status": "CNF"""", """"current_status": null""")
        val details = (parsePnrResponse(partial, "1234567890") as PnrLookup.Success).details
        assertNull(details.toBookingConfirmation().status)
    }

    private val fixture = """
        {
          "pnr": "1234567890",
          "train_number": "12841",
          "train_name": "COROMANDEL EXP",
          "doj": "25-12-2026",
          "class": "3A",
          "chart_prepared": true,
          "boarding_station": {"code": "HWH", "name": "Howrah Jn"},
          "destination_station": {"code": "VSKP", "name": "Visakhapatnam"},
          "passengers": [
            {"number": 1, "booking_status": "GNWL 12", "current_status": "CNF",
             "coach": "B2", "berth": "23", "berth_type": "Side Lower"}
          ]
        }
    """.trimIndent()
}
