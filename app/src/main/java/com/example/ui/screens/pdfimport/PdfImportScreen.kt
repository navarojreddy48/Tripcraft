package com.example.ui.screens.pdfimport

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.models.ImportConflictStrategy
import com.example.data.models.PdfImportSuccessSummary
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MetricSummaryTile
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.ImportTargetMode
import com.example.viewmodel.PdfImportStep
import com.example.viewmodel.PdfImportUiState
import com.example.viewmodel.PdfImportViewModel

@Composable
fun PdfImportScreen(
    preselectedGroupId: String?,
    uiState: PdfImportUiState,
    viewModel: PdfImportViewModel,
    onOpenImportedItinerary: (String) -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(preselectedGroupId) {
        viewModel.initializeSession(preselectedGroupId)
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onPdfUriSelected(context, uri)
        }
    }

    BackHandler(enabled = uiState.step == PdfImportStep.EXTRACTING) {
        viewModel.cancelExtraction()
    }
    BackHandler(enabled = uiState.step == PdfImportStep.SELECT_GROUP && !uiState.isImporting) {
        viewModel.goToStep(PdfImportStep.PREVIEW)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("pdf_import_screen")
    ) {
        PdfImportStepBar(currentStep = uiState.step)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (uiState.step) {
                PdfImportStep.SELECT_PDF -> {
                    PdfSelectionStepContent(
                        uiState = uiState,
                        onPickPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        onStartExtraction = { viewModel.startExtraction(context) }
                    )
                }

                PdfImportStep.EXTRACTING -> {
                    PdfExtractionProgressContent(
                        fileName = uiState.selectedPdf?.fileName.orEmpty(),
                        progressMessage = uiState.extractionProgressMessage,
                        onCancel = viewModel::cancelExtraction
                    )
                }

                PdfImportStep.PREVIEW -> {
                    val plan = uiState.extractedPlan
                    if (plan != null) {
                        PdfPlanPreviewSection(
                            uiState = uiState,
                            plan = plan,
                            onCaptureUndoCheckpoint = viewModel::captureUndoCheckpoint,
                            onUndoEdit = viewModel::undoLastEdit,
                            onResetToOriginal = viewModel::resetToExtractedOriginal,
                            onEditTripMetadata = { name, dest, start, end, budget, recordUndo, lat, lon ->
                                viewModel.updateTripMetadata(
                                    tripName = name,
                                    destination = dest,
                                    startDate = start,
                                    endDate = end,
                                    estimatedBudgetText = budget,
                                    recordUndo = recordUndo,
                                    destinationLatitude = lat,
                                    destinationLongitude = lon
                                )
                            },
                            onAddDay = viewModel::addDay,
                            onEditDayDate = viewModel::updateDayDate,
                            onRemoveDay = viewModel::removeDay,
                            onAddBlankActivityInline = viewModel::addBlankActivityInline,
                            onUpdateActivityInline = { dayNum, activity ->
                                viewModel.updateActivityInline(dayNum, activity, recordUndo = false)
                            },
                            onMoveActivityToDay = viewModel::moveActivityToDay,
                            onSaveActivity = viewModel::saveActivity,
                            onVerifyActivity = viewModel::verifyActivity,
                            onRemoveActivity = viewModel::removeActivity,
                            onMoveActivity = viewModel::moveActivity,
                            onResolveSingleActivityCoordinate = viewModel::resolveSingleActivityCoordinate,
                            onAddBlankMealInline = viewModel::addBlankMealInline,
                            onUpdateMealInline = { dayNum, meal ->
                                viewModel.updateMealInline(dayNum, meal, recordUndo = false)
                            },
                            onMoveMealToDay = viewModel::moveMealToDay,
                            onRemoveMeal = viewModel::removeMeal,
                            onMoveMeal = viewModel::moveMeal,
                            onSaveTransport = viewModel::saveTransport,
                            onAssignTransportDay = viewModel::assignTransportDay,
                            onRemoveTransport = viewModel::removeTransport,
                            onSaveAccommodation = viewModel::saveAccommodation,
                            onRemoveAccommodation = viewModel::removeAccommodation,
                            onAddBlankEstimatedExpenseInline = viewModel::addBlankEstimatedExpenseInline,
                            onUpdateEstimatedExpenseInline = { estimate ->
                                viewModel.updateEstimatedExpenseInline(estimate, recordUndo = false)
                            },
                            onRemoveEstimatedExpense = viewModel::removeEstimatedExpense,
                            onSyncOverallBudgetFromEstimates = viewModel::syncOverallBudgetFromEstimates,
                            onSaveNote = viewModel::saveNote,
                            onRemoveNote = viewModel::removeNote,
                            onToggleIncludeTransport = viewModel::setIncludeTransportationAsStops,
                            onToggleTransferBudget = viewModel::setTransferEstimatedBudget,
                            onResolveAllCoordinates = viewModel::resolveLocationsToCoordinates,
                            onSearchPlaces = viewModel::searchPlacesForPdf,
                            onChooseAnotherPdf = viewModel::resetFlow,
                            onProceedToGroupSelection = { viewModel.goToStep(PdfImportStep.SELECT_GROUP) }
                        )
                    }
                }

                PdfImportStep.SELECT_GROUP -> {
                    PdfGroupSelectionStepContent(
                        uiState = uiState,
                        onSelectTargetMode = viewModel::setTargetMode,
                        onSelectGroup = viewModel::selectTargetGroup,
                        onBackToPreview = { viewModel.goToStep(PdfImportStep.PREVIEW) },
                        onPrepareImport = viewModel::prepareImportConfirmation
                    )
                }

                PdfImportStep.SUCCESS -> {
                    uiState.importSuccess?.let { summary ->
                        PdfImportSuccessContent(
                            summary = summary,
                            onOpenItinerary = { onOpenImportedItinerary(summary.groupId) },
                            onImportAnother = viewModel::resetFlow
                        )
                    }
                }
            }
        }
    }

    if (uiState.showConfirmDialog) {
        PdfImportConfirmationDialog(
            uiState = uiState,
            onSelectStrategy = viewModel::setConflictStrategy,
            onToggleTransferBudget = viewModel::setTransferEstimatedBudget,
            onDismiss = viewModel::dismissConfirmDialog,
            onConfirm = viewModel::confirmAndExecuteImport
        )
    }

    if (uiState.showDestinationPickerForPinning) {
        PlaceSearchPickerDialog(
            title = "Choose Trip Destination",
            initialQuery = uiState.extractedPlan?.destination.orEmpty(),
            onSearch = viewModel::searchPlacesForPdf,
            onDismiss = viewModel::dismissDestinationPickerForPinning,
            onPlaceSelected = { place ->
                viewModel.confirmDestinationForPinning(place)
            }
        )
    }
}

@Composable
private fun PdfImportStepBar(currentStep: PdfImportStep) {
    val stepIndex = when (currentStep) {
        PdfImportStep.SELECT_PDF -> 0
        PdfImportStep.EXTRACTING -> 1
        PdfImportStep.PREVIEW -> 1
        PdfImportStep.SELECT_GROUP -> 2
        PdfImportStep.SUCCESS -> 3
    }
    val labels = listOf("Select PDF", "Preview", "Group", "Done")

    Surface(
        color = CardBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { idx, label ->
                    val active = idx <= stepIndex
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (active) PrimaryIndigo else SurfaceSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) CardBackground else SecondaryText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (idx == stepIndex) PrimaryIndigo else SecondaryText,
                                fontWeight = if (idx == stepIndex) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(BorderSlate)
            )
        }
    }
}

@Composable
private fun PdfSelectionStepContent(
    uiState: PdfImportUiState,
    onPickPdf: () -> Unit,
    onStartExtraction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("pdf_selection_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (uiState.errorMessage != null) {
            ErrorBanner(message = uiState.errorMessage)
        }
        if (uiState.infoMessage != null) {
            SuccessBanner(message = uiState.infoMessage)
        }

        TravelCard(contentPadding = PaddingValues(20.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(PrimaryIndigoSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = "PDF Travel Plan",
                        tint = PrimaryIndigo,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Import Travel Plan from PDF",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Upload any tour brochure, itinerary draft, table schedule, or scanned PDF. AI extracts days, places, flexible meals, transport, and estimated INR costs for you to edit before importing.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                SecondaryButton(
                    text = if (uiState.selectedPdf == null) "Select PDF Document" else "Choose Different PDF",
                    icon = Icons.Outlined.UploadFile,
                    enabled = !uiState.isReadingFile,
                    onClick = onPickPdf,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "select_pdf_button"
                )
            }
        }

        if (uiState.isReadingFile) {
            TravelCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = PrimaryIndigo
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Validating PDF structure and page count...",
                        style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                    )
                }
            }
        }

        uiState.selectedPdf?.let { pdf ->
            TravelCard(modifier = Modifier.testTag("selected_pdf_info_card")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SuccessSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = "Selected PDF",
                            tint = SuccessGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pdf.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "${Formatters.formatFileSize(pdf.sizeBytes)} • ${pdf.pageCount} page(s) • Verified readable",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                    StatusPill(label = "PDF Ready", tone = BadgeTone.SUCCESS)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Extract Travel Plan with AI",
                    icon = Icons.Outlined.AutoAwesome,
                    onClick = onStartExtraction,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "start_pdf_extraction_button"
                )
            }
        }

        TravelCard {
            Text(
                text = "What We Extract & Protect",
                style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(8.dp))
            listOf(
                "Supports tables, paragraphs, multi-city plans, and scanned/image PDFs (OCR)",
                "Missing dates, times, or locations are never invented — clearly flagged for review",
                "Estimated INR costs stay separate from approved expenses until you review them",
                "Existing itineraries are never overwritten without your explicit confirmation",
                "Max 15 MB PDF • Password-protected & corrupted files are rejected safely"
            ).forEach { bullet ->
                Text(
                    text = "• $bullet",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun PdfExtractionProgressContent(
    fileName: String,
    progressMessage: String,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("pdf_extraction_progress_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TravelCard(contentPadding = PaddingValues(24.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    strokeWidth = 4.dp,
                    color = PrimaryIndigo
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Extracting Travel Plan",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (fileName.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall.copy(color = PrimaryIndigo)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = progressMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceSubtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Reading day schedules, tables, scanned pages, flexible meal slots, transport details, and INR estimates...",
                        style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Cancel Extraction",
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "cancel_pdf_extraction_button"
                )
            }
        }
    }
}

@Composable
private fun PdfGroupSelectionStepContent(
    uiState: PdfImportUiState,
    onSelectTargetMode: (ImportTargetMode) -> Unit,
    onSelectGroup: (String) -> Unit,
    onBackToPreview: () -> Unit,
    onPrepareImport: () -> Unit
) {
    val plan = uiState.extractedPlan
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("pdf_group_selection_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.errorMessage != null) {
            item { ErrorBanner(message = uiState.errorMessage) }
        }

        item {
            SectionHeader(title = "Choose Destination Trip")
        }

        // Option 1: Create New Group
        item {
            val selected = uiState.targetMode == ImportTargetMode.CREATE_NEW_GROUP
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardBackground,
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) PrimaryIndigo else BorderSlate),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTargetMode(ImportTargetMode.CREATE_NEW_GROUP) }
                    .testTag("pdf_target_create_new_group")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectTargetMode(ImportTargetMode.CREATE_NEW_GROUP) },
                        colors = RadioButtonDefaults.colors(selectedColor = PrimaryIndigo)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Add, null, tint = PrimaryIndigo, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Create a New Travel Group",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Text(
                            text = "Creates \"${plan?.tripName ?: plan?.destination ?: "Imported Trip Plan"}\" with you as Admin and imports all ${plan?.totalActivitiesCount ?: 0} activities & ${plan?.totalMealsCount ?: 0} meals.",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                }
            }
        }

        // Option 2: Existing Groups
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "Or Import into an Existing Group")
            Text(
                text = "Only groups where you are an Admin or Co-admin allow itinerary imports.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }

        if (uiState.userGroups.isEmpty()) {
            item {
                TravelCard {
                    Text(
                        text = "You don't belong to any travel groups yet. Use \"Create a New Travel Group\" above.",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
            }
        } else {
            items(uiState.userGroups, key = { it.id }) { group ->
                val canManage = group.parsedUserRole.canManageItineraryAndMovement()
                val isSelected = uiState.targetMode == ImportTargetMode.EXISTING_GROUP && uiState.selectedGroupId == group.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (canManage) CardBackground else SurfaceSubtle,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) PrimaryIndigo else BorderSlate
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = canManage) { onSelectGroup(group.id) }
                        .testTag("pdf_target_group_${group.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canManage) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectGroup(group.id) },
                                colors = RadioButtonDefaults.colors(selectedColor = PrimaryIndigo)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Requires Admin or Co-admin",
                                tint = SecondaryText,
                                modifier = Modifier.padding(12.dp).size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = if (canManage) MainText else SecondaryText,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(
                                    label = group.parsedUserRole.displayLabel,
                                    tone = if (canManage) BadgeTone.PRIMARY else BadgeTone.NEUTRAL
                                )
                            }
                            Text(
                                text = "${group.destination} • ${group.startDate} to ${group.endDate}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                            if (!canManage) {
                                Text(
                                    text = "View-only membership — ask your group Admin or Co-admin to import.",
                                    style = MaterialTheme.typography.labelSmall.copy(color = WarningAmber)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            PrimaryButton(
                text = if (uiState.isCheckingExistingItinerary) "Checking Existing Itinerary..." else "Review & Confirm Import",
                icon = Icons.Outlined.Groups,
                isLoading = uiState.isCheckingExistingItinerary,
                onClick = onPrepareImport,
                modifier = Modifier.fillMaxWidth(),
                testTag = "pdf_review_confirm_import_button"
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Back to Preview",
                onClick = onBackToPreview,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PdfImportConfirmationDialog(
    uiState: PdfImportUiState,
    onSelectStrategy: (ImportConflictStrategy) -> Unit,
    onToggleTransferBudget: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val plan = uiState.extractedPlan ?: return
    val isExistingGroup = uiState.targetMode == ImportTargetMode.EXISTING_GROUP
    val targetGroupObj = uiState.userGroups.firstOrNull { it.id == uiState.selectedGroupId }
    val hasExisting = isExistingGroup && uiState.existingGroupItinerary.isNotEmpty()
    val targetLabel = if (!isExistingGroup) {
        uiState.createdGroupForRetry?.let { "New Group (created): ${it.name}" }
            ?: "New Group: ${plan.tripName ?: plan.destination ?: "Imported Trip Plan"}"
    } else {
        targetGroupObj?.name ?: "Selected Group"
    }
    val budgetEstimate = plan.effectiveBudgetEstimate
    val canSaveBudget = !isExistingGroup || targetGroupObj?.parsedUserRole?.canManageBudget() == true
    val oldBudget = uiState.existingGroupBudget?.totalBudget ?: 0.0
    val existingMemberLimitCount = uiState.existingGroupBudget?.memberLimits?.size ?: 0

    AlertDialog(
        onDismissRequest = { if (!uiState.isImporting) onDismiss() },
        containerColor = CardBackground,
        title = {
            Text(
                text = "Confirm Itinerary Import",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.errorMessage != null) {
                    ErrorBanner(message = uiState.errorMessage)
                }
                if (uiState.createdGroupForRetry != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PrimaryIndigoSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Retrying will reuse \"${uiState.createdGroupForRetry.name}\" instead of creating another group.",
                            style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Text(
                    text = "Destination: $targetLabel",
                    style = MaterialTheme.typography.labelLarge.copy(color = PrimaryIndigo)
                )
                Text(
                    text = "Ready to import ${plan.days.size} day(s), ${plan.totalActivitiesCount} activity stop(s), and ${plan.totalMealsCount} meal(s).",
                    style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                )

                if (budgetEstimate != null && budgetEstimate > 0.0 && canSaveBudget && isExistingGroup) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Update Trip Budget",
                                    style = MaterialTheme.typography.labelLarge.copy(color = MainText),
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = uiState.transferEstimatedBudget,
                                    onCheckedChange = onToggleTransferBudget,
                                    enabled = !uiState.isImporting,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = CardBackground,
                                        checkedTrackColor = PrimaryIndigo
                                    ),
                                    modifier = Modifier.testTag("pdf_confirm_transfer_budget_switch")
                                )
                            }
                            if (uiState.transferEstimatedBudget) {
                                Text(
                                    text = "Current budget: ${if (oldBudget > 0.0) Formatters.formatCurrency(oldBudget) else "Not set"}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                )
                                Text(
                                    text = "New budget: ${Formatters.formatCurrency(budgetEstimate)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = PrimaryIndigo,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = if (existingMemberLimitCount > 0) {
                                        "Existing member limits ($existingMemberLimitCount) will be kept."
                                    } else {
                                        "Existing member limits will be kept."
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(color = SuccessGreen)
                                )
                            } else {
                                Text(
                                    text = "Off by default — current trip budget and member limits stay unchanged.",
                                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                                )
                            }
                        }
                    }
                }

                if (hasExisting) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WarningSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Existing Itinerary Found (${uiState.existingGroupItinerary.size} stops)",
                                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                                )
                            }
                            if (uiState.detectedDuplicates.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${uiState.detectedDuplicates.size} potential duplicate stop(s) detected:",
                                    style = MaterialTheme.typography.bodySmall.copy(color = MainText, fontWeight = FontWeight.SemiBold)
                                )
                                uiState.detectedDuplicates.take(4).forEach { dup ->
                                    Text(
                                        text = "• Day ${dup.dayNumber}: ${dup.incomingTitle}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "How would you like to handle existing stops?",
                        style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                    )
                    ImportConflictStrategy.entries.forEach { strategy ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !uiState.isImporting) { onSelectStrategy(strategy) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = uiState.conflictStrategy == strategy,
                                onClick = { if (!uiState.isImporting) onSelectStrategy(strategy) },
                                colors = RadioButtonDefaults.colors(selectedColor = PrimaryIndigo)
                            )
                            Column(modifier = Modifier.padding(top = 8.dp)) {
                                Text(
                                    text = strategy.label,
                                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                                )
                                Text(
                                    text = strategy.description,
                                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = if (uiState.errorMessage != null) "Retry Import" else "Import Now",
                isLoading = uiState.isImporting,
                onClick = onConfirm,
                testTag = "confirm_execute_pdf_import_button"
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !uiState.isImporting
            ) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
private fun PdfImportSuccessContent(
    summary: PdfImportSuccessSummary,
    onOpenItinerary: () -> Unit,
    onImportAnother: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("pdf_import_success_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TravelCard(contentPadding = PaddingValues(20.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(SuccessSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Import successful",
                        tint = SuccessGreen,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Travel Plan Imported!",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Saved into ${summary.groupName}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = PrimaryIndigo,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryTile(
                label = "Days Imported",
                value = summary.daysImported.toString(),
                icon = Icons.Outlined.Explore,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryTile(
                label = "Activities",
                value = summary.activitiesImported.toString(),
                icon = Icons.Outlined.CheckCircle,
                accentColor = SuccessGreen,
                accentSoft = SuccessSoft,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryTile(
                label = "Meal Entries",
                value = summary.mealsImported.toString(),
                icon = Icons.Outlined.Description,
                accentColor = WarningAmber,
                accentSoft = WarningSoft,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryTile(
                label = "Map Pins",
                value = summary.geocodedPinsCount.toString(),
                icon = Icons.Outlined.Explore,
                modifier = Modifier.weight(1f)
            )
        }

        if (summary.budgetUpdatedInr != null) {
            SuccessBanner(
                message = "Trip Budget updated to ${Formatters.formatCurrency(summary.budgetUpdatedInr)} (INR)."
            )
        }
        if (summary.skippedDuplicatesCount > 0) {
            SuccessBanner(
                message = "Skipped ${summary.skippedDuplicatesCount} duplicate stop(s) already present in the group."
            )
        }

        if (summary.manualCompletionNotes.isNotEmpty()) {
            TravelCard {
                Text(
                    text = "Notes & Manual Follow-ups",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(6.dp))
                summary.manualCompletionNotes.forEach { note ->
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }

        PrimaryButton(
            text = "Open Imported Itinerary",
            icon = Icons.Outlined.Explore,
            onClick = onOpenItinerary,
            modifier = Modifier.fillMaxWidth(),
            testTag = "open_imported_itinerary_button"
        )
        SecondaryButton(
            text = "Import Another PDF",
            onClick = onImportAnother,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
    }
}
