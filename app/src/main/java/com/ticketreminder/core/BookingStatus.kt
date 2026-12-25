package com.ticketreminder.core

/** A traveller's record for a journey, independent of notification delivery. */
enum class BookingStatus(val label: String) {
    PLANNED("Planned"),
    BOOKED("Booked"),
    CONFIRMED("Confirmed"),
    RAC("RAC"),
    WAITLISTED("Waitlisted"),
    CANCELLED("Cancelled"),
    COMPLETED("Completed"),
}
