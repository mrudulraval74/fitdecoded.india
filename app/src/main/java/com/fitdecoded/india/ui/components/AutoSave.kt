package com.fitdecoded.india.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.container
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** An edit that is typed but not saved yet. [saved] is [Unknown] while a write is under way. */
private class PendingEdit(var saved: Any?) {
    var save: (suspend () -> Unit)? = null
    object Unknown
}

/**
 * Saves [value] a moment after the last change instead of on every key press. The value a field opens with is never
 * written back. If the field leaves the screen before the pause is over, the edit is saved right then, not lost.
 * [key] says which record is being edited; [save] errors are shown as a message.
 */
@Composable
fun <T> AutoSave(value: T, key: Any?, delayMs: Long = 300, save: suspend (T) -> Unit) {
    val actions = rememberActions()
    val appScope = LocalContext.current.container.appScope
    val edit = remember(key) { PendingEdit(value) }
    suspend fun write(block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { actions.toast(friendlyMessage(e)) }
    }
    LaunchedEffect(edit, value) {
        if (value == edit.saved) { edit.save = null; return@LaunchedEffect }
        val pending: suspend () -> Unit = { save(value) }
        edit.save = pending
        delay(delayMs)
        edit.saved = PendingEdit.Unknown
        write(pending)
        edit.saved = value
        edit.save = null
    }
    DisposableEffect(edit) {
        onDispose {
            val pending = edit.save ?: return@onDispose
            edit.save = null
            appScope.launch { write(pending) }
        }
    }
}

/**
 * [list] split by [key]. A group whose rows didn't change keeps the same List instance, so editing one row only
 * redraws the card that shows it.
 */
@Composable
fun <T, K> rememberGroups(list: List<T>, key: (T) -> K): Map<K, List<T>> {
    val last = remember { arrayOf<Map<K, List<T>>>(emptyMap()) }
    return remember(list) { regroup(last[0], list, key).also { last[0] = it } }
}

internal fun <T, K> regroup(previous: Map<K, List<T>>, list: List<T>, key: (T) -> K): Map<K, List<T>> =
    list.groupBy(key).mapValues { (k, rows) -> previous[k]?.takeIf { it == rows } ?: rows }
