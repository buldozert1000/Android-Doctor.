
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
import androidx.compose.material.icons.filled.*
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
private val Orange = Color(0xFFE99A25)
private val Red = Color(0xFFE05252)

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

    val ramPercent = if (totalRam > 0) {
        (usedRam / totalRam * 100).toInt()
    } else 0

    val stat = StatFs(Environment.getDataDirectory().path)
    val totalStorage = stat.totalBytes / 1073741824.0
    val freeStorage = stat.availableBytes / 1073741824.0

    val storagePercent = if (totalStorage > 0) {
        (freeStorage / totalStorage * 100).toInt()
    } else 0

    val batteryManager = context.getSystemService(
        Context.BATTERY_SERVICE
    ) as BatteryManager

    val battery = batteryManager.getIntProperty(
        BatteryManager.BATTERY_PROPERTY_CAPACITY
    ).coerceIn(0, 100)

    val problems = mutableListOf<String>()

    if (ramPercent >= 90) {
        problems.add("Высокое использование оперативной памяти.")
    }

    if (storagePercent < 10) {
        problems.add("Мало свободного места в накопителе.")
    }

    if (battery <= 15) {
        problems.add("Низкий уровень заряда батареи.")
    }

    val status = when {
        problems.isNotEmpty() -> "Есть замечания"
        else -> "Критичных замечаний не найдено"
    }

    val statusColor = if (problems.isNotEmpty()) Orange else Green

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.HealthAndSafety,
                null,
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

        Text("Диагностика устройства", color = Muted)

        Card(
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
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
            "Результат диагностики",
            color = Ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (problems.isEmpty())
                        Icons.Filled.CheckCircle
                    else Icons.Filled.Warning,
                    null,
                    tint = statusColor,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        status,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Проверка №$refresh",
                        color = Muted,
                        fontSize = 12.sp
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
            ramPercent / 100f,
            Blue
        )

        MetricCard(
            Icons.Filled.Storage,
            "Свободное место",
            String.format(
                Locale.getDefault(),
                "%.1f GB свободно",
                freeStorage
            ),
            1f - storagePercent / 100f,
            Green
        )

        MetricCard(
            Icons.Filled.BatteryFull,
            "Заряд батареи",
            "$battery%",
            battery / 100f,
            Green
        )

        InfoCard(
            Icons.Filled.Memory,
            "Процессор",
            "${Runtime.getRuntime().availableProcessors()} доступных ядер"
        )

        InfoCard(
            Icons.Filled.Settings,
            "Архитектура",
            Build.SUPPORTED_ABIS.firstOrNull() ?: "Нет данных"
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Рекомендации",
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                if (problems.isEmpty()) {
                    Text(
                        "Основные показатели в норме. Продолжайте следить за состоянием устройства.",
                        color = Green
                    )
                } else {
                    problems.forEach { problem ->
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Filled.Info,
                                null,
                                tint = Orange,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(problem, color = Ink)
                        }
                    }
                }

                Text(
                    "Это базовая проверка доступных системных показателей, а не полная аппаратная диагностика.",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }

        Button(
            onClick = { refresh++ },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(Icons.Filled.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text(
                "ПРОВЕРИТЬ УСТРОЙСТВО",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(20.dp))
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
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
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

@Composable
fun InfoCard(
    icon: ImageVector,
    title: String,
    value: String
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                null,
                tint = Blue,
                modifier = Modifier.size(27.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, color = Ink, fontWeight = FontWeight.Bold)
                Text(value, color = Muted, fontSize = 13.sp)
            }
        }
    }
}
