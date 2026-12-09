package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.UserLocationInfo
import com.example.data.model.AvailabilityFilter
import com.example.data.model.BudgetTier
import com.example.data.model.DiscoveryFilter
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import com.example.ui.components.CategoryBadge
import com.example.ui.components.RatingPill
import com.example.ui.components.TeamSpectrumWatermark
import com.example.ui.components.VerifiedSourceChip
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import com.example.ui.viewmodel.DiscoveryUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    discoveryState: DiscoveryUiState,
    filteredProviders: List<HealthcareProvider>,
    userLocation: UserLocationInfo?,
    filter: DiscoveryFilter,
    specializations: List<String>,
    savedProviderIds: Set<String>,
    compareProviderIds: List<String>,
    onRequestLocationRefresh: () -> Unit,
    onSearchCity: (String) -> Unit,
    onUpdateFilter: ((DiscoveryFilter) -> DiscoveryFilter) -> Unit,
    onResetFilters: () -> Unit,
    onSelectProvider: (HealthcareProvider) -> Unit,
    onToggleSave: (HealthcareProvider, Boolean) -> Unit,
    onToggleCompare: (String) -> Unit,
    onOpenCompareSheet: () -> Unit,
    onClearComparison: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showFilterSheet by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }
    var locationDeniedMsg by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
            locationDeniedMsg = false
            onRequestLocationRefresh()
        } else {
            locationDeniedMsg = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Location Banner
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Current location",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Discovering near",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = userLocation?.label ?: "Location not set yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { showCityDialog = true },
                                modifier = Modifier.testTag("change_city_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EditLocationAlt,
                                    contentDescription = "Search by city or address",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("refresh_gps_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MyLocation,
                                    contentDescription = "Use current GPS location",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Search & Filter Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filter.searchQuery,
                        onValueChange = { q -> onUpdateFilter { it.copy(searchQuery = q) } },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        },
                        trailingIcon = {
                            if (filter.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilter { it.copy(searchQuery = "") } }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("discover_search_input")
                    )

                    Surface(
                        onClick = { showFilterSheet = true },
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("open_filters_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Filter providers",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Filters",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Quick Category Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filter.category == null,
                        onClick = { onUpdateFilter { it.copy(category = null) } },
                        label = { Text("All Types") }
                    )
                    ProviderCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = filter.category == cat,
                            onClick = {
                                onUpdateFilter {
                                    it.copy(category = if (it.category == cat) null else cat)
                                }
                            },
                            label = { Text("${cat.label}s") }
                        )
                    }
                    FilterChip(
                        selected = filter.availability == AvailabilityFilter.OPEN_NOW,
                        onClick = {
                            onUpdateFilter {
                                it.copy(
                                    availability = if (it.availability == AvailabilityFilter.OPEN_NOW) {
                                        AvailabilityFilter.ALL
                                    } else {
                                        AvailabilityFilter.OPEN_NOW
                                    }
                                )
                            }
                        },
                        label = { Text("Open Now") }
                    )
                    FilterChip(
                        selected = filter.minRating >= 4.0f,
                        onClick = {
                            onUpdateFilter {
                                it.copy(minRating = if (it.minRating >= 4.0f) 0f else 4.0f)
                            }
                        },
                        label = { Text("4.0★+") }
                    )
                }
            }

            // Discovery State Body
            when (discoveryState) {
                is DiscoveryUiState.NeedsLocation, is DiscoveryUiState.Idle -> {
                    item {
                        LocationPermissionCard(
                            denied = locationDeniedMsg,
                            onEnableGps = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                )
                            },
                            onEnterCity = { showCityDialog = true }
                        )
                    }
                }

                is DiscoveryUiState.Loading -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Scanning verified hospitals, clinics & physicians nearby...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is DiscoveryUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Discovery Issue",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = discoveryState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onRequestLocationRefresh) {
                                        Text("Retry GPS")
                                    }
                                    OutlinedButton(onClick = { showCityDialog = true }) {
                                        Text("Search City")
                                    }
                                }
                            }
                        }
                    }
                }

                is DiscoveryUiState.Success -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${filteredProviders.size} verified providers within ${filter.maxDistanceKm.toInt()} km",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                TextButton(onClick = onRequestLocationRefresh) {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = "Refresh",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Refresh")
                                }
                            }
                            if (discoveryState.activeSources.isNotEmpty()) {
                                Text(
                                    text = "Live Sources: ${discoveryState.activeSources.joinToString(" • ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!discoveryState.hasGooglePlacesKey) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Tip: Add MAPS_API_KEY in AI Studio Secrets to also unlock Google Maps live tiles, Google ratings & visitor reviews alongside OpenStreetMap & CMS NPI.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredProviders.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_empty_clinic),
                                        contentDescription = "No matching providers illustration",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.no_results_title),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.no_results_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedButton(onClick = onResetFilters) {
                                        Text("Reset All Filters")
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredProviders, key = { it.id }) { provider ->
                            ProviderListCard(
                                provider = provider,
                                isSaved = provider.id in savedProviderIds,
                                isCompared = provider.id in compareProviderIds,
                                onClick = { onSelectProvider(provider) },
                                onToggleSave = {
                                    onToggleSave(provider, provider.id in savedProviderIds)
                                },
                                onToggleCompare = { onToggleCompare(provider.id) },
                                onDial = { phone ->
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                    context.startActivity(intent)
                                }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                TeamSpectrumWatermark()
            }
        }

        // Comparison Floating Bar
        AnimatedVisibility(
            visible = compareProviderIds.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CompareArrows,
                            contentDescription = "Compare",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${compareProviderIds.size}/3 selected to compare",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onClearComparison) {
                            Text("Clear", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
                        }
                        Button(
                            onClick = onOpenCompareSheet,
                            enabled = compareProviderIds.size >= 2,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("compare_now_button")
                        ) {
                            Text("Compare")
                        }
                    }
                }
            }
        }
    }

    if (showCityDialog) {
        CitySearchDialog(
            onDismiss = { showCityDialog = false },
            onSearch = { city ->
                showCityDialog = false
                onSearchCity(city)
            }
        )
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState
        ) {
            FilterSheetContent(
                filter = filter,
                specializations = specializations,
                onUpdate = onUpdateFilter,
                onReset = onResetFilters,
                onClose = { showFilterSheet = false }
            )
        }
    }
}

@Composable
private fun LocationPermissionCard(
    denied: Boolean,
    onEnableGps: () -> Unit,
    onEnterCity: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_clinic),
                contentDescription = "Enable location to discover nearby healthcare providers",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (denied) "Location Access Optional" else "Discover Nearby Care Automatically",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (denied) {
                    "GPS permission was denied. You can still search any city or neighborhood manually to view real nearby hospitals and clinics."
                } else {
                    stringResource(R.string.location_permission_rationale)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onEnableGps,
                    modifier = Modifier.weight(1f).testTag("enable_location_button")
                ) {
                    Text(stringResource(R.string.enable_location))
                }
                OutlinedButton(
                    onClick = onEnterCity,
                    modifier = Modifier.weight(1f).testTag("manual_city_button")
                ) {
                    Text("Enter City")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderListCard(
    provider: HealthcareProvider,
    isSaved: Boolean,
    isCompared: Boolean,
    onClick: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleCompare: () -> Unit,
    onDial: (String) -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = if (isCompared) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${provider.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge(category = provider.category)
                        VerifiedSourceChip(source = provider.dataSource)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggleSave) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isSaved) "Remove bookmark" else "Save provider",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RatingPill(rating = provider.rating, reviewCount = provider.reviewCount)

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (provider.distanceKm > 0.0) {
                            String.format(Locale.US, "%.1f km away", provider.distanceKm)
                        } else {
                            "In searched city"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (provider.openNow == true) {
                    Surface(
                        color = VerifiedEmeraldBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Open Now",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedEmerald,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (provider.openNow == false) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Closed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = provider.address,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (provider.specializations.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    provider.specializations.take(3).forEach { spec ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = spec,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = provider.consultationFeeNote
                    ?: provider.priceLevelLabel?.let { "Pricing tier: $it" }
                    ?: stringResource(R.string.fee_not_published),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!provider.phone.isNullOrBlank()) {
                        AssistChip(
                            onClick = { onDial(provider.phone) },
                            label = { Text("Call") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = "Call clinic",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    AssistChip(
                        onClick = onToggleCompare,
                        label = { Text(if (isCompared) "Comparing" else "Compare") },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.CompareArrows,
                                contentDescription = "Compare facility",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }

                TextButton(onClick = onClick) {
                    Text("Details & Book")
                }
            }
        }
    }
}

@Composable
private fun CitySearchDialog(
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit
) {
    var cityInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search City or Address") },
        text = {
            Column {
                Text(
                    text = "Enter any city, ZIP/postal code, or neighborhood to discover real nearby hospitals, clinics, and doctors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("City or area (e.g., Bengaluru, Seattle)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (cityInput.isNotBlank()) onSearch(cityInput)
                    }),
                    modifier = Modifier.fillMaxWidth().testTag("city_search_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (cityInput.isNotBlank()) onSearch(cityInput) },
                enabled = cityInput.isNotBlank()
            ) {
                Text("Search")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheetContent(
    filter: DiscoveryFilter,
    specializations: List<String>,
    onUpdate: ((DiscoveryFilter) -> DiscoveryFilter) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Filter Healthcare Providers", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onReset) { Text("Reset") }
        }

        // Distance Slider
        Column {
            Text(
                text = "Maximum Distance: ${filter.maxDistanceKm.toInt()} km",
                style = MaterialTheme.typography.titleMedium
            )
            Slider(
                value = filter.maxDistanceKm,
                onValueChange = { dist -> onUpdate { it.copy(maxDistanceKm = dist) } },
                valueRange = 2f..50f,
                steps = 11
            )
        }

        // Specialization
        Column {
            Text("Specialization", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                specializations.take(14).forEach { spec ->
                    FilterChip(
                        selected = filter.specialization == spec,
                        onClick = { onUpdate { it.copy(specialization = spec) } },
                        label = { Text(spec) }
                    )
                }
            }
        }

        // Budget Tier
        Column {
            Text("Budget Tier", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Matches facilities with verified Google price tiers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetTier.entries.forEach { tier ->
                    FilterChip(
                        selected = filter.budgetTier == tier,
                        onClick = { onUpdate { it.copy(budgetTier = tier) } },
                        label = { Text(tier.label) }
                    )
                }
            }
        }

        // Minimum Rating
        Column {
            Text("Minimum Verified Rating", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0f to "Any", 3.5f to "3.5★+", 4.0f to "4.0★+", 4.5f to "4.5★+").forEach { (valRating, label) ->
                    FilterChip(
                        selected = filter.minRating == valRating,
                        onClick = { onUpdate { it.copy(minRating = valRating) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Experience
        Column {
            Text("Minimum Verified Experience", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Only shows providers whose verified registry record states years of practice.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Any", 5 to "5+ yrs", 10 to "10+ yrs").forEach { (yrs, label) ->
                    FilterChip(
                        selected = filter.minExperienceYears == yrs,
                        onClick = { onUpdate { it.copy(minExperienceYears = yrs) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Availability
        Column {
            Text("Availability & Hours", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AvailabilityFilter.entries.forEach { avail ->
                    FilterChip(
                        selected = filter.availability == avail,
                        onClick = { onUpdate { it.copy(availability = avail) } },
                        label = { Text(avail.label) }
                    )
                }
            }
        }

        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Text("Apply Filters")
        }
    }
}
