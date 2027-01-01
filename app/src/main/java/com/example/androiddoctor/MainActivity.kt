package com.example.androiddoctor

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.net.wifi.WifiInfo
import android.telephony.TelephonyManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private val Navy = Color(0xFF071B43)
private val Blue = Color(0xFF164B83)
private val Green = Color(0xFF078B24)
private val Red = Color(0xFFD52B2B)
private val Yellow = Color(0xFFE7A000)
private val Page = Color(0xFFEAF2FC)
private val Line = Color(0xFFB8C8D9)
private val White = Color.White
private val GoodBg = Color(0xFFE2F9E5)
private val BlueBg = Color(0xFFDCEBFF)
private val GreenBg = Color(0xFFDDF5E0)
private val PurpleBg = Color(0xFFE9E6FF)
private val GrayBg = Color(0xFFDCEAF4)

private val FontRegular = FontFamily(
    Font(R.font.doctor_regular, FontWeight.Normal),
    Font(R.font.doctor_bold, FontWeight.Bold)
)

private val CardShape = RoundedCornerShape(22.dp)

class MainActivity : ComponentActivity() {
    private val wifiLocationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor =
            android.graphics.Color.rgb(234, 242, 252)

        window.navigationBarColor =
            android.graphics.Color.rgb(234, 242, 252)

        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        setContent {
            MaterialTheme(
                typography = Typography().let { t ->
                    t.copy(
                        bodyLarge = t.bodyLarge.copy(
                            fontFamily = FontRegular
                        ),
                        bodyMedium = t.bodyMedium.copy(
                            fontFamily = FontRegular
                        ),
                        bodySmall = t.bodySmall.copy(
                            fontFamily = FontRegular
                        ),
                        titleLarge = t.titleLarge.copy(
                            fontFamily = FontRegular
                        ),
                        titleMedium = t.titleMedium.copy(
                            fontFamily = FontRegular
                        ),
                        titleSmall = t.titleSmall.copy(
                            fontFamily = FontRegular
                        ),
                        headlineSmall = t.headlineSmall.copy(
                            fontFamily = FontRegular
                        )
                    )
                }
            ) {
                DoctorScreen()
            }
        }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            wifiLocationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}

private data class CpuTimes(
    val total: Long,
    val idle: Long
)

private data class CpuReading(
    val percent: Int,
    val isAppProcess: Boolean
)

private data class ProcessCpuTimes(
    val cpuMillis: Long,
    val wallMillis: Long
)

private fun readProcessCpuTimes(): ProcessCpuTimes {
    return ProcessCpuTimes(
        cpuMillis = android.os.Process.getElapsedCpuTime(),
        wallMillis = android.os.SystemClock.elapsedRealtime()
    )
}

private fun calculateProcessCpuUsage(
    previous: ProcessCpuTimes,
    current: ProcessCpuTimes
): Int? {
    val cpuDelta = current.cpuMillis - previous.cpuMillis
    val wallDelta = current.wallMillis - previous.wallMillis
    if (cpuDelta < 0L || wallDelta <= 0L) return null

    // Normalize total app-process CPU time by the device's logical core count.
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    return ((cpuDelta.toDouble() / (wallDelta * cores) * 100.0)
        .toInt()).coerceIn(0, 100)
}

private suspend fun readCpuTimes(): CpuTimes? =
    withContext(Dispatchers.IO) {
        try {
            // Linux/Android exports cumulative CPU counters in the first
            // line of /proc/stat: cpu user nice system idle iowait ...
            val line = File("/proc/stat").useLines { lines ->
                lines.firstOrNull { it.startsWith("cpu ") }
            } ?: return@withContext null

            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 5 || parts[0] != "cpu") {
                return@withContext null
            }

            val values = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (values.size < 4) return@withContext null

            val total = values.sum()
            val idle = values[3] + (values.getOrNull(4) ?: 0L)

            if (total <= 0L) null else CpuTimes(total, idle)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

private fun calculateCpuUsage(
    previous: CpuTimes,
    current: CpuTimes
): Int? {
    val totalDelta = current.total - previous.total
    val idleDelta = current.idle - previous.idle

    if (totalDelta <= 0L || idleDelta < 0L) return null

    return (((totalDelta - idleDelta).toDouble() / totalDelta) * 100.0)
        .toInt()
        .coerceIn(0, 100)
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

data class NetData(
    val mobile: Boolean = false,
    val wifi: Boolean = false,
    val mDown: Double = 0.0,
    val mUp: Double = 0.0,
    val wDown: Double = 0.0,
    val wUp: Double = 0.0,
    val mRx: Long = -1,
    val mTx: Long = -1,
    val totalRx: Long = -1,
    val totalTx: Long = -1,
    val mDownloaded: Long = -1,
    val wDownloaded: Long = -1,
    val mobileOperator: String = "Оператор не определён",
    val wifiName: String = "Сеть не определена"
)

data class IpData(
    val ip: String = "Определение...",
    val country: String = "Определение..."
)

private fun bytes(v: Long): String {
    if (v < 0) return "Недоступно"

    val g = v / 1073741824.0

    return if (g >= 1) {
        String.format("%.1f ГБ", g)
    } else {
        String.format("%.0f МБ", v / 1048576.0)
    }
}

private fun traffic(v: Long): String {
    if (v < 0) return "Недоступно"

    val kb = v / 1024.0
    val mb = kb / 1024
    val gb = mb / 1024

    return when {
        gb >= 1 -> String.format("%.2f ГБ", gb)
        mb >= 1 -> String.format("%.1f МБ", mb)
        kb >= 1 -> String.format("%.0f КБ", kb)
        else -> "$v Б"
    }
}

private fun speed(v: Double): String {
    return if (v >= 1) {
        String.format("%.1f Мбит/с", v)
    } else {
        String.format("%.0f Кбит/с", v * 1000)
    }
}

private fun battery(c: Context): Pair<Int, Float> {
    val i = c.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    )

    val level =
        i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0

    val scale =
        i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100

    return (
        if (scale > 0) level * 100 / scale else 0
    ).coerceIn(0, 100) to (
        (i?.getIntExtra(
            BatteryManager.EXTRA_TEMPERATURE,
            0
        ) ?: 0) / 10f
    )
}

private fun vpn(c: Context): Boolean = try {
    val m = c.getSystemService(
        Context.CONNECTIVITY_SERVICE
    ) as ConnectivityManager

    val n = m.activeNetwork

    n != null &&
        m.getNetworkCapabilities(n)?.hasTransport(
            NetworkCapabilities.TRANSPORT_VPN
        ) == true
} catch (_: Exception) {
    false
}

private fun device(c: Context): DeviceData {
    val am = c.getSystemService(
        Context.ACTIVITY_SERVICE
    ) as ActivityManager

    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)

    val st = android.os.StatFs(
        android.os.Environment.getDataDirectory().path
    )

    val (b, t) = battery(c)

    val pm = c.getSystemService(
        Context.POWER_SERVICE
    ) as PowerManager

    val thermal =
        if (Build.VERSION.SDK_INT >= 29) {
            when (pm.currentThermalStatus) {
                0 -> "Нормальное"
                1 -> "Низкая нагрузка"
                2 -> "Умеренный нагрев"
                3 -> "Сильный нагрев"
                4 -> "Критический нагрев"
                5 -> "Аварийный нагрев"
                6 -> "Перегрев"
                else -> "Неизвестно"
            }
        } else {
            "Недоступно"
        }

    val s = SystemClock.elapsedRealtime() / 1000

    return DeviceData(
        mi.totalMem,
        mi.totalMem - mi.availMem,
        mi.availMem,
        st.totalBytes,
        st.totalBytes - st.availableBytes,
        st.availableBytes,
        b,
        t,
        vpn(c),
        Build.SUPPORTED_ABIS.firstOrNull() ?: "Неизвестно",
        Runtime.getRuntime().availableProcessors(),
        "${s / 3600} ч ${(s % 3600) / 60} мин",
        thermal
    )
}

private fun net(
    c: Context,
    previous: NetData
): NetData {

    val cm = c.getSystemService(
        Context.CONNECTIVITY_SERVICE
    ) as ConnectivityManager

    var mobileConnected = false
    var wifiConnected = false

    cm.allNetworks.forEach { network ->
        val capabilities = cm.getNetworkCapabilities(network)

        if (
            capabilities?.hasTransport(
                NetworkCapabilities.TRANSPORT_CELLULAR
            ) == true
        ) {
            mobileConnected = true
        }

        if (
            capabilities?.hasTransport(
                NetworkCapabilities.TRANSPORT_WIFI
            ) == true
        ) {
            wifiConnected = true
        }
    }

    val mobileRx = TrafficStats.getMobileRxBytes()
    val mobileTx = TrafficStats.getMobileTxBytes()
    val totalRx = TrafficStats.getTotalRxBytes()
    val totalTx = TrafficStats.getTotalTxBytes()

    val mobileOperator = try {
        val telephony = c.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        telephony.networkOperatorName
            .takeIf { it.isNotBlank() }
            ?: "Оператор не определён"
    } catch (_: Exception) {
        "Оператор не определён"
    }

    val wifiName = try {
        if (!wifiConnected ||
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            "Сеть не определена"
        } else {
            // Android 10+ exposes the current Wi-Fi details through the active
            // network capabilities. Keep WifiManager as a compatibility fallback.
            val activeWifiInfo = cm.allNetworks
                .asSequence()
                .mapNotNull { cm.getNetworkCapabilities(it) }
                .firstOrNull {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                }
                ?.transportInfo as? WifiInfo

            val wifiManager = c.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as WifiManager
            val rawSsid = activeWifiInfo?.ssid
                ?: wifiManager.connectionInfo?.ssid

            rawSsid
                ?.removePrefix("\"")
                ?.removeSuffix("\"")
                ?.takeIf {
                    it.isNotBlank() &&
                        it != "<unknown ssid>" &&
                        it != "0x" &&
                        it != "unknown"
                }
                ?: "Сеть не определена"
        }
    } catch (_: SecurityException) {
        "Нет разрешения на определение Wi-Fi"
    } catch (_: Exception) {
        "Сеть не определена"
    }

    fun rate(current: Long, old: Long): Double {
        return if (
            current >= 0 &&
            old >= 0 &&
            current >= old
        ) {
            (current - old) * 8.0 / 1_000_000.0
        } else {
            0.0
        }
    }

    val wifiRx =
        if (totalRx >= 0 && mobileRx >= 0) {
            totalRx - mobileRx
        } else {
            -1L
        }

    val wifiTx =
        if (totalTx >= 0 && mobileTx >= 0) {
            totalTx - mobileTx
        } else {
            -1L
        }

    val oldWifiRx =
        if (previous.totalRx >= 0 && previous.mRx >= 0) {
            previous.totalRx - previous.mRx
        } else {
            -1L
        }

    val oldWifiTx =
        if (previous.totalTx >= 0 && previous.mTx >= 0) {
            previous.totalTx - previous.mTx
        } else {
            -1L
        }

    return NetData(
        mobileConnected,
        wifiConnected,
        rate(mobileRx, previous.mRx),
        rate(mobileTx, previous.mTx),
        rate(wifiRx, oldWifiRx),
        rate(wifiTx, oldWifiTx),
        mobileRx,
        mobileTx,
        totalRx,
        totalTx,
        mobileRx,
        wifiRx,
        mobileOperator,
        wifiName
    )
}

private suspend fun ipInfo(): IpData =
    withContext(Dispatchers.IO) {
        fun readFrom(url: String): IpData? {
            var connection: HttpsURLConnection? = null

            return try {
                // Use Android's normal default network. This works with Wi-Fi,
                // mobile data, and VPN without binding the request to a Network.
                connection = (URL(url).openConnection() as HttpsURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "AndroidDoctor/1.5")
                }

                val response = connection.inputStream.bufferedReader().use {
                    it.readText()
                }
                val json = JSONObject(response)

                val ipAddress = json.optString("ip")
                    .takeIf { it.isNotBlank() && it != "null" }
                val countryName = json.optString("country")
                    .takeIf { it.isNotBlank() && it != "null" }

                if (ipAddress != null) {
                    IpData(
                        ip = ipAddress,
                        country = countryName ?: "Страна не определена"
                    )
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }

        // Primary provider, then an independent fallback in case the first
        // service is unavailable on a particular carrier or Wi-Fi network.
        readFrom("https://ipwho.is/")?.let {
            return@withContext it
        }

        readFrom("https://ipapi.co/json/")?.let {
            return@withContext it
        }

        IpData("Недоступно", "Недоступно")
    }

private fun copy(c: Context, s: String) {
    if (
        s.isBlank() ||
        s == "Недоступно" ||
        s == "Определение..."
    ) {
        Toast.makeText(
            c,
            "IP-адрес недоступен",
            Toast.LENGTH_SHORT
        ).show()
        return
    }

    val clipboard = c.getSystemService(
        Context.CLIPBOARD_SERVICE
    ) as ClipboardManager

    clipboard.setPrimaryClip(
        ClipData.newPlainText("IP", s)
    )

    Toast.makeText(
        c,
        "IP-адрес скопирован",
        Toast.LENGTH_SHORT
    ).show()
}

@Composable
private fun Txt(
    s: String,
    size: Int = 14,
    bold: Boolean = false,
    color: Color = Navy,
    modifier: Modifier = Modifier
) {
    Text(
        s,
        modifier,
        fontSize = size.sp,
        fontWeight = if (bold) {
            FontWeight.Bold
        } else {
            FontWeight.Normal
        },
        color = color,
        fontFamily = FontRegular,
        lineHeight = (size + 3).sp
    )
}

@Composable
private fun Panel(
    title: String,
    icon: ImageVector,
    header: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = White
        ),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(header)
                    .padding(
                        horizontal = 16.dp,
                        vertical = 9.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(38.dp)
                )

                Spacer(Modifier.width(12.dp))

                Txt(title, 21, true)
            }

            Column(
                Modifier.padding(
                    horizontal = 14.dp,
                    vertical = 7.dp
                ),
                content = content
            )
        }
    }
}

@Composable
private fun Rule() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Line)
    )
}

@Composable
private fun Meter(
    p: Int,
    color: Color = Green,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .height(13.dp)
            .background(
                Color(0xFFD0D9E7),
                RoundedCornerShape(20.dp)
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth(
                    p.coerceIn(0, 100) / 100f
                )
                .fillMaxHeight()
                .background(
                    color,
                    RoundedCornerShape(20.dp)
                )
        )
    }
}

@Composable
private fun CircleMeter(
    percent: Int?,
    color: Color = Green,
    size: androidx.compose.ui.unit.Dp = 58.dp
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = (percent ?: 0).coerceIn(0, 100) / 100f,
            modifier = Modifier.fillMaxSize(),
            color = color,
            trackColor = Color(0xFFDCE6F3),
            strokeWidth = 5.dp
        )
        Text(
            percent?.let { "$it%" } ?: "—",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            fontFamily = FontRegular,
            maxLines = 1
        )
    }
}

private fun Modifier.iconGlow(): Modifier = this.drawBehind {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0x443B82F6),
                Color(0x1C3B82F6),
                Color.Transparent
            ),
            radius = size.minDimension * 1.05f
        )
    )
}

@Composable
private fun ResourceIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Blue,
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String,
    percent: Int? = null,
    valueColor: Color = Navy,
    showDivider: Boolean = true
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 0.dp,
                vertical = 7.dp
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(icon)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(44.dp).background(Line))
            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Navy,
                    fontFamily = FontRegular,
                    maxLines = 1,
                    softWrap = false
                )
                if (percent != null) {
                    Text(
                        subtitle,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = Navy,
                        fontFamily = FontRegular,
                        maxLines = 2
                    )
                } else {
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        color = Navy,
                        fontFamily = FontRegular,
                        maxLines = 2
                    )
                }
            }

            if (percent != null) {
                Spacer(Modifier.width(6.dp))
                CircleMeter(
                    percent = percent,
                    color = when {
                        percent >= 85 -> Red
                        percent >= 65 -> Yellow
                        else -> Green
                    },
                    size = 56.dp
                )
            } else {
                Spacer(Modifier.width(6.dp))
                Text(
                    value,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    fontFamily = FontRegular,
                    modifier = Modifier.widthIn(max = 132.dp),
                    textAlign = TextAlign.End,
                    maxLines = 2
                )
            }
        }
        if (showDivider) Rule()
    }
}

@Composable
private fun ProcessorRow(
    cores: Int,
    architecture: String,
    usage: CpuReading?
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(Icons.Outlined.DeveloperBoard)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .width(1.dp)
                    .height(48.dp)
                    .background(Line)
            )
            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Txt("Процессор", 16, true)
                Text(
                    "$cores ядер",
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = Navy,
                    fontFamily = FontRegular
                )
                Text(
                    architecture,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = Navy,
                    fontFamily = FontRegular,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(Modifier.width(8.dp))
            CircleMeter(
                percent = usage?.percent,
                color = when {
                    usage == null -> Color(0xFF9AA8B8)
                    usage.percent >= 85 -> Red
                    usage.percent >= 65 -> Yellow
                    else -> Green
                },
                size = 56.dp
            )
        }
    }
    Rule()
}

/*
 * Адаптивная карточка состояния устройства.
 * На узком экране проверки располагаются ниже
 * заголовка диагностики, а не сжимаются в три колонки.
 */
@Composable
private fun DeviceStatusCard(
    issues: List<String>,
    batteryOk: Boolean,
    memoryOk: Boolean,
    hot: Boolean
) {
    val ok = issues.isEmpty()

    val checks = listOf(
        "Аккумулятор — ${
            if (batteryOk) "в норме" else "требует внимания"
        }",
        "Память — ${
            if (memoryOk) "в норме" else "высокая загрузка"
        }",
        "Система — ${
            if (hot) "нагрев повышен" else "без перегрева"
        }"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = GoodBg
        ),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {
        Column(Modifier.padding(12.dp)) {

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.MonitorHeart,
                    null,
                    tint = Green,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("Состояние устройства", 19, true)

                    Txt(
                        if (ok) "Всё в порядке" else "Есть замечания",
                        21,
                        true,
                        if (ok) Green else Yellow
                    )

                    Txt(
                        if (ok) {
                            "Критических проблем не обнаружено"
                        } else {
                            "Обнаружены параметры, требующие внимания"
                        },
                        12
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = White
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    if (maxWidth < 370.dp) {

                        Column(
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.AssignmentTurnedIn,
                                    null,
                                    tint = Green,
                                    modifier = Modifier.size(35.dp).iconGlow()
                                )

                                Spacer(Modifier.width(8.dp))

                                Txt(
                                    "Результат диагностики",
                                    15,
                                    true,
                                    modifier = Modifier.weight(1f)
                                )

                                Column(
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally
                                ) {
                                    Txt("Проблем:", 12, true)

                                    Txt(
                                        "${issues.size}",
                                        20,
                                        true,
                                        if (ok) Green else Yellow
                                    )
                                }
                            }

                            checks.forEach { item ->
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (ok) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Outlined.Info
                                        },
                                        null,
                                        tint = if (ok) Green else Yellow,
                                        modifier = Modifier.size(26.dp).iconGlow()
                                    )

                                    Spacer(Modifier.width(7.dp))

                                    Txt(item, 12, true)
                                }
                            }
                        }

                    } else {

                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.AssignmentTurnedIn,
                                null,
                                tint = Green,
                                modifier = Modifier.size(38.dp).iconGlow()
                            )

                            Spacer(Modifier.width(7.dp))

                            Txt(
                                "Результат диагностики",
                                14,
                                true,
                                modifier = Modifier.weight(1.2f)
                            )

                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(58.dp)
                                    .background(Line)
                            )

                            Column(
                                Modifier
                                    .weight(2f)
                                    .padding(horizontal = 8.dp)
                            ) {
                                checks.forEach { item ->
                                    Row(
                                        verticalAlignment =
                                            Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (ok) {
                                                Icons.Outlined.CheckCircle
                                            } else {
                                                Icons.Outlined.Info
                                            },
                                            null,
                                            tint = if (ok) Green else Yellow,
                                            modifier = Modifier.size(21.dp).iconGlow()
                                        )

                                        Spacer(Modifier.width(4.dp))

                                        Txt(item, 11, true)
                                    }
                                }
                            }

                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(58.dp)
                                    .background(Line)
                            )

                            Column(
                                Modifier.weight(0.7f),
                                horizontalAlignment =
                                    Alignment.CenterHorizontally
                            ) {
                                Txt("Проблем:", 12, true)

                                Txt(
                                    "${issues.size}",
                                    21,
                                    true,
                                    if (ok) Green else Yellow
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DoctorScreen() {
    val c = LocalContext.current

    var d by remember {
        mutableStateOf(device(c))
    }

    var n by remember {
        mutableStateOf(NetData())
    }

    var ip by remember {
        mutableStateOf(IpData())
    }

    var cpuUsage by remember {
        mutableStateOf<CpuReading?>(null)
    }

    LaunchedEffect(Unit) {
        while (true) {
            d = device(c)
            delay(3000)
        }
    }

    LaunchedEffect(Unit) {
        var previousSystem: CpuTimes? = null
        var previousProcess = readProcessCpuTimes()

        while (true) {
            val currentSystem = readCpuTimes()
            val currentProcess = readProcessCpuTimes()

            val oldSystem = previousSystem
            val systemPercent = if (oldSystem != null && currentSystem != null) {
                calculateCpuUsage(oldSystem, currentSystem)
            } else {
                null
            }

            if (systemPercent != null) {
                cpuUsage = CpuReading(systemPercent, isAppProcess = false)
            } else {
                // Some Android builds restrict /proc/stat. In that case show
                // the app's own CPU share, clearly labeled as app load.
                val appPercent = calculateProcessCpuUsage(
                    previousProcess,
                    currentProcess
                )
                cpuUsage = appPercent?.let {
                    CpuReading(it, isAppProcess = true)
                }
            }

            previousSystem = currentSystem
            previousProcess = currentProcess
            delay(1000)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            n = net(c, n)
            delay(1000)
        }
    }

    // Resolve the public IP through the currently active default network,
    // whether it is a regular connection or a VPN connection.
    LaunchedEffect(Unit) {
        val cm = c.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        while (true) {
            ip = ipInfo()
            delay(60000)
        }
    }

    val ramPct =
        if (d.ramTotal > 0) {
            (d.ramUsed * 100 / d.ramTotal).toInt()
        } else {
            0
        }

    val diskPct =
        if (d.storageTotal > 0) {
            (d.storageUsed * 100 / d.storageTotal).toInt()
        } else {
            0
        }

    val hot =
        d.thermal.contains("Сильный") ||
        d.thermal.contains("Критический") ||
        d.thermal.contains("Аварийный") ||
        d.thermal == "Перегрев"

    val issues = buildList {
        if (d.battery < 20) {
            add("Аккумулятор — низкий заряд")
        }

        if (d.batteryTemp >= 45) {
            add("Аккумулятор — повышенная температура")
        }

        if (ramPct > 90) {
            add("Память — высокая загрузка")
        }

        if (
            d.storageTotal > 0 &&
            d.storageFree.toDouble() / d.storageTotal < 0.1
        ) {
            add("Накопитель — мало свободного места")
        }

        if (hot) {
            add("Система — повышенный нагрев")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        DeviceStatusCard(
            issues = issues,
            batteryOk = d.battery >= 20 && d.batteryTemp < 45,
            memoryOk = ramPct <= 90,
            hot = hot
        )

        Panel(
            "Системные ресурсы",
            Icons.Outlined.Layers,
            BlueBg
        ) {
            DetailRow(
                Icons.Outlined.Memory,
                "Оперативная память",
                "Всего: ${bytes(d.ramTotal)}\nИспользует: ${bytes(d.ramUsed)}",
                "",
                ramPct
            )

            DetailRow(
                Icons.Outlined.Storage,
                "Накопитель",
                "Всего: ${bytes(d.storageTotal)}\nИспользует: ${bytes(d.storageUsed)}",
                "",
                diskPct
            )

            ProcessorRow(
                cores = d.cpuCores,
                architecture = d.cpuArchitecture,
                usage = cpuUsage
            )

            DetailRow(
                Icons.Outlined.LocalFireDepartment,
                "Нагрев системы",
                "Тепловое состояние",
                d.thermal,
                valueColor = if (hot) Red else Green,
                showDivider = false
            )
        }

        Panel(
            "Состояние аккумулятора",
            Icons.Outlined.BatteryChargingFull,
            GreenBg
        ) {
            val bc = when {
                d.battery < 20 -> Red
                d.battery <= 50 -> Yellow
                else -> Green
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.BatteryStd,
                    null,
                    tint = Green,
                    modifier = Modifier.size(38.dp)
                )

                Spacer(Modifier.width(12.dp))

                Box(
                    Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(Line)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("Заряд", 16, true)
                    Txt("Уровень заряда", 12)
                }

                Meter(
                    d.battery,
                    bc,
                    Modifier.weight(1f)
                )

                Spacer(Modifier.width(8.dp))

                Txt("${d.battery}%", 20, true, bc)
            }

            Rule()

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.DeviceThermostat,
                    null,
                    tint = Green,
                    modifier = Modifier.size(38.dp)
                )

                Spacer(Modifier.width(12.dp))

                Box(
                    Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(Line)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("Температура", 16, true)
                    Txt("Текущая температура", 12)
                }

                Txt(
                    String.format("%.1f °C", d.batteryTemp),
                    20,
                    true,
                    if (d.batteryTemp >= 45) Red else Navy
                )
            }

            Rule()

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    null,
                    tint = Green,
                    modifier = Modifier.size(38.dp)
                )

                Spacer(Modifier.width(12.dp))

                Box(
                    Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(Line)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("Время работы", 16, true)
                    Txt("С момента последней загрузки", 12)
                }

                Txt(d.uptime, 19, true)
            }
        }

        Panel(
            "Интернет",
            Icons.Outlined.Wifi,
            PurpleBg
        ) {
            NetRow(
                Icons.Outlined.SignalCellularAlt,
                "Мобильный интернет",
                if (n.mobile) n.mobileOperator else "Оператор не определён",
                n.mobile,
                n.mDown,
                n.mUp,
                n.mDownloaded
            )

            NetRow(
                Icons.Outlined.Wifi,
                "Wi-Fi",
                if (n.wifi) n.wifiName else "Сеть не определена",
                n.wifi,
                n.wDown,
                n.wUp,
                n.wDownloaded
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.VpnKey,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(37.dp)
                )

                Spacer(Modifier.width(12.dp))

                Box(
                    Modifier
                        .width(1.dp)
                        .height(38.dp)
                        .background(Line)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("VPN сеть", 15, true)
                    Txt("Статус подключения", 12)
                }

                StatusPill(d.vpn)
            }

            Rule()

            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Language, null, tint = Blue, modifier = Modifier.size(37.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.width(1.dp).height(42.dp).background(Line))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt("IP адрес", 15, true)
                    Text(
                        if (d.vpn) ip.ip else "IP устройства скрыт",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Navy,
                        fontFamily = FontRegular,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    onClick = { copy(c, ip.ip) },
                    enabled = d.vpn && ip.ip != "Недоступно" && ip.ip != "Определение...",
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .defaultMinSize(minWidth = 0.dp, minHeight = 0.dp)
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = Blue
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Копировать",
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = Navy,
                        fontFamily = FontRegular
                    )
                }
            }
            Rule()

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.LocationOn,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(37.dp)
                )

                Spacer(Modifier.width(12.dp))

                Box(
                    Modifier
                        .width(1.dp)
                        .height(38.dp)
                        .background(Line)
                )

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Txt("Страна VPN", 15, true)
                    Txt("Расположение сервера", 12)
                }

                Txt(
                    if (d.vpn) ip.country else "—",
                    17,
                    true
                )
            }
        }

        Panel(
            "О программе",
            Icons.Outlined.Info,
            GrayBg
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 390.dp
                if (compact) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.android_doctor_icon),
                            contentDescription = "Иконка Android Doctor",
                            modifier = Modifier.size(76.dp)
                        )
                        Spacer(Modifier.height(5.dp))
                        Txt("Android Doctor", 18, true)
                        Text(
                            "Диагностика и оптимизация Android-устройств",
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = Navy,
                            fontFamily = FontRegular,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(0.9f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Rule()
                        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                            AboutLine(Icons.Outlined.Sell, "Версия:", "1.5")
                            AboutLine(Icons.Outlined.CalendarMonth, "Дата обновления:", "31.12.2026")
                            AboutLine(Icons.Outlined.PersonOutline, "Разработчик:", "Dmitry Pakhomov")
                            AboutLine(Icons.Outlined.AssignmentTurnedIn, "Тестировщик:", "Dmitry Zaytsev")
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier.weight(1f).padding(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            androidx.compose.foundation.Image(
                                painter = painterResource(R.drawable.android_doctor_icon),
                                contentDescription = "Иконка Android Doctor",
                                modifier = Modifier.size(76.dp)
                            )
                            Txt("Android Doctor", 18, true)
                            Text(
                                "Диагностика и оптимизация Android-устройств",
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                color = Navy,
                                fontFamily = FontRegular,
                                textAlign = TextAlign.Center
                            )
                        }
                        Box(Modifier.width(1.dp).height(130.dp).background(Line))
                        Column(Modifier.weight(1.4f).padding(start = 12.dp)) {
                            AboutLine(Icons.Outlined.Sell, "Версия:", "1.5")
                            AboutLine(Icons.Outlined.CalendarMonth, "Дата обновления:", "31.12.2026")
                            AboutLine(Icons.Outlined.PersonOutline, "Разработчик:", "Dmitry Pakhomov")
                            AboutLine(Icons.Outlined.AssignmentTurnedIn, "Тестировщик:", "Dmitry Zaytsev")
                        }
                    }
                }
            }
        }

        if (issues.isNotEmpty()) {
            Txt("Результат диагностики", 18, true)

            issues.forEach {
                Txt("• $it", 14, true, Yellow)
            }
        }
    }
}

@Composable
private fun StatusPill(on: Boolean) {
    Box(
        Modifier
            .background(
                if (on) GoodBg else Color(0xFFE7EBF0),
                RoundedCornerShape(20.dp)
            )
            .padding(
                horizontal = 14.dp,
                vertical = 6.dp
            )
    ) {
        Txt(
            if (on) "● Подключен" else "● Не подключен",
            13,
            true,
            if (on) Green else Color.Gray
        )
    }
}

@Composable
private fun NetRow(
    icon: ImageVector,
    title: String,
    sub: String,
    connected: Boolean,
    down: Double,
    up: Double,
    downloaded: Long
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Blue, modifier = Modifier.size(35.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.width(1.dp).height(48.dp).background(Line))
        Spacer(Modifier.width(9.dp))

        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = Navy, fontFamily = FontRegular, maxLines = 1, softWrap = false)
            Text(sub, fontSize = 11.sp, lineHeight = 14.sp,
                color = Navy, fontFamily = FontRegular, maxLines = 2)
            Text(
                if (connected) "● Подключено" else "● Отключено",
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = if (connected) Green else Color.Gray,
                fontFamily = FontRegular, maxLines = 1, softWrap = false
            )
            if (connected) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("↓ ${speed(down)}", modifier = Modifier.weight(1f),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Navy,
                        fontFamily = FontRegular, maxLines = 1, softWrap = false)
                    Text("↑ ${speed(up)}", modifier = Modifier.weight(1f),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Navy,
                        fontFamily = FontRegular, maxLines = 1, softWrap = false)
                }
            } else {
                Text("Скорость недоступна", fontSize = 10.sp, color = Color.Gray,
                    fontFamily = FontRegular, maxLines = 1, softWrap = false)
            }
        }

        Spacer(Modifier.width(5.dp))
        Column(
            modifier = Modifier.widthIn(min = 54.dp, max = 68.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Outlined.Download, null, tint = Blue, modifier = Modifier.size(20.dp))
            Text(if (connected) traffic(downloaded) else "—", fontSize = 11.sp,
                fontWeight = FontWeight.Bold, color = Navy, fontFamily = FontRegular,
                maxLines = 1, softWrap = false)
        }
    }
    Rule()
}

@Composable
private fun AboutLine(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            tint = Blue,
            modifier = Modifier.size(26.dp)
        )

        Spacer(Modifier.width(8.dp))

        Column {
            Txt("$label $value", 12, true)
        }
    }

    Rule()
}
