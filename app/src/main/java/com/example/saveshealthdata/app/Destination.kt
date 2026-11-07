package com.example.saveshealthdata.app

import kotlinx.serialization.Serializable

sealed interface Destination {
    @Serializable
    data object Exercises : Destination

    @Serializable
    data class ExerciseDetails(val exerciseId: String) : Destination

    @Serializable
    data object Diagnostics : Destination

    @Serializable
    data object History : Destination

    @Serializable
    data object HistoricalImport : Destination

    @Serializable
    data object Sync : Destination
}
