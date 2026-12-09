package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.core.haversineDistanceKm
import com.example.data.model.BudgetTier
import com.example.data.model.FacilityReview
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GooglePlacesService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    fun isConfigured(): Boolean {
        val key = BuildConfig.MAPS_API_KEY
        return key.isNotBlank() && key != "MY_MAPS_API_KEY"
    }

    suspend fun searchNearbyMedical(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        textQuery: String? = null
    ): Result<List<HealthcareProvider>> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.success(emptyList())
        }
        try {
            val apiKey = BuildConfig.MAPS_API_KEY
            val fieldMask = listOf(
                "places.id",
                "places.displayName",
                "places.formattedAddress",
                "places.nationalPhoneNumber",
                "places.internationalPhoneNumber",
                "places.location",
                "places.rating",
                "places.userRatingCount",
                "places.regularOpeningHours",
                "places.currentOpeningHours",
                "places.priceLevel",
                "places.websiteUri",
                "places.googleMapsUri",
                "places.primaryType",
                "places.primaryTypeDisplayName",
                "places.types",
                "places.reviews",
                "places.accessibilityOptions"
            ).joinToString(",")

            val url: String
            val bodyJson: JSONObject
            if (!textQuery.isNullOrBlank()) {
                url = "https://places.googleapis.com/v1/places:searchText"
                bodyJson = JSONObject().apply {
                    put("textQuery", "$textQuery hospital clinic doctor")
                    put("maxResultCount", 20)
                    put(
                        "locationBias",
                        JSONObject().put(
                            "circle",
                            JSONObject().apply {
                                put(
                                    "center",
                                    JSONObject().put("latitude", latitude).put("longitude", longitude)
                                )
                                put("radius", radiusMeters.coerceIn(1000.0, 50000.0))
                            }
                        )
                    )
                }
            } else {
                url = "https://places.googleapis.com/v1/places:searchNearby"
                bodyJson = JSONObject().apply {
                    put("includedTypes", JSONArray(listOf("hospital", "doctor", "medical_lab", "dentist", "physiotherapist")))
                    put("maxResultCount", 20)
                    put(
                        "locationRestriction",
                        JSONObject().put(
                            "circle",
                            JSONObject().apply {
                                put(
                                    "center",
                                    JSONObject().put("latitude", latitude).put("longitude", longitude)
                                )
                                put("radius", radiusMeters.coerceIn(1000.0, 50000.0))
                            }
                        )
                    )
                }
            }

            val request = Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .addHeader("X-Goog-Api-Key", apiKey)
                .addHeader("X-Goog-FieldMask", fieldMask)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(TAG, "Places API returned HTTP ${response.code}: $raw")
                    return@withContext Result.failure(
                        IllegalStateException("Google Places API error (${response.code})")
                    )
                }
                val root = JSONObject(raw)
                val places = root.optJSONArray("places") ?: JSONArray()
                val providers = mutableListOf<HealthcareProvider>()
                for (i in 0 until places.length()) {
                    parsePlace(places.getJSONObject(i), latitude, longitude)?.let { providers.add(it) }
                }
                Result.success(providers)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Places API lookup failed", e)
            Result.failure(e)
        }
    }

    private fun parsePlace(
        obj: JSONObject,
        userLat: Double,
        userLng: Double
    ): HealthcareProvider? {
        val rawId = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val safeId = ("gp_$rawId").replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val name = obj.optJSONObject("displayName")?.optString("text")?.takeIf { it.isNotBlank() }
            ?: return null
        val address = obj.optString("formattedAddress").ifBlank { "Address not listed" }
        val loc = obj.optJSONObject("location") ?: return null
        val lat = loc.optDouble("latitude", Double.NaN)
        val lng = loc.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lng.isNaN()) return null

        val primaryType = obj.optString("primaryType")
        val primaryTypeLabel = obj.optJSONObject("primaryTypeDisplayName")?.optString("text")
        val typesArray = obj.optJSONArray("types")
        val typeStrings = mutableListOf<String>()
        if (typesArray != null) {
            for (i in 0 until typesArray.length()) {
                typeStrings.add(typesArray.optString(i))
            }
        }

        val category = when {
            primaryType == "hospital" || "hospital" in typeStrings -> ProviderCategory.HOSPITAL
            primaryType == "doctor" || primaryType == "dentist" || primaryType == "physiotherapist" -> ProviderCategory.DOCTOR
            else -> ProviderCategory.CLINIC
        }

        val specializations = buildList {
            if (!primaryTypeLabel.isNullOrBlank()) add(primaryTypeLabel)
            typeStrings
                .filter { it in ALLOWED_SPECIALTY_TYPES }
                .forEach { t -> add(formatTypeLabel(t)) }
        }.distinct().ifEmpty { listOf(category.label) }

        val phone = obj.optString("nationalPhoneNumber").ifBlank {
            obj.optString("internationalPhoneNumber").ifBlank { null }
        }
        val rating = if (obj.has("rating")) obj.optDouble("rating") else null
        val reviewCount = if (obj.has("userRatingCount")) obj.optInt("userRatingCount") else null

        val currentHours = obj.optJSONObject("currentOpeningHours")
        val regularHours = obj.optJSONObject("regularOpeningHours")
        val openNow = when {
            currentHours?.has("openNow") == true -> currentHours.optBoolean("openNow")
            regularHours?.has("openNow") == true -> regularHours.optBoolean("openNow")
            else -> null
        }

        val weekdayDesc = mutableListOf<String>()
        val descArr = (currentHours ?: regularHours)?.optJSONArray("weekdayDescriptions")
        if (descArr != null) {
            for (i in 0 until descArr.length()) {
                descArr.optString(i).takeIf { it.isNotBlank() }?.let { weekdayDesc.add(it) }
            }
        }

        val (priceLabel, budgetMatch) = mapPriceLevel(obj.optString("priceLevel"))
        val wheelchair = obj.optJSONObject("accessibilityOptions")?.let { acc ->
            if (acc.has("wheelchairAccessibleEntrance")) acc.optBoolean("wheelchairAccessibleEntrance") else null
        }

        val reviewsList = mutableListOf<FacilityReview>()
        val reviewsArr = obj.optJSONArray("reviews")
        if (reviewsArr != null) {
            for (i in 0 until reviewsArr.length()) {
                val r = reviewsArr.optJSONObject(i) ?: continue
                val author = r.optJSONObject("authorAttribution")?.optString("displayName") ?: "Verified Visitor"
                val rScore = r.optDouble("rating", 0.0)
                val time = r.optString("relativePublishTimeDescription")
                val text = r.optJSONObject("text")?.optString("text").orEmpty()
                if (text.isNotBlank() || rScore > 0.0) {
                    reviewsList.add(
                        FacilityReview(
                            authorName = author,
                            rating = rScore,
                            relativeTime = time,
                            text = text,
                            source = "Google Places"
                        )
                    )
                }
            }
        }

        return HealthcareProvider(
            id = safeId,
            name = name,
            category = category,
            address = address,
            phone = phone,
            website = obj.optString("websiteUri").ifBlank { null },
            googleMapsUri = obj.optString("googleMapsUri").ifBlank { null },
            latitude = lat,
            longitude = lng,
            distanceKm = haversineDistanceKm(userLat, userLng, lat, lng),
            specializations = specializations,
            rating = rating,
            reviewCount = reviewCount,
            openNow = openNow,
            openingHoursText = weekdayDesc,
            priceLevelLabel = priceLabel,
            budgetTierMatch = budgetMatch,
            consultationFeeNote = null,
            experienceYears = null,
            npiNumber = null,
            emergencyService = if (category == ProviderCategory.HOSPITAL) true else null,
            wheelchairAccessible = wheelchair,
            reviews = reviewsList,
            dataSource = "Google Places"
        )
    }

    private fun mapPriceLevel(raw: String): Pair<String?, BudgetTier?> = when (raw) {
        "PRICE_LEVEL_FREE", "PRICE_LEVEL_INEXPENSIVE" -> "Low-cost / Inexpensive" to BudgetTier.LOW
        "PRICE_LEVEL_MODERATE" -> "Moderate Pricing" to BudgetTier.MODERATE
        "PRICE_LEVEL_EXPENSIVE", "PRICE_LEVEL_VERY_EXPENSIVE" -> "Premium" to BudgetTier.PREMIUM
        else -> null to null
    }

    private fun formatTypeLabel(raw: String): String =
        raw.split("_").joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercase() }
        }

    private companion object {
        const val TAG = "GooglePlacesService"
        val ALLOWED_SPECIALTY_TYPES = setOf(
            "hospital", "doctor", "dentist", "physiotherapist", "medical_lab", "pharmacy", "health"
        )
    }
}
