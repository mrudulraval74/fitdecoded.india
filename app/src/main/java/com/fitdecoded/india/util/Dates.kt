package com.fitdecoded.india.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Dates {
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun today(): Long = LocalDate.now(zone).toEpochDay()
    fun dayOf(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()
    fun date(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)
    fun startOfDayMillis(epochDay: Long): Long = LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()
    fun dateTime(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
    fun age(dobEpochDay: Long, onDay: Long = today()): Int = Period.between(date(dobEpochDay), date(onDay)).years

    private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    private val dowFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    fun fmtDay(epochDay: Long): String = date(epochDay).format(dayFmt)
    fun fmtShort(epochDay: Long): String = date(epochDay).format(shortFmt)
    fun fmtDow(epochDay: Long): String = date(epochDay).format(dowFmt)
    fun fmtTime(millis: Long): String = dateTime(millis).format(timeFmt)
    fun relative(epochDay: Long): String = when (today() - epochDay) {
        0L -> "Today"; 1L -> "Yesterday"; else -> fmtDow(epochDay)
    }

    fun fmtDuration(ms: Long): String {
        val totalMin = ms / 60_000
        val h = totalMin / 60; val m = totalMin % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }
}

fun Double.fmt1(): String = String.format(Locale.US, "%.1f", this)
fun Double.fmt0(): String = String.format(Locale.US, "%.0f", this)
fun Double.trimmed(): String = if (this % 1.0 == 0.0) this.toLong().toString() else String.format(Locale.US, "%.1f", this)
