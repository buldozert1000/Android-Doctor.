package com.example.androiddoctor

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                DoctorScreen(this)
            }
        }
    }
}

@Composable
fun DoctorScreen(context: Context) {
    var refresh by remember { mutableIntStateOf(0) }

    val manager = context.getSystemService(
        Context.ACTIVITY_SERVICE
    ) as ActivityManager

    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)

    val totalRam = memory.totalMem / 1073741824.0
    val freeRam = memory.availMem / 1073741824.0
    val usedRam = totalRam - freeRam

    val stat = StatFs(context.filesDir.absolutePath)
    val totalStorage = stat.totalBytes / 1073741824.0
    val freeStorage = stat.availableBytes / 1073741824.0

    val batteryManager = context.getSystemService(
        Context.BATTERY_SERVICE
    ) as BatteryManager

    val battery = batteryManager.getIntProperty(
        BatteryManager.BATTERY_PROPERTY_CAPACITY
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Android Doctor",
            style = MaterialTheme.typography.headlineMedium
        )

        Text("Диагностика смартфона")

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Устройство")
                Text("${Build.MANUFACTURER} ${Build.MODEL}")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Android")
                Text(Build.VERSION.RELEASE ?: "Неизвестно")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Оперативная память")
                Text(
                    String.format(
                        Locale.getDefault(),
                        "%.2f GB занято из %.2f GB",
                        usedRam,
                        totalRam
                    )
                )
                LinearProgressIndicator(
                    progress = {
                        (usedRam / totalRam).toFloat().coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Накопитель")
                Text(
                    String.format(
                        Locale.getDefault(),
                        "%.1f GB свободно из %.1f GB",
                        freeStorage,
                        totalStorage
                    )
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Батарея")
                Text("$battery%")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Процессор")
                Text(Build.SUPPORTED_ABIS.firstOrNull() ?: "Нет данных")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Безопасная оптимизация")
                Text("• Проверяйте свободное место.")
                Text("• Обновляйте приложения.")
                Text("• Перезагрузка может устранить временные сбои.")
                Text("• Не используйте сомнительные очистители памяти.")
            }
        }

        Button(
            onClick = { refresh++ },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("ПРОВЕРИТЬ СМАРТФОН")
        }

        Text("Проверка №$refresh")
    }
}
