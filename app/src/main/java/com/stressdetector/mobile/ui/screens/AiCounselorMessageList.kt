package com.stressdetector.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.domain.voice.VoiceOutputState
import com.stressdetector.mobile.ml.llm.ModelDownloadState
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.viewmodels.CounselorPhase
import com.stressdetector.mobile.ui.viewmodels.CrisisPersistenceState

@Composable
internal fun CounselorMessageList(model: CounselorScreenModel, innerPadding: PaddingValues) {
    val horizontalPadding = counselorHorizontalPadding(model.navigation.windowSizeClass)
    LazyColumn(
        state = model.layout.listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .widthIn(max = AppSpacing.ReadableContent)
            .padding(horizontal = horizontalPadding),
        contentPadding = PaddingValues(top = AppSpacing.Small, bottom = AppSpacing.Compact),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
    ) { counselorMessageItems(model) }
}

private fun LazyListScope.counselorMessageItems(model: CounselorScreenModel) {
    val runtime = model.runtime
    val state = runtime.state
    if (!state.isModelReady && state.phase != CounselorPhase.CRISIS_ESCALATION) {
        item {
            ModelMissingCard(
                downloadState = state.modelDownloadState,
                onNavigateToProfile = model.navigation.onNavigateToProfile,
                showQuickAlternatives = state.messages.isEmpty(),
                onOpenAssessments = model.navigation.onOpenAssessments,
                onNavigateToLibrary = model.navigation.onNavigateToLibrary
            )
        }
    }
    (state.crisisPersistenceState as? CrisisPersistenceState.RetryableFailure)?.let { failure ->
        item { CrisisPersistenceRetryCard(failure.message, runtime.viewModel::retryCrisisPersistence) }
    }
    if (state.messages.isEmpty() && state.isModelReady && !state.canCancel) {
        item { emptyChatState() }
    }
    items(state.messages, key = { it.id }) { message ->
        ChatMessageBubble(
            message = message,
            actions = ChatMessageActions(
                isSpeaking = isSpeaking(state, message),
                isVoiceStopping = state.voicePlayback.activeMessageId == message.id &&
                    state.voiceOutputState is VoiceOutputState.Stopping,
                onSpeak = runtime.viewModel::toggleVoiceReply,
                onStopSpeaking = runtime.viewModel::stopVoiceReply,
                onOpenCitation = { rawUrl -> openCitation(model.layout.context, rawUrl) },
                onOpenCrisisSupport = { action -> openCrisisSupport(model.layout.context, action) },
                onOpenAssessment = model.navigation.onOpenAssessment,
                onContinueResponse = runtime.viewModel::continueResponse,
                onReviewPlan = { id, status -> runtime.viewModel.reviewCounselingPlan(id, status) },
                onRequestPlanRevision = { id -> model.dialogs.onPlanRevisionMessageIdChanged(id) },
                onStartJournal = { msgId, prompt -> runtime.viewModel.openJournalSheet(msgId, prompt) },
                onAcceptGoal = { msgId, goal -> runtime.viewModel.acceptGoalSuggestion(msgId, goal) },
                onRespondRecommendation = { msgId, payload, status ->
                    runtime.viewModel.respondToAssessmentRecommendation(msgId, payload, status)
                }
            )
        )
    }
    state.statusMessage?.takeIf { state.isModelReady || state.phase != CounselorPhase.MODEL_MISSING }
        ?.let { message -> item(key = "turn-status") { StatusMessageItem(model, message) } }
}

@Composable
private fun StatusMessageItem(model: CounselorScreenModel, message: String) {
    val state = model.runtime.state
    if (!state.canCancel && (state.phase == CounselorPhase.ERROR || state.phase == CounselorPhase.RETRIEVAL_UNAVAILABLE)) {
        RuntimeErrorCard(
            message = message,
            technicalMessage = state.runtimeTechnicalMessage,
            showTechnicalDetails = model.dialogs.showTechnicalDetails,
            onToggleTechnicalDetails = {
                model.dialogs.onTechnicalDetailsChanged(!model.dialogs.showTechnicalDetails)
            },
            actions = RuntimeRecoveryActions(
                onRetry = model.runtime.viewModel::retryLastMessage,
                onSelectDocument = if (state.phase == CounselorPhase.RETRIEVAL_UNAVAILABLE) model.navigation.onNavigateToLibrary else null,
                onSearchWeb = if (state.phase == CounselorPhase.RETRIEVAL_UNAVAILABLE) model.runtime.viewModel::requestWebFallback else null
            )
        )
    } else {
        if (state.isRetrieving) CircularProgressIndicator(modifier = Modifier.size(24.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun ModelMissingCard(
    downloadState: ModelDownloadState,
    onNavigateToProfile: () -> Unit,
    showQuickAlternatives: Boolean = false,
    onOpenAssessments: () -> Unit = {},
    onNavigateToLibrary: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
                Text("Asisten AI belum siap", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    modelDownloadMessage(downloadState),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onNavigateToProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Unduh asisten AI" }
                ) { Text("Unduh Asisten AI") }
            }
        }
        if (showQuickAlternatives) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                    Text(
                        "Tersedia sekarang",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Sambil menyiapkan model, Anda tetap dapat mengisi kuesioner atau membaca panduan lokal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                        OutlinedButton(
                            onClick = onOpenAssessments,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Isi Asesmen") }
                        OutlinedButton(
                            onClick = onNavigateToLibrary,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Buka Pustaka") }
                    }
                }
            }
        }
    }
}

private fun modelDownloadMessage(downloadState: ModelDownloadState): String = when (downloadState) {
    is ModelDownloadState.Verifying -> "Model sedang diverifikasi. AI+ akan siap sebentar lagi."
    is ModelDownloadState.Downloading -> "Model sedang diunduh di latar belakang."
    is ModelDownloadState.WaitingForNetwork -> downloadState.message
    is ModelDownloadState.TransferRetry -> "Pengunduhan sempat terganggu: ${downloadState.message}"
    else -> "Unduh model AI lokal untuk mulai berdiskusi secara privat di perangkat Anda."
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun RuntimeErrorCard(
    message: String,
    technicalMessage: String?,
    showTechnicalDetails: Boolean,
    onToggleTechnicalDetails: () -> Unit,
    actions: RuntimeRecoveryActions
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = actions.onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text("Coba lagi") }
                if (technicalMessage != null || actions.onSelectDocument != null || actions.onSearchWeb != null) {
                    TextButton(
                        onClick = onToggleTechnicalDetails,
                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                            stateDescription = if (showTechnicalDetails) "Detail teknis terbuka" else "Detail teknis tertutup"
                        }
                    ) {
                        Text(if (showTechnicalDetails) "Tutup opsi" else "Opsi lainnya")
                    }
                }
                if (showTechnicalDetails) {
                    actions.onSelectDocument?.let {
                        TextButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) { Text("Dokumen") }
                    }
                    actions.onSearchWeb?.let {
                        TextButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cari sumber web") }
                    }
                }
            }
            if (showTechnicalDetails && !technicalMessage.isNullOrBlank()) {
                Text(
                    technicalMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

private data class RuntimeRecoveryActions(val onRetry: () -> Unit, val onSelectDocument: (() -> Unit)?, val onSearchWeb: (() -> Unit)?)

@Composable
private fun emptyChatState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Ada yang ingin kamu ceritakan?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(
            "Bisa bercerita, berdiskusi, atau meminta dukungan untuk menghadapi stres. Pesan diproses secara lokal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CrisisPersistenceRetryCard(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onRetry) { Text("Coba simpan lagi") }
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}
