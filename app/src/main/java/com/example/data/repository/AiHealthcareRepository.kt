package com.example.data.repository

import android.util.Log
import com.example.data.model.AiRecommendationResult
import com.example.data.model.BudgetTier
import com.example.data.model.HealthcareProvider
import com.example.data.model.PersistedChatMessage
import com.example.data.model.RecommendedProviderMatch
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

class AiHealthcareRepository {

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "topSummary" to Schema.string(description = "Concise 2-sentence overview matching the user's requirements to verified local providers."),
            "urgencyNotice" to Schema.string(description = "Clear safety guidance on whether emergency care is warranted or routine booking is appropriate."),
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "providerId" to Schema.string(description = "Exact ID from the supplied verified provider list."),
                        "providerName" to Schema.string(description = "Exact name from the supplied verified provider list."),
                        "matchScore" to Schema.integer(description = "Suitability score 1-100 based strictly on supplied verified attributes."),
                        "whyMatched" to Schema.string(description = "Specific reasons based on verified specialization, distance, rating, and hours."),
                        "cautionOrNote" to Schema.string(description = "Transparent note on any unpublished data such as fees or live slots.")
                    )
                ),
                description = "Up to 3 best-matching verified providers ordered from best to third best."
            ),
            "suggestedQuestions" to Schema.array(
                items = Schema.string(),
                description = "3 practical questions the patient can ask the clinic before or during the visit."
            )
        )
    )

    private val recommendationSystemInstruction = content {
        text(
            """
            You are MedCompass's Healthcare Recommendation Engine.
            CRITICAL INTEGRITY RULES:
            1. Recommend ONLY providers from the supplied verified list, using their EXACT providerId and providerName.
            2. NEVER invent doctors, prices, ratings, phone numbers, experience years, or appointment slots not present in the supplied data.
            3. If a field (like consultation fee or rating) is marked "Not published", acknowledge that transparently and advise calling the clinic.
            4. Do not diagnose medical conditions. Focus on care navigation, specialty fit, distance, accessibility, and safety triage.
            """.trimIndent()
        )
    }

    private val chatSystemInstruction = content {
        text(
            """
            You are MedCompass Care Navigator, a compassionate, medically responsible healthcare guidance assistant.
            ROLE & BOUNDARIES:
            - Help users understand what medical specialization fits their symptoms or needs, prepare questions for their doctor, and pick from the REAL nearby hospitals, clinics, and verified physicians provided in the conversation context.
            - NEVER fabricate hospital names, doctor names, consultation prices, ratings, or available time slots.
            - If the user asks about fees or live appointment slots that are not in the verified context, explicitly say those details are not published by the facility and suggest calling the clinic's verified number or submitting an Appointment Request in MedCompass.
            - Always advise calling local emergency services immediately if the user describes red-flag symptoms (e.g., chest pain, severe breathing difficulty, stroke signs, heavy bleeding).
            - Keep responses clear, structured, warm, and concise.
            """.trimIndent()
        )
    }

    private fun buildRecConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = recommendationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildChatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryRecModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildRecConfig(ThinkingLevel.LOW),
            systemInstruction = recommendationSystemInstruction
        )
    }

    private val fallbackRecModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildRecConfig(ThinkingLevel.MINIMAL),
            systemInstruction = recommendationSystemInstruction
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildChatConfig(ThinkingLevel.LOW),
            systemInstruction = chatSystemInstruction
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildChatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = chatSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun recommendProviders(
        userNeeds: String,
        preferredSpecialty: String,
        budgetTier: BudgetTier,
        maxDistanceKm: Float,
        candidates: List<HealthcareProvider>
    ): AiRecommendationResult {
        require(candidates.isNotEmpty()) { "No nearby verified providers available to analyze." }
        val contextSlice = candidates.take(15).joinToString("\n") { p ->
            val ratingText = p.rating?.let { String.format(Locale.US, "%.1f (%d reviews)", it, p.reviewCount ?: 0) }
                ?: "Rating not published"
            val feeText = p.consultationFeeNote ?: p.priceLevelLabel ?: "Fee not published"
            val openText = when (p.openNow) {
                true -> "Open now"
                false -> "Currently closed"
                null -> p.openingHoursText.firstOrNull() ?: "Hours not published"
            }
            "- providerId=${p.id} | name=${p.name} | type=${p.category.label} | specialties=${p.specializations.joinToString(", ")} | distanceKm=${String.format(Locale.US, "%.2f", p.distanceKm)} | rating=$ratingText | pricing=$feeText | hours=$openText | emergency=${p.emergencyService ?: "unknown"} | source=${p.dataSource}"
        }

        val prompt = """
            Patient Requirements:
            - Need / Symptoms / Request: ${userNeeds.ifBlank { "General healthcare checkup and best nearby facility" }}
            - Preferred Specialty: $preferredSpecialty
            - Budget Preference: ${budgetTier.label}
            - Max Distance: ${maxDistanceKm.toInt()} km

            Verified Nearby Providers (use ONLY these):
            $contextSlice
        """.trimIndent()

        val rawJson = runWithFallback(primaryRecModel, fallbackRecModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI recommendation model returned an empty response.")
        }

        val json = JSONObject(rawJson)
        val matchesArr = json.optJSONArray("matches")
        val matches = buildList {
            if (matchesArr != null) {
                for (i in 0 until matchesArr.length()) {
                    val m = matchesArr.optJSONObject(i) ?: continue
                    add(
                        RecommendedProviderMatch(
                            providerId = m.optString("providerId"),
                            providerName = m.optString("providerName"),
                            matchScore = m.optInt("matchScore", 80).coerceIn(1, 100),
                            whyMatched = m.optString("whyMatched"),
                            cautionOrNote = m.optString("cautionOrNote")
                        )
                    )
                }
            }
        }
        val questionsArr = json.optJSONArray("suggestedQuestions")
        val questions = buildList {
            if (questionsArr != null) {
                for (i in 0 until questionsArr.length()) {
                    questionsArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }

        return AiRecommendationResult(
            topSummary = json.optString("topSummary"),
            urgencyNotice = json.optString("urgencyNotice"),
            matches = matches,
            suggestedQuestions = questions
        )
    }

    suspend fun streamChatReply(
        historyMessages: List<PersistedChatMessage>,
        userMessage: String,
        nearbyProviders: List<HealthcareProvider>,
        locationLabel: String,
        onPartialText: (String) -> Unit
    ): String {
        val groundedFacilities = if (nearbyProviders.isEmpty()) {
            "No nearby facilities loaded yet."
        } else {
            nearbyProviders.take(12).joinToString("\n") { p ->
                val ratingStr = p.rating?.let { "${String.format(Locale.US, "%.1f", it)}★" } ?: "unrated"
                val phoneStr = p.phone ?: "no phone listed"
                "- ${p.name} (${p.category.label}, ${p.specializations.take(2).joinToString("/")}, ${String.format(Locale.US, "%.1f", p.distanceKm)} km, $ratingStr, $phoneStr, source: ${p.dataSource})"
            }
        }

        val sdkHistory = buildList<Content> {
            add(
                content("user") {
                    text("Context: User location is $locationLabel. Real nearby discovered facilities:\n$groundedFacilities")
                }
            )
            add(
                content("model") {
                    text("Understood. I will ground all facility suggestions strictly in the verified list for $locationLabel and never fabricate fees, ratings, or doctors.")
                }
            )
            historyMessages.takeLast(14).forEach { msg ->
                val roleName = if (msg.role == "MODEL") "model" else "user"
                add(content(roleName) { text(msg.text) })
            }
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            val finalStr = accumulated.toString()
            if (finalStr.isBlank()) {
                throw IllegalStateException("AI Care Navigator returned an empty response.")
            }
            finalStr
        }
    }

    private companion object {
        const val TAG = "AiHealthcareRepo"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
