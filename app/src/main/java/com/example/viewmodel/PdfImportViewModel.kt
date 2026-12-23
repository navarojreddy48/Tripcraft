package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebasePdfTravelPlanExtractor
import com.example.data.ai.TravelPlanAiExtractor
import com.example.data.firebase.TravelDataRepository
import com.example.data.models.CreateGroupRequest
import com.example.data.models.DuplicateItineraryMatch
import com.example.data.models.ExtractedAccommodation
import com.example.data.models.ExtractedActivity
import com.example.data.models.ExtractedDay
import com.example.data.models.ExtractedExpenseEstimate
import com.example.data.models.ExtractedMeal
import com.example.data.models.ExtractedTransport
import com.example.data.models.ExtractedTravelPlan
import com.example.data.models.ImportConflictStrategy
import com.example.data.models.ItineraryItem
import com.example.data.models.PdfImportSuccessSummary
import com.example.data.models.SelectedPdfFile
import com.example.data.models.TravelGroup
import com.example.data.remote.GeocodedLocation
import com.example.data.remote.WeatherService
import com.example.utils.Formatters
import com.example.utils.PdfDocumentReader
import com.example.utils.PdfPlanParserValidator
import com.example.utils.TravelFinanceCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PdfImportStep {
    SELECT_PDF,
    EXTRACTING,
    PREVIEW,
    SELECT_GROUP,
    SUCCESS
}

enum class ImportTargetMode {
    CREATE_NEW_GROUP,
    EXISTING_GROUP
}

data class PdfImportUiState(
    val step: PdfImportStep = PdfImportStep.SELECT_PDF,
    val preselectedGroupId: String? = null,
    val selectedPdf: SelectedPdfFile? = null,
    val isReadingFile: Boolean = false,
    val extractionProgressMessage: String = "Analyzing PDF travel plan...",
    val extractedPlan: ExtractedTravelPlan? = null,
    val originalExtractedPlan: ExtractedTravelPlan? = null,
    val undoStack: List<ExtractedTravelPlan> = emptyList(),
    val userGroups: List<TravelGroup> = emptyList(),
    val targetMode: ImportTargetMode = ImportTargetMode.CREATE_NEW_GROUP,
    val selectedGroupId: String? = null,
    val includeTransportationAsStops: Boolean = true,
    val transferEstimatedBudget: Boolean = false,
    val isGeocodingAll: Boolean = false,
    val geocodingActivityId: String? = null,
    val geocodingStatusMessage: String? = null,
    val showDestinationPickerForPinning: Boolean = false,
    val pendingPinTargetActivityKey: String? = null,
    val showConfirmDialog: Boolean = false,
    val isCheckingExistingItinerary: Boolean = false,
    val existingGroupItinerary: List<ItineraryItem> = emptyList(),
    val existingGroupBudget: com.example.data.models.TripBudget? = null,
    val createdGroupForRetry: TravelGroup? = null,
    val detectedDuplicates: List<DuplicateItineraryMatch> = emptyList(),
    val conflictStrategy: ImportConflictStrategy = ImportConflictStrategy.MERGE_SKIP_DUPLICATES,
    val isImporting: Boolean = false,
    val importSuccess: PdfImportSuccessSummary? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val hasModifiedDraft: Boolean
        get() = extractedPlan != null && originalExtractedPlan != null && extractedPlan != originalExtractedPlan
}

/**
 * End-to-end ViewModel managing PDF selection, validation, Gemini AI extraction,
 * inline editing, geocoding, duplicate/conflict review, and Firestore itinerary import.
 */
class PdfImportViewModel(
    private val repository: TravelDataRepository,
    private val extractor: TravelPlanAiExtractor = FirebasePdfTravelPlanExtractor(),
    private val weatherService: WeatherService = WeatherService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PdfImportUiState())
    val uiState: StateFlow<PdfImportUiState> = _uiState.asStateFlow()

    private var extractionJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeUserGroups()
                .catch { /* handled in UI error states if needed */ }
                .collect { groups ->
                    _uiState.update { state ->
                        val preselected = state.preselectedGroupId
                        val validPreselected = preselected?.takeIf { id ->
                            groups.any { it.id == id && it.parsedUserRole.canManageItineraryAndMovement() }
                        }
                        state.copy(
                            userGroups = groups,
                            selectedGroupId = state.selectedGroupId ?: validPreselected,
                            targetMode = if (state.selectedGroupId != null || validPreselected != null) {
                                ImportTargetMode.EXISTING_GROUP
                            } else {
                                state.targetMode
                            }
                        )
                    }
                }
        }
    }

    fun initializeSession(preselectedGroupId: String?) {
        val current = _uiState.value
        val cleanedId = preselectedGroupId?.takeIf { it.isNotBlank() }
        // Reset cleanly if starting a new import session or coming back after a completed import
        if (current.step == PdfImportStep.SUCCESS || current.preselectedGroupId != cleanedId) {
            extractionJob?.cancel()
            extractionJob = null
            val existingGroups = current.userGroups
            val canUsePreselected = cleanedId != null &&
                existingGroups.any { it.id == cleanedId && it.parsedUserRole.canManageItineraryAndMovement() }
            _uiState.value = PdfImportUiState(
                step = PdfImportStep.SELECT_PDF,
                preselectedGroupId = cleanedId,
                userGroups = existingGroups,
                targetMode = if (canUsePreselected) ImportTargetMode.EXISTING_GROUP else ImportTargetMode.CREATE_NEW_GROUP,
                selectedGroupId = if (canUsePreselected) cleanedId else null
            )
        }
    }

    fun resetFlow() {
        extractionJob?.cancel()
        extractionJob = null
        val groups = _uiState.value.userGroups
        val preselected = _uiState.value.preselectedGroupId
        val canUsePreselected = preselected != null &&
            groups.any { it.id == preselected && it.parsedUserRole.canManageItineraryAndMovement() }
        _uiState.value = PdfImportUiState(
            step = PdfImportStep.SELECT_PDF,
            preselectedGroupId = preselected,
            userGroups = groups,
            targetMode = if (canUsePreselected) ImportTargetMode.EXISTING_GROUP else ImportTargetMode.CREATE_NEW_GROUP,
            selectedGroupId = if (canUsePreselected) preselected else null
        )
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun goToStep(step: PdfImportStep) {
        _uiState.update { it.copy(step = step, errorMessage = null, showConfirmDialog = false) }
    }

    // --- Step 2: Select & Validate PDF ---

    fun onPdfUriSelected(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingFile = true, errorMessage = null, infoMessage = null) }
            val result = withContext(Dispatchers.IO) {
                PdfDocumentReader.readAndValidatePdf(appContext, uri)
            }
            result.onSuccess { pdfFile ->
                _uiState.update {
                    it.copy(
                        isReadingFile = false,
                        selectedPdf = pdfFile,
                        errorMessage = null,
                        infoMessage = "Validated ${pdfFile.fileName} (${pdfFile.pageCount} page(s), ${Formatters.formatFileSize(pdfFile.sizeBytes)})."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isReadingFile = false,
                        selectedPdf = null,
                        errorMessage = err.message ?: "Could not read the selected PDF."
                    )
                }
            }
        }
    }

    // --- Step 3: AI Extraction ---

    fun startExtraction(context: Context) {
        val pdfFile = _uiState.value.selectedPdf ?: run {
            _uiState.update { it.copy(errorMessage = "Please select a valid PDF file first.") }
            return
        }
        extractionJob?.cancel()
        val appContext = context.applicationContext
        val job = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    step = PdfImportStep.EXTRACTING,
                    extractionProgressMessage = "Preparing ${pdfFile.fileName}...",
                    createdGroupForRetry = null,
                    errorMessage = null,
                    infoMessage = null
                )
            }
            try {
                val result = extractor.extractTravelPlan(appContext, pdfFile) { progressMsg ->
                    _uiState.update { it.copy(extractionProgressMessage = progressMsg) }
                }
                result.onSuccess { plan ->
                    val normalizedPlan = if (plan.days.isEmpty()) {
                        plan.copy(days = listOf(ExtractedDay(dayNumber = 1)))
                    } else {
                        plan
                    }
                    val hasBudget = (normalizedPlan.effectiveBudgetEstimate ?: 0.0) > 0.0
                    _uiState.update { state ->
                        // Item 1: For existing groups, transfer budget MUST be OFF by default.
                        val defaultTransfer = hasBudget && state.targetMode == ImportTargetMode.CREATE_NEW_GROUP
                        state.copy(
                            step = PdfImportStep.PREVIEW,
                            extractedPlan = normalizedPlan,
                            originalExtractedPlan = normalizedPlan,
                            undoStack = emptyList(),
                            transferEstimatedBudget = defaultTransfer,
                            errorMessage = if (!normalizedPlan.isRelevantTravelPlan) {
                                "This PDF does not look like a travel itinerary. Review the extracted text or choose a different PDF."
                            } else null
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            step = PdfImportStep.SELECT_PDF,
                            errorMessage = err.message ?: "AI extraction failed. Please retry."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
        extractionJob = job
        job.invokeOnCompletion {
            if (extractionJob === job) {
                extractionJob = null
            }
        }
    }

    fun cancelExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        _uiState.update {
            it.copy(
                step = PdfImportStep.SELECT_PDF,
                extractionProgressMessage = "Analyzing PDF travel plan...",
                infoMessage = "Extraction canceled.",
                errorMessage = null
            )
        }
    }

    // --- Step 5: Fully Editable Preview Mutations ---

    fun undoLastEdit() {
        _uiState.update { state ->
            val previous = state.undoStack.lastOrNull() ?: return@update state
            state.copy(
                extractedPlan = previous,
                undoStack = state.undoStack.dropLast(1),
                infoMessage = "Reverted last edit."
            )
        }
    }

    fun resetToExtractedOriginal() {
        _uiState.update { state ->
            val original = state.originalExtractedPlan ?: return@update state
            if (state.extractedPlan == original) return@update state
            val updatedStack = state.extractedPlan?.let { (state.undoStack + it).takeLast(25) } ?: state.undoStack
            state.copy(
                extractedPlan = original,
                undoStack = updatedStack,
                infoMessage = "Restored original extracted PDF schedule."
            )
        }
    }

    /**
     * Captures a single undo snapshot before an inline edit session begins so keystrokes
     * update state live while "Undo" reverts the whole card edit cleanly.
     */
    fun captureUndoCheckpoint() {
        _uiState.update { state ->
            val current = state.extractedPlan ?: return@update state
            if (state.undoStack.lastOrNull() == current) return@update state
            state.copy(undoStack = (state.undoStack + current).takeLast(25))
        }
    }

    fun updateTripMetadata(
        tripName: String,
        destination: String,
        startDate: String,
        endDate: String,
        estimatedBudgetText: String,
        recordUndo: Boolean = true,
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        clearDestinationCoordinates: Boolean = false
    ) {
        updatePlan(recordUndo = recordUndo) { plan ->
            val parsedBudget = estimatedBudgetText.trim().replace(",", "").toDoubleOrNull()
                ?.takeIf { it > 0.0 }
                ?.let { TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(it)) }
            val trimmedDest = destination.trim().ifBlank { null }
            val destChanged = trimmedDest != plan.destination
            val newLat = when {
                clearDestinationCoordinates -> null
                destinationLatitude != null && destinationLongitude != null -> destinationLatitude
                destChanged -> null
                else -> plan.destinationLatitude
            }
            val newLon = when {
                clearDestinationCoordinates -> null
                destinationLatitude != null && destinationLongitude != null -> destinationLongitude
                destChanged -> null
                else -> plan.destinationLongitude
            }
            plan.copy(
                tripName = tripName.trim().ifBlank { null },
                destination = trimmedDest,
                destinationLatitude = newLat,
                destinationLongitude = newLon,
                startDate = startDate.trim().ifBlank { null },
                endDate = endDate.trim().ifBlank { null },
                estimatedBudget = parsedBudget
            )
        }
    }

    fun addDay(): Int {
        var addedDayNum = 1
        updatePlan { plan ->
            val nextDay = (plan.days.maxOfOrNull { it.dayNumber } ?: 0) + 1
            if (nextDay > 60) {
                addedDayNum = plan.days.maxOfOrNull { it.dayNumber } ?: 1
                return@updatePlan plan
            }
            addedDayNum = nextDay
            plan.copy(days = plan.days + ExtractedDay(dayNumber = nextDay))
        }
        return addedDayNum
    }

    fun updateDayDate(dayNumber: Int, dateText: String) {
        updatePlan { plan ->
            val cleaned = dateText.trim().ifBlank { null }
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber == dayNumber) day.copy(date = cleaned) else day
                }
            )
        }
    }

    fun removeDay(dayNumber: Int) {
        updatePlan { plan ->
            if (plan.days.size <= 1) {
                // Keep at least Day 1 as an editable container, just clear its items
                plan.copy(
                    days = listOf(ExtractedDay(dayNumber = 1, date = null, activities = emptyList(), meals = emptyList()))
                )
            } else {
                val remaining = plan.days
                    .filterNot { it.dayNumber == dayNumber }
                    .sortedBy { it.dayNumber }
                    .mapIndexed { idx, day -> day.copy(dayNumber = idx + 1) }
                plan.copy(days = remaining)
            }
        }
    }

    fun saveActivity(
        sourceDayNumber: Int,
        targetDayNumber: Int,
        activity: ExtractedActivity,
        isNew: Boolean
    ) {
        updatePlan { plan ->
            val ensuredDays = if (plan.days.none { it.dayNumber == targetDayNumber }) {
                (plan.days + ExtractedDay(dayNumber = targetDayNumber)).sortedBy { it.dayNumber }
            } else {
                plan.days
            }

            val updatedDays = ensuredDays.map { day ->
                when {
                    // Moving existing activity across days
                    !isNew && sourceDayNumber != targetDayNumber && day.dayNumber == sourceDayNumber -> {
                        day.copy(activities = day.activities.filterNot { it.id == activity.id })
                    }
                    !isNew && sourceDayNumber != targetDayNumber && day.dayNumber == targetDayNumber -> {
                        day.copy(activities = day.activities + activity)
                    }
                    day.dayNumber == targetDayNumber -> {
                        if (isNew) {
                            day.copy(activities = day.activities + activity)
                        } else {
                            day.copy(activities = day.activities.map { if (it.id == activity.id) activity else it })
                        }
                    }
                    else -> day
                }
            }
            plan.copy(days = updatedDays)
        }
    }

    fun verifyActivity(dayNumber: Int, activityId: String) {
        updatePlan { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else day.copy(
                        activities = day.activities.map { act ->
                            if (act.id == activityId) act.copy(needsConfirmation = false) else act
                        }
                    )
                }
            )
        }
    }

    fun removeActivity(dayNumber: Int, activityId: String) {
        updatePlan { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else day.copy(activities = day.activities.filterNot { it.id == activityId })
                }
            )
        }
    }

    fun addBlankActivityInline(dayNumber: Int): String {
        val newActivity = ExtractedActivity(
            name = "",
            location = "",
            category = "sightseeing",
            durationMinutes = 60,
            needsConfirmation = false
        )
        saveActivity(
            sourceDayNumber = dayNumber,
            targetDayNumber = dayNumber,
            activity = newActivity,
            isNew = true
        )
        return newActivity.id
    }

    fun updateActivityInline(
        dayNumber: Int,
        activity: ExtractedActivity,
        recordUndo: Boolean = false
    ) {
        updatePlan(recordUndo = recordUndo) { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else day.copy(
                        activities = day.activities.map { item ->
                            if (item.id == activity.id) activity else item
                        }
                    )
                }
            )
        }
    }

    fun moveActivityToDay(sourceDayNumber: Int, targetDayNumber: Int, activityId: String) {
        if (sourceDayNumber == targetDayNumber) return
        val existing = _uiState.value.extractedPlan?.days
            ?.firstOrNull { it.dayNumber == sourceDayNumber }
            ?.activities
            ?.firstOrNull { it.id == activityId } ?: return
        saveActivity(
            sourceDayNumber = sourceDayNumber,
            targetDayNumber = targetDayNumber,
            activity = existing,
            isNew = false
        )
    }

    fun moveActivity(dayNumber: Int, index: Int, direction: Int) {
        updatePlan { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else {
                        val target = index + direction
                        if (index !in day.activities.indices || target !in day.activities.indices) day
                        else {
                            val mutable = day.activities.toMutableList()
                            val moved = mutable.removeAt(index)
                            mutable.add(target, moved)
                            day.copy(activities = mutable)
                        }
                    }
                }
            )
        }
    }

    fun saveMeal(
        sourceDayNumber: Int,
        targetDayNumber: Int,
        meal: ExtractedMeal,
        isNew: Boolean
    ) {
        updatePlan { plan ->
            val ensuredDays = if (plan.days.none { it.dayNumber == targetDayNumber }) {
                (plan.days + ExtractedDay(dayNumber = targetDayNumber)).sortedBy { it.dayNumber }
            } else {
                plan.days
            }

            val updatedDays = ensuredDays.map { day ->
                when {
                    !isNew && sourceDayNumber != targetDayNumber && day.dayNumber == sourceDayNumber -> {
                        day.copy(meals = day.meals.filterNot { it.id == meal.id })
                    }
                    !isNew && sourceDayNumber != targetDayNumber && day.dayNumber == targetDayNumber -> {
                        day.copy(meals = day.meals + meal)
                    }
                    day.dayNumber == targetDayNumber -> {
                        if (isNew) {
                            day.copy(meals = day.meals + meal)
                        } else {
                            day.copy(meals = day.meals.map { if (it.id == meal.id) meal else it })
                        }
                    }
                    else -> day
                }
            }
            plan.copy(days = updatedDays)
        }
    }

    fun removeMeal(dayNumber: Int, mealId: String) {
        updatePlan { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else day.copy(meals = day.meals.filterNot { it.id == mealId })
                }
            )
        }
    }

    fun addBlankMealInline(dayNumber: Int): String {
        val newMeal = ExtractedMeal(
            type = "lunch",
            location = "",
            time = null,
            notes = ""
        )
        saveMeal(
            sourceDayNumber = dayNumber,
            targetDayNumber = dayNumber,
            meal = newMeal,
            isNew = true
        )
        return newMeal.id
    }

    fun updateMealInline(
        dayNumber: Int,
        meal: ExtractedMeal,
        recordUndo: Boolean = false
    ) {
        updatePlan(recordUndo = recordUndo) { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else day.copy(
                        meals = day.meals.map { item ->
                            if (item.id == meal.id) meal else item
                        }
                    )
                }
            )
        }
    }

    fun moveMealToDay(sourceDayNumber: Int, targetDayNumber: Int, mealId: String) {
        if (sourceDayNumber == targetDayNumber) return
        val existing = _uiState.value.extractedPlan?.days
            ?.firstOrNull { it.dayNumber == sourceDayNumber }
            ?.meals
            ?.firstOrNull { it.id == mealId } ?: return
        saveMeal(
            sourceDayNumber = sourceDayNumber,
            targetDayNumber = targetDayNumber,
            meal = existing,
            isNew = false
        )
    }

    fun moveMeal(dayNumber: Int, index: Int, direction: Int) {
        updatePlan { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    if (day.dayNumber != dayNumber) day
                    else {
                        val target = index + direction
                        if (index !in day.meals.indices || target !in day.meals.indices) day
                        else {
                            val mutable = day.meals.toMutableList()
                            val moved = mutable.removeAt(index)
                            mutable.add(target, moved)
                            day.copy(meals = mutable)
                        }
                    }
                }
            )
        }
    }

    fun saveTransport(transport: ExtractedTransport, isNew: Boolean) {
        updatePlan { plan ->
            val updated = if (isNew) {
                plan.transportation + transport
            } else {
                plan.transportation.map { if (it.id == transport.id) transport else it }
            }
            plan.copy(transportation = updated)
        }
    }

    fun assignTransportDay(transportId: String, dayNumber: Int) {
        updatePlan { plan ->
            val maxDay = plan.days.maxOfOrNull { it.dayNumber } ?: 1
            val safeDay = dayNumber.coerceIn(1, maxDay.coerceAtLeast(1))
            val matchedDate = plan.days.firstOrNull { it.dayNumber == safeDay }?.date
            plan.copy(
                transportation = plan.transportation.map { leg ->
                    if (leg.id == transportId) {
                        leg.copy(dayNumber = safeDay, date = matchedDate ?: leg.date)
                    } else leg
                }
            )
        }
    }

    fun removeTransport(transportId: String) {
        updatePlan { plan ->
            plan.copy(transportation = plan.transportation.filterNot { it.id == transportId })
        }
    }

    fun saveAccommodation(accommodation: ExtractedAccommodation, isNew: Boolean) {
        updatePlan { plan ->
            val updated = if (isNew) {
                plan.accommodations + accommodation
            } else {
                plan.accommodations.map { if (it.id == accommodation.id) accommodation else it }
            }
            plan.copy(accommodations = updated)
        }
    }

    fun removeAccommodation(accommodationId: String) {
        updatePlan { plan ->
            plan.copy(accommodations = plan.accommodations.filterNot { it.id == accommodationId })
        }
    }

    fun saveNote(index: Int?, noteText: String) {
        val cleaned = noteText.trim()
        if (cleaned.isBlank()) return
        updatePlan { plan ->
            val updated = if (index == null || index !in plan.notes.indices) {
                plan.notes + cleaned
            } else {
                plan.notes.mapIndexed { i, existing -> if (i == index) cleaned else existing }
            }
            plan.copy(notes = updated)
        }
    }

    fun removeNote(index: Int) {
        updatePlan { plan ->
            if (index !in plan.notes.indices) return@updatePlan plan
            plan.copy(notes = plan.notes.filterIndexed { i, _ -> i != index })
        }
    }

    fun saveEstimatedExpense(estimate: ExtractedExpenseEstimate, isNew: Boolean) {
        updatePlan { plan ->
            val sanitizedAmount = com.example.utils.TravelFinanceCalculator.fromPaise(
                com.example.utils.TravelFinanceCalculator.toPaise(estimate.amount.coerceAtLeast(0.0))
            )
            val clean = estimate.copy(
                amount = sanitizedAmount,
                currency = Formatters.DEFAULT_CURRENCY_CODE
            )
            val updated = if (isNew) {
                plan.estimatedExpenses + clean
            } else {
                plan.estimatedExpenses.map { if (it.id == clean.id) clean else it }
            }
            plan.copy(estimatedExpenses = updated)
        }
    }

    fun addBlankEstimatedExpenseInline(): String {
        val fresh = ExtractedExpenseEstimate(
            category = "Food",
            amount = 0.0,
            currency = Formatters.DEFAULT_CURRENCY_CODE,
            note = ""
        )
        updatePlan { plan ->
            plan.copy(estimatedExpenses = plan.estimatedExpenses + fresh)
        }
        return fresh.id
    }

    fun updateEstimatedExpenseInline(
        estimate: ExtractedExpenseEstimate,
        recordUndo: Boolean = false
    ) {
        updatePlan(recordUndo = recordUndo) { plan ->
            val sanitizedAmount = com.example.utils.TravelFinanceCalculator.fromPaise(
                com.example.utils.TravelFinanceCalculator.toPaise(estimate.amount.coerceAtLeast(0.0))
            )
            val clean = estimate.copy(
                amount = sanitizedAmount,
                currency = Formatters.DEFAULT_CURRENCY_CODE
            )
            plan.copy(
                estimatedExpenses = plan.estimatedExpenses.map { if (it.id == clean.id) clean else it }
            )
        }
    }

    fun syncOverallBudgetFromEstimates() {
        updatePlan { plan ->
            val itemizedSum = com.example.utils.TravelFinanceCalculator.fromPaise(
                plan.estimatedExpenses.sumOf { com.example.utils.TravelFinanceCalculator.toPaise(it.amount.coerceAtLeast(0.0)) }
            )
            if (itemizedSum <= 0.0) plan else plan.copy(estimatedBudget = itemizedSum)
        }
        val effective = _uiState.value.extractedPlan?.effectiveBudgetEstimate ?: 0.0
        if (effective > 0.0) {
            _uiState.update { state ->
                state.copy(
                    // Do not silently turn on budget transfer for existing groups.
                    transferEstimatedBudget = if (state.targetMode == ImportTargetMode.CREATE_NEW_GROUP) true else state.transferEstimatedBudget,
                    infoMessage = "Overall INR budget synced to ${Formatters.formatCurrency(effective)}."
                )
            }
        }
    }

    fun removeEstimatedExpense(estimateId: String) {
        updatePlan { plan ->
            plan.copy(estimatedExpenses = plan.estimatedExpenses.filterNot { it.id == estimateId })
        }
    }

    fun setIncludeTransportationAsStops(enabled: Boolean) {
        _uiState.update { it.copy(includeTransportationAsStops = enabled) }
    }

    fun setTransferEstimatedBudget(enabled: Boolean) {
        _uiState.update { it.copy(transferEstimatedBudget = enabled) }
    }

    fun searchPlacesForPdf(query: String, onResult: (Result<List<GeocodedLocation>>) -> Unit) {
        viewModelScope.launch {
            val biasCenter = resolveDestinationBiasCenter(_uiState.value)
            val res = weatherService.searchPlaces(
                query = query,
                biasLatitude = biasCenter?.first,
                biasLongitude = biasCenter?.second
            )
            onResult(res)
        }
    }

    private fun resolveDestinationBiasCenter(state: PdfImportUiState): Pair<Double, Double>? {
        if (state.targetMode == ImportTargetMode.EXISTING_GROUP) {
            val targetGroup = state.userGroups.firstOrNull { it.id == state.selectedGroupId }
            if (targetGroup != null && targetGroup.hasDestinationCoordinates) {
                return targetGroup.destinationLatitude!! to targetGroup.destinationLongitude!!
            }
        }
        val plan = state.extractedPlan
        if (plan != null && plan.hasDestinationCoordinates) {
            return plan.destinationLatitude!! to plan.destinationLongitude!!
        }
        return null
    }

    private fun resolveDestinationHint(state: PdfImportUiState): String {
        if (state.targetMode == ImportTargetMode.EXISTING_GROUP) {
            val targetGroup = state.userGroups.firstOrNull { it.id == state.selectedGroupId }
            if (targetGroup != null && targetGroup.destination.isNotBlank()) {
                return targetGroup.destination.trim()
            }
        }
        return state.extractedPlan?.destination.orEmpty().trim()
    }

    fun dismissDestinationPickerForPinning() {
        _uiState.update {
            it.copy(
                showDestinationPickerForPinning = false,
                pendingPinTargetActivityKey = null
            )
        }
    }

    fun confirmDestinationForPinning(place: GeocodedLocation) {
        val pendingKey = _uiState.value.pendingPinTargetActivityKey
        updatePlan { current ->
            current.copy(
                destination = place.displayName,
                destinationLatitude = place.latitude,
                destinationLongitude = place.longitude
            )
        }
        _uiState.update {
            it.copy(
                showDestinationPickerForPinning = false,
                pendingPinTargetActivityKey = null,
                geocodingStatusMessage = "Destination set to ${place.displayName}."
            )
        }
        if (pendingKey == "ALL") {
            resolveLocationsToCoordinates()
        } else if (!pendingKey.isNullOrBlank()) {
            val parts = pendingKey.split(":", limit = 2)
            val dayNum = parts.getOrNull(0)?.toIntOrNull()
            val actId = parts.getOrNull(1)
            if (dayNum != null && !actId.isNullOrBlank()) {
                resolveSingleActivityCoordinate(dayNum, actId)
            }
        }
    }

    private suspend fun lookupBiasedStopCandidate(
        rawLoc: String,
        destHint: String,
        biasCenter: Pair<Double, Double>?
    ): Pair<GeocodedLocation?, Boolean> {
        val query = if (destHint.isNotBlank() && !rawLoc.contains(destHint, ignoreCase = true)) {
            "$rawLoc, $destHint"
        } else {
            rawLoc
        }
        val candidates = weatherService.searchPlaces(
            query = query,
            biasLatitude = biasCenter?.first,
            biasLongitude = biasCenter?.second
        ).getOrNull() ?: if (query != rawLoc) {
            weatherService.searchPlaces(
                query = rawLoc,
                biasLatitude = biasCenter?.first,
                biasLongitude = biasCenter?.second
            ).getOrNull()
        } else null

        val best = candidates?.firstOrNull() ?: return null to false
        return evaluatePdfStopCandidate(best, biasCenter?.first, biasCenter?.second)
    }

    fun resolveSingleActivityCoordinate(dayNumber: Int, activityId: String) {
        val state = _uiState.value
        val plan = state.extractedPlan ?: return
        val act = plan.days.firstOrNull { it.dayNumber == dayNumber }
            ?.activities?.firstOrNull { it.id == activityId } ?: return
        val rawLoc = act.location.ifBlank { act.name }.trim()
        if (rawLoc.isBlank()) return

        val biasCenter = resolveDestinationBiasCenter(state)
        if (biasCenter == null) {
            _uiState.update {
                it.copy(
                    showDestinationPickerForPinning = true,
                    pendingPinTargetActivityKey = "$dayNumber:$activityId",
                    geocodingStatusMessage = "Choose the trip destination first before pinning stops."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(geocodingActivityId = activityId, geocodingStatusMessage = null) }
            val destHint = resolveDestinationHint(state)
            val (geo, exceedsLimit) = lookupBiasedStopCandidate(rawLoc, destHint, biasCenter)

            if (geo != null) {
                updatePlan { current ->
                    current.copy(
                        days = current.days.map { day ->
                            if (day.dayNumber != dayNumber) day
                            else day.copy(
                                activities = day.activities.map { item ->
                                    if (item.id == activityId) {
                                        item.copy(
                                            latitude = geo.latitude,
                                            longitude = geo.longitude,
                                            needsConfirmation = false
                                        )
                                    } else item
                                }
                            )
                        }
                    )
                }
                _uiState.update {
                    it.copy(
                        geocodingActivityId = null,
                        geocodingStatusMessage = "Pinned \"${act.name}\" at ${geo.displayName}"
                    )
                }
            } else if (exceedsLimit) {
                updatePlan { current ->
                    current.copy(
                        days = current.days.map { day ->
                            if (day.dayNumber != dayNumber) day
                            else day.copy(
                                activities = day.activities.map { item ->
                                    if (item.id == activityId) {
                                        item.copy(
                                            latitude = null,
                                            longitude = null,
                                            needsConfirmation = true
                                        )
                                    } else item
                                }
                            )
                        }
                    )
                }
                _uiState.update {
                    it.copy(
                        geocodingActivityId = null,
                        geocodingStatusMessage = "\"${act.name}\" left unpinned (> ${MAX_PDF_STOP_DISTANCE_KM.toInt()} km from destination) — marked Needs Review."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        geocodingActivityId = null,
                        geocodingStatusMessage = "Could not auto-locate \"${act.name}\" — tap Edit to choose a place."
                    )
                }
            }
        }
    }

    /**
     * Resolves missing map coordinates for extracted activities biased toward the trip destination.
     * Leaves any stop unpinned and marked "needsConfirmation = true" if the best match is > 300 km
     * from the destination.
     */
    fun resolveLocationsToCoordinates() {
        val state = _uiState.value
        val plan = state.extractedPlan ?: return
        if (state.isGeocodingAll) return
        val biasCenter = resolveDestinationBiasCenter(state)
        if (biasCenter == null) {
            _uiState.update {
                it.copy(
                    showDestinationPickerForPinning = true,
                    pendingPinTargetActivityKey = "ALL",
                    geocodingStatusMessage = "Choose the trip destination first before pinning stops."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isGeocodingAll = true, geocodingStatusMessage = "Resolving map pins near trip destination...")
            }
            var resolvedCount = 0
            var needsReviewCount = 0
            var unresolvedCount = 0
            val destHint = resolveDestinationHint(state)

            val updatedDays = plan.days.map { day ->
                val updatedActivities = day.activities.map { act ->
                    if (act.hasCoordinates) return@map act
                    val rawLoc = act.location.ifBlank { act.name }.trim()
                    if (rawLoc.isBlank()) {
                        unresolvedCount++
                        return@map act
                    }
                    val (geo, exceedsLimit) = lookupBiasedStopCandidate(rawLoc, destHint, biasCenter)
                    when {
                        geo != null -> {
                            resolvedCount++
                            act.copy(
                                latitude = geo.latitude,
                                longitude = geo.longitude,
                                needsConfirmation = false
                            )
                        }
                        exceedsLimit -> {
                            needsReviewCount++
                            act.copy(
                                latitude = null,
                                longitude = null,
                                needsConfirmation = true
                            )
                        }
                        else -> {
                            unresolvedCount++
                            act
                        }
                    }
                }
                day.copy(activities = updatedActivities)
            }

            updatePlan { it.copy(days = updatedDays) }
            val extraParts = buildList {
                if (needsReviewCount > 0) add("$needsReviewCount marked Needs Review (> ${MAX_PDF_STOP_DISTANCE_KM.toInt()} km away)")
                if (unresolvedCount > 0) add("$unresolvedCount not auto-located")
            }
            _uiState.update {
                it.copy(
                    isGeocodingAll = false,
                    geocodingStatusMessage = "Pinned $resolvedCount location(s) on map" +
                        if (extraParts.isNotEmpty()) " • ${extraParts.joinToString(" • ")}" else ""
                )
            }
        }
    }

    companion object {
        const val MAX_PDF_STOP_DISTANCE_KM = 300.0

        /**
         * Returns (acceptedLocation, exceededDistanceLimit). If destination coordinates are known
         * and the candidate is more than 300 km away, returns (null, true) so the stop stays
         * unpinned and gets marked needsConfirmation = true.
         */
        fun evaluatePdfStopCandidate(
            candidate: GeocodedLocation,
            destLatitude: Double?,
            destLongitude: Double?,
            maxDistanceKm: Double = MAX_PDF_STOP_DISTANCE_KM
        ): Pair<GeocodedLocation?, Boolean> {
            if (destLatitude != null && destLongitude != null &&
                destLatitude in -90.0..90.0 && destLongitude in -180.0..180.0
            ) {
                val distKm = TravelFinanceCalculator.haversineDistanceKm(
                    destLatitude, destLongitude, candidate.latitude, candidate.longitude
                )
                if (distKm > maxDistanceKm) {
                    return null to true
                }
            }
            return candidate to false
        }
    }

    // --- Step 6 & 7: Group Selection, Conflict Check, and Confirmed Import ---

    fun setTargetMode(mode: ImportTargetMode) {
        _uiState.update { state ->
            state.copy(
                targetMode = mode,
                transferEstimatedBudget = if (mode == ImportTargetMode.EXISTING_GROUP && state.targetMode != ImportTargetMode.EXISTING_GROUP) {
                    false
                } else {
                    state.transferEstimatedBudget
                },
                existingGroupBudget = if (mode == ImportTargetMode.CREATE_NEW_GROUP) null else state.existingGroupBudget,
                errorMessage = null
            )
        }
    }

    fun selectTargetGroup(groupId: String) {
        val group = _uiState.value.userGroups.firstOrNull { it.id == groupId }
        if (group == null) {
            _uiState.update { it.copy(errorMessage = "Selected group not found.") }
            return
        }
        if (!group.parsedUserRole.canManageItineraryAndMovement()) {
            _uiState.update {
                it.copy(errorMessage = "Only the Admin or Co-admin of \"${group.name}\" can import itineraries.")
            }
            return
        }
        _uiState.update { state ->
            val groupChanged = state.selectedGroupId != groupId || state.targetMode != ImportTargetMode.EXISTING_GROUP
            state.copy(
                targetMode = ImportTargetMode.EXISTING_GROUP,
                selectedGroupId = groupId,
                transferEstimatedBudget = if (groupChanged) false else state.transferEstimatedBudget,
                existingGroupBudget = if (groupChanged) null else state.existingGroupBudget,
                errorMessage = null
            )
        }
    }

    fun setConflictStrategy(strategy: ImportConflictStrategy) {
        _uiState.update { it.copy(conflictStrategy = strategy) }
    }

    fun dismissConfirmDialog() {
        _uiState.update { it.copy(showConfirmDialog = false) }
    }

    /**
     * Prepares the final Import Confirmation Dialog.
     * For existing groups, loads the current itinerary to check for conflicts and potential duplicates
     * so we NEVER silently overwrite an existing itinerary.
     */
    fun prepareImportConfirmation() {
        val state = _uiState.value
        val plan = state.extractedPlan ?: return
        if (state.includeTransportationAsStops) {
            val unresolved = PdfPlanParserValidator.unresolvedTransports(plan)
            if (unresolved.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        errorMessage = "Choose a day number for ${unresolved.size} transport leg(s) in the preview before importing (or turn off \"Include transportation as stops\")."
                    )
                }
                return
            }
        }

        val incomingItems = PdfPlanParserValidator.toItineraryRequests(
            plan = plan,
            includeTransportationAsStops = state.includeTransportationAsStops
        )
        if (incomingItems.isEmpty() && state.targetMode == ImportTargetMode.EXISTING_GROUP) {
            _uiState.update {
                it.copy(errorMessage = "Add at least one activity or meal before importing.")
            }
            return
        }

        if (state.targetMode == ImportTargetMode.CREATE_NEW_GROUP) {
            _uiState.update {
                it.copy(
                    existingGroupItinerary = emptyList(),
                    existingGroupBudget = null,
                    detectedDuplicates = emptyList(),
                    showConfirmDialog = true,
                    errorMessage = null
                )
            }
            return
        }

        val groupId = state.selectedGroupId
        val targetGroup = state.userGroups.firstOrNull { it.id == groupId }
        if (groupId.isNullOrBlank() || targetGroup == null) {
            _uiState.update { it.copy(errorMessage = "Please select a destination travel group.") }
            return
        }
        if (!targetGroup.parsedUserRole.canManageItineraryAndMovement()) {
            _uiState.update {
                it.copy(errorMessage = "Only the Admin or Co-admin of \"${targetGroup.name}\" can import itineraries.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingExistingItinerary = true, errorMessage = null) }
            val existingBudget = repository.getGroupBudgetSnapshot(groupId).getOrNull()
            repository.getGroupItinerarySnapshot(groupId)
                .onSuccess { existing ->
                    val duplicates = PdfPlanParserValidator.detectDuplicates(existing, incomingItems)
                    _uiState.update {
                        it.copy(
                            isCheckingExistingItinerary = false,
                            existingGroupItinerary = existing,
                            existingGroupBudget = existingBudget,
                            detectedDuplicates = duplicates,
                            conflictStrategy = if (duplicates.isNotEmpty()) {
                                ImportConflictStrategy.MERGE_SKIP_DUPLICATES
                            } else {
                                ImportConflictStrategy.MERGE_KEEP_ALL
                            },
                            showConfirmDialog = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingExistingItinerary = false,
                            errorMessage = err.message ?: "Failed to check existing group itinerary."
                        )
                    }
                }
        }
    }

    /**
     * Executes the user-confirmed import with duplicate-submission locking.
     */
    fun confirmAndExecuteImport() {
        val state = _uiState.value
        if (state.isImporting) return
        val plan = state.extractedPlan ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null) }
            try {
                val targetGroup: TravelGroup = when (state.targetMode) {
                    ImportTargetMode.CREATE_NEW_GROUP -> {
                        // Item 3: Reuse the already-created group if retrying after a partial failure.
                        val existingRetryGroup = state.createdGroupForRetry
                        if (existingRetryGroup != null) {
                            existingRetryGroup
                        } else {
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            val tripName = plan.tripName?.takeIf { it.isNotBlank() }
                                ?: plan.destination?.let { "$it Trip" }
                                ?: "Imported Trip Plan"
                            val dest = plan.destination?.takeIf { it.isNotBlank() } ?: "Destination TBD"
                            val start = plan.startDate?.takeIf { it.isNotBlank() } ?: today
                            val end = plan.endDate?.takeIf { it.isNotBlank() } ?: start
                            val descNotes = buildList {
                                if (plan.accommodations.isNotEmpty()) {
                                    add("Stay: ${plan.accommodations.joinToString(", ") { it.name }}")
                                }
                                if (plan.notes.isNotEmpty()) {
                                    add(plan.notes.take(2).joinToString(" • "))
                                }
                            }.joinToString("\n").take(450)

                            val created = repository.createGroup(
                                CreateGroupRequest(
                                    name = tripName.take(100),
                                    destination = dest.take(120),
                                    startDate = start,
                                    endDate = end,
                                    description = descNotes,
                                    currency = Formatters.DEFAULT_CURRENCY_CODE,
                                    destinationLatitude = plan.destinationLatitude,
                                    destinationLongitude = plan.destinationLongitude
                                )
                            ).getOrThrow()
                            _uiState.update { it.copy(createdGroupForRetry = created) }
                            created
                        }
                    }
                    ImportTargetMode.EXISTING_GROUP -> {
                        val found = state.userGroups.firstOrNull { it.id == state.selectedGroupId }
                            ?: throw IllegalStateException("Selected group was not found.")
                        if (!found.parsedUserRole.canManageItineraryAndMovement()) {
                            throw IllegalAccessException("Only Admin or Co-admin can import into ${found.name}.")
                        }
                        found
                    }
                }

                val allRequests = PdfPlanParserValidator.toItineraryRequests(
                    plan = plan,
                    includeTransportationAsStops = state.includeTransportationAsStops
                )
                val replaceExisting = state.targetMode == ImportTargetMode.EXISTING_GROUP &&
                    state.existingGroupItinerary.isNotEmpty() &&
                    state.conflictStrategy == ImportConflictStrategy.REPLACE_EXISTING

                val (filteredRequests, skippedCount) = if (state.targetMode == ImportTargetMode.EXISTING_GROUP && !replaceExisting) {
                    PdfPlanParserValidator.applyConflictStrategy(
                        existing = state.existingGroupItinerary,
                        incoming = allRequests,
                        strategy = state.conflictStrategy
                    )
                } else {
                    allRequests to 0
                }

                if (filteredRequests.isNotEmpty() || replaceExisting) {
                    repository.importItineraryItems(
                        groupId = targetGroup.id,
                        items = filteredRequests,
                        replaceExisting = replaceExisting,
                        sourceFileName = plan.sourceFileName
                    ).getOrThrow()
                }

                // Transfer estimated budget to Trip Budget ONLY when user explicitly opted in
                // AND holds Admin permission. NEVER creates approved expenses.
                var savedBudgetAmount: Double? = null
                val budgetEstimate = plan.effectiveBudgetEstimate
                val canSaveBudget = state.targetMode == ImportTargetMode.CREATE_NEW_GROUP ||
                    targetGroup.parsedUserRole.canManageBudget()
                if (state.transferEstimatedBudget && budgetEstimate != null && budgetEstimate > 0.0 && canSaveBudget) {
                    val budgetRes = repository.saveTripBudget(
                        groupId = targetGroup.id,
                        totalBudget = budgetEstimate,
                        memberLimits = emptyMap(),
                        preserveMemberLimits = state.targetMode == ImportTargetMode.EXISTING_GROUP
                    )
                    if (budgetRes.isSuccess) {
                        savedBudgetAmount = budgetEstimate
                    }
                }

                val daysImported = filteredRequests.map { it.dayNumber }.distinct().size
                val mealsImported = filteredRequests.count { it.type != "place" }
                val transportCount = if (state.includeTransportationAsStops) plan.transportation.size else 0
                val activitiesImported = (filteredRequests.size - mealsImported - transportCount).coerceAtLeast(0)
                val geocodedPins = filteredRequests.count { it.latitude != null && it.longitude != null }

                val manualNotes = buildList {
                    addAll(plan.missingFields)
                    val unpinned = filteredRequests.count { it.latitude == null || it.longitude == null }
                    if (unpinned > 0) {
                        add("$unpinned stop(s) do not have map pins yet — you can pin them anytime in the Map or Itinerary tab.")
                    }
                    if (state.transferEstimatedBudget && budgetEstimate != null && !canSaveBudget) {
                        add("Estimated budget (${Formatters.formatCurrency(budgetEstimate)}) was not applied because only a group Admin can update Trip Budget.")
                    }
                    if (plan.estimatedExpenses.isNotEmpty()) {
                        add("Estimated costs from the PDF were kept separate and were NOT added as approved expenses.")
                    }
                }.distinct()

                _uiState.update {
                    it.copy(
                        isImporting = false,
                        showConfirmDialog = false,
                        createdGroupForRetry = null,
                        step = PdfImportStep.SUCCESS,
                        importSuccess = PdfImportSuccessSummary(
                            groupId = targetGroup.id,
                            groupName = targetGroup.name,
                            daysImported = daysImported,
                            activitiesImported = activitiesImported,
                            mealsImported = mealsImported,
                            transportEntriesImported = transportCount,
                            geocodedPinsCount = geocodedPins,
                            skippedDuplicatesCount = skippedCount,
                            budgetUpdatedInr = savedBudgetAmount,
                            manualCompletionNotes = manualNotes
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep confirm dialog open so the error is shown inline and retrying reuses createdGroupForRetry.
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        showConfirmDialog = true,
                        errorMessage = e.message ?: "Failed to import itinerary. Please try again."
                    )
                }
            }
        }
    }

    private fun updatePlan(
        recordUndo: Boolean = true,
        transform: (ExtractedTravelPlan) -> ExtractedTravelPlan
    ) {
        _uiState.update { state ->
            val existing = state.extractedPlan ?: return@update state
            val updatedRaw = transform(existing)
            val updated = updatedRaw.copy(
                missingFields = PdfPlanParserValidator.computeMissingFields(updatedRaw)
            )
            if (updated == existing) return@update state
            state.copy(
                extractedPlan = updated,
                undoStack = if (recordUndo) (state.undoStack + existing).takeLast(25) else state.undoStack,
                errorMessage = null
            )
        }
    }
}
