package com.manasadigital.nawafai

import android.content.Context
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight local crash recorder (zero network, zero external analytics).
 * Captures the exact class + message + top stack frames into `filesDir/last_crash.txt`
 * so the user can view/copy the exact reason on-screen after any unexpected stop.
 */
object CrashReporter {
    private const val FILE_NAME = "last_crash.txt"
    @Volatile private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val dir = ctx.applicationContext.filesDir
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(dir, thread.name, throwable) }
            if (prev != null) {
                prev.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }

    private fun save(dir: File, threadName: String, t: Throwable) {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        val safeTrace = LocalPolicyGuard.sanitizeLog(sw.toString()).take(2200)
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        File(dir, FILE_NAME).writeText(
            "[$ts] thread=$threadName\n$safeTrace",
            Charsets.UTF_8,
        )
    }

    fun readLastCrash(ctx: Context): String? = runCatching {
        val f = File(ctx.filesDir, FILE_NAME)
        if (f.exists()) f.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE_NAME).delete() }
    }
}
