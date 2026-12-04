package com.harmanibike.ridenavigator

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.speech.tts.TextToSpeech
import android.location.LocationListener
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.Polyline
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import com.harmanibike.ridenavigator.data.GpxImporter
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

@Composable
fun MapScreen(mapMode: String, voiceEnabled: Boolean, onStartRide: () -> Unit, onOpenRoutes: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var currentMarker by remember { mutableStateOf<Marker?>(null) }
    var routeLine by remember { mutableStateOf<Polyline?>(null) }
    val routeDirectory = remember(context) { File(context.filesDir, "routes") }
    var routeFiles by remember { mutableStateOf(emptyList<String>()) }
    var selectedRouteFile by remember { mutableStateOf<String?>(null) }
    var savedRouteName by remember { mutableStateOf<String?>(null) }
    var savedRoutePoints by remember { mutableStateOf(emptyList<LatLng>()) }
    var savedRouteDistance by remember { mutableStateOf(0.0) }
    var savedRouteAscent by remember { mutableStateOf(0.0) }
    var savedRoutePointCount by remember { mutableStateOf(0) }
    var savedRouteElevations by remember { mutableStateOf(emptyList<Double>()) }
    var startRouteMarker by remember { mutableStateOf<Marker?>(null) }
    var endRouteMarker by remember { mutableStateOf<Marker?>(null) }
    var online by remember { mutableStateOf(false) }
    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var mapError by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var lastSpokenTurn by remember { mutableStateOf("") }
    val textToSpeech = remember(context) {
        TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }
    DisposableEffect(textToSpeech) {
        onDispose {
            runCatching { textToSpeech.stop() }
            textToSpeech.shutdown()
        }
    }
    LaunchedEffect(ttsReady) {
        if (ttsReady) textToSpeech.setLanguage(Locale("id", "ID"))
    }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var offRouteConfirmed by remember { mutableStateOf(false) }
    val routeDeviationMeters = remember(currentLocation, savedRoutePoints) {
        currentLocation?.let { location -> distanceToRouteMeters(location, savedRoutePoints) }
    }
    val nextTurnGuidance = remember(currentLocation, savedRoutePoints) {
        currentLocation?.let { location -> nextGpxTurnGuidance(location, savedRoutePoints) }
    }

    LaunchedEffect(voiceEnabled, ttsReady, nextTurnGuidance, routeDeviationMeters, selectedRouteFile) {
        val guidance = nextTurnGuidance
        val canAnnounce = voiceEnabled && ttsReady &&
            routeDeviationMeters != null && routeDeviationMeters <= 60.0 &&
            guidance?.startsWith("Perkiraan belok") == true
        if (canAnnounce && guidance != null) {
            val turnKey = guidance.substringBefore(" dalam ")
            if (turnKey != lastSpokenTurn) {
                textToSpeech.speak(guidance, TextToSpeech.QUEUE_FLUSH, null, "ride_turn_guidance")
                lastSpokenTurn = turnKey
            }
        } else {
            lastSpokenTurn = ""
            if (!voiceEnabled) textToSpeech.stop()
        }
    }

    LaunchedEffect(routeDeviationMeters, selectedRouteFile) {
        val deviation = routeDeviationMeters
        if (deviation != null && deviation > 60.0) {
            delay(5_000L)
            if (routeDeviationMeters != null && routeDeviationMeters > 60.0) offRouteConfirmed = true
        } else if (deviation == null || deviation < 45.0) {
            offRouteConfirmed = false
        }
    }

    LaunchedEffect(context) {
        val files = withContext(Dispatchers.IO) {
            routeDirectory.listFiles { file -> file.isFile && file.extension.equals("gpx", true) }
                ?.sortedByDescending { it.lastModified() }
                ?.map { it.name } ?: emptyList()
        }
        routeFiles = files
        val requestedRoute = context.getSharedPreferences("ride_navigator", Context.MODE_PRIVATE)
            .getString("selected_gpx_route", null)
        selectedRouteFile = requestedRoute?.takeIf { it in files }
            ?: selectedRouteFile?.takeIf { it in files }
            ?: files.firstOrNull()
    }

    LaunchedEffect(selectedRouteFile) {
        val fileName = selectedRouteFile
        if (fileName == null) {
            savedRouteName = null
            savedRoutePoints = emptyList()
            savedRouteDistance = 0.0
            savedRouteAscent = 0.0
            savedRoutePointCount = 0
            savedRouteElevations = emptyList()
        } else {
            val routeData = withContext(Dispatchers.IO) {
                runCatching {
                    File(routeDirectory, fileName).inputStream().use { GpxImporter.parse(it) }
                }.getOrNull()
            }
            if (selectedRouteFile == fileName) {
                savedRouteName = routeData?.name ?: fileName
                val source = routeData?.points.orEmpty()
                savedRouteDistance = routeData?.distanceMeters ?: 0.0
                savedRoutePointCount = source.size
                savedRouteElevations = source.mapNotNull { it.elevationMeters }
                savedRouteAscent = source.zipWithNext().sumOf { (before, after) ->
                    val delta = (after.elevationMeters ?: 0.0) - (before.elevationMeters ?: 0.0)
                    if (before.elevationMeters != null && after.elevationMeters != null && delta in 0.8..15.0) delta else 0.0
                }
                // Limit map annotations to keep rendering responsive on entry-level phones.
                val stride = (source.size / 2500).coerceAtLeast(1)
                savedRoutePoints = source.filterIndexed { index, _ -> index % stride == 0 || index == source.lastIndex }
                    .map { LatLng(it.latitude, it.longitude) }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    DisposableEffect(context) {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = connectivity.getNetworkCapabilities(network)
                online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
            override fun onLost(network: Network) {
                online = connectivity.activeNetwork?.let {
                    connectivity.getNetworkCapabilities(it)
                        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                } == true
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivity.registerNetworkCallback(request, callback)
        online = connectivity.activeNetwork?.let {
            connectivity.getNetworkCapabilities(it)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } == true
        onDispose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(null) }
    }

    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(locationGranted, map) {
        if (locationGranted) {
            val location = getLastKnownLocation(context)
            if (location != null) {
                currentLocation = location
                val point = LatLng(location.latitude, location.longitude)
                currentMarker?.let { map?.removeAnnotation(it) }
                currentMarker = map?.addMarker(MarkerOptions().position(point).title("Posisi sepeda"))
                map?.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 15.0))
            }
        }
    }

    LaunchedEffect(map, savedRoutePoints) {
        val activeMap = map ?: return@LaunchedEffect
        routeLine?.let { activeMap.removeAnnotation(it) }
        startRouteMarker?.let { activeMap.removeAnnotation(it) }
        endRouteMarker?.let { activeMap.removeAnnotation(it) }
        routeLine = null
        startRouteMarker = null
        endRouteMarker = null
        if (savedRoutePoints.size >= 2) {
            routeLine = activeMap.addPolyline(
                PolylineOptions()
                    .addAll(savedRoutePoints)
                    .color(android.graphics.Color.rgb(255, 90, 31))
                    .width(5f)
            )
            startRouteMarker = activeMap.addMarker(
                MarkerOptions().position(savedRoutePoints.first()).title("Titik awal")
            )
            endRouteMarker = activeMap.addMarker(
                MarkerOptions().position(savedRoutePoints.last()).title("Titik akhir")
            )
        }
    }

    fun fitSavedRoute() {
        val activeMap = map ?: return
        if (savedRoutePoints.size < 2) return
        val boundsBuilder = LatLngBounds.Builder()
        savedRoutePoints.forEach { boundsBuilder.include(it) }
        runCatching {
            activeMap.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 90))
        }
    }

    // Keep the position marker fresh while this map screen is visible.
    // Do not continuously move the camera: riders can inspect the map freely.
    DisposableEffect(locationGranted, map, context) {
        if (!locationGranted || map == null) {
            onDispose { }
        } else {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (location.accuracy <= 0f || location.accuracy > 50f) return
                    currentLocation = location
                    val point = LatLng(location.latitude, location.longitude)
                    currentMarker?.let { map?.removeAnnotation(it) }
                    currentMarker = map?.addMarker(MarkerOptions().position(point).title("Posisi sepeda"))
                }

                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            try {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3_000L, 2f, listener)
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5_000L, 10f, listener)
                }
            } catch (_: SecurityException) {
                // Permission may be revoked while the screen is open.
            } catch (_: IllegalArgumentException) {
                // A location provider may be unavailable on the device.
            }
            onDispose { runCatching { manager.removeUpdates(listener) } }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                mapView.getMapAsync { mapLibreMap ->
                    map = mapLibreMap
                    mapLibreMap.uiSettings.isCompassEnabled = true
                    mapLibreMap.uiSettings.isRotateGesturesEnabled = true
                    mapLibreMap.setStyle(MAP_STYLE_URL) {
                        mapError = false
                    }
                }
                mapView
            }
        )

        Card(
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp, vertical = 12.dp),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Jelajahi rute sepeda", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (online) "● Online • Peta tersedia" else "● Offline • GPS tetap aktif",
                    color = if (online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall
                )
                Text("Mode peta: $mapMode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    savedRouteName?.let { "Rute aktif: $it" } ?: "Impor GPX untuk menampilkan garis rute",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (savedRoutePoints.size >= 2) {
                    val deviationText = when {
                        routeDeviationMeters == null -> "Menunggu GPS untuk memeriksa jalur"
                        routeDeviationMeters <= 30.0 -> "✓ Di jalur • ${routeDeviationMeters.toInt()} m dari garis rute"
                        routeDeviationMeters <= 60.0 -> "Mendekati batas jalur • ${routeDeviationMeters.toInt()} m"
                        else -> if (offRouteConfirmed) "⚠ Keluar jalur • ${routeDeviationMeters.toInt()} m dari rute" else "Memeriksa posisi • ${routeDeviationMeters.toInt()} m dari rute"
                    }
                    Text(
                        deviationText,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            routeDeviationMeters == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            routeDeviationMeters <= 30.0 -> Color(0xFF16865B)
                            routeDeviationMeters <= 60.0 -> Color(0xFFE09A24)
                            else -> if (offRouteConfirmed) MaterialTheme.colorScheme.error else Color(0xFFE09A24)
                        }
                    )
                    if (routeDeviationMeters != null && routeDeviationMeters <= 60.0) {
                        Text(
                            nextTurnGuidance ?: "Ikuti jalur GPX",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (routeFiles.isNotEmpty()) {
            Card(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 118.dp, end = 76.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("Pilih rute GPX", style = MaterialTheme.typography.titleSmall)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        routeFiles.forEach { fileName ->
                            FilterChip(
                                selected = selectedRouteFile == fileName,
                                onClick = {
                                    selectedRouteFile = fileName
                                    context.getSharedPreferences("ride_navigator", Context.MODE_PRIVATE)
                                        .edit().putString("selected_gpx_route", fileName).apply()
                                },
                                label = { Text(fileName.removeSuffix(".gpx").take(18), maxLines = 1) }
                            )
                        }
                    }
                    Text(savedRouteName ?: "Memuat rute…", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(formatRouteDistance(savedRouteDistance), style = MaterialTheme.typography.labelSmall)
                        Text("↑ ${savedRouteAscent.toInt()} m", style = MaterialTheme.typography.labelSmall)
                        Text("$savedRoutePointCount titik", style = MaterialTheme.typography.labelSmall)
                    }
                    if (savedRouteElevations.size >= 2) {
                        val minElevation = savedRouteElevations.minOrNull() ?: 0.0
                        val maxElevation = savedRouteElevations.maxOrNull() ?: 0.0
                        Text("Profil elevasi • ${minElevation.toInt()}–${maxElevation.toInt()} m", style = MaterialTheme.typography.labelSmall)
                        Canvas(Modifier.fillMaxWidth().height(58.dp)) {
                            val values = savedRouteElevations
                            val low = values.minOrNull() ?: 0.0
                            val high = values.maxOrNull() ?: low
                            val span = (high - low).coerceAtLeast(1.0)
                            val profile = Path()
                            values.forEachIndexed { index, value ->
                                val x = if (values.size == 1) 0f else size.width * index / (values.size - 1)
                                val y = size.height - ((value - low) / span * (size.height - 6.dp.toPx())).toFloat() - 3.dp.toPx()
                                if (index == 0) profile.moveTo(x, y) else profile.lineTo(x, y)
                            }
                            drawPath(profile, Color(0xFFFF5A1F), style = Stroke(width = 3.dp.toPx()))
                        }
                    } else {
                        Text("Profil elevasi tidak tersedia pada GPX ini", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { fitSavedRoute() }, enabled = savedRoutePoints.size >= 2) {
                        Text("Lihat seluruh rute")
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (!locationGranted) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                } else {
                    val location = getLastKnownLocation(context)
                    if (location != null) {
                        currentLocation = location
                        val point = LatLng(location.latitude, location.longitude)
                        currentMarker?.let { map?.removeAnnotation(it) }
                        currentMarker = map?.addMarker(MarkerOptions().position(point).title("Posisi sepeda"))
                        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 16.0))
                    }
                }
            },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(68.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Text(if (locationGranted) "◎" else "＋", fontSize = 40.sp, lineHeight = 44.sp)
        }

        Card(
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Siap menjelajah?", style = MaterialTheme.typography.titleMedium)
                Text("Rekam perjalanan atau buka rute yang sudah disimpan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onStartRide, modifier = Modifier.weight(1f)) {
                        Text("Mulai ride")
                    }
                    OutlinedButton(onClick = onOpenRoutes, modifier = Modifier.weight(1f)) {
                        Text("Rute tersimpan")
                    }
                }
            }
        }

        if (!online || mapError) {
            Card(
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                Text(
                    if (mapError) "Peta online gagal dimuat. Periksa koneksi atau sumber peta."
                    else "Tidak ada internet tervalidasi. Peta offline belum tersedia sampai paket wilayah diunduh.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}


private fun distanceToRouteMeters(location: Location, points: List<LatLng>): Double? {
    if (points.size < 2) return null
    val latitudeScale = 110540.0
    val longitudeScale = 111320.0 * kotlin.math.cos(Math.toRadians(location.latitude))
    val px = location.longitude * longitudeScale
    val py = location.latitude * latitudeScale
    var nearest = Double.POSITIVE_INFINITY

    for (index in 0 until points.lastIndex) {
        val a = points[index]
        val b = points[index + 1]
        val ax = a.longitude * longitudeScale
        val ay = a.latitude * latitudeScale
        val bx = b.longitude * longitudeScale
        val by = b.latitude * latitudeScale
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0.0) 0.0 else
            (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val closestX = ax + t * dx
        val closestY = ay + t * dy
        val distance = kotlin.math.hypot(px - closestX, py - closestY)
        if (distance < nearest) nearest = distance
    }
    return nearest.takeIf { it.isFinite() }
}

private fun getLastKnownLocation(context: Context): Location? {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return runCatching {
        val providers = manager.getProviders(true)
        providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }.getOrNull()
}

private fun formatRouteDistance(meters: Double): String = if (meters >= 1000.0) String.format(java.util.Locale("id", "ID"), "%.2f km", meters / 1000.0) else "${meters.toInt()} m"

private fun nextGpxTurnGuidance(location: Location, points: List<LatLng>): String? {
    if (points.size < 4) return null
    var nearestIndex = 0
    var nearestDistance = Float.MAX_VALUE
    val result = FloatArray(1)
    points.forEachIndexed { index, point ->
        Location.distanceBetween(location.latitude, location.longitude, point.latitude, point.longitude, result)
        if (result[0] < nearestDistance) { nearestDistance = result[0]; nearestIndex = index }
    }
    fun bearing(from: LatLng, to: LatLng): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val deltaLon = Math.toRadians(to.longitude - from.longitude)
        val y = kotlin.math.sin(deltaLon) * kotlin.math.cos(lat2)
        val x = kotlin.math.cos(lat1) * kotlin.math.sin(lat2) - kotlin.math.sin(lat1) * kotlin.math.cos(lat2) * kotlin.math.cos(deltaLon)
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360.0) % 360.0
    }
    var distanceToTurn = 0.0
    val searchEnd = (nearestIndex + 100).coerceAtMost(points.lastIndex - 1)
    for (index in (nearestIndex + 1)..searchEnd) {
        val previous = points[index - 1]; val current = points[index]; val next = points[index + 1]
        Location.distanceBetween(previous.latitude, previous.longitude, current.latitude, current.longitude, result)
        distanceToTurn += result[0]
        val incoming = bearing(previous, current); val outgoing = bearing(current, next)
        val signed = ((outgoing - incoming + 540.0) % 360.0) - 180.0
        if (kotlin.math.abs(signed) >= 38.0 && kotlin.math.abs(signed) <= 150.0) {
            if (distanceToTurn > 500.0) return "Ikuti jalur GPX"
            val direction = if (signed > 0) "kanan" else "kiri"
            val distanceText = if (distanceToTurn >= 1000.0) String.format(java.util.Locale("id", "ID"), "%.1f km", distanceToTurn / 1000.0) else "${distanceToTurn.toInt()} m"
            return "Perkiraan belok $direction dalam $distanceText"
        }
    }
    return "Ikuti jalur GPX • belum ada belokan dekat"
}
