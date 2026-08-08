package com.linz.smartgallery.domain.util

fun unixSecondsToMillisOrNull(value: Long?): Long? {
    if (value == null || value <= 0L || value > Long.MAX_VALUE / 1_000L) return null
    return value * 1_000L
}

fun unixMillisOrNull(value: Long?): Long? = value?.takeIf { it > 0L }
