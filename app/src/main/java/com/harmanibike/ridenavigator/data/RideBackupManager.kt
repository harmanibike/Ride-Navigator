package com.harmanibike.ridenavigator.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

data class BackupImportResult(val restoredRides: Int, val skippedRides: Int, val restoredPoints: Int)

object RideBackupManager {
    private const val FORMAT = "ride-navigator-backup"
    private const val VERSION = 1

    suspend fun exportBackup(
        context: Context,
        uri: Uri,
        database: RideDatabase,
        settings: RideSettings
    ): Int {
        val rides = database.rideDao().getAllOnce()
        val rideArray = JSONArray()
        for (ride in rides) {
            val points = database.rideDao().getPoints(ride.id)
            val pointArray = JSONArray()
            points.forEach { point ->
                pointArray.put(JSONObject().apply {
                    put("latitude", point.latitude)
                    put("longitude", point.longitude)
                    put("altitudeMeters", point.altitudeMeters)
                    put("accuracyMeters", point.accuracyMeters.toDouble())
                    put("recordedAt", point.recordedAt)
                })
            }
            rideArray.put(JSONObject().apply {
                put("title", ride.title)
                put("bikeType", ride.bikeType)
                put("distanceMeters", ride.distanceMeters)
                put("durationSeconds", ride.durationSeconds)
                put("elevationGainMeters", ride.elevationGainMeters)
                put("startedAt", ride.startedAt)
                put("gpxFilePath", ride.gpxFilePath ?: JSONObject.NULL)
                put("maxSpeedKmh", ride.maxSpeedKmh)
                put("points", pointArray)
            })
        }

        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("createdAt", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("bikeType", settings.bikeType)
                put("mapMode", settings.mapMode)
                put("routeMode", settings.routeMode)
                put("voiceEnabled", settings.voiceEnabled)
            })
            put("rides", rideArray)
        }
        context.contentResolver.openOutputStream(uri, "w")?.bufferedWriter()?.use {
            it.write(root.toString())
        } ?: throw IllegalStateException("Tidak dapat membuka file tujuan.")
        return rides.size
    }

    suspend fun importBackup(
        context: Context,
        uri: Uri,
        database: RideDatabase,
        settingsRepository: SettingsRepository
    ): BackupImportResult {
        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
            it.readText()
        } ?: throw IllegalStateException("Tidak dapat membaca file backup.")
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "File bukan backup Ride Navigator." }
        require(root.optInt("version", -1) == VERSION) { "Versi backup tidak didukung." }
        val rideArray = root.optJSONArray("rides")
            ?: throw IllegalArgumentException("Data riwayat tidak ditemukan.")

        var restored = 0
        var skipped = 0
        var pointCount = 0
        database.withTransaction {
            for (i in 0 until rideArray.length()) {
                val item = rideArray.getJSONObject(i)
                val title = item.getString("title")
                val startedAt = item.getLong("startedAt")
                if (database.rideDao().findByTitleAndStartedAt(title, startedAt) != null) {
                    skipped++
                    continue
                }
                // GPX files are not embedded in this backup format; never restore an
                // absolute path that points to another installation's private storage.
                val newRideId = database.rideDao().insert(
                    RideEntity(
                        title = title,
                        bikeType = item.optString("bikeType", "MTB"),
                        distanceMeters = item.optDouble("distanceMeters", 0.0),
                        durationSeconds = item.optLong("durationSeconds", 0L),
                        elevationGainMeters = item.optDouble("elevationGainMeters", 0.0),
                        startedAt = startedAt,
                        gpxFilePath = null,
                        maxSpeedKmh = item.optDouble("maxSpeedKmh", 0.0)
                    )
                )
                val pointsJson = item.optJSONArray("points") ?: JSONArray()
                val points = ArrayList<RidePointEntity>(pointsJson.length())
                for (p in 0 until pointsJson.length()) {
                    val point = pointsJson.getJSONObject(p)
                    val latitude = point.getDouble("latitude")
                    val longitude = point.getDouble("longitude")
                    require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitude backup tidak valid." }
                    require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitude backup tidak valid." }
                    val altitude = point.optDouble("altitudeMeters", 0.0)
                    val accuracy = point.optDouble("accuracyMeters", 0.0)
                    require(altitude.isFinite() && accuracy.isFinite() && accuracy >= 0.0) { "Data GPS backup tidak valid." }
                    points.add(
                        RidePointEntity(
                            rideId = newRideId,
                            latitude = latitude,
                            longitude = longitude,
                            altitudeMeters = altitude,
                            accuracyMeters = accuracy.toFloat(),
                            recordedAt = point.getLong("recordedAt")
                        )
                    )
                }
                if (points.isNotEmpty()) {
                    database.rideDao().insertPoints(points)
                    pointCount += points.size
                }
                restored++
            }
        }

        val savedSettings = root.optJSONObject("settings")
        if (savedSettings != null) {
            settingsRepository.saveBikeType(savedSettings.optString("bikeType", "MTB"))
            settingsRepository.saveMapMode(savedSettings.optString("mapMode", "AUTO"))
            settingsRepository.saveRouteMode(savedSettings.optString("routeMode", "ALL_TERRAINS"))
            settingsRepository.saveVoiceEnabled(savedSettings.optBoolean("voiceEnabled", true))
        }
        return BackupImportResult(restored, skipped, pointCount)
    }
}
