package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LocationTracker
import com.example.core.UserLocationInfo
import com.example.data.model.AiRecommendationResult
import com.example.data.model.Appointment
import com.example.data.model.AvailabilityFilter
import com.example.data.model.BudgetTier
import com.example.data.model.DiscoveryFilter
import com.example.data.model.HealthcareProvider
import com.example.data.model.PersistedChatMessage
import com.example.data.model.ProviderCategory
import com.example.data.model.ProviderReview
import com.example.data.model.SavedProvider
import com.example.data.model.UserProfile
import com.example.data.remote.HealthcareDiscoveryRepository
import com.example.data.repository.AiHealthcareRepository
import com.example.data.repository.FirestoreRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DiscoveryUiState {
    data object Idle : DiscoveryUiState
    data object NeedsLocation : DiscoveryUiState
    data object Loading : DiscoveryUiState
    data class Success(
        val providers: List<HealthcareProvider>,
        val activeSources: List<String>,
        val hasGooglePlacesKey: Boolean,
        val statusNote: String? = null
    ) : DiscoveryUiState
    data class Error(val message: String) : DiscoveryUiState
}

sealed interface RecommendationUiState {
    data object Idle : RecommendationUiState
    data object Loading : RecommendationUiState
    data class Success(val result: AiRecommendationResult) : RecommendationUiState
    data class Error(val message: String) : RecommendationUiState
}

sealed interface ChatStreamUiState {
    data object Idle : ChatStreamUiState
    data object Loading : ChatStreamUiState
    data class Streaming(val partialText: String) : ChatStreamUiState
    data class Error(val message: String) : ChatStreamUiState
}

sealed interface StreamUiState<out T> {
    data object Loading : StreamUiState<Nothing>
    data class Success<T>(val data: T) : StreamUiState<T>
    data class Error(val message: String) : StreamUiState<Nothing>
}

class MedCompassViewModel(
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    private val currentUserEmail: String?,
    private val firestoreRepo: FirestoreRepository,
    private val discoveryRepo: HealthcareDiscoveryRepository,
    private val aiRepo: AiHealthcareRepository,
    private val locationTracker: LocationTracker
) : ViewModel() {

    private val _userLocation = MutableStateFlow<UserLocationInfo?>(null)
    val userLocation: StateFlow<UserLocationInfo?> = _userLocation.asStateFlow()

    private val _discoveryState = MutableStateFlow<DiscoveryUiState>(DiscoveryUiState.Idle)
    val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

    private val _filter = MutableStateFlow(DiscoveryFilter())
    val filter: StateFlow<DiscoveryFilter> = _filter.asStateFlow()

    private val _selectedProviderId = MutableStateFlow<String?>(null)
    val selectedProviderId: StateFlow<String?> = _selectedProviderId.asStateFlow()

    private val _compareProviderIds = MutableStateFlow<List<String>>(emptyList())
    val compareProviderIds: StateFlow<List<String>> = _compareProviderIds.asStateFlow()

    private val _recommendationState = MutableStateFlow<RecommendationUiState>(RecommendationUiState.Idle)
    val recommendationState: StateFlow<RecommendationUiState> = _recommendationState.asStateFlow()

    private val _chatStreamState = MutableStateFlow<ChatStreamUiState>(ChatStreamUiState.Idle)
    val chatStreamState: StateFlow<ChatStreamUiState> = _chatStreamState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val hasGoogleMapsApiKey: Boolean = discoveryRepo.hasGoogleMapsApiKey()

    val userProfile: StateFlow<UserProfile?> = firestoreRepo.observeUserProfile(currentUserId)
        .catch { error ->
            unwrapFirestoreErrorOrThrow(error, "observeUserProfile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val appointmentsState: StateFlow<StreamUiState<List<Appointment>>> =
        firestoreRepo.observeAppointments(currentUserId)
            .map<List<Appointment>, StreamUiState<List<Appointment>>> { StreamUiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreErrorOrThrow(error, "observeAppointments")
                emit(StreamUiState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    val savedProvidersState: StateFlow<StreamUiState<List<SavedProvider>>> =
        firestoreRepo.observeSavedProviders(currentUserId)
            .map<List<SavedProvider>, StreamUiState<List<SavedProvider>>> { StreamUiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreErrorOrThrow(error, "observeSavedProviders")
                emit(StreamUiState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    val chatMessagesState: StateFlow<StreamUiState<List<PersistedChatMessage>>> =
        firestoreRepo.observeChatMessages(currentUserId)
            .map<List<PersistedChatMessage>, StreamUiState<List<PersistedChatMessage>>> { StreamUiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreErrorOrThrow(error, "observeChatMessages")
                emit(StreamUiState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    @Suppress("OPT_IN_USAGE")
    val selectedProviderReviews: StateFlow<StreamUiState<List<ProviderReview>>> =
        _selectedProviderId.flatMapLatest { providerId ->
            if (providerId.isNullOrBlank()) {
                flowOf(StreamUiState.Success(emptyList()))
            } else {
                firestoreRepo.observeProviderReviews(providerId)
                    .map<List<ProviderReview>, StreamUiState<List<ProviderReview>>> { StreamUiState.Success(it) }
                    .catch { error ->
                        val msg = unwrapFirestoreErrorOrThrow(error, "observeProviderReviews")
                        emit(StreamUiState.Error(msg))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Success(emptyList()))

    val filteredProviders: StateFlow<List<HealthcareProvider>> = combine(
        _discoveryState,
        _filter
    ) { state, currentFilter ->
        val raw = (state as? DiscoveryUiState.Success)?.providers.orEmpty()
        applyFilters(raw, currentFilter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allProviders: StateFlow<List<HealthcareProvider>> = _discoveryState
        .map { (it as? DiscoveryUiState.Success)?.providers.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val availableSpecializations: StateFlow<List<String>> = allProviders
        .map { list ->
            val dynamic = list.flatMap { it.specializations }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
            listOf("All") + dynamic
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), listOf("All"))

    init {
        viewModelScope.launch {
            firestoreRepo.ensureAndSaveUserProfile(
                displayName = currentUserDisplayName,
                email = currentUserEmail,
                preferredSpecialty = null,
                maxDistanceKm = 15,
                budgetTier = BudgetTier.ANY
            )
        }
        if (locationTracker.hasLocationPermission()) {
            refreshWithCurrentLocation()
        } else {
            _discoveryState.value = DiscoveryUiState.NeedsLocation
        }
    }

    private fun unwrapFirestoreErrorOrThrow(error: Throwable, tag: String): String {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w(TAG, "$tag failed", root)
        return root.message ?: "Unable to sync data with Firestore."
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun refreshWithCurrentLocation() {
        viewModelScope.launch {
            _discoveryState.value = DiscoveryUiState.Loading
            val loc = locationTracker.getCurrentLocation()
            if (loc == null) {
                _discoveryState.value = DiscoveryUiState.NeedsLocation
                return@launch
            }
            _userLocation.value = loc
            discoverAtLocation(loc, _filter.value.maxDistanceKm, _filter.value.searchQuery)
        }
    }

    fun searchByCityOrAddress(locationQuery: String) {
        if (locationQuery.isBlank()) return
        viewModelScope.launch {
            _discoveryState.value = DiscoveryUiState.Loading
            val geocoded = locationTracker.geocodeQuery(locationQuery.trim())
            if (geocoded == null) {
                _discoveryState.value = DiscoveryUiState.Error(
                    "Could not find location \"$locationQuery\". Try a city name or enable GPS."
                )
                return@launch
            }
            _userLocation.value = geocoded
            discoverAtLocation(geocoded, _filter.value.maxDistanceKm, _filter.value.searchQuery)
        }
    }

    fun refreshDiscovery() {
        val loc = _userLocation.value
        if (loc != null) {
            viewModelScope.launch {
                _discoveryState.value = DiscoveryUiState.Loading
                discoverAtLocation(loc, _filter.value.maxDistanceKm, _filter.value.searchQuery)
            }
        } else if (locationTracker.hasLocationPermission()) {
            refreshWithCurrentLocation()
        } else {
            _discoveryState.value = DiscoveryUiState.NeedsLocation
        }
    }

    private suspend fun discoverAtLocation(
        loc: UserLocationInfo,
        radiusKm: Float,
        query: String
    ) {
        try {
            val result = discoveryRepo.discoverNearby(
                location = loc,
                radiusKm = radiusKm,
                searchQuery = query.takeIf { it.isNotBlank() }
            )
            _discoveryState.value = DiscoveryUiState.Success(
                providers = result.providers,
                activeSources = result.activeSources,
                hasGooglePlacesKey = result.hasGooglePlacesKey,
                statusNote = result.statusNote
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Discovery failed", e)
            _discoveryState.value = DiscoveryUiState.Error(
                e.localizedMessage ?: "Failed to discover nearby medical facilities."
            )
        }
    }

    fun updateFilter(transform: (DiscoveryFilter) -> DiscoveryFilter) {
        val oldRadius = _filter.value.maxDistanceKm
        val updated = transform(_filter.value)
        _filter.value = updated
        if (updated.maxDistanceKm > oldRadius && _userLocation.value != null) {
            refreshDiscovery()
        }
    }

    fun resetFilters() {
        _filter.value = DiscoveryFilter()
    }

    fun selectProvider(providerId: String?) {
        _selectedProviderId.value = providerId
    }

    fun toggleCompareProvider(providerId: String) {
        val current = _compareProviderIds.value
        _compareProviderIds.value = when {
            providerId in current -> current - providerId
            current.size >= 3 -> current.drop(1) + providerId
            else -> current + providerId
        }
    }

    fun clearComparison() {
        _compareProviderIds.value = emptyList()
    }

    fun toggleSaveProvider(provider: HealthcareProvider, currentlySaved: Boolean) {
        viewModelScope.launch {
            val res = firestoreRepo.toggleSaveProvider(provider, currentlySaved)
            res.onSuccess { nowSaved ->
                _snackbarMessage.value = if (nowSaved) {
                    "Saved ${provider.name} to bookmarks"
                } else {
                    "Removed ${provider.name} from bookmarks"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update bookmark"
            }
        }
    }

    fun bookAppointment(
        provider: HealthcareProvider,
        doctorName: String?,
        specialization: String,
        preferredDate: String,
        preferredTimeWindow: String,
        visitType: String,
        reason: String,
        onBooked: () -> Unit
    ) {
        viewModelScope.launch {
            val res = firestoreRepo.createAppointment(
                provider = provider,
                doctorName = doctorName,
                specialization = specialization,
                preferredDate = preferredDate,
                preferredTimeWindow = preferredTimeWindow,
                visitType = visitType,
                reason = reason
            )
            res.onSuccess {
                _snackbarMessage.value = "Appointment request sent for ${provider.name}"
                onBooked()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to submit appointment request"
            }
        }
    }

    fun cancelAppointment(appointmentId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.cancelAppointment(appointmentId)
            res.onSuccess {
                _snackbarMessage.value = "Appointment cancelled"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Unable to cancel appointment"
            }
        }
    }

    fun submitReview(
        provider: HealthcareProvider,
        rating: Int,
        comment: String,
        visitType: String,
        onSubmitted: () -> Unit
    ) {
        viewModelScope.launch {
            val res = firestoreRepo.submitProviderReview(
                provider = provider,
                authorName = currentUserDisplayName,
                rating = rating,
                comment = comment,
                visitType = visitType
            )
            res.onSuccess {
                _snackbarMessage.value = "Thank you! Your review was published."
                onSubmitted()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to post review"
            }
        }
    }

    fun saveUserPreferences(preferredSpecialty: String, maxDistanceKm: Int, budgetTier: BudgetTier) {
        viewModelScope.launch {
            firestoreRepo.ensureAndSaveUserProfile(
                displayName = currentUserDisplayName,
                email = currentUserEmail,
                preferredSpecialty = preferredSpecialty,
                maxDistanceKm = maxDistanceKm,
                budgetTier = budgetTier
            ).onSuccess {
                _snackbarMessage.value = "Care preferences saved"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save preferences"
            }
        }
    }

    fun runAiRecommendation(userNeeds: String) {
        val providers = allProviders.value
        if (providers.isEmpty()) {
            _recommendationState.value = RecommendationUiState.Error(
                "Discover nearby hospitals or clinics first so Gemini can rank real local providers."
            )
            return
        }
        viewModelScope.launch {
            _recommendationState.value = RecommendationUiState.Loading
            try {
                val f = _filter.value
                val result = aiRepo.recommendProviders(
                    userNeeds = userNeeds,
                    preferredSpecialty = f.specialization,
                    budgetTier = f.budgetTier,
                    maxDistanceKm = f.maxDistanceKm,
                    candidates = providers
                )
                _recommendationState.value = RecommendationUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI recommendation timed out", e)
                _recommendationState.value = RecommendationUiState.Error(
                    "AI recommendation timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI recommendation failed", e)
                _recommendationState.value = RecommendationUiState.Error(
                    e.localizedMessage ?: "Failed to generate AI recommendation."
                )
            }
        }
    }

    fun sendChatMessage(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isBlank()) return

        val currentHistory = (chatMessagesState.value as? StreamUiState.Success)?.data.orEmpty()
        val nearby = allProviders.value
        val locLabel = _userLocation.value?.label ?: "Current Area"

        viewModelScope.launch {
            _chatStreamState.value = ChatStreamUiState.Loading
            val saveUserRes = firestoreRepo.saveChatMessage(role = "USER", text = trimmed)
            if (saveUserRes.isFailure) {
                _chatStreamState.value = ChatStreamUiState.Error(
                    saveUserRes.exceptionOrNull()?.localizedMessage ?: "Failed to save message."
                )
                return@launch
            }

            try {
                val reply = aiRepo.streamChatReply(
                    historyMessages = currentHistory,
                    userMessage = trimmed,
                    nearbyProviders = nearby,
                    locationLabel = locLabel,
                    onPartialText = { partial ->
                        _chatStreamState.value = ChatStreamUiState.Streaming(partial)
                    }
                )
                val mentionedFacilities = nearby
                    .filter { reply.contains(it.name, ignoreCase = true) }
                    .map { it.name }
                    .take(5)

                firestoreRepo.saveChatMessage(
                    role = "MODEL",
                    text = reply,
                    recommendedFacilityNames = mentionedFacilities
                )
                _chatStreamState.value = ChatStreamUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _chatStreamState.value = ChatStreamUiState.Error("Care Navigator timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _chatStreamState.value = ChatStreamUiState.Error(
                    e.localizedMessage ?: "Failed to reach Gemini Care Navigator."
                )
            }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            firestoreRepo.clearChatHistory()
                .onSuccess { _snackbarMessage.value = "Chat history cleared" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not clear chat" }
        }
    }

    private fun applyFilters(
        providers: List<HealthcareProvider>,
        f: DiscoveryFilter
    ): List<HealthcareProvider> {
        val q = f.searchQuery.trim()
        return providers.filter { p ->
            val matchesQuery = q.isBlank() ||
                p.name.contains(q, ignoreCase = true) ||
                p.address.contains(q, ignoreCase = true) ||
                p.specializations.any { it.contains(q, ignoreCase = true) } ||
                (p.npiNumber?.contains(q, ignoreCase = true) == true)

            val matchesCategory = f.category == null || p.category == f.category

            val matchesSpec = f.specialization == "All" ||
                p.specializations.any { it.contains(f.specialization, ignoreCase = true) }

            val matchesDistance = p.distanceKm <= f.maxDistanceKm

            val matchesBudget = f.budgetTier == BudgetTier.ANY ||
                p.budgetTierMatch == f.budgetTier

            val matchesRating = f.minRating <= 0f ||
                (p.rating != null && p.rating >= f.minRating)

            val matchesExperience = f.minExperienceYears <= 0 ||
                (p.experienceYears != null && p.experienceYears >= f.minExperienceYears)

            val matchesAvailability = when (f.availability) {
                AvailabilityFilter.ALL -> true
                AvailabilityFilter.OPEN_NOW -> p.openNow == true
                AvailabilityFilter.EMERGENCY_24_7 -> p.emergencyService == true
            }

            matchesQuery && matchesCategory && matchesSpec &&
                matchesDistance && matchesBudget && matchesRating &&
                matchesExperience && matchesAvailability
        }
    }

    private companion object {
        const val TAG = "MedCompassVM"
    }
}
