package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FirebaseTravelRepository
import com.example.data.firebase.FirestoreWriteHelper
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

/**
 * Lives in MainActivity's ViewModelStore so the active login session's ViewModels
 * survive screen rotation, while being completely cleared on sign-out so signing
 * back in to the same UID never shows stale state.
 */
internal class SessionViewModelStore : ViewModel() {
    private var currentUid: String? = null
    private var store: ViewModelStore = ViewModelStore()
    var sessionEpoch: Int = 0
        private set

    fun storeFor(uid: String): ViewModelStore {
        if (currentUid != uid) {
            store.clear()
            store = ViewModelStore()
            currentUid = uid
            sessionEpoch += 1
        }
        return store
    }

    fun clear() {
        if (currentUid != null) {
            store.clear()
            store = ViewModelStore()
            currentUid = null
            sessionEpoch += 1
        }
    }

    override fun onCleared() {
        store.clear()
        super.onCleared()
    }
}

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
                val sessionHolder: SessionViewModelStore = viewModel(
                    factory = remember {
                        viewModelFactory {
                            initializer { SessionViewModelStore() }
                        }
                    }
                )

                val authStateFlow = remember { Firebase.auth.authStateFlow() }
                val currentUser by authStateFlow.collectAsStateWithLifecycle(
                    initialValue = Firebase.auth.currentUser
                )

                val user = currentUser
                if (user == null) {
                    SideEffect { sessionHolder.clear() }
                    // Signed-out gate: zero feature ViewModels or Firestore listeners instantiated
                    AuthScreen()
                } else {
                    val sessionStore = remember(user.uid, sessionHolder) {
                        sessionHolder.storeFor(user.uid)
                    }
                    val sessionOwner = remember(sessionStore) {
                        object : ViewModelStoreOwner {
                            override val viewModelStore: ViewModelStore = sessionStore
                        }
                    }
                    val sessionEpoch = sessionHolder.sessionEpoch

                    // Scope all ViewModels and Firestore listeners to the current login session
                    key(user.uid, sessionEpoch) {
                        CompositionLocalProvider(LocalViewModelStoreOwner provides sessionOwner) {
                            val db = remember(user.uid, sessionEpoch) {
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
                            val repository = remember(user.uid, sessionEpoch, db) {
                                FirebaseTravelRepository(db = db, auth = Firebase.auth)
                            }
                            val preferencesManager = remember(appContext) {
                                PreferencesManager(appContext)
                            }
                            val networkMonitor = remember(appContext) {
                                NetworkMonitor(appContext)
                            }
                            SideEffect {
                                FirestoreWriteHelper.isOnlineProvider = { networkMonitor.isOnline.value }
                            }
                            val weatherService = remember(appContext) { WeatherService(appContext) }

                            val factory = remember(
                                user.uid,
                                sessionEpoch,
                                repository,
                                preferencesManager,
                                networkMonitor,
                                weatherService
                            ) {
                                viewModelFactory {
                                    initializer {
                                        DashboardViewModel(
                                            repository = repository,
                                            networkMonitor = networkMonitor,
                                            notificationPrefsFlow = preferencesManager.notificationPreferencesFlow,
                                            weatherService = weatherService
                                        )
                                    }
                                    initializer { GroupDetailViewModel(repository, weatherService, networkMonitor) }
                                    initializer {
                                        NotificationsViewModel(
                                            repository = repository,
                                            notificationPrefsFlow = preferencesManager.notificationPreferencesFlow
                                        )
                                    }
                                    initializer { ProfileViewModel(repository, preferencesManager) }
                                    initializer { PdfImportViewModel(repository = repository, weatherService = weatherService) }
                                }
                            }

                            val dashboardViewModel: DashboardViewModel = viewModel(
                                key = "dashboard",
                                factory = factory
                            )
                            val groupDetailViewModel: GroupDetailViewModel = viewModel(
                                key = "group_detail",
                                factory = factory
                            )
                            val notificationsViewModel: NotificationsViewModel = viewModel(
                                key = "notifications",
                                factory = factory
                            )
                            val profileViewModel: ProfileViewModel = viewModel(
                                key = "profile",
                                factory = factory
                            )
                            val pdfImportViewModel: PdfImportViewModel = viewModel(
                                key = "pdf_import",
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
                                        sessionHolder.clear()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
