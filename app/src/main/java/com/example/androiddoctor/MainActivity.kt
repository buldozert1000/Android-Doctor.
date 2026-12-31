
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                DoctorScreen()
            }
        }
    }
}

data class DiagnosticResult(
    val ramUsed: Double,
    val storageFree: Double,
    val storageTotal: Double,
    val battery: Int,
    val problems: List<String>,
    val reasons: List<String>
)

fun runDiagnostic(context: Context): DiagnosticResult {
    val problems = mutableListOf<String>()
    val reasons = mutableListOf<String>()

    // Проверка оперативной памяти
    val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)

    val ramUsed = if (memoryInfo.totalMem > 0) {
        ((memoryInfo.totalMem - memoryInfo.availMem).toDouble() /
                memoryInfo.totalMem.toDouble()) * 100
    } else {
        0.0
    }

    if (ramUsed >= 90) {
        problems.add("Высокая загрузка оперативной памяти")
        reasons.add(
            "Используется ${ramUsed.toInt()}% оперативной памяти. " +
            "Это может вызывать замедление переключения между приложениями."
        )
    }

    // Проверка накопителя
    val stat = StatFs(Environment.getDataDirectory().path)
    val storageTotal = stat.totalBytes.toDouble()
    val storageFree = stat.availableBytes.toDouble()

    val freePercent = if (storageTotal > 0) {
        storageFree / storageTotal * 100
    } else {
        100.0
    }

    if (freePercent < 10) {
        problems.add("Мало свободного места")
        reasons.add(
            "Свободно только ${freePercent.toInt()}% накопителя. " +
            "Недостаток места может мешать нормальной работе системы."
        )
    }

    // Проверка батареи
    val batteryManager =
        context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    val battery = batteryManager.getIntProperty(
        BatteryManager.BATTERY_PROPERTY_CAPACITY
    )

    if (battery in 0..15) {
        problems.add("Низкий заряд батареи")
        reasons.add(
            "Заряд батареи составляет $battery%. " +
            "При низком заряде энергосбережение может ограничивать производительность."
        )
    }

    if (problems.isEmpty()) {
        reasons.add(
            "Критичных отклонений по проверенным показателям не обнаружено. " +
            "Это не исключает другие причины замедления работы."
        )
    }

    return DiagnosticResult(
        ramUsed = ramUsed,
        storageFree = storageFree,
        storageTotal = storageTotal,
        battery = battery,
        problems = problems,
        reasons = reasons
    )
}

fun formatGb(bytes: Double): String {
    return String.format(
        Locale.getDefault(),
        "%.1f ГБ",
        bytes / (1024.0 * 1024.0 * 1024.0)
    )
}

@Composable
fun DoctorScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current

    var result by remember {
        mutableStateOf<DiagnosticResult?>(null)
    }

    val current = result

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(
            text = "Android Doctor",
            fontSize = 28.sp,
            color = Color(0xFF1769AA)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Диагностика устройства",
            fontSize = 16.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(24.dp))

        InfoCard(
            title = "Устройство",
            value = "${Build.MANUFACTURER} ${Build.MODEL}"
        )

        Spacer(modifier = Modifier.height(12.dp))

        InfoCard(
            title = "Версия Android",
            value = Build.VERSION.RELEASE
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                result = runDiagnostic(context)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1769AA)
            )
        ) {
            Text("ПРОВЕРИТЬ УСТРОЙСТВО", fontSize = 16.sp)
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (current != null) {
            Text(
                text = "Результаты проверки",
                fontSize = 21.sp,
                color = Color(0xFF222222)
            )

            Spacer(modifier = Modifier.height(12.dp))

            MetricCard(
                title = "Оперативная память",
                value = "${current.ramUsed.toInt()}% используется"
            )

            MetricCard(
                title = "Свободное место",
                value = formatGb(current.storageFree) +
                        " из " + formatGb(current.storageTotal)
            )

            MetricCard(
                title = "Заряд батареи",
                value = if (current.battery >= 0) {
                    "${current.battery}%"
                } else {
                    "Нет данных"
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            val hasProblems = current.problems.isNotEmpty()

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (hasProblems)
                        Color(0xFFFFF3E0)
                    else
                        Color(0xFFE8F5E9)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (hasProblems)
                            "Есть замечания"
                        else
                            "Критичных замечаний не найдено",
                        fontSize = 19.sp,
                        color = if (hasProblems)
                            Color(0xFFB45F06)
                        else
                            Color(0xFF287A3D)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Причина",
                        fontSize = 18.sp,
                        color = Color.DarkGray
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    current.reasons.forEachIndexed { index, reason ->
                        if (current.problems.isNotEmpty()) {
                            Text(
                                text = "• ${current.problems[index]}",
                                fontSize = 15.sp,
                                color = Color(0xFF333333)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        Text(
                            text = reason,
                            fontSize = 14.sp,
                            color = Color.DarkGray
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        } else {
            Text(
                text = "Нажмите кнопку, чтобы начать диагностику.",
                fontSize = 14.sp,
                color = Color.Gray
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Android Doctor • Диагностика устройства",
            fontSize = 12.sp,
            color = Color.Gray
        )
    }
}

@Composable
fun InfoCard(title: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF4F7FA)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontSize = 13.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 17.sp, color = Color.DarkGray)
        }
    }
}

@Composable
fun MetricCard(title: String, value: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF4F7FA)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontSize = 14.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(5.dp))
            Text(value, fontSize = 19.sp, color = Color(0xFF1769AA))
        }
    }
}
