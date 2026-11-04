package com.example.saveshealthdata.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.saveshealthdata.core.ui.theme.SaveSHealthDataTheme

@Composable
fun HealthPermissionsScreen(onClose: () -> Unit) {
    SaveSHealthDataTheme {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Доступ к тренировкам", style = MaterialTheme.typography.headlineSmall)
                Text("Приложение читает тренировки из Health Connect, чтобы показать их время, источник и сегменты с повторениями.")
                Text("Данные обрабатываются на телефоне. По вашей команде JSON сохраняется в выбранный вами файл. Приложение не отправляет данные на сервер и не изменяет записи Health Connect.")
                Text("Доступ можно отозвать в настройках Health Connect → Разрешения приложений → SaveSHealthData.")
                Button(onClick = onClose) { Text("Закрыть") }
            }
        }
    }
}
