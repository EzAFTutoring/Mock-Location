package com.gpssimlab.domain

import java.util.Locale

object Formatters {
    fun distance(meters: Double): String = when {
        meters < 1000 -> "%.0f m".format(Locale.US, meters)
        meters < 100_000 -> "%.2f km".format(Locale.US, meters / 1000)
        else -> "%.0f km".format(Locale.US, meters / 1000)
    }

    fun speedKmh(kmh: Double): String = "%.1f km/h".format(Locale.US, kmh)

    fun duration(seconds: Double): String {
        val s = seconds.toLong().coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${sec}s"
            else -> "${sec}s"
        }
    }
}
