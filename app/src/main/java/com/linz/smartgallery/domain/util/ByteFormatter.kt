package com.linz.smartgallery.domain.util

import java.text.NumberFormat
import java.util.Locale

fun formatBytes(bytes: Long, locale: Locale = Locale.getDefault()): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    if (safeBytes < 1_000L) return "$safeBytes B"

    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = safeBytes.toDouble()
    var unitIndex = -1
    while (value >= 1_000.0 && unitIndex < units.lastIndex) {
        value /= 1_000.0
        unitIndex++
    }

    val numberFormat = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = when {
            value < 10.0 -> 2
            value < 100.0 -> 1
            else -> 0
        }
    }
    return "${numberFormat.format(value)} ${units[unitIndex]}"
}
