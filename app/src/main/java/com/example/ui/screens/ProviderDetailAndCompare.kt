package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HealthcareProvider
import com.example.data.model.ProviderReview
import com.example.ui.components.CategoryBadge
import com.example.ui.components.RatingPill
import com.example.ui.components.TeamSpectrumWatermark
import com.example.ui.components.VerifiedSourceChip
import com.example.ui.theme.AmberRating
import com.example.ui.viewmodel.StreamUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProviderDetailScreen(
    provider: HealthcareProvider,
    isSaved: Boolean,
    communityReviewsState: StreamUiState<List<ProviderReview>>,
    onBack: () -> Unit,
    onToggleSave: () -> Unit,
    onBookAppointment: (
        doctorName: String?,
        specialization: String,
        preferredDate: String,
        preferredTimeWindow: String,
        visitType: String,
        reason: String
    ) -> Unit,
    onSubmitReview: (rating: Int, comment: String, visitType: String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showBookingDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Provider Profile", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleSave) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Save provider"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryBadge(category = provider.category)
                        VerifiedSourceChip(source = provider.dataSource)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    provider.npiNumber?.let { npi ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Verified NPI Credential #$npi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RatingPill(rating = provider.rating, reviewCount = provider.reviewCount)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2f km away", provider.distanceKm),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = provider.address,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            // Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showBookingDialog = true },
                    modifier = Modifier.weight(1f).testTag("open_book_appointment_button")
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Request Booking")
                }
                OutlinedButton(
                    onClick = {
                        val mapsUri = provider.googleMapsUri ?: String.format(
                            Locale.US,
                            "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                            provider.latitude, provider.longitude, provider.latitude, provider.longitude,
                            Uri.encode(provider.name)
                        )
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUri)))
                    }
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = "Open in Google Maps", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Map")
                }
            }

            // Contact, Fee & Hours Verification Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Verified Facility Information", style = MaterialTheme.typography.titleLarge)

                    InfoRow(label = "Phone", value = provider.phone ?: "Not published by facility")
                    if (!provider.phone.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${provider.phone}")))
                            }
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "Call", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call ${provider.phone}")
                        }
                    }

                    InfoRow(
                        label = "Consultation Fee",
                        value = provider.consultationFeeNote
                            ?: provider.priceLevelLabel?.let { "Tier: $it (exact fee not published)" }
                            ?: stringResource(R.string.fee_not_published)
                    )

                    InfoRow(
                        label = "Availability",
                        value = when (provider.openNow) {
                            true -> "Open now — call or send request to confirm slot"
                            false -> "Currently closed — request an upcoming date"
                            null -> stringResource(R.string.availability_call_confirm)
                        }
                    )

                    if (provider.openingHoursText.isNotEmpty()) {
                        Column {
                            Text("Operating Hours", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(4.dp))
                            provider.openingHoursText.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        InfoRow(label = "Timings", value = stringResource(R.string.hours_not_published))
                    }

                    if (!provider.website.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.website)))
                            }
                        ) {
                            Icon(Icons.Filled.Language, contentDescription = "Website", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Visit Official Website")
                        }
                    }

                    Text("Specializations", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        provider.specializations.forEach { spec ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = spec,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Reviews Section (Google Places + Verified Community Reviews)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Verified Reviews", style = MaterialTheme.typography.titleLarge)
                        TextButton(
                            onClick = { showReviewDialog = true },
                            modifier = Modifier.testTag("write_review_button")
                        ) {
                            Icon(Icons.Filled.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Write Review")
                        }
                    }

                    val communityList = (communityReviewsState as? StreamUiState.Success)?.data.orEmpty()
                    if (provider.reviews.isEmpty() && communityList.isEmpty()) {
                        Text(
                            text = "No verified reviews yet for this provider. Be the first MedCompass patient to share your experience.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        communityList.forEach { rev ->
                            ReviewItem(
                                author = rev.authorName,
                                rating = rev.rating.toDouble(),
                                subtitle = "${rev.visitType.replace('_', ' ')} • MedCompass Patient",
                                comment = rev.comment
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                        provider.reviews.forEach { rev ->
                            ReviewItem(
                                author = rev.authorName,
                                rating = rev.rating,
                                subtitle = "${rev.relativeTime} • ${rev.source}",
                                comment = rev.text
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }
            }

            TeamSpectrumWatermark()
        }
    }

    if (showBookingDialog) {
        AppointmentBookingDialog(
            provider = provider,
            onDismiss = { showBookingDialog = false },
            onConfirm = { docName, spec, date, timeWindow, visitType, reason ->
                showBookingDialog = false
                onBookAppointment(docName, spec, date, timeWindow, visitType, reason)
            }
        )
    }

    if (showReviewDialog) {
        WriteReviewDialog(
            providerName = provider.name,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, comment, visitType ->
                showReviewDialog = false
                onSubmitReview(rating, comment, visitType)
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ReviewItem(
    author: String,
    rating: Double,
    subtitle: String,
    comment: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = author, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = AmberRating, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(String.format(Locale.US, "%.1f", rating), style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (comment.isNotBlank()) {
            Text(text = comment, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun ComparisonScreenDialog(
    providers: List<HealthcareProvider>,
    onDismiss: () -> Unit,
    onSelectProvider: (HealthcareProvider) -> Unit
) {
    BackHandler { onDismiss() }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Hospital & Clinic Comparison", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onDismiss) { Text("Close") }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    providers.forEach { p ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.width(235.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CategoryBadge(category = p.category)
                                Text(
                                    text = p.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    minLines = 2
                                )
                                HorizontalDivider()
                                CompareMetric("Distance", String.format(Locale.US, "%.1f km", p.distanceKm))
                                CompareMetric(
                                    "Verified Rating",
                                    p.rating?.let { String.format(Locale.US, "%.1f★ (%d)", it, p.reviewCount ?: 0) } ?: "Not published"
                                )
                                CompareMetric(
                                    "Open Status",
                                    when (p.openNow) {
                                        true -> "Open Now"
                                        false -> "Closed"
                                        null -> p.openingHoursText.firstOrNull() ?: "Not published"
                                    }
                                )
                                CompareMetric(
                                    "Fee / Price Tier",
                                    p.consultationFeeNote ?: p.priceLevelLabel ?: "Not published"
                                )
                                CompareMetric(
                                    "Emergency 24/7",
                                    when (p.emergencyService) {
                                        true -> "Yes"
                                        false -> "No"
                                        null -> "Not listed"
                                    }
                                )
                                CompareMetric(
                                    "Wheelchair Access",
                                    when (p.wheelchairAccessible) {
                                        true -> "Accessible"
                                        false -> "Not accessible"
                                        null -> "Not listed"
                                    }
                                )
                                CompareMetric("Specialties", p.specializations.take(2).joinToString(", "))
                                CompareMetric("Phone", p.phone ?: "Not listed")
                                CompareMetric("Data Source", p.dataSource)

                                Button(
                                    onClick = { onSelectProvider(p) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("View & Book")
                                }
                            }
                        }
                    }
                }

                TeamSpectrumWatermark()
            }
        }
    }
}

@Composable
private fun CompareMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AppointmentBookingDialog(
    provider: HealthcareProvider,
    onDismiss: () -> Unit,
    onConfirm: (
        doctorName: String?,
        specialization: String,
        preferredDate: String,
        preferredTimeWindow: String,
        visitType: String,
        reason: String
    ) -> Unit
) {
    var doctorName by remember {
        mutableStateOf(if (provider.category == com.example.data.model.ProviderCategory.DOCTOR) provider.name else "")
    }
    var specialization by remember {
        mutableStateOf(provider.specializations.firstOrNull() ?: "General Consultation")
    }
    var preferredDate by remember { mutableStateOf("2026-12-12") }
    var timeWindow by remember { mutableStateOf("Morning (9 AM - 12 PM)") }
    var visitType by remember { mutableStateOf("IN_PERSON") }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Appointment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Submits a booking request to your account. Confirm final slot availability with the clinic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = specialization,
                    onValueChange = { specialization = it },
                    label = { Text("Specialization") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = doctorName,
                    onValueChange = { doctorName = it },
                    label = { Text("Preferred Doctor (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = preferredDate,
                    onValueChange = { preferredDate = it },
                    label = { Text("Preferred Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Time Window", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Morning (9 AM - 12 PM)", "Afternoon (12 PM - 4 PM)", "Evening (4 PM - 7 PM)").forEach { w ->
                        FilterChip(
                            selected = timeWindow == w,
                            onClick = { timeWindow = w },
                            label = { Text(w) }
                        )
                    }
                }
                Text("Visit Type", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = visitType == "IN_PERSON",
                        onClick = { visitType = "IN_PERSON" },
                        label = { Text("In-Person") }
                    )
                    FilterChip(
                        selected = visitType == "TELEHEALTH",
                        onClick = { visitType = "TELEHEALTH" },
                        label = { Text("Telehealth") }
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason for visit *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("booking_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        doctorName.takeIf { it.isNotBlank() },
                        specialization,
                        preferredDate,
                        timeWindow,
                        visitType,
                        reason
                    )
                },
                enabled = preferredDate.isNotBlank() && reason.isNotBlank() && specialization.isNotBlank(),
                modifier = Modifier.testTag("confirm_booking_button")
            ) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun WriteReviewDialog(
    providerName: String,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, comment: String, visitType: String) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var visitType by remember { mutableStateOf("IN_PERSON") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review $providerName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rating", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "$star stars",
                                tint = if (star <= rating) AmberRating else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = visitType == "IN_PERSON",
                        onClick = { visitType = "IN_PERSON" },
                        label = { Text("In-Person") }
                    )
                    FilterChip(
                        selected = visitType == "TELEHEALTH",
                        onClick = { visitType = "TELEHEALTH" },
                        label = { Text("Telehealth") }
                    )
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Share your verified experience *") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("review_comment_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment, visitType) },
                enabled = comment.trim().length >= 3,
                modifier = Modifier.testTag("submit_review_button")
            ) {
                Text("Post Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
