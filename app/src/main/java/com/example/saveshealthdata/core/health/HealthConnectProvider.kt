package com.example.saveshealthdata.core.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord

class HealthConnectProvider(context: Context) : HealthConnection {
    private val context = context.applicationContext
    override val readPermissions = setOf(HealthPermission.getReadPermission(ExerciseSessionRecord::class))

    override fun availability() = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.UPDATE_REQUIRED
        else -> HealthAvailability.UNAVAILABLE
    }

    private fun client(): HealthConnectClient {
        when (availability()) {
            HealthAvailability.UPDATE_REQUIRED ->
                throw HealthAccessException("Установите или обновите Health Connect.")
            HealthAvailability.UNAVAILABLE ->
                throw HealthAccessException("Health Connect недоступен на этом устройстве или в этом профиле.")
            HealthAvailability.AVAILABLE -> Unit
        }
        return HealthConnectClient.getOrCreate(context)
    }

    override suspend fun hasReadPermission(): Boolean =
        availability() == HealthAvailability.AVAILABLE &&
            client().permissionController.getGrantedPermissions().containsAll(readPermissions)

    /** Check again before every request: permissions may be revoked outside this app. */
    suspend fun authorizedClient(): HealthConnectClient {
        val client = client()
        if (!client.permissionController.getGrantedPermissions().containsAll(readPermissions)) {
            throw SecurityException("Разрешите чтение тренировок в Health Connect.")
        }
        return client
    }

    override fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    override fun settingsIntent(): Intent = when (availability()) {
        HealthAvailability.UPDATE_REQUIRED -> Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"),
        )
        else -> Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
    }
}
