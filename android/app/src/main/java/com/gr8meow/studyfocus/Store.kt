package com.gr8meow.studyfocus

import android.content.Context
import java.time.LocalDate

class Store(context: Context) {
    val p = context.getSharedPreferences("study", Context.MODE_PRIVATE)

    val start get() = p.getLong("start", 0)
    val end get() = p.getLong("end", 0)
    val classMode get() = p.getBoolean("class", false)
    val running get() = System.currentTimeMillis() < end

    fun begin(subject: String, minutes: Int, isClass: Boolean) {
        val now = System.currentTimeMillis()
        p.edit().putLong("start", now).putLong("end", now + minutes * 60_000L)
            .putString("subject", subject).putBoolean("class", isClass).apply()
    }

    /** Saves the studied minutes once a session has finished or been stopped. */
    fun settle(stop: Boolean = false) {
        if (end == 0L || (running && !stop)) return
        val minutes = ((minOf(System.currentTimeMillis(), end) - start) / 60_000).toInt()
        val day = LocalDate.ofEpochDay(java.time.Instant.ofEpochMilli(start)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay())
        val key = "$day|${p.getString("subject", "")}"
        p.edit().putInt(key, p.getInt(key, 0) + minutes).remove("start").remove("end").apply()
    }

    fun minutes(day: LocalDate, subject: String) = p.getInt("$day|$subject", 0)
}
