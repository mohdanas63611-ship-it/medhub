package com.example.data.remote

import android.util.Log
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class NpiRegistryService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    suspend fun searchDoctorsByCity(
        city: String?,
        state: String?,
        specialtyQuery: String? = null,
        fallbackLat: Double,
        fallbackLng: Double
    ): Result<List<HealthcareProvider>> = withContext(Dispatchers.IO) {
        if (city.isNullOrBlank()) {
            return@withContext Result.success(emptyList())
        }
        try {
            val urlBuilder = "https://npiregistry.cms.hhs.gov/api/".toHttpUrl().newBuilder()
                .addQueryParameter("version", "2.1")
                .addQueryParameter("enumeration_type", "NPI-1")
                .addQueryParameter("city", city)
                .addQueryParameter("limit", "15")

            if (!state.isNullOrBlank() && state.length == 2) {
                urlBuilder.addQueryParameter("state", state.uppercase(Locale.US))
            }
            if (!specialtyQuery.isNullOrBlank() && specialtyQuery != "All") {
                urlBuilder.addQueryParameter("taxonomy_description", specialtyQuery)
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "MedCompassAndroid/1.0")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("NPI Registry HTTP ${response.code}"))
                }
                val raw = response.body?.string().orEmpty()
                val root = JSONObject(raw)
                val arr = root.optJSONArray("results") ?: return@withContext Result.success(emptyList())
                val doctors = mutableListOf<HealthcareProvider>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val npi = item.optString("number").takeIf { it.isNotBlank() } ?: continue
                    val basic = item.optJSONObject("basic") ?: continue
                    val first = basic.optString("first_name")
                    val last = basic.optString("last_name")
                    val cred = basic.optString("credential")
                    val fullName = listOf("Dr.", first, last)
                        .filter { it.isNotBlank() }
                        .joinToString(" ") + if (cred.isNotBlank()) ", $cred" else ""
                    if (first.isBlank() && last.isBlank()) continue

                    val addresses = item.optJSONArray("addresses")
                    var practiceAddr = ""
                    var practicePhone: String? = null
                    if (addresses != null) {
                        for (j in 0 until addresses.length()) {
                            val addr = addresses.optJSONObject(j) ?: continue
                            if (addr.optString("address_purpose") == "LOCATION" || j == 0) {
                                val line1 = addr.optString("address_1")
                                val addrCity = addr.optString("city")
                                val addrState = addr.optString("state")
                                val postal = addr.optString("postal_code").take(5)
                                practiceAddr = listOf(line1, addrCity, "$addrState $postal".trim())
                                    .filter { it.isNotBlank() }
                                    .joinToString(", ")
                                practicePhone = addr.optString("telephone_number").ifBlank { null }
                                if (addr.optString("address_purpose") == "LOCATION") break
                            }
                        }
                    }
                    if (practiceAddr.isBlank()) continue

                    val taxonomies = item.optJSONArray("taxonomies")
                    val specs = mutableListOf<String>()
                    if (taxonomies != null) {
                        for (t in 0 until taxonomies.length()) {
                            val tax = taxonomies.optJSONObject(t) ?: continue
                            val desc = tax.optString("desc").trim()
                            if (desc.isNotBlank()) specs.add(desc)
                        }
                    }

                    val encodedQuery = URLEncoder.encode("$fullName $practiceAddr", "UTF-8")
                    doctors.add(
                        HealthcareProvider(
                            id = "npi_$npi",
                            name = fullName,
                            category = ProviderCategory.DOCTOR,
                            address = practiceAddr,
                            phone = practicePhone,
                            website = null,
                            googleMapsUri = "https://www.google.com/maps/search/?api=1&query=$encodedQuery",
                            latitude = fallbackLat,
                            longitude = fallbackLng,
                            distanceKm = 0.0,
                            specializations = specs.distinct().ifEmpty { listOf("Licensed Physician") },
                            rating = null,
                            reviewCount = null,
                            openNow = null,
                            openingHoursText = emptyList(),
                            priceLevelLabel = null,
                            budgetTierMatch = null,
                            consultationFeeNote = null,
                            experienceYears = null,
                            npiNumber = npi,
                            emergencyService = null,
                            wheelchairAccessible = null,
                            reviews = emptyList(),
                            dataSource = "CMS NPI Registry"
                        )
                    )
                }
                Result.success(doctors)
            }
        } catch (e: Exception) {
            Log.w(TAG, "NPI Registry lookup skipped/failed: ${e.message}")
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "NpiRegistryService"
    }
}
