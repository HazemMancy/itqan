package com.hazem.itqan

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Keeps the last error that stopped Itqan, or that a reminder ran into, in the app's own files and nowhere else. Settings
 * then offers it to share by the reader's own choice, so a fault that happens on one phone can be found and fixed.
 * Nothing is sent by itself.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"
    private const val MAX = 16_000

    /** Called once from [ItqanApp]: notes an error that would stop the app, then lets Android handle it as usual. */
    fun install(context: Context) {
        val app = context.applicationContext
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, error, thread.name) }
            before?.uncaughtException(thread, error)
        }
    }

    /** Notes an error that was caught and handled, so it can still be reported. */
    fun note(context: Context, error: Throwable) {
        runCatching { write(context.applicationContext, error, Thread.currentThread().name) }
    }

    /** The last report, or null when there is none. */
    fun read(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.isFile }?.runCatching { readText() }?.getOrNull()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }

    private fun write(context: Context, error: Throwable, thread: String) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = buildString {
            appendLine("Itqan ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Time ${Instant.now()}, thread $thread")
            appendLine()
            append(trace)
        }
        File(context.filesDir, FILE).writeText(text.take(MAX))
    }
}
