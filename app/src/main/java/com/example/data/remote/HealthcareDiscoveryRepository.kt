package com.example.data.remote

import com.example.core.UserLocationInfo
import com.example.core.haversineDistanceKm
import com.example.data.model.HealthcareProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

data class DiscoveryResult(
    val providers: List<HealthcareProvider>,
    val activeSources: List<String>,
    val hasGooglePlacesKey: Boolean,
    val statusNote: String? = null
)

class HealthcareDiscoveryRepository(
    private val placesService: GooglePlacesService = GooglePlacesService(),
    private val overpassService: OverpassService = OverpassService(),
    private val npiService: NpiRegistryService = NpiRegistryService()
) {
    fun hasGoogleMapsApiKey(): Boolean = placesService.isConfigured()

    suspend fun discoverNearby(
        location: UserLocationInfo,
        radiusKm: Float,
        searchQuery: String? = null
    ): DiscoveryResult = coroutineScope {
        val radiusMeters = (radiusKm * 1000f).toDouble()
        val hasKey = placesService.isConfigured()

        val placesDeferred = async {
            if (hasKey) {
                placesService.searchNearbyMedical(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    radiusMeters = radiusMeters,
                    textQuery = searchQuery
                )
            } else {
                Result.success(emptyList())
            }
        }

        val overpassDeferred = async {
            overpassService.searchNearbyMedical(
                latitude = location.latitude,
                longitude = location.longitude,
                radiusMeters = radiusMeters.toInt()
            )
        }

        val npiDeferred = async {
            val isUs = location.countryCode.equals("US", ignoreCase = true)
            if (isUs) {
                npiService.searchDoctorsByCity(
                    city = location.city,
                    state = location.stateCode,
                    specialtyQuery = searchQuery?.takeIf { it.isNotBlank() },
                    fallbackLat = location.latitude,
                    fallbackLng = location.longitude
                )
            } else {
                Result.success(emptyList())
            }
        }

        val placesResult = placesDeferred.await()
        val overpassResult = overpassDeferred.await()
        val npiResult = npiDeferred.await()

        val merged = mutableListOf<HealthcareProvider>()
        val sources = mutableListOf<String>()

        placesResult.getOrNull()?.let { list ->
            if (list.isNotEmpty()) {
                merged.addAll(list)
                sources.add("Google Places")
            }
        }

        overpassResult.getOrNull()?.let { osmList ->
            if (osmList.isNotEmpty()) {
                sources.add("OpenStreetMap")
                for (osm in osmList) {
                    val duplicate = merged.any { existing ->
                        val sameName = existing.name.lowercase(Locale.US) == osm.name.lowercase(Locale.US)
                        val veryClose = haversineDistanceKm(
                            existing.latitude, existing.longitude,
                            osm.latitude, osm.longitude
                        ) < 0.12
                        sameName || (veryClose && existing.name.take(8).equals(osm.name.take(8), ignoreCase = true))
                    }
                    if (!duplicate) {
                        merged.add(osm)
                    }
                }
            }
        }

        npiResult.getOrNull()?.let { npiList ->
            if (npiList.isNotEmpty()) {
                sources.add("CMS NPI Registry")
                merged.addAll(npiList)
            }
        }

        val sorted = merged.sortedWith(
            compareBy<HealthcareProvider> { it.distanceKm }
                .thenByDescending { it.rating ?: 0.0 }
        )

        val warning = buildList {
            if (placesResult.isFailure) {
                add("Google Places unavailable (${placesResult.exceptionOrNull()?.message}).")
            }
            if (overpassResult.isFailure && merged.isEmpty()) {
                add("Nearby facility lookup failed: ${overpassResult.exceptionOrNull()?.message}.")
            }
        }.joinToString(" ").ifBlank { null }

        DiscoveryResult(
            providers = sorted,
            activeSources = sources.distinct(),
            hasGooglePlacesKey = hasKey,
            statusNote = warning
        )
    }
}
