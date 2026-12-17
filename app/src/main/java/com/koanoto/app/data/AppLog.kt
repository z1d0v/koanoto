package com.koanoto.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Local-only ring-buffer diagnostic log (zero telemetry, zero network transmission).
 * Users can optionally export this file from Settings when reporting a bug.
 */
object AppLog {
    private const val MAX_LINES = 400
    private val lines = ConcurrentLinkedDeque<String>()

    fun i(tag: String, msg: String) = append("I", tag, msg)
    fun w(tag: String, msg: String) = append("W", tag, msg)
    fun e(tag: String, msg: String, err: Throwable? = null) {
        val suffix = if (err != null) " · ${err::class.java.simpleName}: ${err.message}" else ""
        append("E", tag, "$msg$suffix")
    }

    private fun append(level: String, tag: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        lines.addLast("$ts $level/$tag: $msg")
        while (lines.size > MAX_LINES) lines.pollFirst()
    }

    fun dump(): String = lines.joinToString("\n").ifBlank { "(no log entries yet)" }
}
