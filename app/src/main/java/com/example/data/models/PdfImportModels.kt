package com.example.data.models

import com.example.utils.Formatters
import java.util.UUID

/**
 * Structured travel plan extracted from a user-uploaded PDF document.
 * Strictly distinguishes estimated costs from actual/approved expenses and
 * explicitly tracks fields that were absent in the source PDF.
 */
data class ExtractedTravelPlan(
    val tripName: String? = null,
    val destination: String? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val estimatedBudget: Double? = null,
    val days: List<ExtractedDay> = emptyList(),
    val transportation: List<ExtractedTransport> = emptyList(),
    val accommodations: List<ExtractedAccommodation> = emptyList(),
    val estimatedExpenses: List<ExtractedExpenseEstimate> = emptyList(),
    val notes: List<String> = emptyList(),
    val missingFields: List<String> = emptyList(),
    val extractedRawSummary: String = "",
    val isRelevantTravelPlan: Boolean = true,
    val sourceFileName: String = "",
    val sourcePageCount: Int = 0
) {
    val hasDestinationCoordinates: Boolean
        get() = destinationLatitude != null && destinationLongitude != null &&
            destinationLatitude in -90.0..90.0 && destinationLongitude in -180.0..180.0
    val totalActivitiesCount: Int get() = days.sumOf { it.activities.size }
    val totalMealsCount: Int get() = days.sumOf { it.meals.size }
    val totalEstimatedExpensesSum: Double
        get() = estimatedExpenses.sumOf { it.amount }
    val effectiveBudgetEstimate: Double?
        get() = estimatedBudget?.takeIf { it > 0.0 }
            ?: totalEstimatedExpensesSum.takeIf { it > 0.0 }
}

data class ExtractedDay(
    val dayNumber: Int,
    val date: String? = null,
    val activities: List<ExtractedActivity> = emptyList(),
    val meals: List<ExtractedMeal> = emptyList()
)

data class ExtractedActivity(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val location: String = "",
    val startTime: String? = null,
    val durationMinutes: Int? = null,
    val category: String = "sightseeing",
    val status: String = "planned",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val needsConfirmation: Boolean = false
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
}

data class ExtractedMeal(
    val id: String = UUID.randomUUID().toString(),
    val type: String = "lunch", // breakfast, lunch, dinner
    val location: String = "",
    val time: String? = null,
    val notes: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val parsedItineraryType: ItineraryItemType
        get() = ItineraryItemType.fromApi(type).takeIf { it.isMeal() } ?: ItineraryItemType.LUNCH

    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
}

data class ExtractedTransport(
    val id: String = UUID.randomUUID().toString(),
    val mode: String = "",
    val from: String = "",
    val to: String = "",
    val departureTime: String? = null,
    val arrivalTime: String? = null,
    val distanceText: String? = null,
    val notes: String = "",
    val dayNumber: Int? = null,
    val date: String? = null
) {
    val hasAssignedDay: Boolean
        get() = dayNumber != null && dayNumber in 1..60
}

data class ExtractedAccommodation(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val location: String = "",
    val checkIn: String? = null,
    val checkOut: String? = null,
    val notes: String = ""
)

data class ExtractedExpenseEstimate(
    val id: String = UUID.randomUUID().toString(),
    val category: String = "Other",
    val amount: Double = 0.0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val note: String = ""
)

data class SelectedPdfFile(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val pdfBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SelectedPdfFile) return false
        return uriString == other.uriString && fileName == other.fileName && sizeBytes == other.sizeBytes && pageCount == other.pageCount
    }

    override fun hashCode(): Int {
        var result = uriString.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + pageCount
        return result
    }
}

enum class ImportConflictStrategy(val label: String, val description: String) {
    MERGE_SKIP_DUPLICATES(
        "Add & Skip Duplicates",
        "Keep existing itinerary stops and add only new items from this PDF."
    ),
    MERGE_KEEP_ALL(
        "Add All Items",
        "Keep existing itinerary stops and append every extracted stop."
    ),
    REPLACE_EXISTING(
        "Replace Existing Itinerary",
        "Delete current stops in this group and replace them with this PDF plan."
    )
}

data class DuplicateItineraryMatch(
    val dayNumber: Int,
    val incomingTitle: String,
    val existingTitle: String
)

data class PdfImportSuccessSummary(
    val groupId: String,
    val groupName: String,
    val daysImported: Int,
    val activitiesImported: Int,
    val mealsImported: Int,
    val transportEntriesImported: Int,
    val geocodedPinsCount: Int,
    val skippedDuplicatesCount: Int,
    val budgetUpdatedInr: Double?,
    val manualCompletionNotes: List<String>
)
