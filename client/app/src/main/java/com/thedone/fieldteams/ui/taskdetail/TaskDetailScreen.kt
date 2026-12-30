package com.thedone.fieldteams.ui.taskdetail

import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.ui.components.SyncStatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    viewModel: TaskDetailViewModel,
    onBack: () -> Unit,
) {

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.feedbackMessage) {
        state.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onFeedbackShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Görev Detayı") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Geri") }
                },
                actions = {
                    SyncStatusBadge(
                        status = state.syncStatus,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // reject
            state.rejectionReason?.let { reason ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Son işlem reddedildi: $reason",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }

            }

            // header,des,field ...
            Text(state.title, style = MaterialTheme.typography.headlineSmall)
            Text(state.description, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "Ekip: ${state.teamName} • Durum: ${state.status.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.dueDate?.let { due ->
                Text(
                    text = "Son Tarih: $due",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // ATANDI -> BAŞLADI -> -TAMAMLANDI
            if (state.allowedNextStatuses.isNotEmpty()) {
                val next = state.allowedNextStatuses.first()
                val enabled = next != TaskStatus.COMPLETED || state.canComplete
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { viewModel.onStatusSelected(next) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Durumu '${next.label}' Yap") }

                    if (!enabled) {
                        Text(
                            text = "Notu olmayan görev tamamlanamaz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // öncelik seçimi
            Text("Öncelik", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskPriority.entries.forEach { priority ->
                    FilterChip(
                        selected = state.priority == priority,
                        { viewModel.onPrioritySelected(priority) },
                        enabled = state.canChangePriority,
                        label = { Text(priority.label) }
                    )
                }
            }

            if (!state.canChangePriority) {
                Text(
                    text = "Tamamlanan görevin önceliği değiştirilemez.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text("Notlar (${state.notes.size})", style = MaterialTheme.typography.titleMedium)
            state.notes.forEach { note ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(note.text, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = note.createdAtIso,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }


            OutlinedTextField(
                value = state.noteInput,
                onValueChange = viewModel::onNoteInputChanged,
                label = { Text("Yeni not ekle") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = viewModel::onAddNote,
                enabled = state.noteInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Not Ekle") }


        }
    }

    // çakışma çözümm
    state.conflict?.let { conflictUi ->
        ConflictResolutionDialog(
            conflictUi = conflictUi,
            onAcceptServer = { viewModel.onResolveConflict(keepLocal = false) },
            onKeepLocal = { viewModel.onResolveConflict(keepLocal = true) }
        )
    }
}

@Composable
private fun ConflictResolutionDialog(
    conflictUi: ConflictUi,
    onAcceptServer: () -> Unit,
    onKeepLocal: () -> Unit,
) {
    val info = conflictUi.info
    AlertDialog(
        onDismissRequest = {}, // Kullanıcı karar vermeden kapanmasın
        title = { Text("Çakışma Tespit Edildi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(info.reason, style = MaterialTheme.typography.bodyMedium)
                Text("Senin seçimin: ${info.localValue}")
                Text("Sunucudaki güncel değer: ${info.serverValue} (v${info.serverVersion})")
                conflictUi.keepLocalBlockedReason?.let { blocked ->
                    Text(
                        text = blocked,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onAcceptServer) {
                Text("Sunucuyu Kabul Et")
            }
        },
        confirmButton = {
            Button(
                onClick = onKeepLocal,
                enabled = conflictUi.canKeepLocal
            ) {
                Text("Benim Değerimi Koru")
            }
        }
    )
}
