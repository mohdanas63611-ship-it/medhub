package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.LocationTracker
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.model.HealthcareProvider
import com.example.data.remote.HealthcareDiscoveryRepository
import com.example.data.repository.AiHealthcareRepository
import com.example.data.repository.FirestoreRepository
import com.example.ui.screens.AiCareScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingsAndProfileScreen
import com.example.ui.screens.ComparisonScreenDialog
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MapExploreScreen
import com.example.ui.screens.ProviderDetailScreen
import com.example.ui.theme.MedCompassTheme
import com.example.ui.viewmodel.MedCompassViewModel
import com.example.ui.viewmodel.StreamUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before Compose or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display
        enableEdgeToEdge()

        setContent {
            MedCompassTheme {
                AppContent()
            }
        }
    }
}

private enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DISCOVER("discover", R.string.nav_discover, Icons.Filled.LocalHospital, Icons.Outlined.LocalHospital),
    MAP("map", R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map),
    AI_CARE("ai_care", R.string.nav_ai_guide, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    BOOKINGS("bookings", R.string.nav_bookings, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth)
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            MedCompassMainShell(
                currentUserId = user.uid,
                displayName = user.displayName ?: "Patient",
                email = user.email,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedCompassMainShell(
    currentUserId: String,
    displayName: String,
    email: String?,
    onSignOut: () -> Unit
) {
    val viewModel: MedCompassViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MedCompassViewModel(
                    currentUserId = currentUserId,
                    currentUserDisplayName = displayName,
                    currentUserEmail = email,
                    firestoreRepo = FirestoreRepository(db),
                    discoveryRepo = HealthcareDiscoveryRepository(),
                    aiRepo = AiHealthcareRepository(),
                    locationTracker = LocationTracker(app)
                )
            }
        }
    )

    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val filteredProviders by viewModel.filteredProviders.collectAsStateWithLifecycle()
    val allProviders by viewModel.allProviders.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val specializations by viewModel.availableSpecializations.collectAsStateWithLifecycle()
    val compareIds by viewModel.compareProviderIds.collectAsStateWithLifecycle()
    val savedProvidersState by viewModel.savedProvidersState.collectAsStateWithLifecycle()
    val appointmentsState by viewModel.appointmentsState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val recommendationState by viewModel.recommendationState.collectAsStateWithLifecycle()
    val chatMessagesState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val chatStreamState by viewModel.chatStreamState.collectAsStateWithLifecycle()
    val selectedProviderReviews by viewModel.selectedProviderReviews.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val savedIds = remember(savedProvidersState) {
        (savedProvidersState as? StreamUiState.Success)?.data
            ?.map { it.providerId.ifBlank { it.id } }
            ?.toSet()
            ?: emptySet()
    }

    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var activeDetailProvider by remember { mutableStateOf<HealthcareProvider?>(null) }
    var showCompareDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val detail = activeDetailProvider
    if (detail != null) {
        ProviderDetailScreen(
            provider = detail,
            isSaved = detail.id in savedIds,
            communityReviewsState = selectedProviderReviews,
            onBack = {
                activeDetailProvider = null
                viewModel.selectProvider(null)
            },
            onToggleSave = {
                viewModel.toggleSaveProvider(detail, detail.id in savedIds)
            },
            onBookAppointment = { doctorName, spec, date, timeWindow, visitType, reason ->
                viewModel.bookAppointment(
                    provider = detail,
                    doctorName = doctorName,
                    specialization = spec,
                    preferredDate = date,
                    preferredTimeWindow = timeWindow,
                    visitType = visitType,
                    reason = reason,
                    onBooked = {
                        activeDetailProvider = null
                        viewModel.selectProvider(null)
                        activeTabIndex = TopDestination.BOOKINGS.ordinal
                    }
                )
            },
            onSubmitReview = { rating, comment, visitType ->
                viewModel.submitReview(
                    provider = detail,
                    rating = rating,
                    comment = comment,
                    visitType = visitType,
                    onSubmitted = {}
                )
            }
        )
        return
    }

    if (showCompareDialog) {
        val compareList = allProviders.filter { it.id in compareIds }
        ComparisonScreenDialog(
            providers = compareList,
            onDismiss = { showCompareDialog = false },
            onSelectProvider = { chosen ->
                showCompareDialog = false
                viewModel.selectProvider(chosen.id)
                activeDetailProvider = chosen
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 600.dp
        val destinations = TopDestination.entries

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar {
                        destinations.forEachIndexed { index, dest ->
                            val selected = activeTabIndex == index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTabIndex = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedScreen) {
                    NavigationRail {
                        destinations.forEachIndexed { index, dest ->
                            val selected = activeTabIndex == index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTabIndex = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (destinations[activeTabIndex]) {
                        TopDestination.DISCOVER -> DiscoverScreen(
                            discoveryState = discoveryState,
                            filteredProviders = filteredProviders,
                            userLocation = userLocation,
                            filter = filter,
                            specializations = specializations,
                            savedProviderIds = savedIds,
                            compareProviderIds = compareIds,
                            onRequestLocationRefresh = viewModel::refreshWithCurrentLocation,
                            onSearchCity = viewModel::searchByCityOrAddress,
                            onUpdateFilter = viewModel::updateFilter,
                            onResetFilters = viewModel::resetFilters,
                            onSelectProvider = { p ->
                                viewModel.selectProvider(p.id)
                                activeDetailProvider = p
                            },
                            onToggleSave = viewModel::toggleSaveProvider,
                            onToggleCompare = viewModel::toggleCompareProvider,
                            onOpenCompareSheet = { showCompareDialog = true },
                            onClearComparison = viewModel::clearComparison
                        )

                        TopDestination.MAP -> MapExploreScreen(
                            providers = filteredProviders,
                            userLocation = userLocation,
                            hasGoogleMapsApiKey = viewModel.hasGoogleMapsApiKey,
                            onRefreshLocation = viewModel::refreshWithCurrentLocation,
                            onSelectProvider = { p ->
                                viewModel.selectProvider(p.id)
                                activeDetailProvider = p
                            }
                        )

                        TopDestination.AI_CARE -> AiCareScreen(
                            providers = allProviders,
                            recommendationState = recommendationState,
                            chatMessagesState = chatMessagesState,
                            chatStreamState = chatStreamState,
                            onRunRecommendation = viewModel::runAiRecommendation,
                            onSendChat = viewModel::sendChatMessage,
                            onClearChat = viewModel::clearChatHistory,
                            onOpenProviderById = { id ->
                                val found = allProviders.firstOrNull { it.id == id }
                                if (found != null) {
                                    viewModel.selectProvider(found.id)
                                    activeDetailProvider = found
                                } else {
                                    viewModel.showMessage("Provider not currently in discovered list.")
                                }
                            }
                        )

                        TopDestination.BOOKINGS -> BookingsAndProfileScreen(
                            userDisplayName = displayName,
                            userEmail = email,
                            userProfile = userProfile,
                            appointmentsState = appointmentsState,
                            savedProvidersState = savedProvidersState,
                            onCancelAppointment = viewModel::cancelAppointment,
                            onOpenSavedProvider = { p ->
                                viewModel.selectProvider(p.id)
                                activeDetailProvider = p
                            },
                            onSavePreferences = viewModel::saveUserPreferences,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
