package com.example.saveshealthdata.features.workouts.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saveshealthdata.core.files.DocumentWriter
import com.example.saveshealthdata.core.health.HealthAvailability
import com.example.saveshealthdata.core.health.HealthConnection
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.androidx.compose.koinViewModel

@Composable
fun WorkoutsScreen(
    modifier: Modifier = Modifier,
    healthConnection: HealthConnection = koinInject(),
    documentWriter: DocumentWriter = koinInject(),
    vm: WorkoutsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permissionContract = remember(healthConnection) { healthConnection.permissionContract() }
    val permissionLauncher = rememberLauncherForActivityResult(permissionContract) { granted ->
        vm.connectionResult(granted.containsAll(healthConnection.readPermissions))
    }

    LaunchedEffect(healthConnection) {
        if (!state.connected && !state.busy) {
            try {
                val granted = healthConnection.hasReadPermission()
                vm.connectionResult(granted, showDenial = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                vm.reportMessage(error.message ?: "Could not check Health Connect access")
            }
        }
    }

    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        pickerOpen = false
        if (uri == null) {
            vm.takeExport()
            vm.reportMessage("Save cancelled")
        } else {
            vm.saveExport { content -> documentWriter.write(uri, content) }
        }
    }
    LaunchedEffect(state.pendingExport, pickerOpen) {
        val export = state.pendingExport
        if (export != null && !pickerOpen) {
            pickerOpen = true
            exportLauncher.launch(export.fileName)
        }
    }

    WorkoutsContent(
        state = state,
        onConnect = {
            vm.connecting()
            scope.launch {
                try {
                    when (healthConnection.availability()) {
                        HealthAvailability.AVAILABLE -> {
                            if (healthConnection.hasReadPermission()) vm.connectionResult(true)
                            else permissionLauncher.launch(healthConnection.readPermissions)
                        }
                        HealthAvailability.UPDATE_REQUIRED -> vm.connectionResult(false, "Install or update Health Connect.")
                        HealthAvailability.UNAVAILABLE -> vm.connectionResult(false, "Health Connect is unavailable on this device or profile.")
                    }
                } catch (cancelled: CancellationException) {
                    vm.connectionResult(false, "Connection request cancelled. Try again.")
                    throw cancelled
                } catch (error: Exception) {
                    vm.connectionResult(false, error.message ?: "Could not open Health Connect permissions")
                }
            }
        },
        onSettings = {
            try {
                context.startActivity(healthConnection.settingsIntent())
            } catch (_: Exception) {
                vm.reportMessage("Open Health Connect from your phone settings or Google Play.")
            }
        },
        onDatesChanged = vm::changeDates,
        onLoad = vm::load,
        onExport = vm::prepareExport,
        onLoadDetails = vm::loadDetails,
        onLoadAllDetails = vm::loadAllDetails,
        modifier = modifier,
    )
}

@Composable
private fun WorkoutsContent(
    state: WorkoutsState,
    onConnect: () -> Unit,
    onSettings: () -> Unit,
    onDatesChanged: (String, String) -> Unit,
    onLoad: () -> Unit,
    onExport: () -> Unit,
    onLoadDetails: (WorkoutSummary) -> Unit,
    onLoadAllDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.busy && state.pendingExport == null
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Hevy workouts", style = MaterialTheme.typography.headlineSmall)
            Text("Records are read from Health Connect ExerciseSessionRecord entries written by Hevy.")
        }
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.message?.let { message -> item { SelectionContainer { Text(message) } } }
        if (!state.connected) {
            item {
                Button(onClick = onConnect, enabled = enabled) { Text("Allow workout access") }
                OutlinedButton(onClick = onSettings, enabled = enabled) { Text("Open or install Health Connect") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.firstDate,
                    onValueChange = { onDatesChanged(it, state.lastDate) },
                    label = { Text("From") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.lastDate,
                    onValueChange = { onDatesChanged(state.firstDate, it) },
                    label = { Text("Through") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
            }
            Text("Time zone: ${state.zoneId}. Both dates are included.")
        }
        item {
            Button(onClick = onLoad, enabled = enabled && state.connected) { Text("Read Hevy workouts") }
            OutlinedButton(
                onClick = onExport,
                enabled = enabled && state.connected && state.loadedRange != null,
            ) { Text("Save period as JSON") }
        }
        state.loadedRange?.let { range ->
            item {
                Text("Hevy records from ${range.first} through ${range.last}: ${state.workouts.size}",
                    style = MaterialTheme.typography.titleMedium)
                if (state.workouts.isEmpty()) Text("No Hevy workouts found in this date range.")
                val withUrl = state.workouts.count { it.workoutUrl != null }
                Text("With workout URL: $withUrl")
                OutlinedButton(onClick = onLoadAllDetails, enabled = enabled && withUrl > 0) { Text("Get all workout details") }
            }
        }
        items(state.workouts, key = { it.id }) { workout ->
            HevyWorkoutCard(workout, state.details[workout.id] ?: WorkoutDetailsState.NotLoaded, { onLoadDetails(workout) })
        }
    }
}

@Composable
private fun HevyWorkoutCard(workout: WorkoutSummary, details: WorkoutDetailsState, onLoadDetails: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Card(Modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("title: ${workout.title}")
                Text("notes: ${workout.notes}")
                Text("startTime: ${workout.startTime}")
                Text("metadata.id: ${workout.id}")
                Text("metadata.dataOrigin: ${workout.dataOrigin}")
                val url = workout.workoutUrl
                if (url == null) {
                    Text("No URL found in notes")
                } else {
                    Text(
                        text = url,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { uriHandler.openUri(url) },
                    )
                    Button(onClick = { uriHandler.openUri(url) }) { Text("Open Hevy workout") }
                    Button(onClick = onLoadDetails, enabled = details !is WorkoutDetailsState.Loading) { Text("Get workout details") }
                }
                when (details) {
                    WorkoutDetailsState.NotLoaded -> Unit
                    WorkoutDetailsState.Loading -> Text("Loading workout page…")
                    is WorkoutDetailsState.Failed -> Text("Could not read workout: ${details.message}", color = MaterialTheme.colorScheme.error)
                    is WorkoutDetailsState.Loaded -> {
                        val parsed = details.result
                        Text("Workout: ${parsed.workout.title ?: "(untitled)"}", style = MaterialTheme.typography.titleMedium)
                        Text("Date: ${parsed.workout.date.rawValue}")
                        Text("Parser: ${parsed.strategy}")
                        if (parsed.missingFields.isNotEmpty()) Text("Missing: ${parsed.missingFields.joinToString()}")
                        parsed.workout.exercises.forEach { exercise ->
                            Text("${exercise.order}. ${exercise.title}", style = MaterialTheme.typography.titleSmall)
                            exercise.sets.forEach { set ->
                                val setName = when (set.type.canonical) {
                                    com.example.saveshealthdata.features.workouts.domain.model.HevySetType.Kind.NORMAL -> "Working"
                                    com.example.saveshealthdata.features.workouts.domain.model.HevySetType.Kind.WARM_UP -> "Warm-up"
                                    com.example.saveshealthdata.features.workouts.domain.model.HevySetType.Kind.DROP_SET -> "Drop set"
                                    com.example.saveshealthdata.features.workouts.domain.model.HevySetType.Kind.FAILURE -> "To failure"
                                    com.example.saveshealthdata.features.workouts.domain.model.HevySetType.Kind.UNKNOWN -> "${set.type.rawValue ?: "Unknown type"}"
                                }
                                val weight = set.weight?.let { "${it.rawValue}${it.rawUnit?.let { unit -> " $unit" } ?: " kg"}" } ?: "no weight"
                                val reps = set.repetitions?.toString() ?: "no reps"
                                Text("  ${set.order}. $setName — $weight × $reps")
                            }
                        }
                    }
                }
            }
        }
    }
}
