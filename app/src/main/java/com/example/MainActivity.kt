package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FirebaseTravelRepository
import com.example.data.local.PreferencesManager
import com.example.data.remote.WeatherService
import com.example.ui.navigation.TravelPlannerAuthenticatedApp
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.auth.GoogleSignInHelper
import com.example.ui.screens.auth.authStateFlow
import com.example.ui.theme.TravelPlannerTheme
import com.example.utils.NetworkMonitor
import com.example.utils.configureAppCheck
import com.example.viewmodel.DashboardViewModel
import com.example.viewmodel.GroupDetailViewModel
import com.example.viewmodel.NotificationsViewModel
import com.example.viewmodel.PdfImportViewModel
import com.example.viewmodel.ProfileViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        // Strict light status & navigation bar styling for the premium light theme
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            TravelPlannerTheme {
                val context = LocalContext.current
                val appContext = context.applicationContext
                val scope = rememberCoroutineScope()

                val authStateFlow = remember { Firebase.auth.authStateFlow() }
                val currentUser by authStateFlow.collectAsStateWithLifecycle(
                    initialValue = Firebase.auth.currentUser
                )

                val user = currentUser
                if (user == null) {
                    // Signed-out gate: zero feature ViewModels or Firestore listeners instantiated
                    AuthScreen()
                } else {
                    // Scope all ViewModels and Firestore listeners to the authenticated user's UID
                    key(user.uid) {
                        val db = remember(user.uid) {
                            FirebaseFirestore.getInstance(
                                appContext.getString(R.string.firestore_database_id)
                            ).also { instance ->
                                // Enable persistent 100 MB offline disk cache for offline travel access
                                runCatching {
                                    val cache = PersistentCacheSettings.newBuilder()
                                        .setSizeBytes(100L * 1024L * 1024L)
                                        .build()
                                    instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                                        .setLocalCacheSettings(cache)
                                        .build()
                                }
                            }
                        }
                        val repository = remember(user.uid, db) {
                            FirebaseTravelRepository(db = db, auth = Firebase.auth)
                        }
                        val preferencesManager = remember(appContext) {
                            PreferencesManager(appContext)
                        }
                        val networkMonitor = remember(appContext) {
                            NetworkMonitor(appContext)
                        }
                        val weatherService = remember { WeatherService() }

                        val factory = remember(user.uid, repository, preferencesManager, networkMonitor, weatherService) {
                            viewModelFactory {
                                initializer { DashboardViewModel(repository, networkMonitor) }
                                initializer { GroupDetailViewModel(repository, weatherService, networkMonitor) }
                                initializer { NotificationsViewModel(repository) }
                                initializer { ProfileViewModel(repository, preferencesManager) }
                                initializer { PdfImportViewModel(repository = repository, weatherService = weatherService) }
                            }
                        }

                        val dashboardViewModel: DashboardViewModel = viewModel(
                            key = "dashboard_${user.uid}",
                            factory = factory
                        )
                        val groupDetailViewModel: GroupDetailViewModel = viewModel(
                            key = "group_detail_${user.uid}",
                            factory = factory
                        )
                        val notificationsViewModel: NotificationsViewModel = viewModel(
                            key = "notifications_${user.uid}",
                            factory = factory
                        )
                        val profileViewModel: ProfileViewModel = viewModel(
                            key = "profile_${user.uid}",
                            factory = factory
                        )
                        val pdfImportViewModel: PdfImportViewModel = viewModel(
                            key = "pdf_import_${user.uid}",
                            factory = factory
                        )

                        TravelPlannerAuthenticatedApp(
                            dashboardViewModel = dashboardViewModel,
                            groupDetailViewModel = groupDetailViewModel,
                            notificationsViewModel = notificationsViewModel,
                            profileViewModel = profileViewModel,
                            pdfImportViewModel = pdfImportViewModel,
                            onSignOut = {
                                scope.launch {
                                    GoogleSignInHelper.signOut(appContext)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
