package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.UserLocationInfo
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import com.example.ui.components.CategoryBadge
import com.example.ui.components.RatingPill
import com.example.ui.components.TeamSpectrumWatermark
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MapExploreScreen(
    providers: List<HealthcareProvider>,
    userLocation: UserLocationInfo?,
    hasGoogleMapsApiKey: Boolean,
    onRefreshLocation: () -> Unit,
    onSelectProvider: (HealthcareProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var focusedProvider by remember(providers) {
        mutableStateOf(providers.firstOrNull())
    }

    val centerLat = userLocation?.latitude ?: providers.firstOrNull()?.latitude ?: 37.7749
    val centerLng = userLocation?.longitude ?: providers.firstOrNull()?.longitude ?: -122.4194

    Box(modifier = modifier.fillMaxSize()) {
        if (hasGoogleMapsApiKey) {
            val cameraPositionState = rememberCameraPositionState {
                position = CameraPosition.fromLatLngZoom(LatLng(centerLat, centerLng), 13f)
            }
            LaunchedEffect(centerLat, centerLng) {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(LatLng(centerLat, centerLng), 13f)
                )
            }

            GoogleMap(
                modifier = Modifier.fillMaxSize().testTag("google_map_view"),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = false),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    myLocationButtonEnabled = false
                )
            ) {
                if (userLocation != null) {
                    Marker(
                        state = MarkerState(position = LatLng(userLocation.latitude, userLocation.longitude)),
                        title = "You (${userLocation.label})",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )
                }

                providers.forEach { provider ->
                    val hue = when (provider.category) {
                        ProviderCategory.HOSPITAL -> BitmapDescriptorFactory.HUE_RED
                        ProviderCategory.CLINIC -> BitmapDescriptorFactory.HUE_CYAN
                        ProviderCategory.DOCTOR -> BitmapDescriptorFactory.HUE_GREEN
                    }
                    Marker(
                        state = MarkerState(position = LatLng(provider.latitude, provider.longitude)),
                        title = provider.name,
                        snippet = provider.specializations.firstOrNull() ?: provider.category.label,
                        icon = BitmapDescriptorFactory.defaultMarker(hue),
                        onClick = {
                            focusedProvider = provider
                            false
                        }
                    )
                }
            }
        } else {
            InteractiveRadarMapFallback(
                centerLat = centerLat,
                centerLng = centerLng,
                locationLabel = userLocation?.label ?: "Select GPS or City",
                providers = providers,
                focusedProvider = focusedProvider,
                onSelectPin = { focusedProvider = it }
            )
        }

        // Top info pill + recenter FAB
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = "${providers.size} facilities mapped • ${userLocation?.label ?: "Set location"}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FloatingActionButton(
                onClick = onRefreshLocation,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Recenter on GPS")
            }
        }

        // Bottom Selected Facility Card + Team Watermark
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            focusedProvider?.let { p ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CategoryBadge(category = p.category)
                                RatingPill(rating = p.rating, reviewCount = p.reviewCount)
                            }
                            Text(
                                text = String.format(Locale.US, "%.1f km", p.distanceKm),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = p.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = p.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSelectProvider(p) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Details & Book")
                            }
                            OutlinedButton(
                                onClick = {
                                    val mapsUri = p.googleMapsUri ?: String.format(
                                        Locale.US,
                                        "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                                        p.latitude, p.longitude, p.latitude, p.longitude, Uri.encode(p.name)
                                    )
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUri)))
                                }
                            ) {
                                Icon(
                                    Icons.Filled.Directions,
                                    contentDescription = "Directions",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Maps")
                            }
                            if (!p.phone.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${p.phone}")))
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Call,
                                        contentDescription = "Call",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            TeamSpectrumWatermark()
        }
    }
}

@Composable
private fun InteractiveRadarMapFallback(
    centerLat: Double,
    centerLng: Double,
    locationLabel: String,
    providers: List<HealthcareProvider>,
    focusedProvider: HealthcareProvider?,
    onSelectPin: (HealthcareProvider) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val centerX = widthPx / 2f
        val centerY = heightPx * 0.42f
        val maxRadiusPx = minOf(widthPx, heightPx) * 0.36f
        val maxDistKm = max(2.0, providers.maxOfOrNull { it.distanceKm } ?: 10.0)

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle street-grid lines
            val step = 72f
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }

            // Concentric radar rings
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            listOf(0.35f, 0.7f, 1.0f).forEach { factor ->
                drawCircle(
                    color = primaryColor.copy(alpha = 0.32f),
                    radius = maxRadiusPx * factor,
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 2f, pathEffect = dash)
                )
            }

            // User center dot
            drawCircle(
                color = primaryColor.copy(alpha = 0.2f),
                radius = 28f,
                center = Offset(centerX, centerY)
            )
            drawCircle(
                color = primaryColor,
                radius = 12f,
                center = Offset(centerX, centerY)
            )
        }

        // Pin overlays computed from real relative lat/lng bearing & distance
        providers.take(18).forEachIndexed { idx, p ->
            val dLat = p.latitude - centerLat
            val dLng = (p.longitude - centerLng) * cos(Math.toRadians(centerLat))
            val normDist = (p.distanceKm / maxDistKm).coerceIn(0.1, 1.0).toFloat()
            val angleRad = if (dLat == 0.0 && dLng == 0.0) {
                (idx * 45.0) * Math.PI / 180.0
            } else {
                kotlin.math.atan2(-dLat, dLng)
            }
            val pinX = centerX + (cos(angleRad) * maxRadiusPx * normDist).toFloat()
            val pinY = centerY + (sin(angleRad) * maxRadiusPx * normDist).toFloat()
            val isSelected = focusedProvider?.id == p.id
            val pinColor = when (p.category) {
                ProviderCategory.HOSPITAL -> Color(0xFFC43E3A)
                ProviderCategory.CLINIC -> MaterialTheme.colorScheme.primary
                ProviderCategory.DOCTOR -> Color(0xFF147A57)
            }
            val pinIcon = when (p.category) {
                ProviderCategory.HOSPITAL -> Icons.Filled.LocalHospital
                ProviderCategory.CLINIC -> Icons.Filled.MedicalServices
                ProviderCategory.DOCTOR -> Icons.Filled.Person
            }

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (pinX - 20.dp.toPx()).roundToInt(),
                            (pinY - 20.dp.toPx()).roundToInt()
                        )
                    }
                    .size(if (isSelected) 46.dp else 38.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) pinColor else pinColor.copy(alpha = 0.88f))
                    .clickable { onSelectPin(p) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = pinIcon,
                    contentDescription = p.name,
                    tint = Color.White,
                    modifier = Modifier.size(if (isSelected) 24.dp else 18.dp)
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 68.dp, start = 16.dp, end = 16.dp)
        ) {
            Text(
                text = "Interactive Proximity Map ($locationLabel). Add MAPS_API_KEY in AI Studio Secrets for full Google Maps tiles.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
