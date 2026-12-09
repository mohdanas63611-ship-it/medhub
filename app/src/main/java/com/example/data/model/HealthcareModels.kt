package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProviderCategory(val label: String) {
    HOSPITAL("Hospital"),
    CLINIC("Clinic"),
    DOCTOR("Doctor")
}

enum class BudgetTier(val label: String) {
    ANY("Any Budget"),
    LOW("Budget-Friendly"),
    MODERATE("Moderate"),
    PREMIUM("Premium")
}

data class FacilityReview(
    val authorName: String,
    val rating: Double,
    val relativeTime: String,
    val text: String,
    val source: String
)

data class HealthcareProvider(
    val id: String,
    val name: String,
    val category: ProviderCategory,
    val address: String,
    val phone: String? = null,
    val website: String? = null,
    val googleMapsUri: String? = null,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val specializations: List<String> = emptyList(),
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val openNow: Boolean? = null,
    val openingHoursText: List<String> = emptyList(),
    val priceLevelLabel: String? = null,
    val budgetTierMatch: BudgetTier? = null,
    val consultationFeeNote: String? = null,
    val experienceYears: Int? = null,
    val npiNumber: String? = null,
    val emergencyService: Boolean? = null,
    val wheelchairAccessible: Boolean? = null,
    val reviews: List<FacilityReview> = emptyList(),
    val dataSource: String
)

enum class AvailabilityFilter(val label: String) {
    ALL("All"),
    OPEN_NOW("Open Now"),
    EMERGENCY_24_7("24/7 / Emergency")
}

data class DiscoveryFilter(
    val searchQuery: String = "",
    val category: ProviderCategory? = null,
    val specialization: String = "All",
    val maxDistanceKm: Float = 15f,
    val budgetTier: BudgetTier = BudgetTier.ANY,
    val minRating: Float = 0f,
    val minExperienceYears: Int = 0,
    val availability: AvailabilityFilter = AvailabilityFilter.ALL
)

// --- Firestore Models (1:1 parity with firestore.rules) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val preferredSpecialty: String? = null,
    val maxDistanceKm: Long = 15L,
    val budgetTier: String = "ANY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Appointment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val facilityId: String = "",
    val facilityName: String = "",
    val facilityAddress: String = "",
    val facilityPhone: String? = null,
    val doctorName: String? = null,
    val specialization: String = "",
    val preferredDate: String = "",
    val preferredTimeWindow: String = "",
    val visitType: String = "IN_PERSON",
    val reason: String = "",
    val status: String = "REQUESTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedProvider(
    @DocumentId val id: String = "",
    val userId: String = "",
    val providerId: String = "",
    val name: String = "",
    val category: String = "HOSPITAL",
    val address: String = "",
    val phone: String? = null,
    val specialization: String = "",
    val rating: Double? = null,
    val reviewCount: Long? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val source: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProviderReview(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    val visitType: String = "IN_PERSON",
    val publicListing: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PersistedChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val text: String = "",
    val recommendedFacilityNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- Gemini Structured AI Recommendation Models ---

data class RecommendedProviderMatch(
    val providerId: String,
    val providerName: String,
    val matchScore: Int,
    val whyMatched: String,
    val cautionOrNote: String
)

data class AiRecommendationResult(
    val topSummary: String,
    val urgencyNotice: String,
    val matches: List<RecommendedProviderMatch>,
    val suggestedQuestions: List<String>
)
