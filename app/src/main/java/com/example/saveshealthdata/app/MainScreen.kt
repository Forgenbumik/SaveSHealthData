package com.example.saveshealthdata.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.saveshealthdata.core.ui.theme.SaveSHealthDataTheme
import com.example.saveshealthdata.features.workouts.presentation.WorkoutsScreen

@Composable
fun MainScreen() {
    SaveSHealthDataTheme {
        val navController = rememberNavController()
        Scaffold(Modifier.fillMaxSize()) { padding ->
            NavHost(navController, startDestination = Destination.Workouts, modifier = Modifier.padding(padding)) {
                composable<Destination.Workouts> { WorkoutsScreen() }
            }
        }
    }
}
