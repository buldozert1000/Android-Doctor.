
package com.example.androiddoctor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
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
import androidx.compose.material.icons.filled.*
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
import java.io.File

private val BackgroundColor = Color(0xFFF3F6FB)
private val CardColor = Color.White
private val BlueColor = Color(0xFF2878E5)
private val GreenColor = Color(0xFF20A464)
private val YellowColor = Color(0xFFFFB52E)
private val RedColor = Color(0xFFE34B4B)
private val GrayColor = Color(0xFFDCE1E8)
private val TextColor = Color(0xFF202938)
private val SecondaryText = Color(0xFF7A8494)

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

data class DeviceData(
    val ramTotal: Long,
    val ramUsed: Long,
    val ramFree: Long,
    val storageTotal: Long,
    val storageUsed: Long,
    val storageFree: Long,
    val battery: Int,
    val batteryTemp: Float,
    val vpn: Boolean,
    val cpuArchitecture: String,
    val cpuCores: Int,
    val uptime: String,
    val thermal: String
)

data class NetworkSpeedData(
    val mobileConnected: Boolean = false,
    val wifiConnected: Boolean = false,
    val mobileDownload: Double = 0.0,
    val mobileUpload: Double = 0.0,
    val wifiDownload: Double = 0.0,
    val wifiUpload: Double = 0.0,
    val mobileRx: Long = -1,
    val mobileTx: Long = -1,
    val totalRx: Long = -1,
    val totalTx: Long = -1,
    val mobileDownloaded: Long = -1,
    val wifiDownloaded: Long = -1
)

data class VirusScanResult(
    val checked: Int = 0,
    val suspicious: List<String> = emptyList(),
    val unknownSources: List<String> = emptyList(),
    val completed: Boolean = false,
    val error: String? = null
)

private fun scanInstalledApps(context: Context): VirusScanResult {
    val pm = context.packageManager

    return try {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                android.content.pm.PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val checkedPackages =
            apps.map { it.activityInfo.packageName }.distinct()

        val suspicious = mutableListOf<String>()
        val unknownSources = mutableListOf<String>()

        val riskyPermissions = setOf(
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.SEND_SMS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.RECORD_AUDIO"
        )

        for (packageName in checkedPackages) {
            try {
                val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        android.content.pm.PackageManager.PackageInfoFlags.of(
                            android.content.pm.PackageManager.GET_PERMISSIONS.toLong()
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(
                        packageName,
                        android.content.pm.PackageManager.GET_PERMISSIONS
                    )
                }

                val appName = packageInfo.applicationInfo
                    ?.loadLabel(pm)?.toString() ?: packageName

                val permissions =
                    packageInfo.requestedPermissions?.toSet() ?: emptySet()

                val found = permissions.intersect(riskyPermissions)

                if (found.isNotEmpty()) {
                    suspicious.add(
                        "$appName — запрашивает чувствительные разрешения"
                    )
                }

                val isSystem = packageInfo.applicationInfo?.let {
                    (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                } ?: false

                if (!isSystem && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val installer = pm.getInstallSourceInfo(packageName)
                        .installingPackageName

                    if (installer == null) {
                        unknownSources.add(appName)
                    }
                }
            } catch (_: Exception) {
                // Отдельное приложение могло быть недоступно.
            }
        }

        VirusScanResult(
            checked = checkedPackages.size,
            suspicious = suspicious,
            unknownSources = unknownSources,
            completed = true
        )
    } catch (e: Exception) {
        VirusScanResult(
            completed = false,
            error = "Не удалось получить список приложений"
        )
    }
}

private fun formatBytes(bytes: Long): String {
    val gb = bytes / 1024.0 / 1024.0 / 1024.0
    return if (gb >= 1) {
        String.format("%.1f ГБ", gb)
    } else {
        String.format("%.0f МБ", bytes / 1024.0 / 1024.0)
    }
}

private fun formatTrafficBytes(bytes: Long): String {
    if (bytes < 0) return "Недоступно"

    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0

    return when {
        gb >= 1 -> String.format("%.2f ГБ", gb)
        mb >= 1 -> String.format("%.1f МБ", mb)
        kb >= 1 -> String.format("%.0f КБ", kb)
        else -> "$bytes Б"
    }
}

private fun formatSpeed(speed: Double): String {
    return if (speed >= 1.0) {
        String.format("%.2f Мбит/с", speed)
    } else {
        String.format("%.0f Кбит/с", speed * 1000)
    }
}

private fun readNetworkSpeed(
    context: Context,
    previous: NetworkSpeedData
): NetworkSpeedData {
    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    var mobileConnected = false
    var wifiConnected = false

    try {
        for (network in manager.allNetworks) {
            val capabilities = manager.getNetworkCapabilities(network) ?: continue

            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                mobileConnected = true
            }

            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                wifiConnected = true
            }
        }
    } catch (_: Exception) {
    }

    val mobileRx = TrafficStats.getMobileRxBytes()
    val mobileTx = TrafficStats.getMobileTxBytes()
    val totalRx = TrafficStats.getTotalRxBytes()
    val totalTx = TrafficStats.getTotalTxBytes()

    fun calculateSpeed(current: Long, old: Long): Double {
        if (current < 0 || old < 0 || current < old) return 0.0
        return (current - old) * 8.0 / 1_000_000.0
    }

    val mobileDownload = if (previous.mobileRx >= 0) {
        calculateSpeed(mobileRx, previous.mobileRx)
    } else 0.0

    val mobileUpload = if (previous.mobileTx >= 0) {
        calculateSpeed(mobileTx, previous.mobileTx)
    } else 0.0

    val wifiRx = if (totalRx >= 0 && mobileRx >= 0) {
        (totalRx - mobileRx).coerceAtLeast(0)
    } else -1

    val wifiTx = if (totalTx >= 0 && mobileTx >= 0) {
        (totalTx - mobileTx).coerceAtLeast(0)
    } else -1

    val oldWifiRx = if (previous.totalRx >= 0 && previous.mobileRx >= 0) {
        (previous.totalRx - previous.mobileRx).coerceAtLeast(0)
    } else -1

    val oldWifiTx = if (previous.totalTx >= 0 && previous.mobileTx >= 0) {
        (previous.totalTx - previous.mobileTx).coerceAtLeast(0)
    } else -1

    val wifiDownload = if (oldWifiRx >= 0 && wifiRx >= 0) {
        calculateSpeed(wifiRx, oldWifiRx)
    } else 0.0

    val wifiUpload = if (oldWifiTx >= 0 && wifiTx >= 0) {
        calculateSpeed(wifiTx, oldWifiTx)
    } else 0.0

    return NetworkSpeedData(
        mobileConnected = mobileConnected,
        wifiConnected = wifiConnected,
        mobileDownload = mobileDownload,
        mobileUpload = mobileUpload,
        wifiDownload = wifiDownload,
        wifiUpload = wifiUpload,
        mobileRx = mobileRx,
        mobileTx = mobileTx,
        totalRx = totalRx,
        totalTx = totalTx,
        mobileDownloaded = mobileRx,
        wifiDownloaded = wifiRx
    )
}

private fun readBattery(context: Context): Pair<Int, Float> {
    val intent = context.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    )

    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val battery = if (scale > 0) level * 100 / scale else 0
    val temperature =
        (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

    return battery.coerceIn(0, 100) to temperature
}

private fun isVpnActive(context: Context): Boolean {
    return try {
        val manager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false

        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    } catch (_: Exception) {
        false
    }
}

private fun readDeviceData(context: Context): DeviceData {
    val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)

    val ramTotal = memoryInfo.totalMem
    val ramFree = memoryInfo.availMem
    val ramUsed = (ramTotal - ramFree).coerceAtLeast(0)

    val storage = File(context.filesDir.absolutePath).let {
        val total = it.totalSpace
        val free = it.usableSpace
        Triple(total, total - free, free)
    }

    val (battery, batteryTemp) = readBattery(context)

    val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as PowerManager

    val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Нормальная"
            PowerManager.THERMAL_STATUS_LIGHT -> "Низкая нагрузка"
            PowerManager.THERMAL_STATUS_MODERATE -> "Умеренный нагрев"
            PowerManager.THERMAL_STATUS_SEVERE -> "Сильный нагрев"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Критический нагрев"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Аварийный нагрев"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Перегрев"
            else -> "Неизвестно"
        }
    } else {
        "Недоступно"
    }

    val uptimeSeconds = SystemClock.elapsedRealtime() / 1000
    val hours = uptimeSeconds / 3600
    val minutes = (uptimeSeconds % 3600) / 60

    return DeviceData(
        ramTotal = ramTotal,
        ramUsed = ramUsed,
        ramFree = ramFree,
        storageTotal = storage.first,
        storageUsed = storage.second,
        storageFree = storage.third,
        battery = battery,
        batteryTemp = batteryTemp,
        vpn = isVpnActive(context),
        cpuArchitecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "Неизвестно",
        cpuCores = Runtime.getRuntime().availableProcessors(),
        uptime = "$hours ч $minutes мин",
        thermal = thermal
    )
}

@Composable
fun DoctorScreen() {
    val context = LocalContext.current
    var data by remember { mutableStateOf(readDeviceData(context)) }
    var selectedScreen by remember { mutableStateOf("") }
    var networkSpeed by remember { mutableStateOf(NetworkSpeedData()) }

    LaunchedEffect(Unit) {
        while (true) {
            data = readDeviceData(context)
            delay(3000)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            networkSpeed = readNetworkSpeed(context, networkSpeed)
            delay(1000)
        }
    }

    if (selectedScreen.isNotEmpty()) {
        MonitorScreen(
            title = selectedScreen,
            data = data,
            onBack = { selectedScreen = "" }
        )
        return
    }

    val batteryColor = when {
        data.battery < 20 -> RedColor
        data.battery <= 50 -> YellowColor
        else -> GreenColor
    }

    val problems = buildList {
        if (data.battery < 20) {
            add("Низкий заряд батареи. Рекомендуется подключить зарядное устройство.")
        }
        if (data.batteryTemp >= 45f) {
            add("Повышенная температура батареи. Дайте устройству остыть.")
        }
        if (data.ramTotal > 0 && data.ramUsed.toFloat() / data.ramTotal > 0.9f) {
            add("Оперативная память сильно занята. Возможны замедления.")
        }
        if (data.storageTotal > 0 &&
            data.storageFree.toFloat() / data.storageTotal < 0.1f
        ) {
            add("Мало свободного места в накопителе.")
        }
        if (data.thermal.contains("Сильный") ||
            data.thermal.contains("Критический") ||
            data.thermal.contains("Аварийный") ||
            data.thermal == "Перегрев"
        ) {
            add("Система сообщает о повышенном нагреве устройства.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundColor)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            "Android Doctor",
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            color = TextColor
        )

        Text(
            "Диагностика устройства",
            fontSize = 14.sp,
            color = SecondaryText
        )

        Spacer(Modifier.height(18.dp))

        InfoCard(
            title = "Состояние устройства",
            value = if (problems.isEmpty()) "Всё в порядке" else "Есть замечания",
            subtitle = if (problems.isEmpty())
                "Критических проблем не обнаружено"
            else
                "Обнаружены параметры, требующие внимания",
            icon = Icons.Default.HealthAndSafety,
            color = if (problems.isEmpty()) GreenColor else YellowColor
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Оперативная память",
                value = formatBytes(data.ramTotal),
                subtitle = "Всего",
                icon = Icons.Default.Memory,
                color = BlueColor,
                onClick = { selectedScreen = "Оперативная память" }
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Накопитель",
                value = formatBytes(data.storageTotal),
                subtitle = "Всего",
                icon = Icons.Default.Storage,
                color = BlueColor,
                onClick = { selectedScreen = "Накопитель" }
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Батарея",
                value = "${data.battery}%",
                subtitle = "Уровень заряда",
                icon = Icons.Default.BatteryFull,
                color = batteryColor
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Процессор",
                value = "${data.cpuCores} ядер",
                subtitle = data.cpuArchitecture,
                icon = Icons.Default.Memory,
                color = BlueColor
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Температура батареи",
                value = "${data.batteryTemp} °C",
                subtitle = "Текущая температура",
                icon = Icons.Default.Thermostat,
                color = if (data.batteryTemp >= 45f) RedColor else GreenColor
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Нагрев системы",
                value = data.thermal,
                subtitle = "Тепловое состояние",
                icon = Icons.Default.DeviceThermostat,
                color = if (data.thermal.contains("Сильный") ||
                    data.thermal.contains("Критический")
                ) RedColor else GreenColor
            )
        }

        Spacer(Modifier.height(12.dp))

        MemoryCleanupCard(
            freeRam = data.ramFree,
            onClean = {
                System.gc()
                data = readDeviceData(context)
            }
        )

        Spacer(Modifier.height(12.dp))

        VirusScanCard()

        Spacer(Modifier.height(12.dp))

        InfoCard(
            title = "Время работы",
            value = data.uptime,
            subtitle = "После последней перезагрузки",
            icon = Icons.Default.Schedule,
            color = BlueColor
        )

        Spacer(Modifier.height(12.dp))

        InfoCard(
            title = "VPN",
            value = if (data.vpn) "Включён" else "Отключён",
            subtitle = if (data.vpn) "VPN-соединение активно"
            else "VPN-соединение не обнаружено",
            icon = Icons.Default.VpnKey,
            color = if (data.vpn) GreenColor else GrayColor
        )

        Spacer(Modifier.height(12.dp))

        NetworkSpeedCard(data = networkSpeed)

        Spacer(Modifier.height(18.dp))

        Text(
            "Результат диагностики",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = TextColor
        )

        Spacer(Modifier.height(8.dp))

        if (problems.isEmpty()) {
            InfoCard(
                title = "Проблем не обнаружено",
                value = "Устройство работает нормально",
                subtitle = "Продолжайте следить за состоянием устройства",
                icon = Icons.Default.CheckCircle,
                color = GreenColor
            )
        } else {
            problems.forEach { problem ->
                InfoCard(
                    title = "Обнаружено замечание",
                    value = problem,
                    subtitle = "Рекомендация по результатам проверки",
                    icon = Icons.Default.Warning,
                    color = YellowColor
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        InfoCard(
            title = "О приложении",
            value = "Android Doctor",
            subtitle = "Версия 1.5\nДата обновления: 31.12.2026\nРазработчик: Dmitry Pakhomov\nТестировщик: Dmitry Zaytsev",
            icon = Icons.Default.Info,
            color = BlueColor
        )

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun MemoryCleanupCard(
    freeRam: Long,
    onClean: () -> Unit
) {
    var message by remember { mutableStateOf("") }
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CleaningServices,
                    contentDescription = null,
                    tint = BlueColor,
                    modifier = Modifier.size(28.dp)
                )

                Spacer(Modifier.width(14.dp))

                Text(
                    "Освобождение памяти",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                "Доступно оперативной памяти",
                fontSize = 13.sp,
                color = SecondaryText
            )

            Spacer(Modifier.height(4.dp))

            Text(
                formatBytes(freeRam),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = GreenColor
            )

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    onClean()
                    message = "Запрошена очистка памяти Android Doctor"
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlueColor
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Default.CleaningServices,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text("Освободить память")
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    try {
                        val intent = Intent(
                            android.provider.Settings.ACTION_APPLICATION_SETTINGS
                        )
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        message = "Не удалось открыть список приложений"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Default.Apps,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text("Показать приложения")
            }

            if (message.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))

                Text(
                    message,
                    fontSize = 12.sp,
                    color = SecondaryText
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                "Android автоматически управляет памятью других приложений. Информация об использовании RAM доступна не для всех приложений.",
                fontSize = 11.sp,
                color = SecondaryText
            )
        }
    }
}

@Composable
fun VirusScanCard() {
    val context = LocalContext.current

    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(VirusScanResult()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null,
                    tint = GreenColor,
                    modifier = Modifier.size(28.dp)
                )

                Spacer(Modifier.width(14.dp))

                Text(
                    "Проверка на вирусы",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                "Проверка приложений и потенциально опасных разрешений",
                fontSize = 13.sp,
                color = SecondaryText
            )

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    scanning = true
                    result = scanInstalledApps(context)
                    scanning = false
                },
                enabled = !scanning,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlueColor
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text(
                    if (scanning) "Проверка..." else "Начать проверку"
                )
            }

            if (result.completed) {
                Spacer(Modifier.height(14.dp))

                Text(
                    "Проверено приложений: ${result.checked}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextColor
                )

                Spacer(Modifier.height(8.dp))

                if (result.suspicious.isEmpty() &&
                    result.unknownSources.isEmpty()
                ) {
                    Text(
                        "Подозрительных признаков не обнаружено.",
                        fontSize = 13.sp,
                        color = GreenColor
                    )
                } else {
                    if (result.suspicious.isNotEmpty()) {
                        Text(
                            "Приложения с чувствительными разрешениями:",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = YellowColor
                        )

                        result.suspicious.forEach {
                            Text(
                                "• $it",
                                fontSize = 12.sp,
                                color = TextColor
                            )
                        }
                    }

                    if (result.unknownSources.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))

                        Text(
                            "Неизвестный источник установки:",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = YellowColor
                        )

                        result.unknownSources.forEach {
                            Text(
                                "• $it",
                                fontSize = 12.sp,
                                color = TextColor
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    "Наличие таких признаков не означает, что приложение заражено. Это не полноценный антивирус.",
                    fontSize = 11.sp,
                    color = SecondaryText
                )
            } else if (result.error != null) {
                Spacer(Modifier.height(10.dp))

                Text(
                    result.error ?: "",
                    fontSize = 12.sp,
                    color = RedColor
                )
            }
        }
    }
}

@Composable
fun NetworkSpeedCard(data: NetworkSpeedData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Speed,
                    contentDescription = null,
                    tint = BlueColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    "Скорость интернета",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }

            Spacer(Modifier.height(14.dp))

            NetworkTypeRow(
                title = "Мобильный интернет",
                connected = data.mobileConnected,
                download = data.mobileDownload,
                upload = data.mobileUpload,
                downloaded = data.mobileDownloaded,
                icon = Icons.Default.SignalCellularAlt
            )

            Spacer(Modifier.height(12.dp))

            Divider(color = BackgroundColor)

            Spacer(Modifier.height(12.dp))

            NetworkTypeRow(
                title = "Wi-Fi",
                connected = data.wifiConnected,
                download = data.wifiDownload,
                upload = data.wifiUpload,
                downloaded = data.wifiDownloaded,
                icon = Icons.Default.Wifi
            )
        }
    }
}

@Composable
fun NetworkTypeRow(
    title: String,
    connected: Boolean,
    download: Double,
    upload: Double,
    downloaded: Long,
    icon: ImageVector
) {
    val textColor = if (connected) TextColor else GrayColor
    val secondaryColor = if (connected) SecondaryText else GrayColor
    val iconColor = if (connected) GreenColor else GrayColor

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (connected) "Подключено" else "Отключено",
                fontSize = 11.sp,
                color = secondaryColor
            )
        }

        Spacer(Modifier.height(6.dp))

        if (connected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "↓ ${formatSpeed(download)}",
                    fontSize = 13.sp,
                    color = TextColor
                )
                Text(
                    "↑ ${formatSpeed(upload)}",
                    fontSize = 13.sp,
                    color = TextColor
                )
            }
        } else {
            Text(
                "Скорость недоступна",
                fontSize = 12.sp,
                color = GrayColor
            )
        }

        Spacer(Modifier.height(5.dp))

        Text(
            "Скачано: ${formatTrafficBytes(downloaded)}",
            fontSize = 12.sp,
            color = if (connected) SecondaryText else GrayColor
        )
    }
}

@Composable
fun MetricCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, fontSize = 13.sp, color = SecondaryText)
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(subtitle, fontSize = 11.sp, color = SecondaryText)
        }
    }
}

@Composable
fun InfoCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, color = SecondaryText)
                Spacer(Modifier.height(3.dp))
                Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextColor)
                Text(subtitle, fontSize = 12.sp, color = SecondaryText)
            }
        }
    }
}

@Composable
fun MonitorScreen(
    title: String,
    data: DeviceData,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundColor)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Назад")
            }
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextColor)
        }

        Spacer(Modifier.height(18.dp))

        if (title == "Оперативная память") {
            InfoCard(
                title = "Всего RAM",
                value = formatBytes(data.ramTotal),
                subtitle = "Общий объём оперативной памяти",
                icon = Icons.Default.Memory,
                color = BlueColor
            )
            Spacer(Modifier.height(12.dp))
            InfoCard(
                title = "Используется",
                value = formatBytes(data.ramUsed),
                subtitle = "Занятая оперативная память",
                icon = Icons.Default.Memory,
                color = BlueColor
            )
            Spacer(Modifier.height(12.dp))
            InfoCard(
                title = "Свободно",
                value = formatBytes(data.ramFree),
                subtitle = "Доступная оперативная память",
                icon = Icons.Default.Memory,
                color = GreenColor
            )
        } else {
            InfoCard(
                title = "Всего",
                value = formatBytes(data.storageTotal),
                subtitle = "Общий объём накопителя",
                icon = Icons.Default.Storage,
                color = BlueColor
            )
            Spacer(Modifier.height(12.dp))
            InfoCard(
                title = "Занято",
                value = formatBytes(data.storageUsed),
                subtitle = "Использованное пространство",
                icon = Icons.Default.Storage,
                color = YellowColor
            )
            Spacer(Modifier.height(12.dp))
            InfoCard(
                title = "Свободно",
                value = formatBytes(data.storageFree),
                subtitle = "Доступное пространство",
                icon = Icons.Default.Storage,
                color = GreenColor
            )
        }
    }
}
