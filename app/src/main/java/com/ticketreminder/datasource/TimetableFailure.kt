package com.ticketreminder.datasource

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.DateTimeException
import kotlinx.serialization.SerializationException

internal enum class TimetableProblem(val userMessage: String) {
    ACCESS_DENIED("The timetable provider denied access."),
    OFFLINE("Can’t reach the timetable provider. Check your connection."),
    TIMED_OUT("The timetable request timed out. Try again."),
    RATE_LIMITED("The timetable provider is limiting requests. Try again later."),
    MISSING("No timetable was found for this train."),
    INVALID("The timetable provider returned unusable data."),
    UNAVAILABLE("The timetable service is temporarily unavailable."),
}

internal class TimetableFailure(val problem: TimetableProblem) : IllegalStateException(problem.userMessage)

internal fun timetableHttpFailure(code: Int): TimetableFailure = TimetableFailure(
    when (code) {
        401, 403 -> TimetableProblem.ACCESS_DENIED
        404 -> TimetableProblem.MISSING
        408, 504 -> TimetableProblem.TIMED_OUT
        429 -> TimetableProblem.RATE_LIMITED
        else -> TimetableProblem.UNAVAILABLE
    },
)

internal fun Throwable.timetableMessage(): String = when (this) {
    is TimetableFailure -> problem
    is SocketTimeoutException -> TimetableProblem.TIMED_OUT
    is UnknownHostException, is ConnectException -> TimetableProblem.OFFLINE
    is SerializationException, is DateTimeException, is IllegalArgumentException -> TimetableProblem.INVALID
    else -> TimetableProblem.UNAVAILABLE
}.userMessage
