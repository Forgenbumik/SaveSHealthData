package com.example.saveshealthdata.core.health

import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

interface HealthConnection {
    val readPermissions: Set<String>
    fun availability(): HealthAvailability
    suspend fun hasReadPermission(): Boolean
    fun permissionContract(): ActivityResultContract<Set<String>, Set<String>>
    fun settingsIntent(): Intent
}

enum class HealthAvailability { AVAILABLE, UPDATE_REQUIRED, UNAVAILABLE }

class HealthAccessException(message: String) : Exception(message)
