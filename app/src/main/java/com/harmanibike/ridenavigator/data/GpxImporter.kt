package com.harmanibike.ridenavigator.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import kotlin.math.*

data class ImportedRoutePoint(val latitude: Double, val longitude: Double, val elevationMeters: Double?)

data class ImportedRoute(
    val name: String,
    val points: List<ImportedRoutePoint>,
    val distanceMeters: Double
)

object GpxImporter {
    fun parse(input: InputStream): ImportedRoute {
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        val points = mutableListOf<ImportedRoutePoint>()
        var routeName = "Rute GPX"
        var currentTag = ""
        var elevation: Double? = null
        var firstNameFound = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase()
                    if (currentTag == "trkpt" || currentTag == "rtept" || currentTag == "wpt") {
                        val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                        val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                            elevation = null
                            pendingPoint = Pair(lat, lon)
                        } else {
                            pendingPoint = null
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val value = parser.text.trim()
                    if (currentTag == "name" && value.isNotEmpty() && !firstNameFound) {
                        routeName = value.take(100)
                        firstNameFound = true
                    } else if (currentTag == "ele") {
                        elevation = value.toDoubleOrNull()?.takeIf { it.isFinite() }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase()
                    if ((tag == "trkpt" || tag == "rtept" || tag == "wpt") && pendingPoint != null) {
                        points.add(ImportedRoutePoint(pendingPoint!!.first, pendingPoint!!.second, elevation))
                        pendingPoint = null
                        if (points.size > 200000) throw IllegalArgumentException("File GPX terlalu besar (maksimal 200.000 titik).")
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        if (points.size < 2) throw IllegalArgumentException("GPX harus memiliki minimal 2 titik jalur.")
        var distance = 0.0
        for (i in 1 until points.size) distance += distanceBetween(points[i - 1], points[i])
        return ImportedRoute(routeName, points, distance)
    }

    private var pendingPoint: Pair<Double, Double>? = null

    private fun distanceBetween(a: ImportedRoutePoint, b: ImportedRoutePoint): Double {
        val earth = 6371000.0
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * earth * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
