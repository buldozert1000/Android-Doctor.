
package com.example.androiddoctor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

// Цветовая палитра

private val BackgroundColor = Color(0xFFF5F8FE)
private val CardColor = Color(0xFFFFFFFF)
private val BlueColor = Color(0xFF3D7EF3)
private val GreenColor = Color(0xFF20A464)
private val YellowColor = Color(0xFFFFB52E)
private val RedColor = Color(0xFFE34B4B)
private val GrayColor = Color(0xFFDCE1E8)
private val TextColor = Color(0xFF2C4070)
private val SecondaryText = Color(0xFF647CA8)
private val DividerColor = Color(0xFFE2EAF7)

private val CardShape = RoundedCornerShape(26.dp)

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

// Модели данных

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

data class NetworkIpInfo(
    val vpnIp: String = "Определение...",
    val vpnCountry: String = "Определение..."
)

// Форматирование

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "Недоступно"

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

// Состояние сетей и скорость

private fun readNetworkSpeed(
    context: Context,
    previous: NetworkSpeedData
): NetworkSpeedData {

    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager

    var mobileConnected = false
    var wifiConnected = false

    try {
        for (network in manager.allNetworks) {
            val capabilities =
                manager.getNetworkCapabilities(network) ?: continue

            if (capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_CELLULAR
                )
            ) {
                mobileConnected = true
            }

            if (capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                )
            ) {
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

    val mobileDownload =
        if (previous.mobileRx >= 0) {
            calculateSpeed(mobileRx, previous.mobileRx)
        } else 0.0

    val mobileUpload =
        if (previous.mobileTx >= 0) {
            calculateSpeed(mobileTx, previous.mobileTx)
        } else 0.0

    val wifiRx =
        if (totalRx >= 0 && mobileRx >= 0) {
            (totalRx - mobileRx).coerceAtLeast(0)
        } else -1

    val wifiTx =
        if (totalTx >= 0 && mobileTx >= 0) {
            (totalTx - mobileTx).coerceAtLeast(0)
        } else -1

    val oldWifiRx =
        if (previous.totalRx >= 0 && previous.mobileRx >= 0) {
            (previous.totalRx - previous.mobileRx).coerceAtLeast(0)
        } else -1

    val oldWifiTx =
        if (previous.totalTx >= 0 && previous.mobileTx >= 0) {
            (previous.totalTx - previous.mobileTx).coerceAtLeast(0)
        } else -1

    return NetworkSpeedData(
        mobileConnected = mobileConnected,
        wifiConnected = wifiConnected,
        mobileDownload = mobileDownload,
        mobileUpload = mobileUpload,
        wifiDownload = if (oldWifiRx >= 0) {
            calculateSpeed(wifiRx, oldWifiRx)
        } else 0.0,
        wifiUpload = if (oldWifiTx >= 0) {
            calculateSpeed(wifiTx, oldWifiTx)
        } else 0.0,
        mobileRx = mobileRx,
        mobileTx = mobileTx,
        totalRx = totalRx,
        totalTx = totalTx,
        mobileDownloaded = mobileRx,
        wifiDownloaded = wifiRx
    )
}

// Получение публичного IP

private suspend fun getPublicIp(
    network: Network
): Pair<String, String> {

    return withContext(Dispatchers.IO) {
        var connection: HttpsURLConnection? = null

        try {
            connection = network.openConnection(
                URL("https://ipwho.is/")
            ) as HttpsURLConnection

            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"

            val response =
                connection.inputStream.bufferedReader().use {
                    it.readText()
                }

            val json = JSONObject(response)

            if (json.optBoolean("success", false)) {
                Pair(
                    json.optString("ip", "Недоступно"),
                    json.optString("country", "Недоступно")
                )
            } else {
                Pair("Недоступно", "Недоступно")
            }

        } catch (_: Exception) {
            Pair("Недоступно", "Недоступно")
        } finally {
            connection?.disconnect()
        }
    }
}

private suspend fun readNetworkIpInfo(
    context: Context
): NetworkIpInfo {

    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager

    return try {
        val activeNetwork = manager.activeNetwork

        if (activeNetwork == null) {
            return NetworkIpInfo(
                vpnIp = "Недоступно",
                vpnCountry = "Недоступно"
            )
        }

        val capabilities =
            manager.getNetworkCapabilities(activeNetwork)

        if (
            capabilities?.hasTransport(
                NetworkCapabilities.TRANSPORT_VPN
            ) != true
        ) {
            return NetworkIpInfo(
                vpnIp = "VPN не подключен",
                vpnCountry = "Недоступно"
            )
        }

        val result = getPublicIp(activeNetwork)

        NetworkIpInfo(
            vpnIp = result.first,
            vpnCountry = result.second
        )

    } catch (_: Exception) {
        NetworkIpInfo(
            vpnIp = "Недоступно",
            vpnCountry = "Недоступно"
        )
    }
}

private fun copyIp(context: Context, ip: String) {
    if (
        ip == "Недоступно" ||
        ip == "Определение..." ||
        ip == "VPN не подключен" ||
        ip.isBlank()
    ) {
        Toast.makeText(
            context,
            "IP-адрес недоступен",
            Toast.LENGTH_SHORT
        ).show()
        return
    }

    val clipboard =
        context.getSystemService(Context.CLIPBOARD_SERVICE)
                as ClipboardManager

    clipboard.setPrimaryClip(
        ClipData.newPlainText("VPN IP", ip)
    )

    Toast.makeText(
        context,
        "IP-адрес скопирован",
        Toast.LENGTH_SHORT
    ).show()
}

// Батарея

private fun readBattery(context: Context): Pair<Int, Float> {

    val intent = context.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    )

    val level =
        intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0

    val scale =
        intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100

    val battery =
        if (scale > 0) level * 100 / scale else 0

    val temperature =
        (intent?.getIntExtra(
            BatteryManager.EXTRA_TEMPERATURE,
            0
        ) ?: 0) / 10f

    return battery.coerceIn(0, 100) to temperature
}

// VPN

private fun isVpnActive(context: Context): Boolean {
    return try {
        val manager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        val network = manager.activeNetwork ?: return false

        val capabilities =
            manager.getNetworkCapabilities(network) ?: return false

        capabilities.hasTransport(
            NetworkCapabilities.TRANSPORT_VPN
        )
    } catch (_: Exception) {
        false
    }
}

// Информация об устройстве

private fun readDeviceData(context: Context): DeviceData {

    val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE)
                as android.app.ActivityManager

    val memoryInfo =
        android.app.ActivityManager.MemoryInfo()

    activityManager.getMemoryInfo(memoryInfo)

    val ramTotal = memoryInfo.totalMem
    val ramFree = memoryInfo.availMem
    val ramUsed = (ramTotal - ramFree).coerceAtLeast(0)

    val storageStats = android.os.StatFs(
        android.os.Environment.getDataDirectory().path
    )

    val storageTotal = storageStats.totalBytes
    val storageFree = storageStats.availableBytes
    val storageUsed = storageTotal - storageFree

    val (battery, batteryTemp) = readBattery(context)

    val powerManager =
        context.getSystemService(Context.POWER_SERVICE)
                as PowerManager

    val thermal =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE ->
                    "Нормальная"

                PowerManager.THERMAL_STATUS_LIGHT ->
                    "Низкая нагрузка"

                PowerManager.THERMAL_STATUS_MODERATE ->
                    "Умеренный нагрев"

                PowerManager.THERMAL_STATUS_SEVERE ->
                    "Сильный нагрев"

                PowerManager.THERMAL_STATUS_CRITICAL ->
                    "Критический нагрев"

                PowerManager.THERMAL_STATUS_EMERGENCY ->
                    "Аварийный нагрев"

                PowerManager.THERMAL_STATUS_SHUTDOWN ->
                    "Перегрев"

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
        storageTotal = storageTotal,
        storageUsed = storageUsed,
        storageFree = storageFree,
        battery = battery,
        batteryTemp = batteryTemp,
        vpn = isVpnActive(context),
        cpuArchitecture =
            Build.SUPPORTED_ABIS.firstOrNull() ?: "Неизвестно",
        cpuCores = Runtime.getRuntime().availableProcessors(),
        uptime = "$hours ч $minutes мин",
        thermal = thermal
    )
}

// Главный экран

@Composable
fun DoctorScreen() {

    val context = LocalContext.current

    var data by remember {
        mutableStateOf(readDeviceData(context))
    }

    var networkSpeed by remember {
        mutableStateOf(NetworkSpeedData())
    }

    var networkIp by remember {
        mutableStateOf(NetworkIpInfo())
    }

    var selectedScreen by remember {
        mutableStateOf("")
    }

    LaunchedEffect(Unit) {
        while (true) {
            data = readDeviceData(context)
            delay(3000)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            networkSpeed = readNetworkSpeed(
                context,
                networkSpeed
            )
            delay(1000)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            networkIp = readNetworkIpInfo(context)
            delay(60000)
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

    val problems = buildList {

        if (data.battery < 20) {
            add(
                "Низкий заряд аккумулятора. " +
                "Рекомендуется подключить зарядное устройство."
            )
        }

        if (data.batteryTemp >= 45f) {
            add(
                "Повышенная температура аккумулятора. " +
                "Дайте устройству остыть."
            )
        }

        if (
            data.ramTotal > 0 &&
            data.ramUsed.toFloat() / data.ramTotal > 0.9f
        ) {
            add(
                "Оперативная память сильно занята. " +
                "Возможны замедления."
            )
        }

        if (
            data.storageTotal > 0 &&
            data.storageFree.toFloat() /
            data.storageTotal < 0.1f
        ) {
            add("Мало свободного места в накопителе.")
        }

        if (
            data.thermal.contains("Сильный") ||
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
            .padding(horizontal = 16.dp, vertical = 18.dp)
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
            value = if (problems.isEmpty()) {
                "Всё в порядке"
            } else {
                "Есть замечания"
            },
            subtitle = if (problems.isEmpty()) {
                "Критических проблем не обнаружено"
            } else {
                "Обнаружены параметры, требующие внимания"
            },
            icon = Icons.Outlined.CheckCircle,
            color = if (problems.isEmpty()) GreenColor else YellowColor,
            valueColor = if (problems.isEmpty()) GreenColor else YellowColor
        )

        Spacer(Modifier.height(14.dp))

        SystemResourcesCard(
            data = data,
            onRamClick = {
                selectedScreen = "Оперативная память"
            },
            onStorageClick = {
                selectedScreen = "Накопитель"
            }
        )

        Spacer(Modifier.height(14.dp))

        BatteryStatusCard(data)

        Spacer(Modifier.height(14.dp))

        VpnCard(
            data = data,
            networkIp = networkIp
        )

        Spacer(Modifier.height(14.dp))

        NetworkSpeedCard(networkSpeed)

        Spacer(Modifier.height(14.dp))

        InfoCard(
            title = "Время работы",
            value = data.uptime,
            subtitle = "После последней перезагрузки",
            icon = Icons.Outlined.Schedule,
            color = BlueColor
        )

        Spacer(Modifier.height(18.dp))

        Text(
            "Результат диагностики",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = TextColor
        )

        Spacer(Modifier.height(10.dp))

        if (problems.isEmpty()) {
            InfoCard(
                title = "Проблем не обнаружено",
                value = "Устройство работает нормально",
                subtitle = "",
                icon = Icons.Outlined.CheckCircle,
                color = GreenColor
            )
        } else {
            problems.forEach { problem ->
                InfoCard(
                    title = "Обнаружено замечание",
                    value = problem,
                    subtitle = "Рекомендация по результатам проверки",
                    icon = Icons.Outlined.Warning,
                    color = YellowColor
                )

                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        InfoCard(
            title = "О приложении",
            value = "Android Doctor",
            subtitle =
                "Версия 1.5\n" +
                "Дата обновления: 31.12.2026\n" +
                "Разработчик: Dmitry Pakhomov\n" +
                "Тестировщик: Dmitry Zaytsev",
            icon = Icons.Outlined.Info,
            color = BlueColor
        )

        Spacer(Modifier.height(20.dp))
    }
}

// Системные ресурсы

@Composable
fun SystemResourcesCard(
    data: DeviceData,
    onRamClick: () -> Unit,
    onStorageClick: () -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {

        Column(Modifier.padding(16.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {

                Icon(
                    Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = BlueColor,
                    modifier = Modifier.size(30.dp)
                )

                Spacer(Modifier.width(14.dp))

                Text(
                    "Системные ресурсы",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth()) {

                ResourceItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Memory,
                    title = "Оперативная память",
                    value = formatBytes(data.ramTotal),
                    subtitle = "Всего",
                    onClick = onRamClick
                )

                VerticalDividerLine()

                ResourceItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Storage,
                    title = "Накопитель",
                    value = formatBytes(data.storageTotal),
                    subtitle = "Всего",
                    onClick = onStorageClick
                )
            }

            HorizontalDivider(
                color = DividerColor,
                thickness = 1.dp
            )

            Row(Modifier.fillMaxWidth()) {

                ResourceItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Memory,
                    title = "Процессор",
                    value = "${data.cpuCores} ядер",
                    subtitle = data.cpuArchitecture
                )

                VerticalDividerLine()

                val hot =
                    data.thermal.contains("Сильный") ||
                    data.thermal.contains("Критический") ||
                    data.thermal.contains("Аварийный") ||
                    data.thermal == "Перегрев"

                ResourceItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Thermostat,
                    title = "Нагрев системы",
                    value = data.thermal,
                    subtitle = "Тепловое состояние",
                    valueColor = if (hot) RedColor else GreenColor
                )
            }
        }
    }
}

@Composable
fun VerticalDividerLine() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(88.dp)
            .background(DividerColor)
    )
}

@Composable
fun ResourceItem(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color = TextColor,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.clickable { onClick() }
                } else Modifier
            )
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = BlueColor,
            modifier = Modifier.size(28.dp)
        )

        Spacer(Modifier.width(7.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextColor,
                lineHeight = 15.sp
            )

            Text(
                value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                softWrap = false
            )

            Text(
                subtitle,
                fontSize = 10.sp,
                color = SecondaryText,
                lineHeight = 14.sp
            )
        }
    }
}

// Состояние аккумулятора

@Composable
fun BatteryStatusCard(data: DeviceData) {

    val batteryColor = when {
        data.battery < 20 -> RedColor
        data.battery <= 50 -> YellowColor
        else -> GreenColor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.BatteryFull,
                    contentDescription = null,
                    tint = BlueColor,
                    modifier = Modifier.size(29.dp)
                )

                Spacer(Modifier.width(12.dp))

                Text(
                    "Состояние аккумулятора",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor,
                    maxLines = 1
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.BatteryChargingFull,
                        contentDescription = null,
                        tint = BlueColor,
                        modifier = Modifier.size(29.dp)
                    )

                    Spacer(Modifier.width(7.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            "Заряд",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextColor
                        )

                        Text(
                            "${data.battery}%",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = batteryColor
                        )

                        Text(
                            "Уровень заряда",
                            fontSize = 10.sp,
                            color = SecondaryText
                        )
                    }
                }

                VerticalDividerLine()

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Thermostat,
                        contentDescription = null,
                        tint = BlueColor,
                        modifier = Modifier.size(29.dp)
                    )

                    Spacer(Modifier.width(7.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            "Температура",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextColor,
                            maxLines = 1,
                            softWrap = false
                        )

                        Text(
                            String.format("%.1f °C", data.batteryTemp),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextColor,
                            maxLines = 1,
                            softWrap = false
                        )

                        Text(
                            "Текущая температура",
                            fontSize = 10.sp,
                            color = SecondaryText,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
    }
}

// VPN

@Composable
fun VpnCard(
    data: DeviceData,
    networkIp: NetworkIpInfo
) {

    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {

        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                Icons.Outlined.VpnKey,
                contentDescription = null,
                tint = BlueColor,
                modifier = Modifier.size(48.dp)
            )

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {

                Text(
                    "VPN сеть",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )

                if (data.vpn) {

                    Text(
                        "IP адрес: ${networkIp.vpnIp}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextColor
                    )

                    Text(
                        "Страна VPN: ${networkIp.vpnCountry}",
                        fontSize = 12.sp,
                        color = SecondaryText
                    )

                } else {

                    Text(
                        "VPN не подключен",
                        fontSize = 12.sp,
                        color = SecondaryText
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    if (data.vpn) "Подключен" else "Не подключен",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (data.vpn) GreenColor else GrayColor
                )

                Spacer(Modifier.height(6.dp))

                OutlinedButton(
                    onClick = {
                        copyIp(context, networkIp.vpnIp)
                    },
                    enabled = data.vpn &&
                            networkIp.vpnIp != "Недоступно" &&
                            networkIp.vpnIp != "Определение...",
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(
                        horizontal = 10.dp,
                        vertical = 5.dp
                    )
                ) {

                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )

                    Spacer(Modifier.width(5.dp))

                    Text(
                        "Копировать IP",
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

// Интернет

@Composable
fun NetworkSpeedCard(data: NetworkSpeedData) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {

        Column(Modifier.padding(16.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {

                Icon(
                    Icons.Outlined.Public,
                    contentDescription = null,
                    tint = BlueColor,
                    modifier = Modifier.size(34.dp)
                )

                Spacer(Modifier.width(14.dp))

                Text(
                    "Интернет",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth()) {

                InternetTypeColumn(
                    modifier = Modifier.weight(1f),
                    title = "Мобильный интернет",
                    connected = data.mobileConnected,
                    download = data.mobileDownload,
                    upload = data.mobileUpload,
                    downloaded = data.mobileDownloaded,
                    icon = Icons.Outlined.SignalCellularAlt
                )

                VerticalDividerLine()

                InternetTypeColumn(
                    modifier = Modifier.weight(1f),
                    title = "Wi-Fi",
                    connected = data.wifiConnected,
                    download = data.wifiDownload,
                    upload = data.wifiUpload,
                    downloaded = data.wifiDownloaded,
                    icon = Icons.Outlined.Wifi
                )
            }
        }
    }
}

@Composable
fun InternetTypeColumn(
    modifier: Modifier = Modifier,
    title: String,
    connected: Boolean,
    download: Double,
    upload: Double,
    downloaded: Long,
    icon: ImageVector
) {

    Column(
        modifier = modifier.padding(horizontal = 6.dp)
    ) {

        Row(verticalAlignment = Alignment.CenterVertically) {

            Icon(
                icon,
                contentDescription = null,
                tint = BlueColor,
                modifier = Modifier.size(30.dp)
            )

            Spacer(Modifier.width(8.dp))

            Column {
                Text(
                    title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )

                Text(
                    if (connected) "Подключено" else "Отключено",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (connected) GreenColor else GrayColor
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (connected) {

            Text(
                "↓ ${formatSpeed(download)}",
                fontSize = 12.sp,
                color = TextColor
            )

            Text(
                "↑ ${formatSpeed(upload)}",
                fontSize = 12.sp,
                color = TextColor
            )

        } else {

            Text(
                "Скорость недоступна",
                fontSize = 11.sp,
                color = GrayColor
            )
        }

        Spacer(Modifier.height(8.dp))

        HorizontalDivider(
            color = DividerColor,
            thickness = 1.dp
        )

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {

            Icon(
                Icons.Outlined.Download,
                contentDescription = null,
                tint = BlueColor,
                modifier = Modifier.size(20.dp)
            )

            Spacer(Modifier.width(6.dp))

            Column {
                Text(
                    "Скачано:",
                    fontSize = 11.sp,
                    color = SecondaryText
                )

                Text(
                    if (connected) {
                        formatTrafficBytes(downloaded)
                    } else {
                        "Недоступно"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )
            }
        }
    }
}

// Информационная карточка

@Composable
fun InfoCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    valueColor: Color = TextColor
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {

        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(36.dp)
            )

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {

                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColor
                )

                if (value.isNotEmpty()) {
                    Text(
                        value,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = valueColor
                    )
                }

                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = SecondaryText
                    )
                }
            }
        }
    }
}

// Подробная информация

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
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "Назад",
                    tint = TextColor
                )
            }

            Text(
                title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = TextColor
            )
        }

        Spacer(Modifier.height(18.dp))

        if (title == "Оперативная память") {

            InfoCard(
                title = "Всего RAM",
                value = formatBytes(data.ramTotal),
                subtitle = "Общий объём оперативной памяти",
                icon = Icons.Outlined.Memory,
                color = BlueColor
            )

            Spacer(Modifier.height(12.dp))

            InfoCard(
                title = "Используется",
                value = formatBytes(data.ramUsed),
                subtitle = "Занятая оперативная память",
                icon = Icons.Outlined.Memory,
                color = BlueColor
            )

            Spacer(Modifier.height(12.dp))

            InfoCard(
                title = "Свободно",
                value = formatBytes(data.ramFree),
                subtitle = "Доступная оперативная память",
                icon = Icons.Outlined.Memory,
                color = GreenColor
            )

        } else {

            InfoCard(
                title = "Всего",
                value = formatBytes(data.storageTotal),
                subtitle = "Общий объём накопителя",
                icon = Icons.Outlined.Storage,
                color = BlueColor
            )

            Spacer(Modifier.height(12.dp))

            InfoCard(
                title = "Занято",
                value = formatBytes(data.storageUsed),
                subtitle = "Использованное пространство",
                icon = Icons.Outlined.Storage,
                color = YellowColor
            )

            Spacer(Modifier.height(12.dp))

            InfoCard(
                title = "Свободно",
                value = formatBytes(data.storageFree),
                subtitle = "Доступное пространство",
                icon = Icons.Outlined.Storage,
                color = GreenColor
            )
        }
    }
}
