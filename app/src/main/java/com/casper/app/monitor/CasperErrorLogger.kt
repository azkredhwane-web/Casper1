package com.casper.app.monitor

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps a small, private crash history on this device. No crash data is uploaded. */
object CasperErrorLogger {
    private const val FILE_NAME = "casper_errors.log"
    private const val MAX_BYTES = 256 * 1024L

    @Synchronized
    fun record(context: Context, label: String, error: Throwable) {
        runCatching {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists() && file.length() > MAX_BYTES) {
                val old = file.readLines().takeLast(120).joinToString("\n")
                file.writeText(old)
            }
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            file.appendText(
                "\n===== ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())} | $label =====\n" +
                    trace.take(16_000) + "\n"
            )
        }
    }

    fun read(context: Context): String {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return if (file.isFile) file.readText().takeLast(24_000) else "لا توجد أخطاء مسجلة."
    }

    fun clear(context: Context) {
        File(context.applicationContext.filesDir, FILE_NAME).delete()
    }
}
