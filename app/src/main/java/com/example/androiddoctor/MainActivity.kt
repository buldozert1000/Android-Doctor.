
package com.example.androiddoctor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.RandomAccessFile
import java.util.Locale

private val Blue = Color(0xFF2673CE)
private val Background = Color(0xFFF3F6FA)
private val DarkText = Color(0xFF172B4D)
private val GrayText = Color(0xFF718096)
private val Green = Color(0xFF16A36A)
private val Orange = Color(0xFFE69A32)
private val Red = Color(0xFFD64545)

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
    val ramUsed: Int,
    val ramUsedBytes: Double,
    val ramTotal: Double,
    val ramFree: Double,
    val storageFree: Double,
    val storageUsed: Double,
    val storageTotal: Double,
    val storageFreePercent: Int,
    val battery: Int,
    val batteryTemperature: Float,
    val architecture: String,
    val cpuCores: Int,
    val uptime: Long,
    val thermalStatus: Int,
    val thermalText: String,
    val vpnEnabled: Boolean,
    val problems: List<Pair<String, String>>
)

data class MonitorData(
    val ramTotal: Double,
    val ramUsed: Double,
    val ramFree: Double,
    val ramPercent: Int,
    val cpuPercent: Int,
    val activeProcesses: Int,
    val backgroundProcesses: Int,
    val totalProcesses: Int
)

fun readCpuUsage(): Int {
    return try {
        RandomAccessFile("/proc/stat", "r").use { file ->
            val first = file.readLine().trim().split(Regex("\\s+"))
            val values = first.drop(1).map { it.toLong() }

            val idle1 = values[3] + (values.getOrNull(4) ?: 0L)
            val total1 = values.sum()

            Thread.sleep(250)

            file.seek(0)
            val second = file.readLine().trim().split(Regex("\\s+"))
            val values2 = second.drop(1).map { it.toLong() }

            val idle2 = values2[3] + (values2.getOrNull(4) ?: 0L)
            val total2 = values2.sum()

            val totalDiff = total2 - total1
            val idleDiff = idle2 - idle1

            if (totalDiff <= 0) 0
            else (((totalDiff - idleDiff) * 100) / totalDiff)
                .toInt().coerceIn(0, 100)
        }
    } catch (_: Exception) {
        -1
    }
}

fun readMonitorData(context: Context): MonitorData {
    val manager = context.getSystemService(
        Context.ACTIVITY_SERVICE
    ) as ActivityManager

    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)

    val total = memory.totalMem.toDouble()
    val free = memory.availMem.toDouble()
    val used = (total - free).coerceAtLeast(0.0)

    val percent = if (total > 0) {
        (used * 100 / total).toInt()
    } else 0

    val processInfo = manager.runningAppProcesses.orEmpty()

    val active = processInfo.count {
        it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    val background = processInfo.size - active

    return MonitorData(
        ramTotal = total,
        ramUsed = used,
        ramFree = free,
        ramPercent = percent,
        cpuPercent = readCpuUsage(),
        activeProcesses = active,
        backgroundProcesses = background,
        totalProcesses = processInfo.size
    )
}

fun runDiagnostic(context: Context): DiagnosticResult {
    val problems = mutableListOf<Pair<String, String>>()

    val manager = context.getSystemService(
        Context.ACTIVITY_SERVICE
    ) as ActivityManager

    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)

    val ramTotal = memory.totalMem.toDouble()
    val ramFree = memory.availMem.toDouble()
    val ramUsedBytes = (ramTotal - ramFree).coerceAtLeast(0.0)

    val ramUsed = if (ramTotal > 0) {
        (ramUsedBytes * 100.0 / ramTotal).toInt()
    } else 0

    if (ramUsed >= 90) {
        problems.add(
            "Высокая загрузка RAM" to
                "Используется $ramUsed% оперативной памяти. " +
                "Это может затруднять переключение между приложениями."
        )
    }

    val stat = StatFs(Environment.getDataDirectory().path)
    val storageTotal = stat.totalBytes.toDouble()
    val storageFree = stat.availableBytes.toDouble()
    val storageUsed = (storageTotal - storageFree).coerceAtLeast(0.0)

    val freePercent = if (storageTotal > 0) {
        (storageFree * 100.0 / storageTotal).toInt()
    } else 100

    if (freePercent < 10) {
        problems.add(
            "Мало свободного места" to
                "Свободно только $freePercent% накопителя. " +
                "Недостаток места может мешать нормальной работе системы."
        )
    }

    val batteryManager = context.getSystemService(
        Context.BATTERY_SERVICE
    ) as BatteryManager

    val battery = batteryManager.getIntProperty(
        BatteryManager.BATTERY_PROPERTY_CAPACITY
    )

    if (battery in 0..15) {
        problems.add(
            "Низкий заряд батареи" to
                "Заряд составляет $battery%. " +
                "Режим энергосбережения может ограничивать производительность."
        )
    }

    val batteryIntent = context.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    )

    val temperatureRaw = batteryIntent?.getIntExtra(
        BatteryManager.EXTRA_TEMPERATURE, -1
    ) ?: -1

    val batteryTemperature = if (temperatureRaw >= 0) {
        temperatureRaw / 10f
    } else {
        -1f
    }

    if (batteryTemperature >= 50f) {
        problems.add(
            "Критически высокая температура батареи" to
                "Температура батареи ${batteryTemperature}°C. " +
                "Прекратите нагрузку на устройство и дайте ему остыть."
        )
    } else if (batteryTemperature >= 45f) {
        problems.add(
            "Повышенная температура батареи" to
                "Температура батареи ${batteryTemperature}°C. " +
                "Нагрев может сопровождаться снижением производительности."
        )
    }

    val powerManager = context.getSystemService(
        Context.POWER_SERVICE
    ) as PowerManager

    val thermalStatus = if (Build.VERSION.SDK_INT >= 29) {
        powerManager.currentThermalStatus
    } else -1

    val thermalText = when (thermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "Нормальный"
        PowerManager.THERMAL_STATUS_LIGHT -> "Небольшой нагрев"
        PowerManager.THERMAL_STATUS_MODERATE -> "Умеренный нагрев"
        PowerManager.THERMAL_STATUS_SEVERE -> "Высокий нагрев"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Критический нагрев"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Аварийный нагрев"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Угроза отключения"
        else -> "Нет данных"
    }

    if (thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
        problems.add(
            "Высокий тепловой статус устройства" to
                "Android сообщает о сильном нагреве. " +
                "Система может ограничивать производительность процессора."
        )
    } else if (
        thermalStatus == PowerManager.THERMAL_STATUS_MODERATE
    ) {
        problems.add(
            "Умеренный нагрев устройства" to
                "Система обнаружила повышенную тепловую нагрузку. " +
                "Следите за температурой устройства."
        )
    }

    val architecture = Build.SUPPORTED_ABIS.firstOrNull()
        ?: "Неизвестно"

    val cpuCores = Runtime.getRuntime().availableProcessors()
    val uptime = SystemClock.elapsedRealtime()

    val connectivityManager = context.getSystemService(
        Context.CONNECTIVITY_SERVICE
    ) as ConnectivityManager

    val network = connectivityManager.activeNetwork
    val capabilities = network?.let {
        connectivityManager.getNetworkCapabilities(it)
    }

    val vpnEnabled = capabilities?.hasTransport(
        NetworkCapabilities.TRANSPORT_VPN
    ) == true

    return DiagnosticResult(
        ramUsed = ramUsed,
        ramUsedBytes = ramUsedBytes,
        ramTotal = ramTotal,
        ramFree = ramFree,
        storageFree = storageFree,
        storageUsed = storageUsed,
        storageTotal = storageTotal,
        storageFreePercent = freePercent,
        battery = battery,
        batteryTemperature = batteryTemperature,
        architecture = architecture,
        cpuCores = cpuCores,
        uptime = uptime,
        thermalStatus = thermalStatus,
        thermalText = thermalText,
        vpnEnabled = vpnEnabled,
        problems = problems
    )
}

fun formatGb(bytes: Double): String {
    return String.format(
        Locale.getDefault(),
        "%.1f ГБ",
        bytes / (1024.0 * 1024.0 * 1024.0)
    )
}

fun formatUptime(milliseconds: Long): String {
    val totalMinutes = milliseconds / 60000
    val days = totalMinutes / 1440
    val hours = (totalMinutes % 1440) / 60
    val minutes = totalMinutes % 60

    return if (days > 0) {
        "$days д. $hours ч. $minutes мин."
    } else {
        "$hours ч. $minutes мин."
    }
}

@Composable
fun DoctorScreen() {
    val context = LocalContext.current

    var result by remember {
        mutableStateOf<DiagnosticResult?>(null)
    }

    var monitorScreen by remember {
        mutableStateOf("")
    }

    var monitor by remember {
        mutableStateOf<MonitorData?>(null)
    }

    LaunchedEffect(monitorScreen) {
        if (monitorScreen.isNotEmpty()) {
            while (true) {
                monitor = readMonitorData(context)
                delay(2000)
            }
        }
    }

    if (monitorScreen.isNotEmpty()) {
        MonitorScreen(
            title = monitorScreen,
            data = monitor,
            onBack = { monitorScreen = "" }
        )
        return
    }

    val data = result
    val hasProblems = data?.problems?.isNotEmpty() == true

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Android Doctor",
                        fontSize = 27.sp,
                        fontWeight = FontWeight.Bold,
                        color = DarkText
                    )
                    Text(
                        "Диагностика устройства",
                        fontSize = 14.sp,
                        color = GrayText
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            Color(0xFFDCEBFF),
                            RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.MonitorHeart,
                        contentDescription = null,
                        tint = Blue,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "ОБЩЕЕ СОСТОЯНИЕ",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GrayText,
                        letterSpacing = 1.sp
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (data == null) Icons.Outlined.Shield
                            else if (hasProblems) Icons.Outlined.WarningAmber
                            else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (data == null) Blue
                            else if (hasProblems) Orange else Green,
                            modifier = Modifier.size(30.dp)
                        )

                        Spacer(Modifier.width(10.dp))

                        Text(
                            when {
                                data == null -> "Ожидание проверки"
                                hasProblems -> "Обнаружены замечания"
                                else -> "Критичных замечаний нет"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkText
                        )
                    }

                    Spacer(Modifier.height(7.dp))

                    Text(
                        if (data == null)
                            "Запустите проверку устройства"
                        else "Проверка основных показателей завершена",
                        fontSize = 13.sp,
                        color = GrayText
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                "СОСТОЯНИЕ КОМПОНЕНТОВ",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = GrayText,
                letterSpacing = 1.sp
            )

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Memory,
                    title = "Оперативная память",
                    value = data?.let {
                        "${formatGb(it.ramUsedBytes)} / ${formatGb(it.ramTotal)}"
                    } ?: "--",
                    subtitle = data?.let {
                        "Занято / всего • свободно ${formatGb(it.ramFree)}"
                    } ?: "Занято / всего",
                    iconColor = Blue,
                    onClick = { monitorScreen = "Оперативная память" }
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Storage,
                    title = "Накопитель",
                    value = data?.let {
                        "${formatGb(it.storageFree)} / ${formatGb(it.storageTotal)}"
                    } ?: "--",
                    subtitle = data?.let {
                        "Свободно / всего • занято ${formatGb(it.storageUsed)}"
                    } ?: "Свободно / всего",
                    iconColor = Blue,
                    onClick = { monitorScreen = "Накопитель" }
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "Батарея",
                    value = data?.let {
                        if (it.battery >= 0) "${it.battery}%" else "--"
                    } ?: "--",
                    subtitle = "Уровень заряда",
                    iconColor = Green
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.DeveloperBoard,
                    title = "Процессор",
                    value = data?.architecture?.substringBefore("-") ?: "--",
                    subtitle = data?.let {
                        "${it.cpuCores} доступных ядер"
                    } ?: "Количество ядер",
                    iconColor = Blue
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Thermostat,
                    title = "Температура батареи",
                    value = data?.let {
                        if (it.batteryTemperature >= 0)
                            String.format(
                                Locale.getDefault(),
                                "%.1f °C",
                                it.batteryTemperature
                            )
                        else "--"
                    } ?: "--",
                    subtitle = "Датчик батареи",
                    iconColor = Orange
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.DeviceThermostat,
                    title = "Нагрев системы",
                    value = data?.thermalText ?: "--",
                    subtitle = "Тепловой статус Android",
                    iconColor = Orange
                )
            }

            Spacer(Modifier.height(10.dp))

            ProcessCard(
                onClick = { monitorScreen = "Запущенные процессы" }
            )

            Spacer(Modifier.height(10.dp))

            InfoCard(
                icon = Icons.Outlined.AccessTime,
                title = "Время работы после перезагрузки",
                value = data?.let { formatUptime(it.uptime) } ?: "--"
            )

            Spacer(Modifier.height(10.dp))

            InfoCard(
                icon = Icons.Outlined.VpnKey,
                title = "VPN",
                value = when {
                    data == null -> "Ожидание проверки"
                    data.vpnEnabled -> "Включён"
                    else -> "Выключен"
                }
            )

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = { result = runDiagnostic(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null)
                Spacer(Modifier.width(9.dp))
                Text(
                    "ПРОВЕРИТЬ УСТРОЙСТВО",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Assignment,
                            contentDescription = null,
                            tint = Blue
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "Результат диагностики",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkText
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    if (data == null) {
                        Text(
                            "Здесь появится результат проверки и объяснение возможных причин обнаруженных проблем.",
                            fontSize = 14.sp,
                            color = GrayText
                        )
                    } else if (data.problems.isEmpty()) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = Green
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Проблем не обнаружено",
                                    fontWeight = FontWeight.SemiBold,
                                    color = Green
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    "По проверенным показателям критичных отклонений нет. Это не исключает другие причины замедления работы.",
                                    fontSize = 14.sp,
                                    color = GrayText
                                )
                            }
                        }
                    } else {
                        data.problems.forEach { problem ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = Orange
                                )
                                Spacer(Modifier.width(9.dp))
                                Column {
                                    Text(
                                        problem.first,
                                        fontWeight = FontWeight.SemiBold,
                                        color = DarkText,
                                        fontSize = 15.sp
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(
                                        "Причина: ${problem.second}",
                                        fontSize = 14.sp,
                                        color = GrayText
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = Blue,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "О приложении",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkText
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    AboutRow("Название", "Android Doctor")
                    Spacer(Modifier.height(12.dp))
                    AboutRow("Версия приложения", "1.4")
                    Spacer(Modifier.height(12.dp))
                    AboutRow("Дата обновления", "31.12.2026")
                    Spacer(Modifier.height(12.dp))
                    AboutRow("Создатель", "Dmitriy")
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                "Android Doctor • Диагностика устройства",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 12.sp,
                color = GrayText
            )
        }
    }
}

@Composable
fun MonitorScreen(
    title: String,
    data: MonitorData?,
    onBack: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = "Назад",
                        tint = Blue
                    )
                }

                Text(
                    title,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkText
                )
            }

            Spacer(Modifier.height(20.dp))

            if (title == "Оперативная память") {
                MonitorMetric(
                    "Использование RAM",
                    data?.let { "${it.ramPercent}%" } ?: "--",
                    data?.ramPercent ?: 0
                )

                MonitorMetric(
                    "Занято",
                    data?.let { formatGb(it.ramUsed) } ?: "--"
                )

                MonitorMetric(
                    "Свободно",
                    data?.let { formatGb(it.ramFree) } ?: "--"
                )

                MonitorMetric(
                    "Всего",
                    data?.let { formatGb(it.ramTotal) } ?: "--"
                )
            } else if (title == "Накопитель") {
                MonitorMetric(
                    "Загрузка CPU",
                    data?.let {
                        if (it.cpuPercent >= 0) "${it.cpuPercent}%"
                        else "Нет данных"
                    } ?: "--",
                    data?.cpuPercent?.coerceAtLeast(0) ?: 0
                )

                MonitorMetric(
                    "Использование RAM",
                    data?.let { "${it.ramPercent}%" } ?: "--",
                    data?.ramPercent ?: 0
                )

                MonitorMetric(
                    "Занято RAM",
                    data?.let { formatGb(it.ramUsed) } ?: "--"
                )

                MonitorMetric(
                    "Свободно RAM",
                    data?.let { formatGb(it.ramFree) } ?: "--"
                )
            } else {
                MonitorMetric(
                    "Активные процессы",
                    data?.let { it.activeProcesses.toString() } ?: "--"
                )

                MonitorMetric(
                    "Фоновые процессы",
                    data?.let { it.backgroundProcesses.toString() } ?: "--"
                )

                MonitorMetric(
                    "Всего доступно",
                    data?.let { it.totalProcesses.toString() } ?: "--"
                )

                Text(
                    "Android ограничивает видимость процессов. Это количество процессов, доступных приложению, а не полный список системы.",
                    fontSize = 13.sp,
                    color = GrayText
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = Green
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Обновление каждые 2 секунды",
                    fontSize = 13.sp,
                    color = GrayText
                )
            }
        }
    }
}

@Composable
fun MonitorMetric(
    title: String,
    value: String,
    progress: Int? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, fontSize = 14.sp, color = GrayText)

            Spacer(Modifier.height(7.dp))

            Text(
                value,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = DarkText
            )

            if (progress != null) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = when {
                        progress >= 90 -> Red
                        progress >= 75 -> Orange
                        else -> Blue
                    },
                    trackColor = Color(0xFFE7EDF5)
                )
            }
        }
    }
}

@Composable
fun ProcessCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Apps,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(28.dp)
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Запущенные процессы",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DarkText
                )
                Text(
                    "Активные и фоновые процессы",
                    fontSize = 12.sp,
                    color = GrayText
                )
            }

            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = GrayText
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(28.dp)
            )

            Spacer(Modifier.width(12.dp))

            Column {
                Text(title, fontSize = 13.sp, color = GrayText)
                Text(
                    value,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkText
                )
            }
        }
    }
}

@Composable
fun AboutRow(title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, color = GrayText)
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = DarkText
        )
    }
}

@Composable
fun MetricCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    iconColor: Color,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable { onClick() }
            else Modifier
        ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(25.dp)
            )

            Spacer(Modifier.height(12.dp))

            Text(
                title,
                fontSize = 12.sp,
                color = GrayText,
                minLines = 2
            )

            Spacer(Modifier.height(5.dp))

            Text(
                value,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = DarkText
            )

            Text(
                subtitle,
                fontSize = 10.sp,
                color = GrayText
            )
        }
    }
}
