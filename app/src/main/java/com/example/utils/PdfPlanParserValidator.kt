package com.example.utils

import com.example.data.models.CreateItineraryItemRequest
import com.example.data.models.DuplicateItineraryMatch
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExtractedAccommodation
import com.example.data.models.ExtractedActivity
import com.example.data.models.ExtractedDay
import com.example.data.models.ExtractedExpenseEstimate
import com.example.data.models.ExtractedMeal
import com.example.data.models.ExtractedTransport
import com.example.data.models.ExtractedTravelPlan
import com.example.data.models.ImportConflictStrategy
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemType
import java.util.Locale

/**
 * Pure Kotlin validator, sanitizer, itinerary converter, and duplicate detector for
 * AI-extracted PDF travel plans. Uses a pure-Kotlin JSON parser so validation works identically
 * on Android devices and JVM unit tests, enforces schema bounds, never fabricates missing fields,
 * and ensures all generated itinerary items comply strictly with Firestore security rules.
 */
object PdfPlanParserValidator {

    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun parseAndValidate(
        jsonString: String,
        sourceFileName: String = "",
        sourcePageCount: Int = 0
    ): ExtractedTravelPlan {
        val parsedRoot = SimpleJsonParser(jsonString).parseValue()
        @Suppress("UNCHECKED_CAST")
        val root = (parsedRoot as? Map<String, Any?>)
            ?: throw IllegalArgumentException("AI returned invalid JSON root object.")

        val isRelevant = root.optBool("is_relevant_travel_plan", true)
        val tripName = root.optNullableString("trip_name")?.take(100)
        val destination = root.optNullableString("destination")?.take(120)
        val startDate = sanitizeIsoDate(root.optNullableString("start_date"))
        val endDate = sanitizeIsoDate(root.optNullableString("end_date"))
        val currency = Formatters.DEFAULT_CURRENCY_CODE // INR standardized across the app
        val estimatedBudget = root.optNullablePositiveDouble("estimated_budget")
        val rawSummary = root.optNullableString("extracted_raw_summary")?.take(4000).orEmpty()

        val days = parseDays(root.optList("days"))
        val rawTransportation = parseTransport(root.optList("transportation"))
        val transportation = rawTransportation.map { t ->
            if (t.dayNumber != null) t
            else {
                val inferred = inferTransportDayNumber(t, days, startDate)
                if (inferred != null) t.copy(dayNumber = inferred) else t
            }
        }
        val accommodations = parseAccommodations(root.optList("accommodations"))
        val estimatedExpenses = parseEstimatedExpenses(root.optList("estimated_expenses"))
        val notes = parseStringList(root.optList("notes"), maxItems = 30, maxLen = 300)
        val aiMissing = parseStringList(root.optList("missing_fields"), maxItems = 20, maxLen = 120)

        val preliminary = ExtractedTravelPlan(
            tripName = tripName,
            destination = destination,
            startDate = startDate,
            endDate = endDate,
            currency = currency,
            estimatedBudget = estimatedBudget,
            days = days,
            transportation = transportation,
            accommodations = accommodations,
            estimatedExpenses = estimatedExpenses,
            notes = notes,
            missingFields = aiMissing,
            extractedRawSummary = rawSummary,
            isRelevantTravelPlan = isRelevant && (days.isNotEmpty() || !destination.isNullOrBlank() || !tripName.isNullOrBlank()),
            sourceFileName = sourceFileName,
            sourcePageCount = sourcePageCount
        )

        return preliminary.copy(missingFields = computeMissingFields(preliminary))
    }

    private fun isAutoComputedMissingField(message: String): Boolean {
        return message == "Trip name needs confirmation" ||
            message == "Destination needs confirmation" ||
            message == "Trip start date not found in PDF" ||
            message == "Trip end date not found in PDF" ||
            message == "No day-wise activities were found in this PDF" ||
            message.endsWith("activity time(s) marked as flexible — verify if needed") ||
            message.endsWith("activity location(s) missing") ||
            message.endsWith("transport leg(s) need a day assigned")
    }

    fun computeMissingFields(plan: ExtractedTravelPlan): List<String> {
        val missing = linkedSetOf<String>()
        // Keep custom AI warnings from the PDF while recalculating dynamic field warnings fresh
        missing.addAll(
            plan.missingFields
                .map { it.trim() }
                .filter { it.isNotBlank() && !isAutoComputedMissingField(it) }
        )
        if (plan.tripName.isNullOrBlank()) missing.add("Trip name needs confirmation")
        if (plan.destination.isNullOrBlank()) missing.add("Destination needs confirmation")
        if (plan.startDate.isNullOrBlank()) missing.add("Trip start date not found in PDF")
        if (plan.endDate.isNullOrBlank()) missing.add("Trip end date not found in PDF")
        if (plan.days.isEmpty()) {
            missing.add("No day-wise activities were found in this PDF")
        } else {
            val missingTimes = plan.days.sumOf { d -> d.activities.count { it.startTime.isNullOrBlank() } }
            val missingLocations = plan.days.sumOf { d -> d.activities.count { it.location.isBlank() } }
            if (missingTimes > 0) missing.add("$missingTimes activity time(s) marked as flexible — verify if needed")
            if (missingLocations > 0) missing.add("$missingLocations activity location(s) missing")
        }
        val unassignedTransport = unresolvedTransports(plan).size
        if (unassignedTransport > 0) {
            missing.add("$unassignedTransport transport leg(s) need a day assigned")
        }
        return missing.toList()
    }

    fun resolveTransportDay(transport: ExtractedTransport, plan: ExtractedTravelPlan): Int? {
        if (transport.dayNumber != null && transport.dayNumber in 1..60) {
            return transport.dayNumber
        }
        return inferTransportDayNumber(transport, plan.days, plan.startDate)
    }

    fun unresolvedTransports(plan: ExtractedTravelPlan): List<ExtractedTransport> {
        return plan.transportation.filter { resolveTransportDay(it, plan) == null }
    }

    private fun inferTransportDayNumber(
        transport: ExtractedTransport,
        days: List<ExtractedDay>,
        tripStartDate: String?
    ): Int? {
        val date = transport.date?.trim().takeIf { !it.isNullOrBlank() && ISO_DATE_REGEX.matches(it) } ?: return null
        days.firstOrNull { it.date == date }?.let { return it.dayNumber.coerceIn(1, 60) }
        val start = tripStartDate?.trim().takeIf { !it.isNullOrBlank() && ISO_DATE_REGEX.matches(it) } ?: return null
        val startMs = Formatters.isoDateToEpochMillis(start) ?: return null
        val targetMs = Formatters.isoDateToEpochMillis(date) ?: return null
        val diffDays = ((targetMs - startMs) / 86_400_000L).toInt()
        return if (diffDays in 0..59) diffDays + 1 else null
    }

    /**
     * Merges batch-extracted plans from multi-batch large PDFs (> 10 MB) into a single coherent plan.
     */
    fun mergeExtractedPlans(
        plans: List<ExtractedTravelPlan>,
        sourceFileName: String,
        sourcePageCount: Int,
        skippedWarnings: List<String> = emptyList()
    ): ExtractedTravelPlan {
        if (plans.isEmpty()) {
            return ExtractedTravelPlan(
                isRelevantTravelPlan = false,
                sourceFileName = sourceFileName,
                sourcePageCount = sourcePageCount,
                missingFields = skippedWarnings
            )
        }
        val tripName = plans.firstNotNullOfOrNull { it.tripName?.takeIf(String::isNotBlank) }
        val destination = plans.firstNotNullOfOrNull { it.destination?.takeIf(String::isNotBlank) }
        val startDate = plans.mapNotNull { it.startDate?.takeIf(ISO_DATE_REGEX::matches) }.minOrNull()
        val endDate = plans.mapNotNull { it.endDate?.takeIf(ISO_DATE_REGEX::matches) }.maxOrNull()
        val estimatedBudget = plans.firstNotNullOfOrNull { it.estimatedBudget?.takeIf { b -> b > 0.0 } }

        val mergedDaysMap = sortedMapOf<Int, ExtractedDay>()
        for (plan in plans) {
            for (day in plan.days) {
                val safeDay = day.dayNumber.coerceIn(1, 60)
                val existing = mergedDaysMap[safeDay]
                if (existing == null) {
                    mergedDaysMap[safeDay] = day.copy(dayNumber = safeDay)
                } else {
                    val existingActKeys = existing.activities.map {
                        "${normalizeForComparison(it.name)}|${normalizeForComparison(it.startTime.orEmpty())}"
                    }.toMutableSet()
                    val combinedActivities = existing.activities + day.activities.filter { act ->
                        val key = "${normalizeForComparison(act.name)}|${normalizeForComparison(act.startTime.orEmpty())}"
                        existingActKeys.add(key)
                    }
                    val existingMealKeys = existing.meals.map {
                        "${it.type}|${normalizeForComparison(it.location)}|${normalizeForComparison(it.time.orEmpty())}"
                    }.toMutableSet()
                    val combinedMeals = existing.meals + day.meals.filter { meal ->
                        val key = "${meal.type}|${normalizeForComparison(meal.location)}|${normalizeForComparison(meal.time.orEmpty())}"
                        existingMealKeys.add(key)
                    }
                    mergedDaysMap[safeDay] = existing.copy(
                        date = existing.date ?: day.date,
                        activities = combinedActivities,
                        meals = combinedMeals
                    )
                }
            }
        }
        val mergedDays = mergedDaysMap.values.toList()

        val seenTransport = mutableSetOf<String>()
        val mergedTransport = mutableListOf<ExtractedTransport>()
        for (plan in plans) {
            for (t in plan.transportation) {
                val resolved = if (t.dayNumber != null) t else {
                    inferTransportDayNumber(t, mergedDays, startDate)?.let { t.copy(dayNumber = it) } ?: t
                }
                val key = "${normalizeForComparison(resolved.mode)}|${normalizeForComparison(resolved.from)}|${normalizeForComparison(resolved.to)}|${resolved.dayNumber ?: resolved.date.orEmpty()}|${resolved.departureTime.orEmpty()}"
                if (seenTransport.add(key)) {
                    mergedTransport.add(resolved)
                }
            }
        }

        val seenStay = mutableSetOf<String>()
        val mergedStays = mutableListOf<ExtractedAccommodation>()
        for (plan in plans) {
            for (s in plan.accommodations) {
                val key = "${normalizeForComparison(s.name)}|${s.checkIn.orEmpty()}|${s.checkOut.orEmpty()}"
                if (seenStay.add(key)) mergedStays.add(s)
            }
        }

        val seenExp = mutableSetOf<String>()
        val mergedExpenses = mutableListOf<ExtractedExpenseEstimate>()
        for (plan in plans) {
            for (e in plan.estimatedExpenses) {
                val key = "${e.category}|${TravelFinanceCalculator.toPaise(e.amount)}|${normalizeForComparison(e.note)}"
                if (seenExp.add(key)) mergedExpenses.add(e)
            }
        }

        val mergedNotes = plans.flatMap { it.notes }.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(40)
        val mergedSummary = plans.map { it.extractedRawSummary.trim() }.filter { it.isNotBlank() }.joinToString("\n\n").take(4000)
        val combinedMissing = (plans.flatMap { it.missingFields } + skippedWarnings).distinct()

        val merged = ExtractedTravelPlan(
            tripName = tripName,
            destination = destination,
            startDate = startDate,
            endDate = endDate,
            currency = Formatters.DEFAULT_CURRENCY_CODE,
            estimatedBudget = estimatedBudget,
            days = mergedDays,
            transportation = mergedTransport,
            accommodations = mergedStays,
            estimatedExpenses = mergedExpenses,
            notes = mergedNotes,
            missingFields = combinedMissing,
            extractedRawSummary = mergedSummary,
            isRelevantTravelPlan = plans.any { it.isRelevantTravelPlan },
            sourceFileName = sourceFileName,
            sourcePageCount = sourcePageCount
        )
        return merged.copy(missingFields = computeMissingFields(merged))
    }

    /**
     * Converts an editable ExtractedTravelPlan into ordered Firestore-compatible
     * CreateItineraryItemRequest entries while strictly respecting Firestore validation rules:
     * - dayNumber in 1..60
     * - title 1..120 chars
     * - description 0..500 chars
     * - location 0..200 chars
     * - startTime 0..40 chars
     * - durationMinutes in 5..1440 (default 60 for activities, 45 for meals)
     * - type in ['place', 'breakfast', 'lunch', 'dinner']
     */
    fun toItineraryRequests(
        plan: ExtractedTravelPlan,
        includeTransportationAsStops: Boolean = true
    ): List<CreateItineraryItemRequest> {
        val requests = mutableListOf<CreateItineraryItemRequest>()
        val sortedDays = plan.days.sortedBy { it.dayNumber }

        for (day in sortedDays) {
            val safeDay = day.dayNumber.coerceIn(1, 60)
            for (activity in day.activities) {
                val safeTitle = activity.name.trim().take(120)
                if (safeTitle.isBlank()) continue
                val descParts = buildList {
                    if (activity.description.isNotBlank()) add(activity.description.trim())
                    if (activity.category.isNotBlank() && !activity.category.equals("sightseeing", ignoreCase = true)) {
                        add("Category: ${activity.category.trim()}")
                    }
                }
                requests.add(
                    CreateItineraryItemRequest(
                        dayNumber = safeDay,
                        title = safeTitle,
                        description = descParts.joinToString(" • ").take(500),
                        location = activity.location.trim().take(200),
                        startTime = activity.startTime?.trim().orEmpty().take(40),
                        durationMinutes = (activity.durationMinutes ?: 60).coerceIn(5, 1440),
                        type = ItineraryItemType.PLACE.apiValue,
                        latitude = activity.latitude?.takeIf { it in -90.0..90.0 },
                        longitude = activity.longitude?.takeIf { it in -180.0..180.0 }
                    )
                )
            }

            for (meal in day.meals) {
                val mealType = meal.parsedItineraryType
                val title = if (meal.location.isNotBlank()) {
                    "${mealType.label}: ${meal.location.trim()}".take(120)
                } else {
                    mealType.label
                }
                requests.add(
                    CreateItineraryItemRequest(
                        dayNumber = safeDay,
                        title = title,
                        description = meal.notes.trim().take(500),
                        location = meal.location.trim().take(200),
                        startTime = meal.time?.trim().orEmpty().take(40),
                        durationMinutes = 45,
                        type = mealType.apiValue,
                        latitude = meal.latitude?.takeIf { it in -90.0..90.0 },
                        longitude = meal.longitude?.takeIf { it in -180.0..180.0 }
                    )
                )
            }
        }

        if (includeTransportationAsStops && plan.transportation.isNotEmpty()) {
            val fallbackDay = sortedDays.firstOrNull()?.dayNumber?.coerceIn(1, 60) ?: 1
            for (t in plan.transportation) {
                val targetDay = (resolveTransportDay(t, plan) ?: fallbackDay).coerceIn(1, 60)
                val routeTitle = buildString {
                    append(t.mode.ifBlank { "Transit" }.trim())
                    if (t.from.isNotBlank() || t.to.isNotBlank()) {
                        append(": ")
                        append(t.from.ifBlank { "Origin" }.trim())
                        append(" → ")
                        append(t.to.ifBlank { "Destination" }.trim())
                    }
                }.take(120)
                if (routeTitle.isBlank()) continue
                val notes = buildList {
                    if (!t.departureTime.isNullOrBlank()) add("Dep: ${t.departureTime.trim()}")
                    if (!t.arrivalTime.isNullOrBlank()) add("Arr: ${t.arrivalTime.trim()}")
                    if (!t.distanceText.isNullOrBlank()) add("Distance: ${t.distanceText.trim()}")
                    if (t.notes.isNotBlank()) add(t.notes.trim())
                }.joinToString(" • ").take(500)

                requests.add(
                    CreateItineraryItemRequest(
                        dayNumber = targetDay,
                        title = routeTitle,
                        description = notes,
                        location = t.to.ifBlank { t.from }.trim().take(200),
                        startTime = t.departureTime?.trim().orEmpty().take(40),
                        durationMinutes = 60,
                        type = ItineraryItemType.PLACE.apiValue,
                        latitude = null,
                        longitude = null
                    )
                )
            }
        }

        return requests
    }

    /**
     * Detects likely duplicate stops between an existing group itinerary and incoming PDF items
     * based on same dayNumber + normalized title / substring match.
     */
    fun detectDuplicates(
        existing: List<ItineraryItem>,
        incoming: List<CreateItineraryItemRequest>
    ): List<DuplicateItineraryMatch> {
        if (existing.isEmpty() || incoming.isEmpty()) return emptyList()
        val existingByDay = existing.groupBy { it.dayNumber }
        val matches = mutableListOf<DuplicateItineraryMatch>()

        for (item in incoming) {
            val normIncoming = normalizeForComparison(item.title)
            if (normIncoming.isBlank()) continue
            val sameDay = existingByDay[item.dayNumber].orEmpty()
            val matched = sameDay.firstOrNull { ex ->
                val normEx = normalizeForComparison(ex.title)
                normEx.isNotBlank() && (
                    normEx == normIncoming ||
                        (normIncoming.length >= 6 && normEx.contains(normIncoming)) ||
                        (normEx.length >= 6 && normIncoming.contains(normEx))
                    )
            }
            if (matched != null) {
                matches.add(
                    DuplicateItineraryMatch(
                        dayNumber = item.dayNumber,
                        incomingTitle = item.title,
                        existingTitle = matched.title
                    )
                )
            }
        }
        return matches
    }

    /**
     * Applies the chosen conflict resolution strategy and returns the filtered list of requests
     * plus how many duplicates were skipped.
     */
    fun applyConflictStrategy(
        existing: List<ItineraryItem>,
        incoming: List<CreateItineraryItemRequest>,
        strategy: ImportConflictStrategy
    ): Pair<List<CreateItineraryItemRequest>, Int> {
        if (strategy != ImportConflictStrategy.MERGE_SKIP_DUPLICATES || existing.isEmpty()) {
            return incoming to 0
        }
        val duplicateKeys = detectDuplicates(existing, incoming)
            .map { "${it.dayNumber}|${normalizeForComparison(it.incomingTitle)}" }
            .toSet()

        val filtered = mutableListOf<CreateItineraryItemRequest>()
        var skipped = 0
        for (item in incoming) {
            val key = "${item.dayNumber}|${normalizeForComparison(item.title)}"
            if (key in duplicateKeys) {
                skipped++
            } else {
                filtered.add(item)
            }
        }
        return filtered to skipped
    }

    fun normalizeForComparison(text: String): String {
        return text.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseDays(list: List<Any?>?): List<ExtractedDay> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedDay>()
        for (i in 0 until minOf(list.size, 60)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val dayNum = (obj.optNullablePositiveInt("day_number") ?: (i + 1)).coerceIn(1, 60)
            val date = sanitizeIsoDate(obj.optNullableString("date"))
            val activities = parseActivities(obj.optList("activities"))
            val meals = parseMeals(obj.optList("meals"))
            if (activities.isNotEmpty() || meals.isNotEmpty() || !date.isNullOrBlank()) {
                result.add(
                    ExtractedDay(
                        dayNumber = dayNum,
                        date = date,
                        activities = activities,
                        meals = meals
                    )
                )
            }
        }
        return result.sortedBy { it.dayNumber }
    }

    private fun parseActivities(list: List<Any?>?): List<ExtractedActivity> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedActivity>()
        for (i in 0 until minOf(list.size, 50)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val name = obj.optNullableString("name")?.take(120).orEmpty()
            if (name.isBlank()) continue
            val desc = obj.optNullableString("description")?.take(450).orEmpty()
            val location = obj.optNullableString("location")?.take(180).orEmpty()
            val startTime = obj.optNullableString("start_time")?.take(40)
            val duration = obj.optNullablePositiveInt("duration_minutes")?.coerceIn(5, 1440)
            val category = obj.optNullableString("category")?.take(40) ?: "sightseeing"
            val needsConfirmation = obj.optBool("needs_confirmation", false) ||
                location.isBlank() || startTime.isNullOrBlank()
            result.add(
                ExtractedActivity(
                    name = name,
                    description = desc,
                    location = location,
                    startTime = startTime,
                    durationMinutes = duration,
                    category = category,
                    status = "planned",
                    needsConfirmation = needsConfirmation
                )
            )
        }
        return result
    }

    private fun parseMeals(list: List<Any?>?): List<ExtractedMeal> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedMeal>()
        for (i in 0 until minOf(list.size, 15)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val rawType = obj.optNullableString("type") ?: "lunch"
            val parsed = ItineraryItemType.fromApi(rawType).takeIf { it.isMeal() } ?: ItineraryItemType.LUNCH
            val location = obj.optNullableString("location")?.take(180).orEmpty()
            val time = obj.optNullableString("time")?.take(40)
            val notes = obj.optNullableString("notes")?.take(300).orEmpty()
            result.add(
                ExtractedMeal(
                    type = parsed.apiValue,
                    location = location,
                    time = time,
                    notes = notes
                )
            )
        }
        return result
    }

    private fun parseTransport(list: List<Any?>?): List<ExtractedTransport> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedTransport>()
        for (i in 0 until minOf(list.size, 30)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val mode = obj.optNullableString("mode")?.take(60).orEmpty()
            val from = obj.optNullableString("from")?.take(100).orEmpty()
            val to = obj.optNullableString("to")?.take(100).orEmpty()
            val dep = obj.optNullableString("departure_time")?.take(40)
            val arr = obj.optNullableString("arrival_time")?.take(40)
            val dist = obj.optNullableString("distance")?.take(40)
            val notes = obj.optNullableString("notes")?.take(300).orEmpty()
            val dayNumber = obj.optNullablePositiveInt("day_number")?.coerceIn(1, 60)
            val date = sanitizeIsoDate(obj.optNullableString("date"))
            if (mode.isNotBlank() || from.isNotBlank() || to.isNotBlank() || notes.isNotBlank()) {
                result.add(
                    ExtractedTransport(
                        mode = mode.ifBlank { "Transport" },
                        from = from,
                        to = to,
                        departureTime = dep,
                        arrivalTime = arr,
                        distanceText = dist,
                        notes = notes,
                        dayNumber = dayNumber,
                        date = date
                    )
                )
            }
        }
        return result
    }

    private fun parseAccommodations(list: List<Any?>?): List<ExtractedAccommodation> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedAccommodation>()
        for (i in 0 until minOf(list.size, 20)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val name = obj.optNullableString("name")?.take(120).orEmpty()
            if (name.isBlank()) continue
            result.add(
                ExtractedAccommodation(
                    name = name,
                    location = obj.optNullableString("location")?.take(160).orEmpty(),
                    checkIn = obj.optNullableString("check_in")?.take(40),
                    checkOut = obj.optNullableString("check_out")?.take(40),
                    notes = obj.optNullableString("notes")?.take(300).orEmpty()
                )
            )
        }
        return result
    }

    private fun parseEstimatedExpenses(list: List<Any?>?): List<ExtractedExpenseEstimate> {
        if (list == null) return emptyList()
        val result = mutableListOf<ExtractedExpenseEstimate>()
        for (i in 0 until minOf(list.size, 40)) {
            @Suppress("UNCHECKED_CAST")
            val obj = list[i] as? Map<String, Any?> ?: continue
            val amount = obj.optNullablePositiveDouble("amount") ?: continue
            val rawCat = obj.optNullableString("category") ?: "Other"
            val mappedCategory = mapExpenseCategory(rawCat)
            result.add(
                ExtractedExpenseEstimate(
                    category = mappedCategory.apiValue,
                    amount = TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(amount)),
                    currency = Formatters.DEFAULT_CURRENCY_CODE,
                    note = obj.optNullableString("note")?.take(200).orEmpty()
                )
            )
        }
        return result
    }

    private fun mapExpenseCategory(raw: String): ExpenseCategory {
        val lower = raw.trim().lowercase(Locale.US)
        return when {
            lower.contains("food") || lower.contains("meal") || lower.contains("dining") || lower.contains("breakfast") || lower.contains("lunch") || lower.contains("dinner") ->
                ExpenseCategory.FOOD
            lower.contains("transport") || lower.contains("flight") || lower.contains("train") || lower.contains("cab") || lower.contains("bus") || lower.contains("taxi") || lower.contains("fuel") ->
                ExpenseCategory.TRANSPORTATION
            lower.contains("hotel") || lower.contains("stay") || lower.contains("accom") || lower.contains("resort") || lower.contains("hostel") || lower.contains("lodg") ->
                ExpenseCategory.ACCOMMODATION
            lower.contains("shop") || lower.contains("souvenir") ->
                ExpenseCategory.SHOPPING
            lower.contains("activit") || lower.contains("ticket") || lower.contains("tour") || lower.contains("entry") || lower.contains("sightseeing") ->
                ExpenseCategory.ACTIVITIES
            else -> ExpenseCategory.fromApi(raw)
        }
    }

    private fun parseStringList(list: List<Any?>?, maxItems: Int, maxLen: Int): List<String> {
        if (list == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until minOf(list.size, maxItems)) {
            val text = (list[i] as? String)?.trim()?.take(maxLen).orEmpty()
            if (text.isNotBlank() && !text.equals("null", ignoreCase = true)) {
                result.add(text)
            }
        }
        return result.distinct()
    }

    private fun sanitizeIsoDate(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        return if (ISO_DATE_REGEX.matches(cleaned)) cleaned else null
    }

    private fun Map<String, Any?>.optBool(key: String, default: Boolean): Boolean {
        return when (val v = this[key]) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            else -> default
        }
    }

    private fun Map<String, Any?>.optNullableString(key: String): String? {
        val v = this[key] ?: return null
        val str = v.toString().trim()
        return if (str.isBlank() || str.equals("null", ignoreCase = true)) null else str
    }

    private fun Map<String, Any?>.optNullablePositiveDouble(key: String): Double? {
        val num = when (val v = this[key]) {
            is Number -> v.toDouble()
            is String -> v.trim().replace(",", "").toDoubleOrNull() ?: Double.NaN
            else -> Double.NaN
        }
        return if (num.isFinite() && num > 0.0 && num <= 100_000_000.0) num else null
    }

    private fun Map<String, Any?>.optNullablePositiveInt(key: String): Int? {
        val num = when (val v = this[key]) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull() ?: -1
            else -> -1
        }
        return if (num > 0) num else null
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.optList(key: String): List<Any?>? = this[key] as? List<Any?>

    /**
     * Lightweight RFC-8259 compliant recursive-descent JSON parser in pure Kotlin.
     */
    private class SimpleJsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> consumeLiteral("true", true)
                'f' -> consumeLiteral("false", false)
                'n' -> consumeLiteral("null", null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at position $pos")
                }
                pos++
                map[key] = parseValue()
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                } else if (pos < input.length && input[pos] == '}') {
                    pos++
                    return map
                } else {
                    throw IllegalArgumentException("Expected ',' or '}' at position $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (pos < input.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                } else if (pos < input.length && input[pos] == ']') {
                    pos++
                    return list
                } else {
                    throw IllegalArgumentException("Expected ',' or ']' at position $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON array")
        }

        private fun parseString(): String {
            if (input[pos] != '"') throw IllegalArgumentException("Expected '\"' at position $pos")
            pos++
            val sb = StringBuilder()
            while (pos < input.length) {
                val c = input[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < input.length && input[pos] == '-') pos++
            while (pos < input.length && input[pos] in "0123456789.eE+-") pos++
            val token = input.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun <T> consumeLiteral(literal: String, value: T): T {
            if (!input.startsWith(literal, pos)) {
                throw IllegalArgumentException("Unexpected token at position $pos")
            }
            pos += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
