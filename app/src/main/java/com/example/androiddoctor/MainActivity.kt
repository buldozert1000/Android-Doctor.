
package com.example.androiddoctor

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Blue = Color(0xFF3478F6)
private val Background = Color(0xFFF5F7FB)
private val Ink = Color(0xFF202B3C)
private val Muted = Color(0xFF7C8798)
private val Green = Color(0xFF20A875)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Blue,
                    background = Background,
                    surface = Color.White,
                    onBackground = Ink,
                    onSurface = Ink
                )
            ) {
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
    val usedRam = (totalRam - freeRam).coerceAtLeast(0.0)

    val stat = StatFs(Environment.getDataDirectory().path)
    val totalStorage = stat.totalBytes / 1073741824.0
    val freeStorage = stat.availableBytes / 1073741824.0

    val batteryManager = context.getSystemService(
        Context.BATTERY_SERVICE
    ) as BatteryManager

    val battery = batteryManager.getIntProperty(
        BatteryManager.BATTERY_PROPERTY_CAPACITY
    ).coerceIn(0, 100)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.HealthAndSafety,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Android Doctor",
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        }

        Text("Обзор устройства", color = Muted, fontSize = 14.sp)

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Smartphone,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "${Build.MANUFACTURER} ${Build.MODEL}",
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        "Android ${Build.VERSION.RELEASE}",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Text(
            "Показатели",
            color = Ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        MetricCard(
            Icons.Filled.Memory,
            "Оперативная память",
            String.format(
                Locale.getDefault(),
                "%.1f / %.1f GB",
                usedRam,
                totalRam
            ),
            if (totalRam > 0) (usedRam / totalRam).toFloat() else 0f,
            Blue
        )

        MetricCard(
            Icons.Filled.Storage,
            "Накопитель",
            String.format(
                Locale.getDefault(),
                "%.1f GB свободно",
                freeStorage
            ),
            if (totalStorage > 0)
                (1.0 - freeStorage / totalStorage).toFloat()
            else 0f,
            Green
        )

        MetricCard(
            Icons.Filled.BatteryFull,
            "Батарея",
            "$battery%",
            battery / 100f,
            Green
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Memory,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Процессор", color = Ink, fontWeight = FontWeight.Bold)
                    Text(
                        Build.SUPPORTED_ABIS.firstOrNull() ?: "Нет данных",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Button(
            onClick = { refresh++ },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(Icons.Filled.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text("Проверить устройство")
        }

        Text(
            "Обновление №$refresh",
            color = Muted,
            fontSize = 12.sp
        )
    }
}

@Composable
fun MetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    progress: Float,
    color: Color
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    null,
                    tint = color,
                    modifier = Modifier.size(25.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    title,
                    color = Ink,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Text(value, color = Muted, fontSize = 13.sp)
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = color,
                trackColor = Background
            )
        }
    }
}
