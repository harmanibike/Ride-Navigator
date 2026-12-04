package com.harmanibike.ridenavigator

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.launch
import com.harmanibike.ridenavigator.data.RidePointEntity
import com.harmanibike.ridenavigator.data.ActiveRidePointEntity
import com.harmanibike.ridenavigator.data.ActiveRideSessionEntity
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RideTrackingService : Service(), LocationListener {
    companion object {
        const val ACTION_START = "com.harmanibike.ridenavigator.START"
        const val ACTION_PAUSE = "com.harmanibike.ridenavigator.PAUSE"
        const val ACTION_RESUME = "com.harmanibike.ridenavigator.RESUME"
        const val ACTION_STOP = "com.harmanibike.ridenavigator.STOP"
        const val ACTION_RECOVER = "com.harmanibike.ridenavigator.RECOVER"
        const val ACTION_UPDATE = "com.harmanibike.ridenavigator.UPDATE"
        const val EXTRA_SPEED = "speed_kmh"
        const val EXTRA_DISTANCE = "distance_m"
        const val EXTRA_ELAPSED = "elapsed_ms"
        const val EXTRA_PAUSED = "paused"
        const val EXTRA_ACCURACY = "gps_accuracy_m"
        const val EXTRA_GPS_READY = "gps_ready"
        const val EXTRA_BIKE_TYPE = "bike_type"
        const val EXTRA_RECORDING = "recording"
        private const val CHANNEL_ID = "ride_tracking"
        private const val NOTIFICATION_ID = 41
    }

    private lateinit var locationManager: LocationManager
    private var activeProvider: String = LocationManager.GPS_PROVIDER
    private var lastLocation: Location? = null
    private var distanceMeters = 0.0
    private var speedKmh = 0.0
    private var accuracyMeters = 0f
    private var stableGpsFixes = 0
    private var gpsReady = false
    private var maxSpeedKmh = 0.0
    private var elevationGainMeters = 0.0
    private var startedAt = 0L
    private var pausedAt = 0L
    private var pausedTotal = 0L
    private var isPaused = false
    private var stopRequested = false
    private var autoPaused = false
    private var slowSince = 0L
    private var autoPausedAt = 0L
    private var autoPausedTotal = 0L
    private var bikeType = "MTB"
    private var rideStartedAt = System.currentTimeMillis()
    private val recordedPoints = mutableListOf<RidePointEntity>()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistenceMutex = Mutex()
    private var lastPersistElapsed = 0L
    private var lastRecordedLocation: Location? = null
    private var lastRecordedElapsedNanos = 0L
    private var lastRecordedBearing: Float? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> { bikeType = intent.getStringExtra(EXTRA_BIKE_TYPE) ?: "MTB"; startRide() }
            ACTION_PAUSE -> pauseRide()
            ACTION_RESUME -> resumeRide()
            ACTION_STOP -> stopRide()
            ACTION_RECOVER -> recoverRide()
        }
        return START_NOT_STICKY
    }

    private fun startRide() {
        if (startedAt == 0L) {
            stopRequested = false
            distanceMeters = 0.0
            speedKmh = 0.0
            accuracyMeters = 0f
            stableGpsFixes = 0
            gpsReady = false
            maxSpeedKmh = 0.0
            elevationGainMeters = 0.0
            pausedAt = 0L
            pausedTotal = 0L
            autoPaused = false
            autoPausedAt = 0L
            autoPausedTotal = 0L
            isPaused = false
            slowSince = 0L
            lastLocation = null
            lastRecordedLocation = null
            lastRecordedElapsedNanos = 0L
            lastRecordedBearing = null
            recordedPoints.clear()
            lastPersistElapsed = 0L
            startedAt = SystemClock.elapsedRealtime()
            rideStartedAt = System.currentTimeMillis()
            serviceScope.launch {
                persistenceMutex.withLock {
                    val db = (application as RideNavigatorApp).database
                    db.withTransaction {
                        db.rideDao().clearActiveSession()
                        db.rideDao().saveActiveSession(
                            ActiveRideSessionEntity(
                                bikeType = bikeType,
                                startedAt = rideStartedAt,
                                elapsedMillis = 0L,
                                distanceMeters = 0.0,
                                elevationGainMeters = 0.0,
                                maxSpeedKmh = 0.0,
                                isPaused = false
                            )
                        )
                    }
                }
            }
        }
        startForeground(NOTIFICATION_ID, notification("Mencatat perjalanan"))
        requestGps()
        publish()
    }

    private fun recoverRide() {
        if (startedAt != 0L) return
        serviceScope.launch {
            persistenceMutex.withLock {
                val dao = (application as RideNavigatorApp).database.rideDao()
                val session = dao.getActiveSession() ?: return@withLock
                val points = dao.getActivePoints()
                withContext(Dispatchers.Main) {
                    if (startedAt != 0L) return@withContext
                    bikeType = session.bikeType
                    rideStartedAt = session.startedAt
                    val now = SystemClock.elapsedRealtime()
                    startedAt = (now - session.elapsedMillis).coerceAtLeast(1L)
                    distanceMeters = session.distanceMeters
                    elevationGainMeters = session.elevationGainMeters
                    maxSpeedKmh = session.maxSpeedKmh
                    pausedTotal = 0L
                    autoPausedTotal = 0L
                    autoPaused = false
                    autoPausedAt = 0L
                    isPaused = session.isPaused
                    pausedAt = if (isPaused) now else 0L
                    stopRequested = false
                    lastLocation = null
                    lastRecordedLocation = null
                    lastRecordedElapsedNanos = 0L
                    lastRecordedBearing = null
                    recordedPoints.clear()
                    recordedPoints.addAll(points.map {
                        RidePointEntity(
                            rideId = 0L,
                            latitude = it.latitude,
                            longitude = it.longitude,
                            altitudeMeters = it.altitudeMeters,
                            accuracyMeters = it.accuracyMeters,
                            recordedAt = it.recordedAt
                        )
                    })
                    startForeground(NOTIFICATION_ID, notification("Melanjutkan perjalanan tersimpan"))
                    if (!isPaused) requestGps()
                    publish()
                }
            }
        }
    }

    private fun requestGps() {
        if (isPaused) return
        try {
            val hasFine = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val hasCoarse = checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                stopSelf()
                return
            }
            activeProvider = if (hasFine) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            if (!locationManager.isProviderEnabled(activeProvider)) {
                val fallback = if (hasFine) LocationManager.NETWORK_PROVIDER else LocationManager.PASSIVE_PROVIDER
                if (!locationManager.isProviderEnabled(fallback)) {
                    gpsReady = false
                    accuracyMeters = 0f
                    publish()
                    return
                }
                activeProvider = fallback
            }
            locationManager.requestLocationUpdates(activeProvider, 1000L, 0f, this)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    override fun onLocationChanged(location: Location) {
        if (isPaused) return
        val fixAgeNanos = if (location.elapsedRealtimeNanos > 0L) {
            SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
        } else {
            Long.MAX_VALUE
        }
        val maximumAcceptedAccuracy = if (activeProvider == LocationManager.GPS_PROVIDER) 25f else 35f
        if (fixAgeNanos < 0L || fixAgeNanos > 10_000_000_000L || location.accuracy <= 0f || location.accuracy > maximumAcceptedAccuracy) {
            stableGpsFixes = 0
            gpsReady = false
            accuracyMeters = 0f
            speedKmh = 0.0
            slowSince = 0L
            lastLocation = null
            publish()
            return
        }
        accuracyMeters = location.accuracy
        val stableAccuracyLimit = if (activeProvider == LocationManager.GPS_PROVIDER) 15f else 35f
        val recordAccuracyLimit = if (activeProvider == LocationManager.GPS_PROVIDER) 15f else 30f
        stableGpsFixes = if (location.accuracy <= stableAccuracyLimit) (stableGpsFixes + 1).coerceAtMost(3) else 0
        gpsReady = stableGpsFixes >= 3
        val previous = lastLocation
        val rawSpeedKmh = if (location.hasSpeed() && location.speed >= 0f) {
            (location.speed * 3.6).coerceAtMost(162.0)
        } else {
            0.0
        }
        speedKmh = if (gpsReady) {
            if (speedKmh <= 0.1) rawSpeedKmh else speedKmh * 0.65 + rawSpeedKmh * 0.35
        } else {
            0.0
        }
        if (gpsReady && !autoPaused) maxSpeedKmh = maxOf(maxSpeedKmh, speedKmh)
        if (gpsReady && previous != null && previous.hasAltitude() && location.hasAltitude()) {
            val climb = location.altitude - previous.altitude
            if (climb in 0.8..15.0) elevationGainMeters += climb
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        if (gpsReady && speedKmh < 2.0) {
            if (slowSince == 0L) slowSince = nowElapsed
            if (!autoPaused && nowElapsed - slowSince >= 30_000L) {
                autoPaused = true
                autoPausedAt = nowElapsed
            }
        } else if (speedKmh >= 3.0) {
            slowSince = 0L
            if (autoPaused) {
                autoPausedTotal += nowElapsed - autoPausedAt
                autoPaused = false
                autoPausedAt = 0L
            }
        }
        if (gpsReady && previous != null && !autoPaused) {
            val rawSegment = previous.distanceTo(location).toDouble()
            val seconds = (location.elapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1_000_000_000.0
            val noiseFloor = maxOf(2.0, (previous.accuracy + location.accuracy) * 0.15)
            val segment = (rawSegment - noiseFloor).coerceAtLeast(0.0)
            val segmentSpeed = if (seconds > 0.0) segment / seconds else Double.POSITIVE_INFINITY
            if (rawSegment <= 100.0 && segment > 0.0 && seconds in 0.5..30.0 && segmentSpeed <= 45.0) {
                distanceMeters += segment
            }
        }
        lastLocation = location
        if (gpsReady && !autoPaused && location.accuracy <= recordAccuracyLimit) {
            val previousSaved = lastRecordedLocation
            val elapsedSinceSaved = if (lastRecordedElapsedNanos > 0L) {
                (location.elapsedRealtimeNanos - lastRecordedElapsedNanos) / 1_000_000L
            } else {
                Long.MAX_VALUE
            }
            val distanceSinceSaved = previousSaved?.distanceTo(location)?.toDouble() ?: Double.MAX_VALUE
            val currentBearing = if (previousSaved != null && distanceSinceSaved >= 3.0) {
                previousSaved.bearingTo(location)
            } else {
                null
            }
            val bearingChange = if (currentBearing != null && lastRecordedBearing != null) {
                val delta = kotlin.math.abs(currentBearing - lastRecordedBearing!!)
                minOf(delta, 360f - delta)
            } else {
                0f
            }
            val turning = bearingChange >= 25f
            val shouldRecord = previousSaved == null ||
                (turning && elapsedSinceSaved >= 2_000L && distanceSinceSaved >= 4.0) ||
                (!turning && elapsedSinceSaved >= 5_000L && distanceSinceSaved >= 12.0)
            if (shouldRecord) {
                val savedPoint = RidePointEntity(
                    rideId = 0L,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
                    accuracyMeters = location.accuracy,
                    recordedAt = location.time
                )
                recordedPoints.add(savedPoint)
                persistActiveState(location)
                lastRecordedLocation = Location(location)
                lastRecordedElapsedNanos = location.elapsedRealtimeNanos
                if (currentBearing != null) lastRecordedBearing = currentBearing
            }
        }
        val checkpointNow = SystemClock.elapsedRealtime()
        if (checkpointNow - lastPersistElapsed >= 10_000L) persistActiveState()
        publish()
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification("Kecepatan %.1f km/jam • Jarak %.2f km".format(speedKmh, distanceMeters / 1000.0)))
    }

    private fun pauseRide() {
        if (startedAt == 0L || isPaused) return
        isPaused = true
        slowSince = 0L
        pausedAt = SystemClock.elapsedRealtime()
        locationManager.removeUpdates(this)
        speedKmh = 0.0
        persistActiveState()
        publish()
    }

    private fun resumeRide() {
        if (!isPaused && !autoPaused) return
        val now = SystemClock.elapsedRealtime()
        if (isPaused) {
            pausedTotal += now - pausedAt
            isPaused = false
        }
        if (autoPaused) {
            autoPausedTotal += now - autoPausedAt
            autoPaused = false
            autoPausedAt = 0L
        }
        slowSince = 0L
        lastLocation = null
        requestGps()
        persistActiveState()
        publish()
    }

    private fun persistActiveState(point: Location? = null) {
        if (startedAt == 0L || stopRequested) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - startedAt - pausedTotal - autoPausedTotal -
            (if (isPaused) now - pausedAt else 0L) -
            (if (autoPaused) now - autoPausedAt else 0L)).coerceAtLeast(0L)
        val session = ActiveRideSessionEntity(
            bikeType = bikeType,
            startedAt = rideStartedAt,
            elapsedMillis = elapsed,
            distanceMeters = distanceMeters,
            elevationGainMeters = elevationGainMeters,
            maxSpeedKmh = maxSpeedKmh,
            isPaused = isPaused || autoPaused
        )
        val stagedPoint = point?.let {
            ActiveRidePointEntity(
                latitude = it.latitude,
                longitude = it.longitude,
                altitudeMeters = if (it.hasAltitude()) it.altitude else 0.0,
                accuracyMeters = it.accuracy,
                recordedAt = it.time
            )
        }
        lastPersistElapsed = now
        serviceScope.launch {
            persistenceMutex.withLock {
                val db = (application as RideNavigatorApp).database
                db.withTransaction {
                    if (stagedPoint != null) db.rideDao().insertActivePoint(stagedPoint)
                    db.rideDao().saveActiveSession(session)
                }
            }
        }
    }

    private fun stopRide() {
        if (startedAt == 0L || stopRequested) return
        stopRequested = true
        locationManager.removeUpdates(this)
        publish()
        val now = SystemClock.elapsedRealtime()
        val duration = (now - startedAt - pausedTotal - autoPausedTotal - (if (isPaused) now - pausedAt else 0L) - (if (autoPaused) now - autoPausedAt else 0L)).coerceAtLeast(0L) / 1000L
        val finalDistance = distanceMeters
        val finalBikeType = bikeType
        val finalMaxSpeed = maxSpeedKmh
        val finalElevationGain = elevationGainMeters
        val finalStartedAt = rideStartedAt
        val finalPoints = recordedPoints.toList()
        serviceScope.launch {
            try {
                persistenceMutex.withLock {
                    val app = application as RideNavigatorApp
                    val dao = app.database.rideDao()
                    val stagedPoints = dao.getActivePoints()
                    val finalPoints = if (stagedPoints.isNotEmpty()) {
                        stagedPoints.map {
                            RidePointEntity(
                                rideId = 0L,
                                latitude = it.latitude,
                                longitude = it.longitude,
                                altitudeMeters = it.altitudeMeters,
                                accuracyMeters = it.accuracyMeters,
                                recordedAt = it.recordedAt
                            )
                        }
                    } else {
                        recordedPoints.toList()
                    }
                    app.database.withTransaction {
                        if (duration > 0L && finalDistance >= 10.0) {
                            val rideId = dao.insert(
                                com.harmanibike.ridenavigator.data.RideEntity(
                                    title = "Bersepeda",
                                    bikeType = finalBikeType,
                                    distanceMeters = finalDistance,
                                    durationSeconds = duration,
                                    elevationGainMeters = finalElevationGain,
                                    startedAt = finalStartedAt,
                                    maxSpeedKmh = finalMaxSpeed
                                )
                            )
                            val points = finalPoints.map { it.copy(id = 0L, rideId = rideId) }
                            if (points.isNotEmpty()) dao.insertPoints(points)
                        }
                        dao.clearActiveSession()
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun publish() {
        val now = SystemClock.elapsedRealtime()
        val elapsed = if (startedAt == 0L) 0L else now - startedAt - pausedTotal - autoPausedTotal -
            (if (isPaused) now - pausedAt else 0L) - (if (autoPaused) now - autoPausedAt else 0L)
        sendBroadcast(Intent(ACTION_UPDATE).setPackage(packageName).apply {
            putExtra(EXTRA_SPEED, speedKmh)
            putExtra(EXTRA_DISTANCE, distanceMeters)
            putExtra(EXTRA_ELAPSED, elapsed.coerceAtLeast(0L))
            putExtra(EXTRA_PAUSED, isPaused || autoPaused)
            putExtra(EXTRA_ACCURACY, accuracyMeters)
            putExtra(EXTRA_GPS_READY, gpsReady)
            putExtra(EXTRA_RECORDING, startedAt != 0L && !stopRequested)
        })
    }

    private fun notification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Ride Navigator")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Perekaman perjalanan", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onProviderEnabled(provider: String) {
        if (provider == activeProvider && startedAt != 0L && !isPaused) requestGps()
    }
    override fun onProviderDisabled(provider: String) {
        if (provider != activeProvider) return
        speedKmh = 0.0
        gpsReady = false
        stableGpsFixes = 0
        accuracyMeters = 0f
        lastLocation = null
        publish()
    }
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit

    override fun onDestroy() {
        locationManager.removeUpdates(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
