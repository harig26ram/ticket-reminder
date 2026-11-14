package com.ticketreminder.ui

import com.ticketreminder.core.RouteDraft
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import java.time.LocalTime

/**
 * Extension to convert a persisted [Route] entity to an engine-facing [RouteDraft].
 * Keeps the mapping in the UI layer — core types remain untouched.
 */
fun Route.toDraft(): RouteDraft = RouteDraft(
    trainNumber = trainNumber,
    name = name,
    fromStationCode = fromStationCode,
    toStationCode = toStationCode,
    departureTime = departureTime,
    arrivalTime = arrivalTime,
    travelClass = travelClass,
    tatkalEnabled = tatkalEnabled,
    routeId = id,
)