package com.example.utils

import com.example.data.models.ItineraryDay
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemStatus
import com.example.data.models.MovementRecord
import com.example.data.models.StartMovementRequest
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class MovementRouteEstimate(
    val distanceKm: Double,
    val durationMinutes: Int
)

data class ItineraryDayGroup(
    val dayNumber: Int,
    val date: String,
    val isCurrentDay: Boolean,
    val items: List<ItineraryItem>
)

enum class LinkedItineraryState {
    PLANNED,
    COMPLETED,
    SKIPPED,
    REMOVED,
    UNLINKED
}

data class ResolvedMovementDestination(
    val state: LinkedItineraryState,
    val liveItem: ItineraryItem?,
    val displayName: String,
    val dayNumber: Int?,
    val plannedTime: String?
)

data class MovementSelectionDefaults(
    val currentDayNumber: Int,
    val defaultOrigin: ItineraryItem?,
    val recommendedDestination: ItineraryItem?,
    val hasAnyItinerary: Boolean,
    val hasPlannedDestinations: Boolean,
    val allItemsFinished: Boolean
)

/**
 * Pure itinerary-to-movement planning logic shared between UI, ViewModel, and unit tests.
 * Dynamically derives starting locations, day-ordered destination choices, recommendations,
 * distance/duration estimates, and live itinerary resolution without hardcoded locations.
 */
object MovementItineraryPlanner {

    fun flattenSortedItems(days: List<ItineraryDay>): List<ItineraryItem> {
        return days
            .sortedBy { it.dayNumber }
            .flatMap { day ->
                day.items.sortedWith(
                    compareBy<ItineraryItem> { it.order }
                        .thenBy { it.startTime }
                        .thenBy { it.id }
                )
            }
    }

    fun displayLocationLabel(item: ItineraryItem): String {
        val title = item.title.trim()
        val location = item.location.trim()
        return when {
            title.isNotEmpty() -> title
            location.isNotEmpty() -> location
            else -> "Itinerary Stop"
        }
    }

    fun locationSubtitle(item: ItineraryItem): String {
        val parts = buildList {
            if (item.startTime.isNotBlank()) add(item.startTime.trim())
            val loc = item.location.trim()
            if (loc.isNotEmpty() && !loc.equals(item.title.trim(), ignoreCase = true)) {
                add(loc)
            }
            if (item.durationMinutes > 0) {
                add(formatDurationMinutes(item.durationMinutes))
            }
        }
        return parts.joinToString(" • ")
    }

    fun isSameLocation(first: ItineraryItem?, second: ItineraryItem?): Boolean {
        if (first == null || second == null) return false
        if (first.id.isNotBlank() && second.id.isNotBlank() && first.id == second.id) {
            return true
        }
        val firstName = normalizePlaceKey(displayLocationLabel(first))
        val secondName = normalizePlaceKey(displayLocationLabel(second))
        if (firstName.isNotEmpty() && firstName == secondName) {
            val firstLoc = normalizePlaceKey(first.location)
            val secondLoc = normalizePlaceKey(second.location)
            if (firstLoc.isEmpty() || secondLoc.isEmpty() || firstLoc == secondLoc) {
                return true
            }
        }
        return false
    }

    fun determineCurrentDay(
        days: List<ItineraryDay>,
        tripStartDateIso: String? = null,
        todayIso: String? = null
    ): Int {
        val nonEmptyDays = days.filter { it.items.isNotEmpty() }.sortedBy { it.dayNumber }
        if (nonEmptyDays.isEmpty()) return 1

        // 1. If the trip has a valid start date and today falls on an existing itinerary day, prefer it
        val startDay = parseEpochDayOrNull(tripStartDateIso)
        val today = parseEpochDayOrNull(todayIso) ?: currentLocalEpochDay()
        if (startDay != null) {
            val offsetDay = (today - startDay).toInt() + 1
            if (nonEmptyDays.any { it.dayNumber == offsetDay }) {
                return offsetDay
            }
        }

        // 2. Otherwise use the earliest day that still has a planned stop
        val earliestPlannedDay = nonEmptyDays.firstOrNull { day ->
            day.items.any { it.parsedStatus == ItineraryItemStatus.PLANNED }
        }
        if (earliestPlannedDay != null) {
            return earliestPlannedDay.dayNumber
        }

        // 3. Fallback when all items are completed/skipped: day of most recently completed item or first day
        val lastCompleted = flattenSortedItems(nonEmptyDays)
            .lastOrNull { it.parsedStatus == ItineraryItemStatus.COMPLETED }
        return lastCompleted?.dayNumber ?: nonEmptyDays.first().dayNumber
    }

    fun defaultOriginItem(
        days: List<ItineraryDay>,
        movementHistory: List<MovementRecord>
    ): ItineraryItem? {
        val sorted = flattenSortedItems(days)
        if (sorted.isEmpty()) return null

        // 1. Most recently completed itinerary stop
        val lastCompleted = sorted.lastOrNull { it.parsedStatus == ItineraryItemStatus.COMPLETED }
        if (lastCompleted != null) return lastCompleted

        // 2. Destination of the latest completed movement, if still in itinerary
        val latestCompletedMovementDestId = movementHistory
            .firstOrNull { !it.isOngoing && !it.destinationItineraryItemId.isNullOrBlank() }
            ?.destinationItineraryItemId
        if (!latestCompletedMovementDestId.isNullOrBlank()) {
            sorted.firstOrNull { it.id == latestCompletedMovementDestId }?.let { return it }
        }

        // 3. First stop in the itinerary
        return sorted.first()
    }

    fun recommendedDestination(
        days: List<ItineraryDay>,
        selectedOrigin: ItineraryItem?,
        currentDayNumber: Int
    ): ItineraryItem? {
        val sorted = flattenSortedItems(days)
        if (sorted.isEmpty()) return null

        val eligiblePlanned = sorted.filter { candidate ->
            candidate.parsedStatus == ItineraryItemStatus.PLANNED &&
                !isSameLocation(candidate, selectedOrigin)
        }
        if (eligiblePlanned.isEmpty()) return null

        // If origin is selected, prefer the next planned stop occurring after origin in chronological order
        if (selectedOrigin != null) {
            val originIndex = sorted.indexOfFirst { it.id == selectedOrigin.id }
            if (originIndex >= 0) {
                val afterOrigin = sorted
                    .drop(originIndex + 1)
                    .firstOrNull { candidate ->
                        candidate.parsedStatus == ItineraryItemStatus.PLANNED &&
                            !isSameLocation(candidate, selectedOrigin)
                    }
                if (afterOrigin != null) return afterOrigin
            }
        }

        // Otherwise prioritize current day, then future days, then earlier days
        return eligiblePlanned.firstOrNull { it.dayNumber == currentDayNumber }
            ?: eligiblePlanned.firstOrNull { it.dayNumber > currentDayNumber }
            ?: eligiblePlanned.first()
    }

    fun computeSelectionDefaults(
        days: List<ItineraryDay>,
        movementHistory: List<MovementRecord>,
        tripStartDateIso: String? = null,
        todayIso: String? = null
    ): MovementSelectionDefaults {
        val sorted = flattenSortedItems(days)
        val currentDay = determineCurrentDay(days, tripStartDateIso, todayIso)
        val origin = defaultOriginItem(days, movementHistory)
        val recommended = recommendedDestination(days, origin, currentDay)
        val hasPlanned = sorted.any { it.parsedStatus == ItineraryItemStatus.PLANNED }
        val allFinished = sorted.isNotEmpty() && sorted.none { it.parsedStatus == ItineraryItemStatus.PLANNED }
        return MovementSelectionDefaults(
            currentDayNumber = currentDay,
            defaultOrigin = origin,
            recommendedDestination = recommended,
            hasAnyItinerary = sorted.isNotEmpty(),
            hasPlannedDestinations = hasPlanned,
            allItemsFinished = allFinished
        )
    }

    fun orderedDayGroupsForOrigin(
        days: List<ItineraryDay>,
        currentDayNumber: Int
    ): List<ItineraryDayGroup> {
        return prioritizeDays(days, currentDayNumber).mapNotNull { day ->
            val sortedItems = day.items.sortedWith(
                compareBy<ItineraryItem> { it.order }
                    .thenBy { it.startTime }
                    .thenBy { it.id }
            )
            if (sortedItems.isEmpty()) null
            else ItineraryDayGroup(
                dayNumber = day.dayNumber,
                date = day.date,
                isCurrentDay = day.dayNumber == currentDayNumber,
                items = sortedItems
            )
        }
    }

    fun orderedDayGroupsForDestination(
        days: List<ItineraryDay>,
        currentDayNumber: Int,
        selectedOrigin: ItineraryItem?
    ): List<ItineraryDayGroup> {
        return prioritizeDays(days, currentDayNumber).mapNotNull { day ->
            val eligibleItems = day.items
                .sortedWith(
                    compareBy<ItineraryItem> { it.order }
                        .thenBy { it.startTime }
                        .thenBy { it.id }
                )
                .filterNot { isSameLocation(it, selectedOrigin) }
            if (eligibleItems.isEmpty()) null
            else ItineraryDayGroup(
                dayNumber = day.dayNumber,
                date = day.date,
                isCurrentDay = day.dayNumber == currentDayNumber,
                items = eligibleItems
            )
        }
    }

    fun estimateRoute(
        origin: ItineraryItem?,
        destination: ItineraryItem?
    ): MovementRouteEstimate? {
        if (origin == null || destination == null) return null
        if (!origin.hasCoordinates || !destination.hasCoordinates) return null
        val rawDistance = TravelFinanceCalculator.haversineDistanceKm(
            origin.latitude!!,
            origin.longitude!!,
            destination.latitude!!,
            destination.longitude!!
        )
        val roundedKm = (rawDistance * 10.0).roundToInt() / 10.0
        val minutes = TravelFinanceCalculator.estimateTravelMinutes(rawDistance)
        return MovementRouteEstimate(
            distanceKm = roundedKm,
            durationMinutes = minutes
        )
    }

    fun buildStartMovementRequest(
        origin: ItineraryItem?,
        destination: ItineraryItem?,
        notes: String
    ): Result<StartMovementRequest> {
        if (origin == null) {
            return Result.failure(IllegalArgumentException("Select a starting location from the itinerary."))
        }
        if (destination == null) {
            return Result.failure(IllegalArgumentException("Select a destination from the itinerary."))
        }
        if (isSameLocation(origin, destination)) {
            return Result.failure(IllegalArgumentException("Starting location and destination cannot be the same."))
        }

        val estimate = estimateRoute(origin, destination)
        val originLabel = displayLocationLabel(origin)
        val destinationLabel = displayLocationLabel(destination)

        return Result.success(
            StartMovementRequest(
                origin = originLabel,
                destination = destinationLabel,
                notes = notes.trim(),
                originItineraryItemId = origin.id.takeIf { it.isNotBlank() },
                destinationItineraryItemId = destination.id.takeIf { it.isNotBlank() },
                itineraryDay = destination.dayNumber,
                destinationTitle = destination.title.trim().takeIf { it.isNotBlank() } ?: destinationLabel,
                destinationPlannedTime = destination.startTime.trim().takeIf { it.isNotBlank() },
                estimatedDistanceKm = estimate?.distanceKm,
                estimatedDurationMinutes = estimate?.durationMinutes,
                originLatitude = origin.latitude.takeIf { origin.hasCoordinates },
                originLongitude = origin.longitude.takeIf { origin.hasCoordinates },
                destinationLatitude = destination.latitude.takeIf { destination.hasCoordinates },
                destinationLongitude = destination.longitude.takeIf { destination.hasCoordinates }
            )
        )
    }

    fun resolveMovementDestination(
        movement: MovementRecord,
        days: List<ItineraryDay>
    ): ResolvedMovementDestination {
        val targetId = movement.destinationItineraryItemId
        if (targetId.isNullOrBlank()) {
            return ResolvedMovementDestination(
                state = LinkedItineraryState.UNLINKED,
                liveItem = null,
                displayName = movement.destinationTitle?.takeIf { it.isNotBlank() } ?: movement.destination,
                dayNumber = movement.itineraryDay,
                plannedTime = movement.destinationPlannedTime
            )
        }
        val liveItem = flattenSortedItems(days).firstOrNull { it.id == targetId }
        if (liveItem == null) {
            return ResolvedMovementDestination(
                state = LinkedItineraryState.REMOVED,
                liveItem = null,
                displayName = movement.destinationTitle?.takeIf { it.isNotBlank() } ?: movement.destination,
                dayNumber = movement.itineraryDay,
                plannedTime = movement.destinationPlannedTime
            )
        }
        val state = when (liveItem.parsedStatus) {
            ItineraryItemStatus.PLANNED -> LinkedItineraryState.PLANNED
            ItineraryItemStatus.COMPLETED -> LinkedItineraryState.COMPLETED
            ItineraryItemStatus.SKIPPED -> LinkedItineraryState.SKIPPED
        }
        return ResolvedMovementDestination(
            state = state,
            liveItem = liveItem,
            displayName = displayLocationLabel(liveItem),
            dayNumber = liveItem.dayNumber,
            plannedTime = liveItem.startTime.takeIf { it.isNotBlank() } ?: movement.destinationPlannedTime
        )
    }

    fun formatDistanceKm(distanceKm: Double): String {
        return if (distanceKm < 1.0) {
            "${(distanceKm * 1000.0).roundToInt().coerceAtLeast(50)} m"
        } else {
            String.format(java.util.Locale.US, "%.1f km", distanceKm)
        }
    }

    fun formatDurationMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(1)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "$mins min"
        }
    }

    fun googleMapsDirectionsUrl(
        originName: String,
        originLat: Double?,
        originLng: Double?,
        destName: String,
        destLat: Double?,
        destLng: Double?
    ): String {
        val originParam = if (originLat != null && originLng != null && originLat in -90.0..90.0 && originLng in -180.0..180.0) {
            "$originLat,$originLng"
        } else {
            encodeQuery(originName)
        }
        val destParam = if (destLat != null && destLng != null && destLat in -90.0..90.0 && destLng in -180.0..180.0) {
            "$destLat,$destLng"
        } else {
            encodeQuery(destName)
        }
        return "https://www.google.com/maps/dir/?api=1&origin=$originParam&destination=$destParam&travelmode=driving"
    }

    private fun prioritizeDays(days: List<ItineraryDay>, currentDayNumber: Int): List<ItineraryDay> {
        val sorted = days.sortedBy { it.dayNumber }
        val current = sorted.filter { it.dayNumber == currentDayNumber }
        val future = sorted.filter { it.dayNumber > currentDayNumber }
        val earlier = sorted.filter { it.dayNumber < currentDayNumber }
        return current + future + earlier
    }

    private fun parseEpochDayOrNull(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val candidate = iso.trim().take(10)
        if (!ISO_DATE_REGEX.matches(candidate)) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val parsed = runCatching { sdf.parse(candidate) }.getOrNull() ?: return null
        return Math.floorDiv(parsed.time, MILLIS_PER_DAY)
    }

    private fun currentLocalEpochDay(): Long {
        val local = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(Calendar.YEAR),
                local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH)
            )
        }
        return Math.floorDiv(utc.timeInMillis, MILLIS_PER_DAY)
    }

    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private const val MILLIS_PER_DAY = 86_400_000L

    private fun normalizePlaceKey(value: String): String {
        return value.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    private fun encodeQuery(value: String): String {
        return URLEncoder.encode(value.trim(), StandardCharsets.UTF_8.name())
    }
}
