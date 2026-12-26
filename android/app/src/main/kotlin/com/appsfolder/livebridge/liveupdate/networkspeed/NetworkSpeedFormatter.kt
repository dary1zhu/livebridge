package com.appsfolder.livebridge.liveupdate.networkspeed

import java.util.Locale

object NetworkSpeedFormatter {
    fun formatCompact(bytesPerSecond: Long): String {
        val value = bytesPerSecond.coerceAtLeast(0L)
        return when {
            value < 1_000L -> "${value}B/s"
            value < MAX_KB_THRESHOLD -> "${formatValue(value / KILOBYTE.toDouble())}K/s"
            value < MAX_MB_THRESHOLD -> "${formatValue(value / MEGABYTE.toDouble())}M/s"
            else -> "${formatValue(value / GIGABYTE.toDouble())}G/s"
        }
    }

    private fun formatValue(value: Double): String {
        return if (value < 9.95) {
            "%.1f".format(Locale.ROOT, value)
        } else {
            "%.0f".format(Locale.ROOT, value)
        }
    }

    private const val KILOBYTE = 1024L
    private const val MEGABYTE = 1024L * 1024L
    private const val GIGABYTE = 1024L * 1024L * 1024L
    private const val MAX_KB_THRESHOLD = 1_023_488L // 999.5 * 1024
    private const val MAX_MB_THRESHOLD = 1_048_051_712L // 999.5 * 1024 * 1024
}
