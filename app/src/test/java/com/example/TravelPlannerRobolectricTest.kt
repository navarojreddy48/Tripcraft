package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.models.TravelGroup
import com.example.data.models.UserProfile
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.groups.GroupDetailsScreen
import com.example.ui.theme.TravelPlannerTheme
import com.example.utils.ValidationUtils
import com.example.viewmodel.DashboardUiState
import com.example.viewmodel.GroupDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TravelPlannerRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appNameMatchesTravelPlanner() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Travel Planner", context.getString(R.string.app_name))
    }

    @Test
    fun serverUrlValidation_enforcesHttpsInProductionAndAllowsLocalInDebug() {
        assertTrue(ValidationUtils.isValidServerUrl("https://api.travelplanner.app/api/", allowLocalDebugHttp = false))
        assertFalse(ValidationUtils.isValidServerUrl("http://api.travelplanner.app/api/", allowLocalDebugHttp = false))
        assertTrue(ValidationUtils.isValidServerUrl("http://10.0.2.2:5000/api/", allowLocalDebugHttp = true))
        assertFalse(ValidationUtils.isValidServerUrl("http://10.0.2.2:5000/api/", allowLocalDebugHttp = false))
    }

    @Test
    fun authScreen_rendersGoogleSignInButton() {
        composeTestRule.setContent {
            TravelPlannerTheme {
                AuthScreen()
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_showsEmptyStateWhenUserHasNoGroups() {
        composeTestRule.setContent {
            TravelPlannerTheme {
                DashboardScreen(
                    user = UserProfile(id = "u1", name = "Alex Rivera", email = "alex@example.com"),
                    uiState = DashboardUiState(isLoading = false, groups = emptyList()),
                    onRefresh = {},
                    onCreateGroup = { _, _, _, _, _, _, _, _, _ -> },
                    onJoinGroup = { _, _, _ -> },
                    onOpenGroup = {},
                    onNavigateToGroups = {},
                    onNavigateToExpenses = {},
                    onNavigateToItinerary = {},
                    onNavigateToNotifications = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Alex Rivera").assertIsDisplayed()
        composeTestRule.onNodeWithText("No travel groups yet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_create_group").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_join_group").assertIsDisplayed()
    }

    @Test
    fun groupDetailsScreen_switchesTabsAndShowsAdminItineraryControls() {
        val group = TravelGroup(
            id = "g1",
            name = "Kyoto Trip",
            destination = "Kyoto, Japan",
            startDate = "2026-11-10",
            endDate = "2026-11-16",
            currentUserRole = "admin",
            inviteCode = "KYOTO26"
        )

        composeTestRule.setContent {
            TravelPlannerTheme {
                GroupDetailsScreen(
                    groupId = "g1",
                    initialTabName = "OVERVIEW",
                    currentUserId = "u1",
                    uiState = GroupDetailUiState(groupId = "g1", isLoading = false, group = group),
                    actions = com.example.ui.screens.groups.GroupDetailActions(
                        onLoadGroup = {},
                        onRefresh = {},
                        onSetTripCompleted = {},
                        onSaveBudget = { _, _, _, _ -> },
                        onUpdateMemberRole = { _, _ -> },
                        onRemoveMember = {},
                        onToggleAutoApprove = {},
                        onAddExpense = { _, _, _, _, _, _, _, _, _, _ -> },
                        onApproveExpense = {},
                        onRejectExpense = { _, _, _, _ -> },
                        onOpenReceipt = {},
                        onDismissReceipt = {},
                        onReplaceReceipt = { _, _ -> },
                        onRemoveReceipt = {},
                        onOpenComments = {},
                        onCloseComments = {},
                        onAddComment = { _, _, _, _ -> },
                        onEditComment = { _, _, _ -> },
                        onDeleteComment = { _, _ -> },
                        onCreateSettlement = { _, _, _, _, _, _ -> },
                        onConfirmSettlement = {},
                        onRefreshWeather = {},
                        onSearchPlaces = { _, _ -> },
                        onAddItineraryItem = { _, _, _, _, _, _, _, _, _, _, _ -> },
                        onUpdateItineraryItem = { _, _, _, _ -> },
                        onUpdateItineraryStatus = { _, _ -> },
                        onReorderItineraryItem = { _, _, _ -> },
                        onCreateAnnouncement = { _, _, _, _, _, _ -> },
                        onUpdateAnnouncement = { _, _, _, _, _, _, _ -> },
                        onDeleteAnnouncement = {},
                        onMarkAnnouncementRead = {},
                        onCreateTask = { _, _, _, _, _, _, _, _ -> },
                        onUpdateTaskStatus = { _, _ -> },
                        onDeleteTask = {},
                        onAddEmergencyContact = { _, _, _, _, _, _, _ -> },
                        onUpdateEmergencyContact = { _, _, _, _, _, _, _, _ -> },
                        onDeleteEmergencyContact = {},
                        onStartMovement = {},
                        onEndMovement = { _, _ -> },
                        onStartChatPolling = {},
                        onStopChatPolling = {},
                        onSendChatMessage = {},
                        onCreatePoll = { _, _, _, _, _, _, _ -> },
                        onCastVote = { _, _ -> },
                        onClosePoll = {}
                    )
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("KYOTO26").assertIsDisplayed()
        composeTestRule.onNodeWithTag("group_tab_itinerary").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("itinerary_add_place_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("itinerary_add_meal_button").assertIsDisplayed()
    }
}
