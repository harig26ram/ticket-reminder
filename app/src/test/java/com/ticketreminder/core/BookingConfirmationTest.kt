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

    @Test
    fun `reservation slip reads columns and uses the train start date before the overnight boarding date`() {
        val text = """
            Electronic Reservation Slip
            Booked From     Boarding At    To
            ORIGIN (WL)     MIDDLE (ABC)   DESTINATION (CAN)
            Start Date* 21-Mar-2027   Departure* 01:30 22-Mar-2027   Arrival* 09:45 22-Mar-2027
            PNR    Train No./Name    Class
            1234567890   01234 / TEST SPECIAL   AC 3 TIER (3A)
            Quota    Distance     Booking Date
            GENERAL (GN)   400 KM    01-Feb-2027
            Passenger Details
            # Name Age Gender Booking Status Current Status
            1 Example 40 M GNWL/8 CNF/B2/34/LB
            2 Sample 35 F RAC/2 CNF/B2/35/MB
            Tickets may be cancelled online.
        """.trimIndent()
        assertEquals(
            BookingConfirmation("01234", date, BookingStatus.CONFIRMED, "3A"),
            BookingConfirmationParser.parse(text),
        )
    }

    @Test
    fun `OCR can split table headings and values across lines without inventing a status from Booked From`() {
        val text = """
            Booked From
            Boarding At
            To
            Train Start Date
            Departure
            Arrival
            21 Mar 2027
            22:30 21 Mar 2027
            07:10 22 Mar 2027
            PNR
            Train No. / Name
            Class
            1234567890
            20602 / TEST EXPRESS
            AC CHAIR CAR (CC)
        """.trimIndent()
        assertEquals(BookingConfirmation("20602", date, null, "CC"), BookingConfirmationParser.parse(text))
    }

    @Test
    fun `screenshot reads named class and labelled current status instead of initial waitlist`() {
        val text = """
            Train No./Name
            20602 / TEST EXPRESS
            Date of Boarding
            21 Mar, 2027
            Class
            Sleeper
            Booking Status
            GNWL/35
            Current Status
            RAC/3
        """.trimIndent()
        assertEquals(
            BookingConfirmation("20602", date, BookingStatus.RAC, "SL"),
            BookingConfirmationParser.parse(text),
        )
    }

    @Test
    fun `train start date takes precedence over an explicitly different boarding date`() {
        val text = "Train: 20602 Train Start Date: 21-03-2027 Boarding Date: 22-03-2027 Class: AC 2 Tier"
        assertEquals(BookingConfirmation("20602", date, null, "2A"), BookingConfirmationParser.parse(text))
    }

    @Test
    fun `current statuses for multiple passengers need agreement`() {
        val text = """
            Train No. 20602 Boarding Date: 21/03/2027
            Booking Status: WL/20 Current Status: CNF/C2/45
            Booking Status: WL/21 Current Status: RAC/1
        """.trimIndent()
        assertEquals(BookingConfirmation("20602", date, null), BookingConfirmationParser.parse(text))
    }

    @Test
    fun `rejects invalid start or boarding dates even if another date or status is recognised`() {
        for (field in listOf("Start Date* 31-Apr-2027", "Boarding Date 29 Feb 2027", "Date of Boarding: 01/00/27")) {
            assertNull(BookingConfirmationParser.parse("$sms $field P1-CNF"))
        }
    }

    @Test
    fun `rejects multiple ticket rows with distinct PNRs even for the same train`() {
        val row = "PNR Train No./Name Class\n1234567890 20602 / TEST EXPRESS SLEEPER (SL)"
        val text = "$sms P1-CNF\n$row\n${row.replace("1234567890", "9876543210")}"
        assertNull(BookingConfirmationParser.parse(text))
    }

    @Test
    fun `rejects unrelated numbers and PNR-only headers without a passenger status`() {
        assertNull(BookingConfirmationParser.parse("Invoice 20602 / Example 21 Mar 2027 Class: SL Confirmed"))
        assertNull(BookingConfirmationParser.parse("Booked From Boarding At To\nPNR\n1234567890"))
    }

    @Test
    fun `PNR enquiry reads journey columns and current status without the initial waitlist`() {
        val text = """
            PNR Number: 1234567890
            Train Number Train Name Boarding Date (DD-MM-YYYY) From To Reserved Upto Boarding Point Class
            20602 BDNK MAS SF EXP 21-03-2027 BDNK MAS MAS BDNK SL
            S. No. Booking Status (Coach No , Berth No., Quota) Current Status (Coach No , Berth No.) Coach Position
            1 GNWL/23 CNF/S2/44/LB
            Charting Status
        """.trimIndent()
        assertEquals(
            BookingConfirmation("20602", date, BookingStatus.CONFIRMED, "SL"),
            BookingConfirmationParser.parse(text),
        )
    }

    @Test
    fun `reservation slip station abbreviations in parentheses are not passenger statuses`() {
        val text = """
            Booked From Boarding At To
            WARANGAL (WL) WARANGAL (WL) KANNUR (CAN)
            Train No. 20602 Start Date* 21-Mar-2027
        """.trimIndent()
        assertEquals(BookingConfirmation("20602", date, null), BookingConfirmationParser.parse(text))
    }

    @Test
    fun `numbered instructions below the passenger table do not override current status`() {
        val text = """
            Train No. 20602 Start Date* 21-Mar-2027
            Passenger Details
            # Name Age Gender Booking Status Current Status
            1 Example 40 M GNWL/8 RAC/2
            Payment Details
            1. Carry valid identification.
        """.trimIndent()
        assertEquals(BookingConfirmation("20602", date, BookingStatus.RAC), BookingConfirmationParser.parse(text))
    }
}
