package com.example.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class UserLocationInfo(
    val latitude: Double,
    val longitude: Double,
    val city: String? = null,
    val stateCode: String? = null,
    val countryCode: String? = null,
    val label: String = "Current Location"
)

class LocationTracker(private val context: Context) {
    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): UserLocationInfo? {
        if (!hasLocationPermission()) return null
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val cts = CancellationTokenSource()
        val loc = try {
            fusedClient.getCurrentLocation(priority, cts.token).await()
                ?: fusedClient.lastLocation.await()
        } catch (_: Exception) {
            try {
                fusedClient.lastLocation.await()
            } catch (_: Exception) {
                null
            }
        }

        if (loc == null) return null
        return reverseGeocode(loc.latitude, loc.longitude)
    }

    suspend fun geocodeQuery(query: String): UserLocationInfo? = withContext(Dispatchers.IO) {
        if (query.isBlank() || !Geocoder.isPresent()) return@withContext null
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(query, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, 1).orEmpty()
            }
            val first = addresses.firstOrNull() ?: return@withContext null
            UserLocationInfo(
                latitude = first.latitude,
                longitude = first.longitude,
                city = first.locality ?: first.subAdminArea,
                stateCode = first.adminArea,
                countryCode = first.countryCode,
                label = listOfNotNull(
                    first.locality ?: first.subAdminArea,
                    first.adminArea,
                    first.countryName
                ).distinct().joinToString(", ").ifBlank { query }
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): UserLocationInfo = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) {
            return@withContext UserLocationInfo(
                latitude = lat,
                longitude = lng,
                label = String.format(Locale.US, "%.4f, %.4f", lat, lng)
            )
        }
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1).orEmpty()
            }
            val first = addresses.firstOrNull()
            val city = first?.locality ?: first?.subAdminArea
            val admin = first?.adminArea
            val label = listOfNotNull(city, admin, first?.countryCode)
                .distinct()
                .joinToString(", ")
                .ifBlank { String.format(Locale.US, "%.4f, %.4f", lat, lng) }

            UserLocationInfo(
                latitude = lat,
                longitude = lng,
                city = city,
                stateCode = admin,
                countryCode = first?.countryCode,
                label = label
            )
        } catch (_: Exception) {
            UserLocationInfo(
                latitude = lat,
                longitude = lng,
                label = String.format(Locale.US, "%.4f, %.4f", lat, lng)
            )
        }
    }
}

fun haversineDistanceKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return r * c
}
