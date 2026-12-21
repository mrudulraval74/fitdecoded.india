package com.fitdecoded.india.util

import android.content.Context
import android.content.Intent
import android.os.Build
import com.fitdecoded.india.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Privacy-first crash reporting: when the app crashes, the stack trace (no health data, no account details) is
 * saved on the phone. On the next launch the user is asked whether to share it; nothing is sent automatically.
 */
object CrashReporter {
    private const val FILE = "crash/last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, report(thread.name, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /**
     * For app-wide background jobs: a job that fails is logged and stops, and the app stays open. Without it,
     * any unexpected error in background work closed the whole app.
     */
    val backgroundHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, error ->
        android.util.Log.e("FitDecoded", "Background task failed", error)
    }

    internal fun report(threadName: String, error: Throwable, now: Long = System.currentTimeMillis()): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("FITDECODED crash report")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Time: ${java.util.Date(now)}")
            appendLine("Thread: $threadName")
            appendLine()
            append(trace.take(20_000))
        }
    }

    private fun write(context: Context, text: String) {
        val f = File(context.filesDir, FILE)
        f.parentFile?.mkdirs()
        f.writeText(text)
    }

    /** The report saved by the last crash, if the user hasn't dealt with it yet. */
    fun pending(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }

    /** Opens the share sheet (email, WhatsApp, …) with the report so the user can send it to the developer. */
    fun share(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "FITDECODED crash report ${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Send crash report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        clear(context)
    }
}
