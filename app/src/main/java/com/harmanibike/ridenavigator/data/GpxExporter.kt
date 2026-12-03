package com.harmanibike.ridenavigator.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.xml.stream.XMLOutputFactory

object GpxExporter {
    fun create(ride: RideEntity, points: List<RidePointEntity>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        dateFormat.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<gpx version="1.1" creator="Ride Navigator" xmlns="http://www.topografix.com/GPX/1/1">""")
            append("<metadata><name>").append(xml(ride.title)).append("</name><time>")
                .append(dateFormat.format(Date(ride.startedAt))).append("</time></metadata>")
            append("<trk><name>").append(xml(ride.title)).append("</name><type>")
                .append(xml(ride.bikeType)).append("</type><trkseg>")
            points.forEach { point ->
                append("<trkpt lat=\"").append(point.latitude).append("\" lon=\"")
                    .append(point.longitude).append("\"><ele>").append(point.altitudeMeters)
                    .append("</ele><time>").append(dateFormat.format(Date(point.recordedAt)))
                    .append("</time></trkpt>")
            }
            append("</trkseg></trk></gpx>")
        }
    }

    private fun xml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
