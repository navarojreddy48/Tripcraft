package com.example

import com.example.data.models.CreateItineraryItemRequest
import com.example.data.models.ImportConflictStrategy
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemType
import com.example.utils.Formatters
import com.example.utils.PdfDocumentReader
import com.example.utils.PdfPlanParserValidator
import com.example.utils.PdfValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests covering all 12 PDF travel plan extraction, validation, INR expense,
 * flexible meal, missing-date, corruption, encryption, large-file, and merge/duplicate scenarios.
 */
class PdfImportUnitTests {

    @Test
    fun scenario1_simpleDayWiseItinerary_parsesAndPreservesExactOrder() {
        val json = """
            {
              "is_relevant_travel_plan": true,
              "trip_name": "Jaipur Heritage Weekend",
              "destination": "Jaipur, Rajasthan",
              "start_date": "2026-12-20",
              "end_date": "2026-12-21",
              "currency": "INR",
              "estimated_budget": 18000,
              "days": [
                {
                  "day_number": 1,
                  "date": "2026-12-20",
                  "activities": [
                    {"name": "Amber Fort", "description": "Morning elephant ramp & mirror palace", "location": "Amer, Jaipur", "start_time": "09:00 AM", "duration_minutes": 120, "category": "sightseeing", "needs_confirmation": false},
                    {"name": "Hawa Mahal", "description": "Photo stop & museum", "location": "Badi Choupar, Jaipur", "start_time": "02:30 PM", "duration_minutes": 60, "category": "culture", "needs_confirmation": false}
                  ],
                  "meals": [
                    {"type": "lunch", "location": "LMB Johari Bazar", "time": "01:00 PM", "notes": "Rajasthani Thali"}
                  ]
                }
              ],
              "transportation": [],
              "accommodations": [],
              "estimated_expenses": [],
              "notes": ["Carry sunglasses and water"],
              "missing_fields": [],
              "extracted_raw_summary": "2-day Jaipur itinerary."
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "jaipur.pdf", 2)
        assertTrue(plan.isRelevantTravelPlan)
        assertEquals("Jaipur Heritage Weekend", plan.tripName)
        assertEquals("2026-12-20", plan.startDate)
        assertEquals(18000.0, plan.estimatedBudget ?: 0.0, 0.01)
        assertEquals(1, plan.days.size)
        assertEquals(2, plan.totalActivitiesCount)
        assertEquals(1, plan.totalMealsCount)

        val requests = PdfPlanParserValidator.toItineraryRequests(plan)
        assertEquals(3, requests.size)
        assertEquals("Amber Fort", requests[0].title)
        assertEquals("Hawa Mahal", requests[1].title)
        assertEquals(ItineraryItemType.LUNCH.apiValue, requests[2].type)
    }

    @Test
    fun scenario2_3_tableAndMultiDestinationWithTransportAndAccommodations() {
        val json = """
            {
              "is_relevant_travel_plan": true,
              "trip_name": "Golden Triangle Tour",
              "destination": "Delhi - Agra - Jaipur",
              "start_date": "2027-01-10",
              "end_date": "2027-01-13",
              "currency": "INR",
              "days": [
                {"day_number": 1, "activities": [{"name": "Qutub Minar", "location": "New Delhi", "duration_minutes": 90}], "meals": []},
                {"day_number": 2, "activities": [{"name": "Taj Mahal Sunrise", "location": "Agra", "start_time": "06:00 AM", "duration_minutes": 150}], "meals": []}
              ],
              "transportation": [
                {"mode": "Train", "from": "New Delhi", "to": "Agra Cantt", "departure_time": "08:10 AM", "arrival_time": "09:50 AM", "distance": "195 km", "notes": "Gatimaan Express"}
              ],
              "accommodations": [
                {"name": "Trident Agra", "location": "Fatehabad Road, Agra", "check_in": "2027-01-11", "check_out": "2027-01-12", "notes": "Deluxe room"}
              ],
              "estimated_expenses": [],
              "notes": [],
              "missing_fields": [],
              "extracted_raw_summary": "Tabular 4-day Golden Triangle schedule."
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "golden_triangle.pdf", 4)
        assertEquals(2, plan.days.size)
        assertEquals(1, plan.transportation.size)
        assertEquals("195 km", plan.transportation.first().distanceText)
        assertEquals(1, plan.accommodations.size)

        val withTransport = PdfPlanParserValidator.toItineraryRequests(plan, includeTransportationAsStops = true)
        assertEquals(3, withTransport.size)
        assertTrue(withTransport.last().title.contains("Train: New Delhi"))

        val withoutTransport = PdfPlanParserValidator.toItineraryRequests(plan, includeTransportationAsStops = false)
        assertEquals(2, withoutTransport.size)
    }

    @Test
    fun scenario4_5_flexibleMealTimingsAndInrExpenseEstimates() {
        val json = """
            {
              "is_relevant_travel_plan": true,
              "trip_name": "Goa Coastal Trip",
              "destination": "Goa",
              "currency": "INR",
              "days": [
                {
                  "day_number": 1,
                  "activities": [{"name": "Baga Beach", "location": "North Goa"}],
                  "meals": [
                    {"type": "breakfast", "location": "Resort Buffet", "time": null, "notes": "Flexible morning tiffin"},
                    {"type": "dinner", "location": "Britto's Shack", "time": null, "notes": "Flexible seafood dinner"}
                  ]
                }
              ],
              "estimated_expenses": [
                {"category": "Food", "amount": 2000, "note": "Shacks & cafes"},
                {"category": "Transportation", "amount": 3500, "note": "Scooter & airport cab"},
                {"category": "Accommodation", "amount": 5000, "note": "2 nights resort"},
                {"category": "Activities", "amount": 1500, "note": "Water sports"}
              ]
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "goa_plan.pdf", 2)
        assertEquals(Formatters.DEFAULT_CURRENCY_CODE, plan.currency)
        assertEquals(2, plan.totalMealsCount)
        assertNull(plan.days.first().meals[0].time)
        assertEquals(12000.0, plan.totalEstimatedExpensesSum, 0.01)
        assertEquals(12000.0, plan.effectiveBudgetEstimate ?: 0.0, 0.01)

        val requests = PdfPlanParserValidator.toItineraryRequests(plan)
        val breakfastReq = requests.first { it.type == ItineraryItemType.BREAKFAST.apiValue }
        assertEquals("", breakfastReq.startTime) // Flexible empty startTime preserved
    }

    @Test
    fun scenario6_7_8_scannedMissingDatesAndAmbiguousFieldsNeverInvented() {
        val json = """
            {
              "is_relevant_travel_plan": true,
              "trip_name": null,
              "destination": "Munnar",
              "start_date": null,
              "end_date": "not-a-valid-date",
              "currency": "INR",
              "days": [
                {
                  "day_number": 1,
                  "date": null,
                  "activities": [
                    {"name": "Tea Museum", "location": "", "start_time": null, "duration_minutes": null, "needs_confirmation": true}
                  ],
                  "meals": []
                }
              ],
              "missing_fields": ["Exact travel dates were blurry on scanned page 1"]
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "scanned_munnar.pdf", 1)
        assertNull(plan.tripName)
        assertNull(plan.startDate)
        assertNull(plan.endDate) // invalid date sanitized to null, never fabricated
        assertTrue(plan.days.first().activities.first().needsConfirmation)
        assertTrue(plan.missingFields.any { it.contains("Trip name", ignoreCase = true) })
        assertTrue(plan.missingFields.any { it.contains("start date", ignoreCase = true) })
        assertTrue(plan.missingFields.any { it.contains("location", ignoreCase = true) })
    }

    @Test
    fun scenario9_10_11_pdfValidationRejectsCorruptedEncryptedOversizedAndNonPdf() {
        // 9a. Non-PDF file type
        val wrongExt = PdfDocumentReader.validatePdfMetadataAndHeader(
            fileName = "itinerary.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            bytes = "%PDF-1.7\nhello".toByteArray()
        )
        assertTrue(wrongExt is PdfValidationResult.Invalid)

        // 9b. Empty / corrupted PDF missing %PDF- magic header
        val corrupted = PdfDocumentReader.validatePdfMetadataAndHeader(
            fileName = "broken.pdf",
            mimeType = "application/pdf",
            bytes = "THIS_IS_NOT_A_PDF_FILE_BYTES".toByteArray()
        )
        assertTrue(corrupted is PdfValidationResult.Invalid)
        assertTrue((corrupted as PdfValidationResult.Invalid).reason.contains("corrupted", ignoreCase = true))

        // 10. Password-protected PDF containing /Encrypt dictionary
        val encryptedPdf = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R /Encrypt 5 0 R >>\n%%EOF".toByteArray()
        val encryptedCheck = PdfDocumentReader.validatePdfMetadataAndHeader(
            fileName = "locked.pdf",
            mimeType = "application/pdf",
            bytes = encryptedPdf
        )
        assertTrue(encryptedCheck is PdfValidationResult.Invalid)
        assertTrue((encryptedCheck as PdfValidationResult.Invalid).reason.contains("password-protected", ignoreCase = true))

        // 11. Oversized PDF (> 15 MB)
        val hugeBytes = ByteArray((PdfDocumentReader.MAX_PDF_BYTES + 1024L).toInt())
        "%PDF-1.7\n".toByteArray().copyInto(hugeBytes)
        val oversizedCheck = PdfDocumentReader.validatePdfMetadataAndHeader(
            fileName = "huge_brochure.pdf",
            mimeType = "application/pdf",
            bytes = hugeBytes
        )
        assertTrue(oversizedCheck is PdfValidationResult.Invalid)
        assertTrue((oversizedCheck as PdfValidationResult.Invalid).reason.contains("15 MB", ignoreCase = true))

        // Valid minimal PDF passes metadata & header check
        val validBytes = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF".toByteArray()
        val validCheck = PdfDocumentReader.validatePdfMetadataAndHeader(
            fileName = "trip_plan.pdf",
            mimeType = "application/pdf",
            bytes = validBytes
        )
        assertTrue(validCheck is PdfValidationResult.Valid)
    }

    @Test
    fun scenario12_irrelevantPdfFlaggedProperly() {
        val json = """
            {
              "is_relevant_travel_plan": false,
              "trip_name": null,
              "destination": null,
              "days": [],
              "notes": [],
              "missing_fields": ["Document is an electricity bill, not a travel itinerary"],
              "extracted_raw_summary": "Monthly utility invoice."
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "utility_bill.pdf", 1)
        assertFalse(plan.isRelevantTravelPlan)
        assertTrue(plan.days.isEmpty())
    }

    @Test
    fun duplicateDetectionAndConflictStrategies_preventSilentOverwrites() {
        val existing = listOf(
            ItineraryItem(id = "i1", dayNumber = 1, title = "Amber Fort", location = "Jaipur"),
            ItineraryItem(id = "i2", dayNumber = 1, title = "City Palace Museum", location = "Jaipur")
        )
        val incoming = listOf(
            CreateItineraryItemRequest(1, "Amber Fort", "Morning tour", "Jaipur", "09:00 AM", 120, "place"),
            CreateItineraryItemRequest(1, "Nahargarh Fort Sunset", "Evening view", "Jaipur", "05:00 PM", 90, "place")
        )

        val duplicates = PdfPlanParserValidator.detectDuplicates(existing, incoming)
        assertEquals(1, duplicates.size)
        assertEquals("Amber Fort", duplicates.first().incomingTitle)

        val (deduped, skipped) = PdfPlanParserValidator.applyConflictStrategy(
            existing = existing,
            incoming = incoming,
            strategy = ImportConflictStrategy.MERGE_SKIP_DUPLICATES
        )
        assertEquals(1, skipped)
        assertEquals(1, deduped.size)
        assertEquals("Nahargarh Fort Sunset", deduped.first().title)

        val (keptAll, skippedNone) = PdfPlanParserValidator.applyConflictStrategy(
            existing = existing,
            incoming = incoming,
            strategy = ImportConflictStrategy.MERGE_KEEP_ALL
        )
        assertEquals(0, skippedNone)
        assertEquals(2, keptAll.size)
    }

    @Test
    fun editablePreviewMutations_supportDayEditingLogisticsNotesAndItineraryMapping() {
        val initialPlan = com.example.data.models.ExtractedTravelPlan(
            tripName = "Jaipur Draft",
            destination = "Jaipur",
            days = listOf(
                com.example.data.models.ExtractedDay(
                    dayNumber = 1,
                    activities = listOf(
                        com.example.data.models.ExtractedActivity(
                            id = "a1",
                            name = "Amber Fort",
                            needsConfirmation = true
                        )
                    ),
                    meals = listOf(
                        com.example.data.models.ExtractedMeal(id = "m1", type = "breakfast", location = "Hotel"),
                        com.example.data.models.ExtractedMeal(id = "m2", type = "lunch", location = "LMB")
                    )
                ),
                com.example.data.models.ExtractedDay(
                    dayNumber = 2,
                    activities = emptyList(),
                    meals = emptyList()
                )
            )
        )

        val updatedDays = initialPlan.days.map { d ->
            if (d.dayNumber == 1) d.copy(date = "2026-12-20") else d
        }
        assertEquals("2026-12-20", updatedDays.first().date)

        val enrichedPlan = initialPlan.copy(
            days = updatedDays,
            transportation = listOf(
                com.example.data.models.ExtractedTransport(
                    id = "t1",
                    mode = "Train",
                    from = "Delhi",
                    to = "Jaipur",
                    departureTime = "06:10 AM",
                    arrivalTime = "10:30 AM",
                    distanceText = "270 km"
                )
            ),
            accommodations = listOf(
                com.example.data.models.ExtractedAccommodation(
                    id = "s1",
                    name = "Trident Jaipur",
                    location = "Amber Road",
                    checkIn = "2026-12-20",
                    checkOut = "2026-12-22"
                )
            ),
            notes = listOf("Carry student ID", "Wear comfortable shoes")
        )
        assertEquals(1, enrichedPlan.transportation.size)
        assertEquals(1, enrichedPlan.accommodations.size)
        assertEquals(2, enrichedPlan.notes.size)

        val requests = PdfPlanParserValidator.toItineraryRequests(enrichedPlan, includeTransportationAsStops = true)
        assertEquals(4, requests.size) // 1 activity + 2 meals + 1 transport leg
    }

    @Test
    fun inlineFieldUpdates_recomputeMissingFieldsAndInrTotalsCleanly() {
        val rawMissingPlan = com.example.data.models.ExtractedTravelPlan(
            tripName = null,
            destination = null,
            startDate = null,
            endDate = null,
            days = listOf(
                com.example.data.models.ExtractedDay(
                    dayNumber = 1,
                    activities = listOf(
                        com.example.data.models.ExtractedActivity(
                            id = "a1",
                            name = "Hawa Mahal",
                            location = "",
                            startTime = null
                        ),
                        com.example.data.models.ExtractedActivity(
                            id = "a2",
                            name = "Duplicate Stop",
                            location = "Jaipur",
                            startTime = "04:00 PM"
                        )
                    )
                )
            ),
            estimatedExpenses = listOf(
                com.example.data.models.ExtractedExpenseEstimate(id = "e1", category = "Food", amount = 2500.0, note = "Thali & snacks"),
                com.example.data.models.ExtractedExpenseEstimate(id = "e2", category = "Transportation", amount = 4000.0, note = "Local cab")
            ),
            missingFields = listOf("Page 2 had faint watermark")
        )

        val initialMissing = PdfPlanParserValidator.computeMissingFields(rawMissingPlan)
        assertTrue(initialMissing.any { it.contains("Trip name", ignoreCase = true) })
        assertTrue(initialMissing.any { it.contains("location", ignoreCase = true) })
        assertTrue(initialMissing.contains("Page 2 had faint watermark"))

        // Simulate inline updates: fill trip info, update activity location/time, remove duplicate stop, update INR estimate
        val fixedPlan = rawMissingPlan.copy(
            tripName = "Jaipur Group Escape",
            destination = "Jaipur",
            startDate = "2026-12-20",
            endDate = "2026-12-22",
            days = rawMissingPlan.days.map { day ->
                day.copy(
                    activities = day.activities
                        .filterNot { it.id == "a2" }
                        .map { act ->
                            if (act.id == "a1") act.copy(location = "Badi Choupar, Jaipur", startTime = "10:00 AM") else act
                        }
                )
            },
            estimatedExpenses = rawMissingPlan.estimatedExpenses
                .filterNot { it.id == "e2" }
                .map { est -> if (est.id == "e1") est.copy(amount = 3250.0) else est },
            missingFields = initialMissing
        )

        val updatedMissing = PdfPlanParserValidator.computeMissingFields(fixedPlan)
        assertFalse(updatedMissing.any { it.contains("Trip name", ignoreCase = true) })
        assertFalse(updatedMissing.any { it.contains("location", ignoreCase = true) })
        assertFalse(updatedMissing.any { it.contains("start date", ignoreCase = true) })
        assertEquals(listOf("Page 2 had faint watermark"), updatedMissing)

        assertEquals(1, fixedPlan.totalActivitiesCount)
        assertEquals(3250.0, fixedPlan.totalEstimatedExpensesSum, 0.01)
        assertEquals(3250.0, fixedPlan.effectiveBudgetEstimate ?: 0.0, 0.01)
    }

    @Test
    fun mergeExtractedPlans_combinesBatchesAndPreservesSkippedWarnings() {
        val batch1 = com.example.data.models.ExtractedTravelPlan(
            isRelevantTravelPlan = true,
            tripName = "Kerala Grand Tour",
            destination = "Kochi & Munnar",
            startDate = "2026-12-20",
            endDate = "2026-12-24",
            days = listOf(
                com.example.data.models.ExtractedDay(
                    dayNumber = 1,
                    date = "2026-12-20",
                    activities = listOf(
                        com.example.data.models.ExtractedActivity(id = "a1", name = "Fort Kochi", location = "Kochi")
                    )
                )
            ),
            transportation = listOf(
                com.example.data.models.ExtractedTransport(
                    id = "t1",
                    mode = "Flight",
                    from = "Mumbai",
                    to = "Kochi",
                    dayNumber = 1
                )
            ),
            notes = listOf("Carry light cotton clothes")
        )
        val batch2 = com.example.data.models.ExtractedTravelPlan(
            isRelevantTravelPlan = true,
            days = listOf(
                com.example.data.models.ExtractedDay(
                    dayNumber = 1,
                    date = "2026-12-20",
                    activities = listOf(
                        com.example.data.models.ExtractedActivity(id = "a1b", name = "Chinese Fishing Nets", location = "Kochi")
                    )
                ),
                com.example.data.models.ExtractedDay(
                    dayNumber = 2,
                    date = "2026-12-21",
                    activities = listOf(
                        com.example.data.models.ExtractedActivity(id = "a2", name = "Tea Gardens", location = "Munnar")
                    )
                )
            ),
            transportation = listOf(
                com.example.data.models.ExtractedTransport(
                    id = "t2",
                    mode = "Cab",
                    from = "Kochi",
                    to = "Munnar",
                    dayNumber = 2
                )
            ),
            notes = listOf("Carry light cotton clothes", "Pack a light jacket for Munnar")
        )

        val merged = PdfPlanParserValidator.mergeExtractedPlans(
            plans = listOf(batch1, batch2),
            sourceFileName = "kerala_large.pdf",
            sourcePageCount = 18,
            skippedWarnings = listOf("Pages 13-18 were skipped because extraction failed for that batch.")
        )

        assertTrue(merged.isRelevantTravelPlan)
        assertEquals("Kerala Grand Tour", merged.tripName)
        assertEquals(2, merged.days.size)
        assertEquals(2, merged.days[0].activities.size)
        assertEquals(1, merged.days[1].activities.size)
        assertEquals(2, merged.transportation.size)
        assertEquals(2, merged.notes.size)
        assertTrue(merged.missingFields.any { it.contains("Pages 13-18 were skipped") })
    }

    @Test
    fun transportDayParsingAndResolution_usesDayNumberOrDateAndFlagsUnknown() {
        val json = """
            {
              "is_relevant_travel_plan": true,
              "trip_name": "Rajasthan Loop",
              "destination": "Jaipur - Udaipur",
              "start_date": "2027-02-01",
              "end_date": "2027-02-03",
              "days": [
                {"day_number": 1, "date": "2027-02-01", "activities": [{"name": "Amber Fort", "location": "Jaipur"}], "meals": []},
                {"day_number": 2, "date": "2027-02-02", "activities": [{"name": "City Palace", "location": "Udaipur"}], "meals": []},
                {"day_number": 3, "date": "2027-02-03", "activities": [{"name": "Lake Pichola", "location": "Udaipur"}], "meals": []}
              ],
              "transportation": [
                {"mode": "Flight", "from": "Delhi", "to": "Jaipur", "day_number": 1},
                {"mode": "Train", "from": "Jaipur", "to": "Udaipur", "date": "2027-02-02"},
                {"mode": "Cab", "from": "Udaipur", "to": "Airport"}
              ]
            }
        """.trimIndent()

        val plan = PdfPlanParserValidator.parseAndValidate(json, "rajasthan.pdf", 3)
        assertEquals(1, PdfPlanParserValidator.resolveTransportDay(plan.transportation[0], plan))
        assertEquals(2, PdfPlanParserValidator.resolveTransportDay(plan.transportation[1], plan))
        assertNull(PdfPlanParserValidator.resolveTransportDay(plan.transportation[2], plan))

        val unresolved = PdfPlanParserValidator.unresolvedTransports(plan)
        assertEquals(1, unresolved.size)
        assertEquals("Cab", unresolved.first().mode)
        assertTrue(plan.missingFields.any { it.contains("transport", ignoreCase = true) })

        val requests = PdfPlanParserValidator.toItineraryRequests(plan, includeTransportationAsStops = true)
        assertEquals(1, requests.first { it.title.contains("Flight") }.dayNumber)
        assertEquals(2, requests.first { it.title.contains("Train") }.dayNumber)
    }
}
