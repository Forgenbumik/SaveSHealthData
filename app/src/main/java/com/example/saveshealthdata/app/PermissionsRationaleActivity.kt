package com.example.saveshealthdata.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.saveshealthdata.core.ui.HealthPermissionsScreen

/** Entry point required by Health Connect for the permission rationale. */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HealthPermissionsScreen(onClose = ::finish) }
    }
}
