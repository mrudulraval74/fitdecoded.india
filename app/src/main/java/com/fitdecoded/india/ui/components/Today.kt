package com.fitdecoded.india.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.delay

/**
 * Today's date that moves on at midnight and when the app comes back to the screen (or the time zone changes),
 * so a screen left open overnight doesn't keep showing yesterday.
 */
@Composable
fun rememberToday(): Long {
    var today by remember { mutableLongStateOf(Dates.today()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                today = Dates.today()
                val untilMidnight = Dates.startOfDayMillis(today + 1) - System.currentTimeMillis()
                delay(untilMidnight.coerceIn(1_000L, 3_600_000L) + 500L) // at least hourly, for time-zone changes
            }
        }
    }
    return today
}
