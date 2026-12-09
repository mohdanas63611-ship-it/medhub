package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.Appointment
import com.example.data.model.BudgetTier
import com.example.data.model.HealthcareProvider
import com.example.data.model.PersistedChatMessage
import com.example.data.model.ProviderReview
import com.example.data.model.SavedProvider
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(160).ifBlank { "item" }

    // --- User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureAndSaveUserProfile(
        displayName: String,
        email: String?,
        preferredSpecialty: String?,
        maxDistanceKm: Int,
        budgetTier: BudgetTier
    ): Result<Unit> {
        val currentUid = auth.currentUser?.uid
        var docPath = "users/${currentUid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = displayName.trim().ifBlank { "Patient" }.take(80)
            val safeSpec = preferredSpecialty?.trim()?.take(80)?.takeIf { it.isNotBlank() }
            val safeEmail = email?.trim()?.take(120)?.takeIf { it.isNotBlank() }
            val clampedDist = maxDistanceKm.coerceIn(1, 100)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredSpecialty" to safeSpec,
                    "maxDistanceKm" to clampedDist,
                    "budgetTier" to budgetTier.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredSpecialty" to safeSpec,
                    "maxDistanceKm" to clampedDist,
                    "budgetTier" to budgetTier.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Appointments ---

    fun observeAppointments(userId: String): Flow<List<Appointment>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/appointments"
        emitAll(
            db.collection("users").document(userId).collection("appointments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Appointment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createAppointment(
        provider: HealthcareProvider,
        doctorName: String?,
        specialization: String,
        preferredDate: String,
        preferredTimeWindow: String,
        visitType: String,
        reason: String
    ): Result<Unit> {
        val currentUid = auth.currentUser?.uid
        var docPath = "users/${currentUid ?: "unauthenticated"}/appointments"
        return try {
            val uid = requireUserId()
            require(preferredDate.isNotBlank()) { "Please select a preferred date." }
            require(reason.isNotBlank()) { "Please enter a brief reason for your visit." }
            require(visitType in listOf("IN_PERSON", "TELEHEALTH")) { "Invalid visit type." }

            val docRef = db.collection("users").document(uid).collection("appointments").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "facilityId" to sanitizeDocId(provider.id),
                "facilityName" to provider.name.trim().take(160),
                "facilityAddress" to provider.address.trim().take(250).ifBlank { "Address not listed" },
                "facilityPhone" to provider.phone?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                "doctorName" to doctorName?.trim()?.take(120)?.takeIf { it.isNotBlank() },
                "specialization" to specialization.trim().take(80).ifBlank { "General Care" },
                "preferredDate" to preferredDate.trim().take(30),
                "preferredTimeWindow" to preferredTimeWindow.trim().take(40),
                "visitType" to visitType,
                "reason" to reason.trim().take(400),
                "status" to "REQUESTED",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelAppointment(appointmentId: String): Result<Unit> {
        val currentUid = auth.currentUser?.uid
        var docPath = "users/${currentUid ?: "unauthenticated"}/appointments/$appointmentId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(appointmentId)
            val docRef = db.collection("users").document(uid).collection("appointments").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved Providers ---

    fun observeSavedProviders(userId: String): Flow<List<SavedProvider>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/saved_providers"
        emitAll(
            db.collection("users").document(userId).collection("saved_providers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedProvider::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun toggleSaveProvider(
        provider: HealthcareProvider,
        currentlySaved: Boolean
    ): Result<Boolean> {
        val currentUid = auth.currentUser?.uid
        val docId = sanitizeDocId(provider.id)
        var docPath = "users/${currentUid ?: "unauthenticated"}/saved_providers/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("saved_providers").document(docId)
            docPath = docRef.path
            if (currentlySaved) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "providerId" to docId,
                    "name" to provider.name.trim().take(160),
                    "category" to provider.category.name,
                    "address" to provider.address.trim().take(250).ifBlank { "Address not listed" },
                    "phone" to provider.phone?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                    "specialization" to (provider.specializations.firstOrNull() ?: provider.category.label).take(120),
                    "rating" to provider.rating?.coerceIn(0.0, 5.0),
                    "reviewCount" to provider.reviewCount?.coerceAtLeast(0),
                    "latitude" to provider.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to provider.longitude.coerceIn(-180.0, 180.0),
                    "source" to provider.dataSource.take(60).ifBlank { "Verified API" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Community Provider Reviews ---

    fun observeProviderReviews(providerId: String): Flow<List<ProviderReview>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val safeProviderId = sanitizeDocId(providerId)
        val path = "provider_reviews"
        emitAll(
            db.collection("provider_reviews")
                .whereEqualTo("publicListing", true)
                .whereEqualTo("providerId", safeProviderId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ProviderReview::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser != null) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitProviderReview(
        provider: HealthcareProvider,
        authorName: String,
        rating: Int,
        comment: String,
        visitType: String
    ): Result<Unit> {
        var docPath = "provider_reviews"
        return try {
            val uid = requireUserId()
            require(comment.trim().length >= 3) { "Please write at least 3 characters in your review." }
            require(rating in 1..5) { "Rating must be between 1 and 5." }
            require(visitType in listOf("IN_PERSON", "TELEHEALTH")) { "Invalid visit type." }

            val docRef = db.collection("provider_reviews").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "authorName" to authorName.trim().ifBlank { "Verified Patient" }.take(80),
                "providerId" to sanitizeDocId(provider.id),
                "providerName" to provider.name.trim().take(160),
                "rating" to rating,
                "comment" to comment.trim().take(600),
                "visitType" to visitType,
                "publicListing" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Persisted Multi-turn Gemini Care Chat ---

    fun observeChatMessages(userId: String): Flow<List<PersistedChatMessage>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/chat_messages"
        emitAll(
            db.collection("users").document(userId).collection("chat_messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PersistedChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveChatMessage(
        role: String,
        text: String,
        recommendedFacilityNames: List<String> = emptyList()
    ): Result<Unit> {
        val currentUid = auth.currentUser?.uid
        var docPath = "users/${currentUid ?: "unauthenticated"}/chat_messages"
        return try {
            val uid = requireUserId()
            require(role in listOf("USER", "MODEL")) { "Invalid message role." }
            val trimmed = text.trim().take(8000)
            require(trimmed.isNotBlank()) { "Chat message cannot be blank." }

            val docRef = db.collection("users").document(uid).collection("chat_messages").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "role" to role,
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val safeFacilities = recommendedFacilityNames
                .map { it.trim().take(120) }
                .filter { it.isNotBlank() }
                .take(10)
            if (safeFacilities.isNotEmpty()) {
                payload["recommendedFacilityNames"] = safeFacilities
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(): Result<Unit> {
        val currentUid = auth.currentUser?.uid
        val path = "users/${currentUid ?: "unauthenticated"}/chat_messages"
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid).collection("chat_messages")
                .get()
                .await()
            if (!docs.isEmpty) {
                val batch = db.batch()
                docs.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
