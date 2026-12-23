package com.example

import com.example.data.models.ItineraryDay
import com.example.data.models.ItineraryItem
import com.example.data.models.MovementRecord
import com.example.utils.LinkedItineraryState
import com.example.utils.MovementItineraryPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementItineraryUnitTests {

    private fun sampleHyderabadItinerary(): List<ItineraryDay> = listOf(
        ItineraryDay(
            dayNumber = 1,
            date = "2026-08-10",
            items = listOf(
                ItineraryItem(
                    id = "d1_airport",
                    dayNumber = 1,
                    title = "Hyderabad Airport",
                    location = "Shamshabad, Hyderabad",
                    startTime = "09:00 AM",
                    status = "completed",
                    order = 0,
                    latitude = 17.2403,
                    longitude = 78.4294
                ),
                ItineraryItem(
                    id = "d1_hotel",
                    dayNumber = 1,
                    title = "Hotel Check-in",
                    location = "Banjara Hills",
                    startTime = "11:00 AM",
                    status = "completed",
                    order = 1,
                    latitude = 17.4126,
                    longitude = 78.4398
                ),
                ItineraryItem(
                    id = "d1_charminar",
                    dayNumber = 1,
                    title = "Charminar",
                    location = "Old City, Hyderabad",
                    startTime = "04:00 PM",
                    status = "planned",
                    order = 2,
                    latitude = 17.3616,
                    longitude = 78.4747
                ),
                ItineraryItem(
                    id = "d1_dinner",
                    dayNumber = 1,
                    title = "Dinner Location",
                    location = "Shah Ghouse",
                    startTime = "08:00 PM",
                    type = "dinner",
                    status = "planned",
                    order = 3
                )
            )
        ),
        ItineraryDay(
            dayNumber = 2,
            date = "2026-08-11",
            items = listOf(
                ItineraryItem(
                    id = "d2_golconda",
                    dayNumber = 2,
                    title = "Golconda Fort",
                    location = "Ibrahim Bagh",
                    startTime = "09:30 AM",
                    status = "planned",
                    order = 0,
                    latitude = 17.3833,
                    longitude = 78.4011
                ),
                ItineraryItem(
                    id = "d2_lunch",
                    dayNumber = 2,
                    title = "Lunch Location",
                    location = "Jubilee Hills",
                    startTime = "01:00 PM",
                    type = "lunch",
                    status = "skipped",
                    order = 1
                )
            )
        ),
        ItineraryDay(
            dayNumber = 3,
            date = "2026-08-12",
            items = listOf(
                ItineraryItem(
                    id = "d3_ramoji",
                    dayNumber = 3,
                    title = "Ramoji Film City",
                    location = "Abdullahpurmet",
                    startTime = "08:30 AM",
                    status = "planned",
                    order = 0
                )
            )
        )
    )

    @Test
    fun defaultsSelectMostRecentlyCompletedOriginAndNextPlannedDestination() {
        val days = sampleHyderabadItinerary()
        val defaults = MovementItineraryPlanner.computeSelectionDefaults(
            days = days,
            movementHistory = emptyList(),
            tripStartDateIso = "2026-08-10",
            todayIso = "2026-08-10"
        )

        assertEquals(1, defaults.currentDayNumber)
        assertEquals("d1_hotel", defaults.defaultOrigin?.id)
        assertEquals("d1_charminar", defaults.recommendedDestination?.id)
        assertTrue(defaults.hasAnyItinerary)
        assertTrue(defaults.hasPlannedDestinations)
        assertFalse(defaults.allItemsFinished)
    }

    @Test
    fun destinationGroupsShowCurrentDayFirstAndStrictlyExcludeSelectedOrigin() {
        val days = sampleHyderabadItinerary()
        val origin = days[1].items.first() // Day 2 Golconda Fort

        val groups = MovementItineraryPlanner.orderedDayGroupsForDestination(
            days = days,
            currentDayNumber = 2,
            selectedOrigin = origin
        )

        // Current day (Day 2) first, then future (Day 3), then earlier (Day 1)
        assertEquals(listOf(2, 3, 1), groups.map { it.dayNumber })
        assertTrue(groups.first().isCurrentDay)
        assertFalse(groups.flatMap { it.items }.any { it.id == origin.id })
    }

    @Test
    fun buildStartMovementRequestRejectsSameOriginAndDestination() {
        val days = sampleHyderabadItinerary()
        val stop = days.first().items[2] // Charminar

        val result = MovementItineraryPlanner.buildStartMovementRequest(
            origin = stop,
            destination = stop,
            notes = "Test"
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun routeEstimateComputesDistanceAndDurationWhenCoordinatesExistAndReturnsNullWhenMissing() {
        val days = sampleHyderabadItinerary()
        val hotel = days[0].items[1]
        val charminar = days[0].items[2]
        val dinnerNoCoords = days[0].items[3]

        val estimate = MovementItineraryPlanner.estimateRoute(hotel, charminar)
        assertNotNull(estimate)
        assertTrue((estimate?.distanceKm ?: 0.0) > 4.0)
        assertTrue((estimate?.durationMinutes ?: 0) >= 5)

        val missingEstimate = MovementItineraryPlanner.estimateRoute(charminar, dinnerNoCoords)
        assertNull(missingEstimate)
    }

    @Test
    fun resolveMovementDestinationHandlesPlannedCompletedSkippedAndRemovedItems() {
        val days = sampleHyderabadItinerary()

        val plannedMv = MovementRecord(
            id = "m1",
            origin = "Hotel Check-in",
            destination = "Charminar",
            destinationItineraryItemId = "d1_charminar",
            itineraryDay = 1,
            destinationTitle = "Charminar"
        )
        assertEquals(
            LinkedItineraryState.PLANNED,
            MovementItineraryPlanner.resolveMovementDestination(plannedMv, days).state
        )

        val completedMv = plannedMv.copy(destinationItineraryItemId = "d1_hotel")
        assertEquals(
            LinkedItineraryState.COMPLETED,
            MovementItineraryPlanner.resolveMovementDestination(completedMv, days).state
        )

        val skippedMv = plannedMv.copy(destinationItineraryItemId = "d2_lunch")
        assertEquals(
            LinkedItineraryState.SKIPPED,
            MovementItineraryPlanner.resolveMovementDestination(skippedMv, days).state
        )

        val removedMv = plannedMv.copy(
            destinationItineraryItemId = "deleted_item_99",
            destinationTitle = "Old Museum",
            itineraryDay = 2
        )
        val resolvedRemoved = MovementItineraryPlanner.resolveMovementDestination(removedMv, days)
        assertEquals(LinkedItineraryState.REMOVED, resolvedRemoved.state)
        assertEquals("Old Museum", resolvedRemoved.displayName)
        assertEquals(2, resolvedRemoved.dayNumber)
    }

    @Test
    fun emptyItineraryAndAllFinishedItineraryAreDetectedCleanly() {
        val emptyDefaults = MovementItineraryPlanner.computeSelectionDefaults(
            days = emptyList(),
            movementHistory = emptyList()
        )
        assertFalse(emptyDefaults.hasAnyItinerary)
        assertNull(emptyDefaults.defaultOrigin)
        assertNull(emptyDefaults.recommendedDestination)

        val allDoneDays = listOf(
            ItineraryDay(
                dayNumber = 1,
                items = listOf(
                    ItineraryItem(id = "a", dayNumber = 1, title = "Airport", status = "completed", order = 0),
                    ItineraryItem(id = "b", dayNumber = 1, title = "Museum", status = "skipped", order = 1)
                )
            )
        )
        val finishedDefaults = MovementItineraryPlanner.computeSelectionDefaults(
            days = allDoneDays,
            movementHistory = emptyList()
        )
        assertTrue(finishedDefaults.hasAnyItinerary)
        assertFalse(finishedDefaults.hasPlannedDestinations)
        assertTrue(finishedDefaults.allItemsFinished)
        assertEquals("a", finishedDefaults.defaultOrigin?.id)
        assertNull(finishedDefaults.recommendedDestination)
    }
}
