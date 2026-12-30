package com.fitdecoded.india.ui.screens.lifestyle

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.repo.ValidationException
import com.fitdecoded.india.domain.TreadmillMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.exact

private val TYPES = listOf("treadmill", "walking", "running", "cycling", "cardio", "steps")

/**
 * Adds a walk, run or ride by hand. For a treadmill, speed and time are enough; for a walk or run, time and distance.
 * The rest is worked out and shown in its field, where it can be replaced with the machine's own number.
 */
@Composable
internal fun AddActivityCard(entries: List<ActivityEntry>, unitSys: String?) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val profile by remember(repo) { repo.profileDao.observe() }.collectAsStateWithLifecycle(null)
    val lastWeight by remember(repo) { repo.weightDao.observeLatest() }.collectAsStateWithLifecycle(null)
    val today = rememberToday()

    var type by rememberSaveable { mutableStateOf("treadmill") }
    var day by rememberSaveable(today) { mutableLongStateOf(today) }
    var speed by rememberSaveable { mutableStateOf("") }
    var incline by rememberSaveable { mutableStateOf("") }
    var min by rememberSaveable { mutableStateOf("") }
    // Null means "work it out"; text means the user typed it (blank: leave it out).
    var km by rememberSaveable { mutableStateOf<String?>(null) }
    var steps by rememberSaveable { mutableStateOf<String?>(null) }
    var kcal by rememberSaveable { mutableStateOf<String?>(null) }
    var pickDay by remember { mutableStateOf(false) }
    fun clear() { speed = ""; incline = ""; min = ""; km = null; steps = null; kcal = null }

    val dUnit = Units.distanceUnit(unitSys)
    val speedUnit = if (dUnit == "mi") "mph" else "km/h"
    val treadmill = type == "treadmill"
    val onFoot = treadmill || type == "walking" || type == "running"
    val minutes = min.toIntOrNull()
    val typedKm = km?.toDoubleOrNull()?.let { Units.displayToKm(it, unitSys) }
    val typedSpeed = if (treadmill) speed.toDoubleOrNull()?.let { Units.displayToKm(it, unitSys) } else null
    val speedBad = typedSpeed != null && typedSpeed !in TreadmillMath.SPEED_KMH
    val slope = if (treadmill) incline.toDoubleOrNull() ?: 0.0 else 0.0
    val slopeBad = slope !in TreadmillMath.INCLINE_PCT
    // A distance typed from the display says more about the real speed than the setting does.
    val kmh = if (typedKm != null && minutes != null && minutes > 0) typedKm / (minutes / 60.0) else typedSpeed
    val auto = if (onFoot && kmh != null && minutes != null && !speedBad)
        TreadmillMath.estimate(kmh, minutes, slope, lastWeight?.weightKg ?: profile?.startWeightKg, profile?.heightCm) else null
    val kmShown = km ?: if (treadmill) auto?.let { Units.kmToDisplay(it.distanceKm, unitSys).exact() }.orEmpty() else ""
    val stepsShown = steps ?: auto?.steps?.toString().orEmpty()
    val kcalShown = kcal ?: auto?.activeKcal?.toString().orEmpty()
    val counted = entries.filter { it.epochDay == day && it.source == "health_connect" && it.type == "steps" }.mapNotNull { it.steps }.maxOrNull()

    FDCard {
        ChoiceChips(TYPES, type, { it.replaceFirstChar { c -> c.uppercase() } }, { if (it != type) { type = it; km = null; steps = null; kcal = null } }, scrollable = true)
        Spacer(Modifier.height(8.dp))
        val gap = Arrangement.spacedBy(8.dp)
        when {
            type == "steps" -> NumberField(steps.orEmpty(), { steps = it }, "Steps", Modifier.fillMaxWidth(), decimal = false)
            treadmill -> {
                Row(horizontalArrangement = gap) {
                    NumberField(speed, { speed = it }, "Speed", Modifier.weight(1f), speedUnit, isError = speedBad, errorText = "Check the speed")
                    NumberField(min, { min = it }, "Time", Modifier.weight(1f), "min", decimal = false)
                }
                NumberField(incline, { incline = it }, "Incline (optional)", Modifier.fillMaxWidth(), "%", isError = slopeBad, errorText = "Incline must be 0–40%")
                Spacer(Modifier.height(10.dp))
                Text(if (auto == null) "Enter speed and time. The rest fills in by itself." else "Filled in for you. Change any number to match your treadmill.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Row(horizontalArrangement = gap) {
                    NumberField(kmShown, { km = it }, "Distance", Modifier.weight(1f), dUnit)
                    NumberField(stepsShown, { steps = it }, "Steps", Modifier.weight(1f), decimal = false)
                }
                NumberField(kcalShown, { kcal = it }, "Active calories", Modifier.fillMaxWidth(), "kcal")
            }
            else -> {
                Row(horizontalArrangement = gap) {
                    NumberField(min, { min = it }, "Duration", Modifier.weight(1f), "min", decimal = false)
                    NumberField(kmShown, { km = it }, "Distance", Modifier.weight(1f), dUnit)
                }
                if (onFoot) Text("Enter time and distance. Steps and calories fill in by themselves.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Row(horizontalArrangement = gap) {
                    NumberField(stepsShown, { steps = it }, "Steps (optional)", Modifier.weight(1f), decimal = false)
                    NumberField(kcalShown, { kcal = it }, "Active kcal (optional)", Modifier.weight(1f))
                }
            }
        }
        if (auto != null) Text("Steps and calories are estimates from your height, weight and speed.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        if (counted != null && (type == "steps" || onFoot))
            Text("Your phone or watch already counted %,d steps that day. The daily total uses that number; these steps aren't added on top.".format(counted),
                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = FD.Warning)
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Day: ${Dates.relative(day)}", { pickDay = true }, Modifier.fillMaxWidth(), icon = Icons.Default.CalendarMonth)
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Save", {
            actions.run("Activity saved", guardKey = "save_activity", onDone = { clear(); day = today }) {
                if (treadmill && (speedBad || slopeBad)) throw ValidationException("Check the speed and incline")
                if (treadmill && (minutes ?: 0) <= 0) throw ValidationException("Enter the time in minutes")
                if (treadmill && typedSpeed == null && typedKm == null) throw ValidationException("Enter the speed or the distance")
                val stepsOnly = type == "steps"
                val notes = if (!treadmill) "" else listOfNotNull(kmh?.let { "${Units.kmToDisplay(it, unitSys).exact()} $speedUnit" }, slope.takeIf { it > 0 }?.let { "${it.exact()}% incline" }).joinToString(" · ")
                repo.saveActivity(ActivityEntry(
                    epochDay = day, type = type, steps = (if (stepsOnly) steps.orEmpty() else stepsShown).toIntOrNull(),
                    // The full value, not the rounded one on screen.
                    distanceKm = if (stepsOnly) null else typedKm ?: auto?.distanceKm?.takeIf { treadmill && km == null },
                    durationMin = minutes.takeIf { !stepsOnly }, activeKcal = if (stepsOnly) null else kcalShown.toDoubleOrNull(), notes = notes,
                    timestamp = if (day == today) System.currentTimeMillis() else Dates.startOfDayMillis(day) + 12 * 3_600_000L,
                ))
            }
        }, Modifier.fillMaxWidth())
    }
    if (pickDay) FDDatePickerDialog(day, onSelect = { day = it.coerceAtMost(today) }, onDismiss = { pickDay = false })
}
