package com.harmanibike.ridenavigator

import android.os.Bundle
import android.net.Uri
import android.widget.Toast
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.harmanibike.ridenavigator.data.GpxExporter
import com.harmanibike.ridenavigator.data.GpxImporter
import com.harmanibike.ridenavigator.data.ImportedRoute
import java.io.File
import com.harmanibike.ridenavigator.data.RideBackupManager
import com.harmanibike.ridenavigator.data.RidePointEntity
import com.harmanibike.ridenavigator.data.ActiveRideSessionEntity
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harmanibike.ridenavigator.data.RideSettings
import com.harmanibike.ridenavigator.data.SettingsRepository
import com.harmanibike.ridenavigator.domain.BikeType
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RideNavigatorTheme { RideNavigatorScreen() } }
    }
}

@Composable
private fun RideNavigatorScreen() {
    val context = LocalContext.current
    val repository = remember(context) { SettingsRepository(context) }
    val settings by repository.settings.collectAsState(initial = RideSettings())
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Beranda", "Peta", "Rute", "Riwayat", "Setelan")

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { NavigationTabIcon(index = index, selected = selectedTab == index) },
                        label = { Text(label, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (selectedTab == index) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background
        ) {
            when (selectedTab) {
                0 -> HomeScreen(settings, onOpenMap = { selectedTab = 1 })
                1 -> MapScreen(mapMode = settings.mapMode, voiceEnabled = settings.voiceEnabled, onStartRide = { selectedTab = 0 }, onOpenRoutes = { selectedTab = 2 })
                2 -> ImportedRoutesScreen(onOpenOnMap = { fileName ->
                    context.getSharedPreferences("ride_navigator", Context.MODE_PRIVATE)
                        .edit().putString("selected_gpx_route", fileName).apply()
                    selectedTab = 1
                })
                3 -> RideHistoryScreen()
                else -> SettingsScreen(
                    settings = settings,
                    onBikeSelected = { scope.launch { repository.saveBikeType(it.name) } },
                    onMapModeSelected = { scope.launch { repository.saveMapMode(it) } },
                    onVoiceChanged = { scope.launch { repository.saveVoiceEnabled(it) } }
                )
            }
        }
    }
}


@Composable
private fun NavigationTabIcon(index: Int, selected: Boolean) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(28.dp)) {
        val unit = size.minDimension
        val left = (size.width - unit) / 2f
        val top = (size.height - unit) / 2f
        fun point(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(left + unit * x, top + unit * y)
        val stroke = 2.1.dp.toPx()
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, point(x1, y1), point(x2, y2), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        fun path(block: Path.() -> Unit) {
            drawPath(Path().apply(block), tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        when (index) {
            0 -> path {
                moveTo(.13f, .46f); lineTo(.5f, .15f); lineTo(.87f, .46f)
                moveTo(.23f, .43f); lineTo(.23f, .85f); lineTo(.77f, .85f); lineTo(.77f, .43f)
                moveTo(.44f, .85f); lineTo(.44f, .62f); lineTo(.56f, .62f); lineTo(.56f, .85f)
            }
            1 -> path {
                moveTo(.13f, .23f); lineTo(.38f, .14f); lineTo(.62f, .23f); lineTo(.87f, .14f)
                lineTo(.87f, .77f); lineTo(.62f, .86f); lineTo(.38f, .77f); lineTo(.13f, .86f); close()
                moveTo(.38f, .14f); lineTo(.38f, .77f)
                moveTo(.62f, .23f); lineTo(.62f, .86f)
            }
            2 -> {
                path {
                    moveTo(.17f, .78f)
                    cubicTo(.31f, .72f, .30f, .39f, .48f, .50f)
                    cubicTo(.65f, .62f, .67f, .31f, .83f, .20f)
                }
                drawCircle(tint, stroke * 1.45f, point(.17f, .78f))
                drawCircle(tint, stroke * 1.45f, point(.83f, .20f))
            }
            3 -> {
                drawCircle(tint, unit * .36f, point(.5f, .5f), style = Stroke(width = stroke))
                line(.5f, .28f, .5f, .5f)
                line(.5f, .5f, .67f, .61f)
            }
            else -> {
                val center = point(.5f, .5f)
                drawCircle(tint, unit * .29f, center, style = Stroke(width = stroke))
                drawCircle(tint, unit * .105f, center, style = Stroke(width = stroke))
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val dx = kotlin.math.cos(angle).toFloat()
                    val dy = kotlin.math.sin(angle).toFloat()
                    line(.5f + dx * .35f, .5f + dy * .35f, .5f + dx * .45f, .5f + dy * .45f)
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(settings: RideSettings, onOpenMap: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as RideNavigatorApp
    val rides by app.database.rideDao().observeAll().collectAsState(initial = emptyList())
    val homeScope = rememberCoroutineScope()
    var recoverySession by remember { mutableStateOf<ActiveRideSessionEntity?>(null) }
    LaunchedEffect(Unit) {
        recoverySession = withContext(Dispatchers.IO) { app.database.rideDao().getActiveSession() }
    }
    var speed by remember { mutableDoubleStateOf(0.0) }
    var gpsAccuracy by remember { mutableDoubleStateOf(0.0) }
    var gpsReady by remember { mutableStateOf(false) }
    var distance by remember { mutableDoubleStateOf(0.0) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var paused by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var locationPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var gpsProviderEnabled by remember {
        mutableStateOf(
            runCatching {
                val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
                (manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER))
            }.getOrDefault(false)
        )
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    RideTrackingService.ACTION_UPDATE -> {
                        speed = intent.getDoubleExtra(RideTrackingService.EXTRA_SPEED, 0.0)
                        gpsAccuracy = intent.getFloatExtra(RideTrackingService.EXTRA_ACCURACY, 0f).toDouble()
                        gpsReady = intent.getBooleanExtra(RideTrackingService.EXTRA_GPS_READY, false)
                        distance = intent.getDoubleExtra(RideTrackingService.EXTRA_DISTANCE, 0.0)
                        elapsed = intent.getLongExtra(RideTrackingService.EXTRA_ELAPSED, 0L)
                        paused = intent.getBooleanExtra(RideTrackingService.EXTRA_PAUSED, false)
                        recording = intent.getBooleanExtra(RideTrackingService.EXTRA_RECORDING, true)
                        if (!recording) {
                            paused = false
                            gpsReady = false
                            gpsAccuracy = 0.0
                            speed = 0.0
                            distance = 0.0
                            elapsed = 0L
                        }
                    }
                    android.location.LocationManager.PROVIDERS_CHANGED_ACTION -> {
                        val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
                        gpsProviderEnabled = runCatching { manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(RideTrackingService.ACTION_UPDATE), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(context, receiver, IntentFilter(android.location.LocationManager.PROVIDERS_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[android.Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true
        locationPermissionGranted = granted
        if (granted) {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            gpsProviderEnabled = runCatching { manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
            ContextCompat.startForegroundService(context, Intent(context, RideTrackingService::class.java).putExtra(RideTrackingService.EXTRA_BIKE_TYPE, settings.bikeType).setAction(RideTrackingService.ACTION_START))
            recording = true
        }
    }

    fun startRecording() {
        val permissions = mutableListOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
        val missing = permissions.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            ContextCompat.startForegroundService(context, Intent(context, RideTrackingService::class.java).putExtra(RideTrackingService.EXTRA_BIKE_TYPE, settings.bikeType).setAction(RideTrackingService.ACTION_START))
            gpsReady = false
            recording = true
        } else permissionLauncher.launch(missing.toTypedArray())
    }

    val hours = elapsed / 3_600_000
    val minutes = (elapsed / 60_000) % 60
    val seconds = (elapsed / 1_000) % 60

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("RIDE NAVIGATOR", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("Siap untuk ride?", style = MaterialTheme.typography.headlineMedium)
                Text(parseBikeType(settings.bikeType).displayName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val gpsStatus = when {
                !locationPermissionGranted -> "Izin GPS"
                !gpsProviderEnabled -> "GPS mati"
                recording && gpsReady -> "GPS stabil"
                recording -> "Mencari GPS"
                else -> "GPS siap"
            }
            val gpsStatusColor = when {
                !locationPermissionGranted || !gpsProviderEnabled -> MaterialTheme.colorScheme.error
                recording && !gpsReady -> Color(0xFFE09A24)
                else -> Color(0xFF16865B)
            }
            Card(colors = CardDefaults.cardColors(containerColor = gpsStatusColor.copy(alpha = 0.13f))) {
                Text("● $gpsStatus", modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp), style = MaterialTheme.typography.labelMedium, color = gpsStatusColor)
            }
        }
        Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("KECEPATAN SAAT INI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                val gpsQuality = when {
                    gpsAccuracy <= 0.0 -> "Belum ada titik GPS"
                    gpsAccuracy <= 5.0 -> "Sangat baik"
                    gpsAccuracy <= 10.0 -> "Baik"
                    gpsAccuracy <= 20.0 -> "Cukup"
                    else -> "Lemah"
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Akurasi posisi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                        Text(if (gpsAccuracy > 0.0) "±${"%.1f".format(gpsAccuracy)} m" else "—", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(gpsQuality, style = MaterialTheme.typography.labelMedium, color = when {
                        gpsAccuracy <= 0.0 || gpsAccuracy > 20.0 -> MaterialTheme.colorScheme.error
                        gpsAccuracy <= 5.0 -> Color(0xFF16865B)
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    })
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                    Text("%.1f".format(speed), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                    Text(" km/jam", modifier = Modifier.padding(bottom = 10.dp))
                }
                val speedTrackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                val speedFillColor = Color(0xFFFF5A1F)
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    val fraction = (speed / 60.0).coerceIn(0.0, 1.0).toFloat()
                    drawRoundRect(
                        color = speedTrackColor,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    )
                    if (fraction > 0f) drawRoundRect(
                        color = speedFillColor,
                        size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    )
                }
                Text("Skala indikator 0–60 km/jam", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                if (!locationPermissionGranted) {
                    Text("Izin lokasi belum diberikan. Aktifkan agar kecepatan dan rekaman GPS tersedia.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else if (!gpsProviderEnabled) {
                    Text("GPS perangkat sedang mati. Aktifkan lokasi/GPS dari panel pengaturan Android.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else if (recording) {
                    Text(
                        if (gpsReady) "GPS stabil • titik jalur mulai direkam"
                        else "Kalibrasi lokasi: tunggu 3 titik stabil",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (gpsReady) Color(0xFF16865B) else Color(0xFFE09A24)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Jarak", style = MaterialTheme.typography.labelMedium)
                        Text("%.2f km".format(distance / 1000.0), style = MaterialTheme.typography.titleLarge)
                    }
                    Column {
                        Text("Durasi aktif", style = MaterialTheme.typography.labelMedium)
                        Text("%02d:%02d:%02d".format(hours, minutes, seconds), style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (!recording) {
                    Button(onClick = { startRecording() }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) { Text("Mulai bersepeda") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val action = if (paused) RideTrackingService.ACTION_RESUME else RideTrackingService.ACTION_PAUSE
                                context.startService(Intent(context, RideTrackingService::class.java).setAction(action))
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (paused) "Lanjutkan" else "Jeda") }
                        Button(
                            onClick = {
                                context.startService(Intent(context, RideTrackingService::class.java).setAction(RideTrackingService.ACTION_STOP))
                                recording = false
                                paused = false
                                gpsReady = false
                                gpsAccuracy = 0.0
                                speed = 0.0
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Selesai") }
                    }
                    Text(if (paused) "Perekaman dijeda" else "GPS sedang merekam perjalanan")
                }
            }
        }
        WeeklyActivityCard(rides)
        Button(onClick = onOpenMap, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) { Text("Jelajahi peta  →") }
        Text("Perekaman GPS berjalan dengan notifikasi saat layar mati. Pastikan izin lokasi diberikan dan GPS perangkat aktif.")
        Text("Riwayat disimpan lokal. Rekaman GPS dapat diekspor ke GPX dari menu Riwayat.", style = MaterialTheme.typography.bodySmall)
    }
    recoverySession?.let { saved ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Pulihkan perjalanan sebelumnya?") },
            text = {
                Text(
                    "Ditemukan rekaman yang belum selesai. Jarak tersimpan %.2f km, durasi aktif %02d:%02d. Kamu dapat melanjutkan dari titik GPS terakhir yang tersimpan.".format(
                        saved.distanceMeters / 1000.0,
                        saved.elapsedMillis / 3_600_000,
                        (saved.elapsedMillis / 60_000) % 60
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, RideTrackingService::class.java).setAction(RideTrackingService.ACTION_RECOVER)
                    )
                    recording = true
                    distance = saved.distanceMeters
                    elapsed = saved.elapsedMillis
                    paused = saved.isPaused
                    recoverySession = null
                }) { Text("Pulihkan perjalanan") }
            },
            dismissButton = {
                TextButton(onClick = {
                    homeScope.launch {
                        withContext(Dispatchers.IO) { app.database.rideDao().clearActiveSession() }
                        recoverySession = null
                    }
                }) { Text("Hapus rekaman") }
            }
        )
    }
}



@Composable
private fun WeeklyActivityCard(rides: List<com.harmanibike.ridenavigator.data.RideEntity>) {
    val today = remember {
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val dayMillis = 24L * 60L * 60L * 1000L
    val dailyDistances = remember(rides, today) {
        (6 downTo 0).map { offset ->
            val start = today - offset * dayMillis
            val end = start + dayMillis
            val distance = rides.filter { it.startedAt >= start && it.startedAt < end }.sumOf { it.distanceMeters }
            val label = java.text.SimpleDateFormat("EE", java.util.Locale("id", "ID"))
                .format(java.util.Date(start)).replaceFirstChar { it.uppercase() }
            label to distance
        }
    }
    val weekStart = today - 6L * dayMillis
    val weeklyRides = rides.filter { it.startedAt >= weekStart && it.startedAt < today + dayMillis }
    val totalDistance = weeklyRides.sumOf { it.distanceMeters }
    val totalElevation = weeklyRides.sumOf { it.elevationGainMeters }
    val maxDistance = dailyDistances.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Aktivitas 7 hari", style = MaterialTheme.typography.titleMedium)
                Text("Minggu ini", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("JARAK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("%.1f km".format(totalDistance / 1000.0), style = MaterialTheme.typography.titleLarge)
                }
                Column {
                    Text("RIDE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${weeklyRides.size}", style = MaterialTheme.typography.titleLarge)
                }
                Column {
                    Text("ELEVASI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${totalElevation.toInt()} m", style = MaterialTheme.typography.titleLarge)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(88.dp)) {
                val slot = size.width / 7f
                val barWidth = slot * 0.48f
                dailyDistances.forEachIndexed { index, entry ->
                    val barHeight = (entry.second / maxDistance).toFloat() * (size.height - 20f)
                    val left = index * slot + (slot - barWidth) / 2f
                    drawRoundRect(
                        color = if (entry.second > 0.0) androidx.compose.ui.graphics.Color(0xFFFF5A1F)
                            else emptyBarColor,
                        topLeft = androidx.compose.ui.geometry.Offset(left, size.height - 18f - barHeight),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight.coerceAtLeast(3f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dailyDistances.forEach { (label, _) ->
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (weeklyRides.isEmpty()) {
                Text("Mulai rekam perjalanan untuk melihat perkembangan mingguanmu.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ImportedRoutesScreen(onOpenOnMap: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val routeDirectory = remember(context) { File(context.filesDir, "routes").apply { mkdirs() } }
    var routes by remember { mutableStateOf(emptyList<Pair<File, ImportedRoute>>()) }
    var message by remember { mutableStateOf("Impor file GPX untuk menyimpan dan melihat jalur bersepeda.") }
    var selectedRoute by remember { mutableStateOf<Pair<File, ImportedRoute>?>(null) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }

    suspend fun reloadRoutes() {
        val loaded = withContext(Dispatchers.IO) {
            routeDirectory.listFiles { file -> file.isFile && file.extension.equals("gpx", true) }
                ?.sortedByDescending { it.lastModified() }
                ?.mapNotNull { file ->
                    runCatching { file to file.inputStream().use { GpxImporter.parse(it) } }.getOrNull()
                } ?: emptyList()
        }
        routes = loaded
        if (selectedRoute != null) {
            selectedRoute = loaded.firstOrNull { it.first == selectedRoute?.first }
        }
    }

    LaunchedEffect(routeDirectory) { reloadRoutes() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri ->
        val source = selectedRoute?.first
        if (uri != null && source != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    } ?: throw IllegalArgumentException("Lokasi penyimpanan tidak dapat dibuka.")
                }
            }.onSuccess { message = "Rute berhasil diekspor sebagai GPX." }
                .onFailure { message = "Ekspor gagal: ${it.message}" }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val destination = File(routeDirectory, "route_${System.currentTimeMillis()}.gpx")
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            destination.outputStream().use { output ->
                                val buffer = ByteArray(16 * 1024)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    if (total > 20L * 1024L * 1024L) {
                                        throw IllegalArgumentException("Ukuran GPX melebihi batas 20 MB.")
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        } ?: throw IllegalArgumentException("File tidak dapat dibuka.")
                        val parsed = destination.inputStream().use { GpxImporter.parse(it) }
                        destination to parsed
                    } catch (error: Exception) {
                        destination.delete()
                        throw error
                    }
                }
            }.onSuccess { imported ->
                reloadRoutes()
                selectedRoute = imported
                message = "Rute berhasil diimpor: ${imported.second.name}"
            }.onFailure { error ->
                message = "Impor gagal: ${error.message}"
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Rute tersimpan", style = MaterialTheme.typography.headlineMedium)
            Text("${routes.size} rute GPX tersimpan di perangkat")
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Dari mana mendapatkan GPX?", style = MaterialTheme.typography.titleSmall)
                    Text("• Bikemap — cari rute sepeda dan gunakan ekspor GPX jika tersedia.")
                    Text("• Komoot — rencanakan tur sepeda lalu ekspor sebagai GPX jika tersedia.")
                    Text("• Ride with GPS — buat atau pilih rute, lalu unduh file GPX.")
                    Text("Simpan file .gpx ke folder Download, kemudian impor. Ukuran file dibatasi 20 MB agar tetap ringan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(onClick = { importLauncher.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Impor file GPX")
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
        if (routes.isEmpty()) item { Text("Belum ada rute GPX. Kamu dapat mengimpor file .gpx dari penyimpanan perangkat.") }
        items(routes, key = { it.first.name }) { item ->
            val (file, route) = item
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium)
                    Text("${"%.2f".format(route.distanceMeters / 1000.0)} km • ${route.points.size} titik")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { selectedRoute = item }) { Text("Lihat jalur") }
                        TextButton(onClick = { onOpenOnMap(file.name) }) { Text("Buka di peta") }
                        TextButton(onClick = {
                            selectedRoute = item
                            exportLauncher.launch("${route.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).ifBlank { "rute" }}.gpx")
                        }) { Text("Ekspor") }
                        TextButton(onClick = { pendingDelete = file }) { Text("Hapus") }
                    }
                    if (selectedRoute?.first == file) {
                        ImportedRoutePreview(route)
                        Text("Mulai: ${"%.5f".format(route.points.first().latitude)}, ${"%.5f".format(route.points.first().longitude)}", style = MaterialTheme.typography.bodySmall)
                        Text("Akhir: ${"%.5f".format(route.points.last().latitude)}, ${"%.5f".format(route.points.last().longitude)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    val deleteFile = pendingDelete
    if (deleteFile != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus rute GPX?") },
            text = { Text("File ${deleteFile.name} akan dihapus dari penyimpanan aplikasi. Tindakan ini tidak dapat dibatalkan.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) { deleteFile.delete() }
                        if (selectedRoute?.first == deleteFile) selectedRoute = null
                        reloadRoutes()
                        message = "Rute dihapus."
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ImportedRoutePreview(route: ImportedRoute) {
    val routeColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
        val points = route.points
        if (points.size < 2) return@Canvas
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.000001)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.000001)
        val inset = 12f
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = inset + ((point.longitude - minLon) / lonSpan).toFloat() * (size.width - inset * 2)
            val y = size.height - inset - ((point.latitude - minLat) / latSpan).toFloat() * (size.height - inset * 2)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = routeColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}

@Composable
private fun RideHistoryScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as RideNavigatorApp
    val scope = rememberCoroutineScope()
    val rides by app.database.rideDao().observeAll().collectAsState(initial = emptyList())
    var selectedBikeFilter by remember { mutableStateOf("Semua") }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("Terbaru") }
    val filteredRides = rides
        .filter { selectedBikeFilter == "Semua" || it.bikeType.equals(selectedBikeFilter, ignoreCase = true) }
        .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) || it.bikeType.contains(searchQuery, ignoreCase = true) }
        .let { list ->
            when (sortMode) {
                "Jarak" -> list.sortedByDescending { it.distanceMeters }
                "Durasi" -> list.sortedByDescending { it.durationSeconds }
                else -> list.sortedByDescending { it.startedAt }
            }
        }
    val totalDistanceKm = rides.sumOf { it.distanceMeters } / 1000.0
    val totalElevationM = rides.sumOf { it.elevationGainMeters }
    val totalDurationSec = rides.sumOf { it.durationSeconds }
    var exportRideId by remember { mutableLongStateOf(0L) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        if (uri != null && exportRideId > 0L) {
            val rideId = exportRideId
            scope.launch {
                val gpx = withContext(Dispatchers.IO) {
                    val ride = app.database.rideDao().findById(rideId)
                    val points = app.database.rideDao().getPoints(rideId)
                    if (ride != null) GpxExporter.create(ride, points) else null
                }
                if (gpx != null) withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(gpx) }
                }
            }
        }
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Riwayat perjalanan", style = MaterialTheme.typography.headlineMedium)
            Text("${rides.size} perjalanan tersimpan di perangkat")
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ringkasan semua aktivitas", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        HistoryStat("Jarak total", "${"%.1f".format(totalDistanceKm)} km")
                        HistoryStat("Elevasi", "${"%.0f".format(totalElevationM)} m")
                        HistoryStat("Waktu", "${totalDurationSec / 3600} jam")
                    }
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Cari perjalanan") },
                placeholder = { Text("Nama aktivitas atau jenis sepeda") }
            )
            Text("Urutkan berdasarkan", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Terbaru", "Jarak", "Durasi").forEach { mode ->
                    FilterChip(selected = sortMode == mode, onClick = { sortMode = mode }, label = { Text(mode) })
                }
            }
            Text("Filter jenis sepeda", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Semua", "MTB", "Road Bike", "Gravel", "City Bike", "Touring", "Folding Bike").forEach { bike ->
                    FilterChip(
                        selected = selectedBikeFilter == bike,
                        onClick = { selectedBikeFilter = bike },
                        label = { Text(bike, fontSize = 11.sp) }
                    )
                }
            }
            Text("${filteredRides.size} aktivitas ditampilkan", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (rides.isEmpty()) item { Text("Belum ada perjalanan. Mulai bersepeda dari halaman Beranda, lalu tekan Selesai untuk menyimpan.") }
        else if (filteredRides.isEmpty()) item { Text(if (searchQuery.isNotBlank()) "Tidak ada perjalanan yang cocok dengan pencarian." else "Belum ada perjalanan dengan jenis sepeda ini.") }
        items(filteredRides) { ride ->
            var expanded by remember(ride.id) { mutableStateOf(false) }
            var confirmDelete by remember(ride.id) { mutableStateOf(false) }
            var routePoints by remember(ride.id) { mutableStateOf(emptyList<RidePointEntity>()) }
            LaunchedEffect(expanded, ride.id) {
                if (expanded && routePoints.isEmpty()) {
                    routePoints = withContext(Dispatchers.IO) {
                        app.database.rideDao().getPoints(ride.id)
                    }
                }
            }
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(ride.title, style = MaterialTheme.typography.titleMedium)
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(ride.startedAt)))
                    Text("Sepeda: ${ride.bikeType}")
                    Text("Jarak: ${"%.2f".format(ride.distanceMeters / 1000.0)} km")
                    val averageSpeed = if (ride.durationSeconds > 0) (ride.distanceMeters / ride.durationSeconds) * 3.6 else 0.0
                    Text("Rata-rata: ${"%.1f".format(averageSpeed)} km/jam  •  Maksimum: ${"%.1f".format(ride.maxSpeedKmh)} km/jam")
                    Text("Tanjakan: ${"%.0f".format(ride.elevationGainMeters)} m")
                    val h = ride.durationSeconds / 3600
                    val m = (ride.durationSeconds % 3600) / 60
                    val sec = ride.durationSeconds % 60
                    Text("Durasi aktif: ${"%02d:%02d:%02d".format(h, m, sec)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "Tutup detail" else "Detail jalur")
                        }
                        Button(onClick = { exportRideId = ride.id; exportLauncher.launch("ride_${ride.id}.gpx") }) {
                            Text("Ekspor GPX")
                        }
                        Button(onClick = { confirmDelete = true }) {
                            Text("Hapus")
                        }
                    }
                    if (expanded) {
                        if (routePoints.size >= 2) {
                            RideRoutePreview(routePoints)
                            Text("${routePoints.size} titik GPS direkam")
                            val start = routePoints.first()
                            val end = routePoints.last()
                            Text("Mulai: ${"%.5f".format(start.latitude)}, ${"%.5f".format(start.longitude)}")
                            Text("Selesai: ${"%.5f".format(end.latitude)}, ${"%.5f".format(end.longitude)}")
                        } else {
                            Text("Belum ada cukup titik GPS untuk menggambar jalur.")
                        }
                    }
                    if (confirmDelete) {
                        AlertDialog(
                            onDismissRequest = { confirmDelete = false },
                            title = { Text("Hapus perjalanan?") },
                            text = { Text("Data perjalanan dan seluruh titik GPS-nya akan dihapus dari perangkat. Tindakan ini tidak dapat dibatalkan.") },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmDelete = false
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            app.database.rideDao().deleteById(ride.id)
                                        }
                                    }
                                }) { Text("Hapus") }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmDelete = false }) { Text("Batal") }
                            }
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun HistoryStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RideRoutePreview(points: List<RidePointEntity>) {
    val routeColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
        if (points.size < 2) return@Canvas
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.000001)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.000001)
        val inset = 12f
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = inset + ((point.longitude - minLon) / lonSpan).toFloat() * (size.width - inset * 2)
            val y = size.height - inset - ((point.latitude - minLat) / latSpan).toFloat() * (size.height - inset * 2)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = routeColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}

@Composable
private fun FeatureCard(title: String, description: String) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: RideSettings,
    onBikeSelected: (BikeType) -> Unit,
    onMapModeSelected: (String) -> Unit,
    onVoiceChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as RideNavigatorApp
    val repository = remember(context) { SettingsRepository(context) }
    val scope = rememberCoroutineScope()
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    RideBackupManager.exportBackup(context, uri, app.database, settings)
                }
            }.onSuccess { count ->
                Toast.makeText(context, "Backup berhasil: $count perjalanan.", Toast.LENGTH_LONG).show()
            }.onFailure { error ->
                Toast.makeText(context, "Backup gagal: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingBackupUri = uri }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Pengaturan", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text("Jenis sepeda", style = MaterialTheme.typography.titleMedium)
            Text("Pilih profil untuk menyesuaikan rekomendasi rute.")
        }
        items(BikeType.entries) { bike ->
            Card {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(bike.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(bike.description, style = MaterialTheme.typography.bodySmall)
                    }
                    FilterChip(
                        selected = settings.bikeType == bike.name,
                        onClick = { onBikeSelected(bike) },
                        label = { Text(if (settings.bikeType == bike.name) "Aktif" else "Pilih") }
                    )
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Mode peta", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("AUTO", "ONLINE", "OFFLINE").forEach { mode ->
                    FilterChip(
                        selected = settings.mapMode == mode,
                        onClick = { onMapModeSelected(mode) },
                        label = { Text(mode) }
                    )
                }
            }
            Text("Otomatis memilih online saat tersedia; mode offline membutuhkan data peta wilayah yang sudah diunduh.")
            Spacer(Modifier.height(8.dp))
            FilterChip(
                selected = settings.voiceEnabled,
                onClick = { onVoiceChanged(!settings.voiceEnabled) },
                label = { Text(if (settings.voiceEnabled) "Panduan suara aktif" else "Panduan suara nonaktif") }
            )
            Spacer(Modifier.height(12.dp))
            Text("Backup & pemulihan", style = MaterialTheme.typography.titleMedium)
            Text("Simpan riwayat, jalur GPS, dan pengaturan ke satu file JSON. Pemulihan menggabungkan data yang ada dan melewati perjalanan duplikat.")
            Button(
                onClick = { backupExportLauncher.launch("ride_navigator_backup.json") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Buat backup") }
            Button(
                onClick = { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Pulihkan backup") }
        }
    }

    val restoreUri = pendingBackupUri
    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { pendingBackupUri = null },
            title = { Text("Pulihkan data backup?") },
            text = { Text("Data perjalanan dari file akan digabungkan dengan data yang ada. Perjalanan dengan judul dan waktu mulai yang sama akan dilewati. Pengaturan aplikasi akan mengikuti file backup.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingBackupUri = null
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                RideBackupManager.importBackup(context, restoreUri, app.database, repository)
                            }
                        }.onSuccess { result ->
                            Toast.makeText(
                                context,
                                "Pemulihan selesai: ${result.restoredRides} perjalanan, ${result.restoredPoints} titik GPS. Dilewati: ${result.skippedRides}.",
                                Toast.LENGTH_LONG
                            ).show()
                        }.onFailure { error ->
                            Toast.makeText(context, "Pemulihan gagal: ${error.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Pulihkan") }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackupUri = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun MapIntroScreen(mapMode: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Peta", style = MaterialTheme.typography.headlineMedium)
        Text("Mode pilihan: $mapMode")
        Card {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Integrasi peta sedang disiapkan", style = MaterialTheme.typography.titleMedium)
                Text("Tahap berikutnya menghubungkan MapLibre, izin lokasi GPS, penanda posisi, dan pengelola unduhan peta offline.")
            }
        }
        Text("Catatan: mode offline baru berfungsi setelah paket peta dan data routing untuk wilayah pilihan tersedia di perangkat.")
    }
}

@Composable
private fun SimpleScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(message)
    }
}

private fun parseBikeType(value: String): BikeType =
    BikeType.entries.firstOrNull { it.name == value } ?: BikeType.MTB
