package com.example.data.remote

import android.util.Log
import com.example.core.haversineDistanceKm
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class OverpassService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val endpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    suspend fun searchNearbyMedical(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int
    ): Result<List<HealthcareProvider>> = withContext(Dispatchers.IO) {
        val clampedRadius = radiusMeters.coerceIn(1000, 50000)
        val query = String.format(
            Locale.US,
            """
            [out:json][timeout:18];
            (
              nwr["amenity"~"^(hospital|clinic|doctors)$"](around:%d,%.6f,%.6f);
              nwr["healthcare"~"^(hospital|clinic|doctor|centre)$"](around:%d,%.6f,%.6f);
            );
            out center tags 60;
            """.trimIndent(),
            clampedRadius, latitude, longitude,
            clampedRadius, latitude, longitude
        )

        var lastError: Exception? = null
        for (endpoint in endpoints) {
            try {
                val formBody = FormBody.Builder()
                    .add("data", query)
                    .build()
                val request = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "MedCompassAndroid/1.0")
                    .post(formBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IllegalStateException("Overpass HTTP ${response.code}")
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank() || !body.trimStart().startsWith("{")) {
                        lastError = IllegalStateException("Invalid Overpass response")
                        return@use
                    }
                    val parsed = parseOverpassJson(body, latitude, longitude)
                    return@withContext Result.success(parsed)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Overpass endpoint $endpoint failed: ${e.message}")
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("Overpass search failed"))
    }

    private fun parseOverpassJson(
        raw: String,
        userLat: Double,
        userLng: Double
    ): List<HealthcareProvider> {
        val root = JSONObject(raw)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val results = mutableListOf<HealthcareProvider>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val name = tags.optString("name").ifBlank {
                tags.optString("operator")
            }.trim()
            if (name.isBlank()) continue

            val type = el.optString("type", "node")
            val osmId = el.optLong("id", 0L)
            if (osmId == 0L) continue

            val center = el.optJSONObject("center")
            val lat = if (el.has("lat")) el.optDouble("lat") else center?.optDouble("lat", Double.NaN) ?: Double.NaN
            val lng = if (el.has("lon")) el.optDouble("lon") else center?.optDouble("lon", Double.NaN) ?: Double.NaN
            if (lat.isNaN() || lng.isNaN()) continue

            val amenity = tags.optString("amenity")
            val healthcare = tags.optString("healthcare")
            val category = when {
                amenity == "hospital" || healthcare == "hospital" -> ProviderCategory.HOSPITAL
                amenity == "doctors" || healthcare == "doctor" -> ProviderCategory.DOCTOR
                else -> ProviderCategory.CLINIC
            }

            val addressParts = listOfNotNull(
                listOfNotNull(
                    tags.optString("addr:housenumber").takeIf { it.isNotBlank() },
                    tags.optString("addr:street").takeIf { it.isNotBlank() }
                ).joinToString(" ").takeIf { it.isNotBlank() },
                tags.optString("addr:suburb").takeIf { it.isNotBlank() },
                tags.optString("addr:city").takeIf { it.isNotBlank() },
                tags.optString("addr:state").takeIf { it.isNotBlank() },
                tags.optString("addr:postcode").takeIf { it.isNotBlank() }
            )
            val address = tags.optString("addr:full").ifBlank {
                addressParts.joinToString(", ").ifBlank {
                    String.format(Locale.US, "Near %.4f, %.4f", lat, lng)
                }
            }

            val phone = tags.optString("phone").ifBlank {
                tags.optString("contact:phone").ifBlank { null }
            }
            val website = tags.optString("website").ifBlank {
                tags.optString("contact:website").ifBlank { null }
            }
            val openingHours = tags.optString("opening_hours").ifBlank { null }
            val openNow = when {
                openingHours == null -> null
                openingHours.contains("24/7", ignoreCase = true) -> true
                else -> null
            }

            val rawSpecialties = tags.optString("healthcare:speciality").ifBlank {
                tags.optString("speciality")
            }
            val specs = rawSpecialties.split(";", ",")
                .map { it.trim().replace("_", " ").replaceFirstChar { c -> c.uppercase() } }
                .filter { it.isNotBlank() }
                .ifEmpty {
                    listOf(
                        when (category) {
                            ProviderCategory.HOSPITAL -> "Multi-Specialty Hospital"
                            ProviderCategory.DOCTOR -> "Physician Practice"
                            ProviderCategory.CLINIC -> "Medical Clinic"
                        }
                    )
                }

            val feeTag = tags.optString("fee").ifBlank { null }
            val chargeTag = tags.optString("charge").ifBlank { null }
            val feeNote = when {
                chargeTag != null -> "Listed fee: $chargeTag"
                feeTag.equals("no", ignoreCase = true) -> "No consultation fee listed (public)"
                else -> null
            }

            val emergency = when {
                tags.optString("emergency").equals("yes", ignoreCase = true) -> true
                openingHours?.contains("24/7", ignoreCase = true) == true && category == ProviderCategory.HOSPITAL -> true
                else -> null
            }
            val wheelchair = when (tags.optString("wheelchair").lowercase(Locale.US)) {
                "yes", "designated" -> true
                "no" -> false
                else -> null
            }

            results.add(
                HealthcareProvider(
                    id = "osm_${type}_$osmId",
                    name = name,
                    category = category,
                    address = address,
                    phone = phone,
                    website = website,
                    googleMapsUri = String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", lat, lng),
                    latitude = lat,
                    longitude = lng,
                    distanceKm = haversineDistanceKm(userLat, userLng, lat, lng),
                    specializations = specs,
                    rating = null,
                    reviewCount = null,
                    openNow = openNow,
                    openingHoursText = openingHours?.let { listOf("Hours: $it") } ?: emptyList(),
                    priceLevelLabel = null,
                    budgetTierMatch = null,
                    consultationFeeNote = feeNote,
                    experienceYears = null,
                    npiNumber = null,
                    emergencyService = emergency,
                    wheelchairAccessible = wheelchair,
                    reviews = emptyList(),
                    dataSource = "OpenStreetMap"
                )
            )
        }

        return results
    }

    private companion object {
        const val TAG = "OverpassService"
    }
}
