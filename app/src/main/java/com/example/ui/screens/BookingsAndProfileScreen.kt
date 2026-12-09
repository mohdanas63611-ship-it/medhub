package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Appointment
import com.example.data.model.BudgetTier
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderCategory
import com.example.data.model.SavedProvider
import com.example.data.model.UserProfile
import com.example.ui.components.CategoryBadge
import com.example.ui.components.RatingPill
import com.example.ui.components.TeamSpectrumWatermark
import com.example.ui.components.VerifiedSourceChip
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import com.example.ui.viewmodel.StreamUiState

@Composable
fun BookingsAndProfileScreen(
    userDisplayName: String,
    userEmail: String?,
    userProfile: UserProfile?,
    appointmentsState: StreamUiState<List<Appointment>>,
    savedProvidersState: StreamUiState<List<SavedProvider>>,
    onCancelAppointment: (String) -> Unit,
    onOpenSavedProvider: (HealthcareProvider) -> Unit,
    onSavePreferences: (preferredSpecialty: String, maxDistanceKm: Int, budgetTier: BudgetTier) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Appointments") },
                icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                modifier = Modifier.testTag("bookings_tab")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Saved") },
                icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                modifier = Modifier.testTag("saved_tab")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Profile") },
                icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                modifier = Modifier.testTag("profile_tab")
            )
        }

        when (selectedTab) {
            0 -> AppointmentsTab(appointmentsState = appointmentsState, onCancel = onCancelAppointment)
            1 -> SavedTab(savedProvidersState = savedProvidersState, onOpen = onOpenSavedProvider)
            else -> ProfileTab(
                displayName = userDisplayName,
                email = userEmail,
                userProfile = userProfile,
                onSavePreferences = onSavePreferences,
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun AppointmentsTab(
    appointmentsState: StreamUiState<List<Appointment>>,
    onCancel: (String) -> Unit
) {
    val context = LocalContext.current
    when (appointmentsState) {
        is StreamUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is StreamUiState.Error -> {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                Text(appointmentsState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is StreamUiState.Success -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (appointmentsState.data.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text("No Appointment Requests Yet", style = MaterialTheme.typography.titleLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Select any hospital, clinic, or verified doctor in Discover or Map to submit an appointment request.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(appointmentsState.data, key = { it.id }) { appt ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = appt.facilityName,
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = when (appt.status) {
                                            "CANCELLED" -> MaterialTheme.colorScheme.errorContainer
                                            "CONFIRMED" -> VerifiedEmeraldBg
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = appt.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (appt.status) {
                                                "CANCELLED" -> MaterialTheme.colorScheme.onErrorContainer
                                                "CONFIRMED" -> VerifiedEmerald
                                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${appt.specialization} • ${appt.visitType.replace('_', ' ')}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                appt.doctorName?.let { doc ->
                                    Text("Doctor: $doc", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    text = "${appt.preferredDate} • ${appt.preferredTimeWindow}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = appt.facilityAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Reason: ${appt.reason}",
                                    style = MaterialTheme.typography.bodySmall
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (!appt.facilityPhone.isNullOrBlank()) {
                                        TextButton(
                                            onClick = {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:${appt.facilityPhone}"))
                                                )
                                            }
                                        ) {
                                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Call Clinic")
                                        }
                                    }
                                    if (appt.status != "CANCELLED") {
                                        TextButton(onClick = { onCancel(appt.id) }) {
                                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    TeamSpectrumWatermark()
                }
            }
        }
    }
}

@Composable
private fun SavedTab(
    savedProvidersState: StreamUiState<List<SavedProvider>>,
    onOpen: (HealthcareProvider) -> Unit
) {
    when (savedProvidersState) {
        is StreamUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is StreamUiState.Error -> {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                Text(savedProvidersState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is StreamUiState.Success -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (savedProvidersState.data.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text("No Saved Providers", style = MaterialTheme.typography.titleLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tap the bookmark icon on any hospital, clinic, or doctor card to keep them synced across devices.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(savedProvidersState.data, key = { it.id }) { saved ->
                        val cat = enumValues<ProviderCategory>().firstOrNull { it.name == saved.category }
                            ?: ProviderCategory.CLINIC
                        val asProvider = HealthcareProvider(
                            id = saved.providerId.ifBlank { saved.id },
                            name = saved.name,
                            category = cat,
                            address = saved.address,
                            phone = saved.phone,
                            latitude = saved.latitude,
                            longitude = saved.longitude,
                            distanceKm = 0.0,
                            specializations = listOf(saved.specialization).filter { it.isNotBlank() },
                            rating = saved.rating,
                            reviewCount = saved.reviewCount?.toInt(),
                            dataSource = saved.source.ifBlank { "Saved" }
                        )
                        Card(
                            onClick = { onOpen(asProvider) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CategoryBadge(category = cat)
                                    VerifiedSourceChip(source = saved.source)
                                    RatingPill(rating = saved.rating, reviewCount = saved.reviewCount?.toInt())
                                }
                                Text(saved.name, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = saved.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item { TeamSpectrumWatermark() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileTab(
    displayName: String,
    email: String?,
    userProfile: UserProfile?,
    onSavePreferences: (preferredSpecialty: String, maxDistanceKm: Int, budgetTier: BudgetTier) -> Unit,
    onSignOut: () -> Unit
) {
    var prefSpecialty by remember(userProfile) {
        mutableStateOf(userProfile?.preferredSpecialty.orEmpty())
    }
    var maxDistance by remember(userProfile) {
        mutableFloatStateOf((userProfile?.maxDistanceKm ?: 15L).toFloat())
    }
    var budgetTier by remember(userProfile) {
        mutableStateOf(
            enumValues<BudgetTier>().firstOrNull { it.name == userProfile?.budgetTier } ?: BudgetTier.ANY
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(displayName, style = MaterialTheme.typography.headlineSmall)
                if (!email.isNullOrBlank()) {
                    Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Saved Care Preferences", style = MaterialTheme.typography.titleLarge)

                OutlinedTextField(
                    value = prefSpecialty,
                    onValueChange = { prefSpecialty = it },
                    label = { Text("Preferred Medical Specialty") },
                    placeholder = { Text("e.g., Cardiology, Pediatrics") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Preferred Radius: ${maxDistance.toInt()} km",
                    style = MaterialTheme.typography.titleMedium
                )
                Slider(
                    value = maxDistance,
                    onValueChange = { maxDistance = it },
                    valueRange = 2f..50f,
                    steps = 11
                )

                Text("Budget Preference", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BudgetTier.entries.forEach { tier ->
                        FilterChip(
                            selected = budgetTier == tier,
                            onClick = { budgetTier = tier },
                            label = { Text(tier.label) }
                        )
                    }
                }

                Button(
                    onClick = { onSavePreferences(prefSpecialty, maxDistance.toInt(), budgetTier) },
                    modifier = Modifier.fillMaxWidth().testTag("save_preferences_button")
                ) {
                    Text("Save Preferences to Cloud")
                }
            }
        }

        TeamSpectrumWatermark()
    }
}
