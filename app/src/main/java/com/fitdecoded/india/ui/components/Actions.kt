package com.fitdecoded.india.ui.components

import com.fitdecoded.india.data.repo.RepeatDoseException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.ValidationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

val LocalSnackbar = compositionLocalOf<SnackbarHostState> { error("No snackbar host") }

/** Centralised error handling: user-facing messages for expected errors, generic text for the rest (never raw stack traces). */
fun friendlyMessage(t: Throwable): String = when (t) {
    is ValidationException, is AiException, is BackupException, is com.fitdecoded.india.auth.AuthException -> t.message ?: "Something went wrong"
    is IllegalArgumentException -> t.message ?: "Invalid input"
    is java.io.IOException -> "Storage or network error. Please check space/connection and try again."
    is android.database.sqlite.SQLiteConstraintException -> "That would create a duplicate or break a link between records."
    else -> { Log.w("FitDecoded", "Unexpected error: ${t.javaClass.simpleName}"); "Something went wrong. Please try again." }
}

class Actions(val scope: CoroutineScope, val snackbar: SnackbarHostState, val container: AppContainer) {
    private val inFlight = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Runs [block] (debounced by optional [guardKey]), completes [onDone] immediately on success, always runs [onFinally], and shows [success] / errors. */
    fun run(success: String? = null, onDone: () -> Unit = {}, onFinally: () -> Unit = {}, guardKey: String? = null, block: suspend AppContainer.() -> Unit) {
        if (guardKey != null && !inFlight.add(guardKey)) return
        scope.launch {
            // Slow work (over ~0.7 s) shows the app-wide loading screen; quick actions never flash it.
            val loader = launch { kotlinx.coroutines.delay(700); Busy.start(); try { kotlinx.coroutines.awaitCancellation() } finally { Busy.stop() } }
            try {
                container.block()
                loader.cancel()
                onDone()
                success?.let { toast(it) }
            } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (r: RepeatDoseException) {
                loader.cancel()
                askRepeat(r)
            } catch (t: Throwable) {
                loader.cancel()
                toast(friendlyMessage(t))
            } finally {
                if (guardKey != null) inFlight.remove(guardKey)
                loader.cancel()
                onFinally()
            }
        }
    }
    /** A second dose within minutes is usually a double tap, so it's saved only if the user says so. */
    fun askRepeat(r: RepeatDoseException) {
        toastScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val tr = com.fitdecoded.india.ui.i18n.Translator
            val answer = snackbar.showSnackbar(tr.translate(r.message.orEmpty()), actionLabel = tr.translate("Log again"), duration = androidx.compose.material3.SnackbarDuration.Long)
            if (answer == androidx.compose.material3.SnackbarResult.ActionPerformed) toast(runCatching { r.logAnyway() }.fold({ "Dose logged" }, { friendlyMessage(it) }))
        }
    }

    fun toast(msg: String) {
        toastScope.launch { snackbar.showSnackbar(com.fitdecoded.india.ui.i18n.Translator.translate(msg)) }
    }

    /**
     * Shows "[message] · Undo" and runs [undo] if it's tapped. Not on the caller's scope: the row or card that was
     * deleted leaves the page at once, and that would close the message with it.
     */
    fun undoable(message: String, undo: suspend () -> Unit) {
        toastScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val tr = com.fitdecoded.india.ui.i18n.Translator
            val answer = snackbar.showSnackbar(tr.translate(message), actionLabel = tr.translate("Undo"), duration = androidx.compose.material3.SnackbarDuration.Long)
            if (answer == androidx.compose.material3.SnackbarResult.ActionPerformed) runCatching { undo() }.onFailure { toast(friendlyMessage(it)) }
        }
    }

    private companion object {
        // Survives screen pops so "Saved" toasts finish after onDone = back navigates immediately.
        val toastScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    }
}

@Composable
fun rememberActions(): Actions {
    val scope = rememberCoroutineScope()
    val snack = LocalSnackbar.current
    val ctx = LocalContext.current
    return remember(scope, snack) { Actions(scope, snack, ctx.container) }
}

/** Opens a URL in the installed app (e.g. Instagram) or browser. */
fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun shareFile(context: Context, uri: Uri, mime: String, title: String) {
    val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(i, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

object Brand {
    const val TAGLINE = "EAT RIGHT. TRAIN SMART. DECODE YOUR FITNESS."
    const val DEVELOPER = "VERIQON TECHNOLOGIES"
    const val DEVELOPER_URL = "https://veriqontechnologies.in/"
    const val INSTAGRAM = "https://www.instagram.com/fitdecoded.india?avpt=MWQ1ZGJycDhuYm5jOA%3D%3D"
    const val FACEBOOK = "https://www.facebook.com/share/1EDjhZAdyp/"
}
