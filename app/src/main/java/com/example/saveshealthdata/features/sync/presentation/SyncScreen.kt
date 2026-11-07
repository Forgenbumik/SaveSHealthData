package com.example.saveshealthdata.features.sync.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saveshealthdata.core.health.HealthAvailability
import com.example.saveshealthdata.core.health.HealthConnection
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SyncScreen(
    onBack: () -> Unit,
    healthConnection: HealthConnection = koinInject(),
    viewModel: SyncViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val scope = rememberCoroutineScope()
    val contract = remember(healthConnection) {
        healthConnection.permissionContract()
    }
    val permissionLauncher = rememberLauncherForActivityResult(contract) { granted ->
        if (granted.containsAll(healthConnection.readPermissions)) {
            viewModel.syncNew()
        } else {
            viewModel.reportAccessError(
                "Разрешение Health Connect не предоставлено.",
            )
        }
    }

    SyncContent(
        state = state,
        onUrlChange = viewModel::changeUrl,
        onAdd = viewModel::add,
        onSyncNew = {
            scope.launch {
                try {
                    when (healthConnection.availability()) {
                        HealthAvailability.AVAILABLE -> {
                            if (healthConnection.hasReadPermission()) {
                                viewModel.syncNew()
                            } else {
                                permissionLauncher.launch(
                                    healthConnection.readPermissions,
                                )
                            }
                        }
                        HealthAvailability.UPDATE_REQUIRED -> {
                            viewModel.reportAccessError(
                                "Установите или обновите Health Connect.",
                            )
                        }
                        HealthAvailability.UNAVAILABLE -> {
                            viewModel.reportAccessError(
                                "Health Connect недоступен на этом устройстве.",
                            )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    viewModel.reportAccessError(
                        "Не удалось проверить доступ к Health Connect.",
                    )
                }
            }
        },
        onBack = onBack,
    )
}

@Composable
fun SyncContent(
    state: SyncUiState,
    onUrlChange: (String) -> Unit,
    onAdd: () -> Unit,
    onSyncNew: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Синхронизация", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Читаются доступные тренировки Hevy за последние 30 дней. " +
                "Расширенная история Health Connect не запрашивается.",
        )
        Button(onClick = onSyncNew, enabled = !state.busy) {
            Text("Синхронизировать новые")
        }
        state.lastSuccessfulSyncAt?.let { epochMs ->
            Text("Последняя успешная синхронизация: ${formatTime(epochMs)}")
        }
        state.summary?.let { summary ->
            Text(
                "Проверено: ${summary.scanned}; ссылок: ${summary.linksFound}; " +
                    "новых: ${summary.added}; пропущено: ${summary.skipped}; " +
                    "ошибок: ${summary.failed}.",
            )
        }
        Text("Добавить по ссылке", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.url,
            onValueChange = onUrlChange,
            enabled = !state.busy,
            label = { Text("Публичная ссылка Hevy") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onAdd,
            enabled = !state.busy && state.url.isNotBlank(),
        ) {
            Text("Добавить по ссылке")
        }
        if (state.busy) Text("Выполняется операция…")
        state.message?.let { message ->
            Text(
                text = message,
                color = if (state.error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Button(onClick = onBack, enabled = !state.busy) {
            Text("Назад")
        }
    }
}

private fun formatTime(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
