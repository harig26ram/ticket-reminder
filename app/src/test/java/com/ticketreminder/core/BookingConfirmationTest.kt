package com.ticketreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BookingConfirmationTest {
    private val date = LocalDate.of(2027, 3, 21)
    private val sms = "PNR:1234567890,Trn:20602,DOJ:21-03-27,Dep:06:00,From SBC to MAS,Class:CC"

    @Test
    fun `SMS with assigned seats returns only details needed to match the trip`() {
        val text = "$sms,P1-C2,45,WS,P2-C2,46,MS,Passenger: Example - Indian Railways"
        assertEquals(
            BookingConfirmation("20602", date, BookingStatus.CONFIRMED, "CC"),
            BookingConfirmationParser.parse(text),
        )
        assertEquals(
            BookingConfirmation("20602", date, BookingStatus.CONFIRMED),
            BookingConfirmationParser.parse("PNR:1234567890, Trn:20602, DOJ:21-03-27, P1-S7,34,MB"),
        )
    }

    @Test
    fun `station codes WL and CAN do not override the passenger status`() {
        for (route in listOf("From WL to CAN", "From: CAN to: WL", "From:CAN to MAS", "From SBC to WL")) {
            assertEquals(
                BookingConfirmation("20602", date, BookingStatus.CONFIRMED, "SL"),
                BookingConfirmationParser.parse("Trn:20602,DOJ:21-03-27,$route,Class:SL,P1-CNF"),
            )
        }
    }

    @Test
    fun `rejects impossible or malformed ticket years even with a valid status`() {
        for (year in listOf("0000", "9999", "027", "20277")) {
            assertNull(BookingConfirmationParser.parse("Trn:20602,DOJ:21-03-$year,P1-CNF"))
        }
    }

    @Test
    fun `shared text keeps leading zeros and ignores date of booking`() {
        val text = """
            IRCTC e-ticket
            Date of Booking: 01-Feb-2027
            Train No. / Name: 01234 / TEST SPECIAL
            Date of Journey: 21-Mar-2027
            Class: sl
            Current Status: CNF/S5/35/LB
        """.trimIndent()
        assertEquals(
            BookingConfirmation("01234", date, BookingStatus.CONFIRMED, "SL"),
            BookingConfirmationParser.parse(text),
        )
    }

    @Test
    fun `recognises status codes and English variants`() {
        val examples = mapOf(
            "P1-CNF" to BookingStatus.CONFIRMED,
            "Confirmed" to BookingStatus.CONFIRMED,
            "P1-RAC/23" to BookingStatus.RAC,
            "RAC 5" to BookingStatus.RAC,
            "WL12" to BookingStatus.WAITLISTED,
            "P1-GNWL/34" to BookingStatus.WAITLISTED,
            "RLWL 2" to BookingStatus.WAITLISTED,
            "PQWL/12" to BookingStatus.WAITLISTED,
            "TQWL5" to BookingStatus.WAITLISTED,
            "Waitlisted" to BookingStatus.WAITLISTED,
            "Ticket has been cancelled" to BookingStatus.CANCELLED,
            "CAN" to BookingStatus.CANCELLED,
            "Booked" to BookingStatus.BOOKED,
        )
        examples.forEach { (fragment, expected) ->
            assertEquals(fragment, expected, BookingConfirmationParser.parse("$sms,$fragment")?.status)
        }
    }

    @Test
    fun `partial confirmations return only explicitly recognised fields`() {
        assertEquals(
            BookingConfirmation(null, null, BookingStatus.CANCELLED),
            BookingConfirmationParser.parse("PNR No. 1234567890 has been cancelled."),
        )
        assertEquals(
            BookingConfirmation("20602", date, null),
            BookingConfirmationParser.parse("Train number 20602, Journey Date 21/03/2027"),
        )
    }

    @Test
    fun `mixed passengers or uncertain status require manual review`() {
        for (fragment in listOf("P1-CNF,P2-RAC/4", "P1-B2,21,LB,P2-WL/2", "not confirmed", "Class:CC")) {
            assertEquals(
                BookingConfirmation("20602", date, null, "CC"),
                BookingConfirmationParser.parse("$sms,$fragment"),
            )
        }
    }

    @Test
    fun `rejects unrelated text and verification codes even with ticket details`() {
        val unrelated = listOf("", "CNF", "PNR:1234567890", "Your order 20602 is confirmed")
        for (text in unrelated + listOf("OTP 123456 $sms", "$sms Verification code: 654321")) {
            assertNull(BookingConfirmationParser.parse(text))
        }
    }

    @Test
    fun `rejects conflicting bookings instead of combining fields`() {
        for (other in listOf("PNR:9876543210", "Trn:12345", "DOJ:22-03-27", "Class:SL")) {
            assertNull(BookingConfirmationParser.parse("$sms\n$other"))
        }
    }

    @Test
    fun `rejects invalid dates malformed train numbers and oversized shares`() {
        assertNull(BookingConfirmationParser.parse("Trn:20602,DOJ:29-02-27,CNF"))
        assertNull(BookingConfirmationParser.parse("Trn:206020,DOJ:01-03-27,CNF"))
        assertNull(BookingConfirmationParser.parse(sms + " ".repeat(100_000)))
    }
}
