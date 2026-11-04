package com.example.saveshealthdata.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.saveshealthdata.core.ui.theme.SaveSHealthDataTheme
import com.example.saveshealthdata.features.workouts.presentation.WorkoutsScreen
import com.example.saveshealthdata.features.legacyimport.presentation.HistoricalImportScreen
import com.example.saveshealthdata.features.sync.presentation.SyncScreen

@Composable
fun MainScreen() {
    SaveSHealthDataTheme {
        val navController = rememberNavController()
        Scaffold(Modifier.fillMaxSize()) { padding ->
            NavHost(navController, startDestination = Destination.Workouts, modifier = Modifier.padding(padding)) {
                composable<Destination.Workouts> {
                    Column {
                        Button(onClick = { navController.navigate(Destination.HistoricalImport) }) { Text("Импорт истории") }
                        Button(onClick = { navController.navigate(Destination.Sync) }) { Text("Добавить тренировку по ссылке") }
                        WorkoutsScreen()
                    }
                }
                composable<Destination.HistoricalImport> { HistoricalImportScreen(onBack = { navController.popBackStack() }) }
                composable<Destination.Sync> { SyncScreen(onBack = { navController.popBackStack() }) }
            }
        }
    }
}
