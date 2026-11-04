package com.example.saveshealthdata.app

import kotlinx.serialization.Serializable

sealed interface Destination {
    @Serializable
    data object Workouts : Destination

    @Serializable
    data object HistoricalImport : Destination

    @Serializable
    data object Sync : Destination
}
