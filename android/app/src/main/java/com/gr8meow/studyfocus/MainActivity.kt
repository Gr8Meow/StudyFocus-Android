package com.gr8meow.studyfocus

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.*
import java.time.LocalDate

class MainActivity : Activity() {
    private val subjects = listOf("Biology", "Chemistry", "Physics")
    private val lengths = listOf(25, 45, 60, 90, 120)
    private lateinit var store: Store
    private lateinit var clock: TextView
    private lateinit var stats: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        store = Store(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        fun text(size: Float) = TextView(this).apply { textSize = size; setPadding(0, 16, 0, 16); box.addView(this) }
        fun spinner(items: List<String>) = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
            box.addView(this)
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label; setOnClickListener { action() }; box.addView(this)
        }

        text(28f).text = "Study Focus"
        clock = text(56f)
        val subject = spinner(subjects)
        val length = spinner(lengths.map { "$it minutes" })
        val link = EditText(this).apply { hint = "YouTube class link"; setSingleLine(); box.addView(this) }

        fun begin(isClass: Boolean) {
            if (!blockerOn()) { toast("Turn on Study Focus in Accessibility first"); openSettings(); return }
            if (store.running) { toast("A session is already running"); return }
            store.settle()
            store.begin(subjects[subject.selectedItemPosition], lengths[length.selectedItemPosition], isClass)
            refresh()
        }

        button("Start studying") { begin(false) }
        button("Join YouTube class") {
            val url = Uri.parse(link.text.toString().trim())
            val host = url.host.orEmpty()
            val youtube = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
            val open = Intent(Intent.ACTION_VIEW, url).setPackage("com.google.android.youtube")
            if (!youtube || open.resolveActivity(packageManager) == null)
                toast("Paste a full https YouTube link (YouTube app needed)")
            else {
                begin(true)
                if (store.running && store.classMode) startActivity(open)
            }
        }
        button("Stop session") { store.settle(stop = true); refresh() }
        button("Blocker settings") { openSettings() }
        stats = text(18f)
        setContentView(ScrollView(this).apply { addView(box) })
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun refresh() {
        store.settle()
        val left = maxOf(0, (store.end - System.currentTimeMillis()) / 1000)
        clock.text = "%02d:%02d".format(left / 60, left % 60)

        val today = LocalDate.now()
        val target = when (today.dayOfWeek.value) { 6 -> 7; 7 -> 5; else -> 4 }
        val done = subjects.sumOf { store.minutes(today, it) }
        val week = subjects.joinToString("\n") { s ->
            val m = (0L..6L).sumOf { store.minutes(today.minusDays(it), s) }
            "$s: ${m / 60}h ${m % 60}m"
        }
        stats.text = "Today: ${done / 60}h ${done % 60}m of ${target}h\n\nLast 7 days\n$week"
    }

    private fun blockerOn() = Settings.Secure.getString(contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("$packageName/") == true

    private fun openSettings() = startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
