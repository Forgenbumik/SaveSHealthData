package com.example.saveshealthdata.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.saveshealthdata.core.ui.theme.SaveSHealthDataTheme
import com.example.saveshealthdata.features.exercises.presentation.ExerciseDetailsScreen
import com.example.saveshealthdata.features.exercises.presentation.ExercisesScreen
import com.example.saveshealthdata.features.history.presentation.HistoryScreen
import com.example.saveshealthdata.features.legacyimport.presentation.HistoricalImportScreen
import com.example.saveshealthdata.features.sync.presentation.SyncScreen
import com.example.saveshealthdata.features.workouts.presentation.WorkoutsScreen

@Composable
fun MainScreen() {
    SaveSHealthDataTheme {
        val navController = rememberNavController()
        Scaffold(Modifier.fillMaxSize()) { padding ->
            NavHost(
                navController = navController,
                startDestination = Destination.Exercises,
                modifier = Modifier.padding(padding),
            ) {
                composable<Destination.Exercises> {
                    ExercisesScreen(
                        onExerciseClick = { exerciseId ->
                            navController.navigate(
                                Destination.ExerciseDetails(exerciseId),
                            )
                        },
                        onHistory = {
                            navController.navigate(Destination.History)
                        },
                        onSync = { navController.navigate(Destination.Sync) },
                        onHistoricalImport = {
                            navController.navigate(Destination.HistoricalImport)
                        },
                        onDiagnostics = {
                            navController.navigate(Destination.Diagnostics)
                        },
                    )
                }
                composable<Destination.ExerciseDetails> {
                    ExerciseDetailsScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable<Destination.Diagnostics> {
                    Column {
                        Button(onClick = { navController.popBackStack() }) {
                            Text("Назад к упражнениям")
                        }
                        WorkoutsScreen()
                    }
                }
                composable<Destination.History> {
                    HistoryScreen(
                        onExerciseClick = { exerciseId ->
                            navController.navigate(
                                Destination.ExerciseDetails(exerciseId),
                            )
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable<Destination.HistoricalImport> {
                    HistoricalImportScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable<Destination.Sync> {
                    SyncScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
