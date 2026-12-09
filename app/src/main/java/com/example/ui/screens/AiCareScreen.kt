package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.HealthcareProvider
import com.example.data.model.PersistedChatMessage
import com.example.ui.components.TeamSpectrumWatermark
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import com.example.ui.viewmodel.ChatStreamUiState
import com.example.ui.viewmodel.RecommendationUiState
import com.example.ui.viewmodel.StreamUiState

@Composable
fun AiCareScreen(
    providers: List<HealthcareProvider>,
    recommendationState: RecommendationUiState,
    chatMessagesState: StreamUiState<List<PersistedChatMessage>>,
    chatStreamState: ChatStreamUiState,
    onRunRecommendation: (String) -> Unit,
    onSendChat: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenProviderById: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("AI Matchmaker") },
                icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                modifier = Modifier.testTag("ai_matchmaker_tab")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Care Chat") },
                icon = { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null) },
                modifier = Modifier.testTag("ai_chat_tab")
            )
        }

        if (selectedTab == 0) {
            AiMatchmakerPane(
                providerCount = providers.size,
                recommendationState = recommendationState,
                onRunRecommendation = onRunRecommendation,
                onOpenProviderById = onOpenProviderById
            )
        } else {
            CareChatPane(
                chatMessagesState = chatMessagesState,
                chatStreamState = chatStreamState,
                onSendChat = onSendChat,
                onClearChat = onClearChat
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiMatchmakerPane(
    providerCount: Int,
    recommendationState: RecommendationUiState,
    onRunRecommendation: (String) -> Unit,
    onOpenProviderById: (String) -> Unit
) {
    var needsInput by remember { mutableStateOf("") }
    val quickNeeds = listOf(
        "General health checkup nearby",
        "24/7 emergency hospital close by",
        "Dental checkup & cleaning",
        "Pediatric consultation for fever",
        "Orthopedic joint pain evaluation"
    )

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
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Gemini Provider Matchmaker",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text = "Describe your symptoms, specialty need, or budget preference. Gemini analyzes the $providerCount verified local providers discovered around you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = needsInput,
                    onValueChange = { needsInput = it },
                    label = { Text("What care are you looking for?") },
                    placeholder = { Text("e.g., Cardiologist or hospital open now within 10 km") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("ai_needs_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickNeeds.forEach { sample ->
                        AssistChip(
                            onClick = { needsInput = sample },
                            label = { Text(sample) }
                        )
                    }
                }

                Button(
                    onClick = { onRunRecommendation(needsInput) },
                    enabled = providerCount > 0 && recommendationState !is RecommendationUiState.Loading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_ai_recommend_button")
                ) {
                    if (recommendationState is RecommendationUiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Matching verified providers...")
                    } else {
                        Text("Suggest Best Providers")
                    }
                }
            }
        }

        when (recommendationState) {
            is RecommendationUiState.Idle -> {
                if (providerCount == 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Discover nearby hospitals or clinics in the Discover tab first so Gemini can match real local facilities.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            is RecommendationUiState.Loading -> Unit

            is RecommendationUiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = recommendationState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            is RecommendationUiState.Success -> {
                val res = recommendationState.result
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Recommendation Summary", style = MaterialTheme.typography.titleMedium)
                        Text(res.topSummary, style = MaterialTheme.typography.bodyMedium)
                        if (res.urgencyNotice.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.HealthAndSafety,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(res.urgencyNotice, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                res.matches.forEach { match ->
                    Card(
                        onClick = { onOpenProviderById(match.providerId) },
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
                                    text = match.providerName,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = VerifiedEmeraldBg,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${match.matchScore}% Match",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VerifiedEmerald,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(match.whyMatched, style = MaterialTheme.typography.bodyMedium)
                            if (match.cautionOrNote.isNotBlank()) {
                                Text(
                                    text = match.cautionOrNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (res.suggestedQuestions.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Questions to Ask the Clinic", style = MaterialTheme.typography.titleMedium)
                            res.suggestedQuestions.forEach { q ->
                                Text("• $q", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        TeamSpectrumWatermark()
    }
}

@Composable
private fun CareChatPane(
    chatMessagesState: StreamUiState<List<PersistedChatMessage>>,
    chatStreamState: ChatStreamUiState,
    onSendChat: (String) -> Unit,
    onClearChat: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val messages = (chatMessagesState as? StreamUiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, chatStreamState) {
        val total = messages.size + if (chatStreamState is ChatStreamUiState.Streaming) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val starterPrompts = listOf(
        "Which nearby hospital is best for urgent care?",
        "What questions should I ask before booking?",
        "What specialist should I see for chest tightness or palpitations?"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Gemini Care Navigator (Multi-turn)",
                style = MaterialTheme.typography.titleMedium
            )
            if (messages.isNotEmpty()) {
                IconButton(onClick = onClearChat) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear chat history")
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && chatStreamState is ChatStreamUiState.Idle) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ask MedCompass Care Navigator",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "I maintain your conversation history and recommend only real nearby facilities discovered around you. For emergencies, always call local emergency services.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id.ifBlank { it.text.hashCode().toString() } }) { msg ->
                ChatBubble(
                    isUser = msg.role == "USER",
                    text = msg.text,
                    facilityBadges = msg.recommendedFacilityNames
                )
            }

            if (chatStreamState is ChatStreamUiState.Loading) {
                item {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Thinking...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (chatStreamState is ChatStreamUiState.Streaming) {
                item {
                    ChatBubble(
                        isUser = false,
                        text = chatStreamState.partialText,
                        facilityBadges = emptyList()
                    )
                }
            } else if (chatStreamState is ChatStreamUiState.Error) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = chatStreamState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Starter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            starterPrompts.forEach { prompt ->
                AssistChip(
                    onClick = {
                        onSendChat(prompt)
                    },
                    label = { Text(prompt) }
                )
            }
        }

        // Message Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Ask about symptoms, specialties, or clinics...") },
                maxLines = 3,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).testTag("chat_message_input")
            )
            Surface(
                onClick = {
                    val toSend = draft.trim()
                    if (toSend.isNotBlank()) {
                        draft = ""
                        onSendChat(toSend)
                    }
                },
                enabled = draft.isNotBlank() && chatStreamState !is ChatStreamUiState.Loading && chatStreamState !is ChatStreamUiState.Streaming,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(50.dp).testTag("chat_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        TeamSpectrumWatermark(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    facilityBadges: List<String>
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (facilityBadges.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        facilityBadges.forEach { name ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
