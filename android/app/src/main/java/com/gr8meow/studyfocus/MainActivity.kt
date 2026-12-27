package com.gr8meow.studyfocus

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import java.time.LocalDate

private val SUBJECTS = listOf("Biology", "Chemistry", "Physics")
private val LENGTHS = listOf(25, 45, 60, 90, 120)
private val COLORS = listOf(0xFFEC4899.toInt(), 0xFF8B5CF6.toInt(), 0xFF3B82F6.toInt())
private val BG = 0xFF0B1026.toInt()
private val CARD = 0xFF192044.toInt()
private val INK = 0xFFF0F2FF.toInt()
private val MUTED = 0xFF949CC4.toInt()

private fun hours(m: Int) = "${m / 60}h ${m % 60}m"

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var clock: TextView
    private lateinit var status: TextView
    private lateinit var today: TextView
    private lateinit var progress: ProgressBar
    private lateinit var balance: TextView
    private lateinit var chart: Chart
    private var subject = 0
    private var length = 1
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(vararg colors: Int) = GradientDrawable().apply {
        orientation = GradientDrawable.Orientation.LEFT_RIGHT
        this.colors = if (colors.size == 1) intArrayOf(colors[0], colors[0]) else colors
        cornerRadius = dp(14).toFloat()
    }

    private fun label(text: String, size: Float, color: Int = INK) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun chip(text: String, action: () -> Unit) = label(text, 14f).apply {
        background = shape(CARD)
        setPadding(dp(4), dp(14), dp(4), dp(14))
        setOnClickListener { action() }
    }

    private fun paint(view: View, on: Boolean) { view.background = if (on) shape(COLORS[0], COLORS[1]) else shape(CARD) }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.add(view: View, height: Int = -2) =
        addView(view, LinearLayout.LayoutParams(-1, height).apply { topMargin = dp(10) })

    private fun LinearLayout.row(views: List<View>) {
        val row = LinearLayout(context)
        views.forEach { row.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
        add(row)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        store = Store(this)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val root = column().apply { setBackgroundColor(BG); setPadding(dp(16), dp(20), dp(16), dp(12)) }
        root.add(label("Study Focus", 26f).apply { typeface = Typeface.DEFAULT_BOLD })
        root.add(label("by Gr8Meow", 12f, MUTED))

        val timerPage = column()
        val chartPage = column().apply { visibility = View.GONE }
        val tabs = mutableListOf<TextView>()
        fun show(page: Int) {
            timerPage.visibility = if (page == 0) View.VISIBLE else View.GONE
            chartPage.visibility = if (page == 1) View.VISIBLE else View.GONE
            tabs.forEachIndexed { i, t -> paint(t, i == page) }
        }
        tabs += chip("Timer") { show(0) }
        tabs += chip("Charts") { show(1) }
        root.row(tabs)

        // Timer page
        val card = column().apply { background = shape(CARD); setPadding(0, dp(16), 0, dp(16)) }
        clock = label("00:00", 60f).apply { typeface = Typeface.DEFAULT_BOLD }
        status = label("Ready", 14f, MUTED)
        card.add(clock); card.add(status)
        timerPage.add(card)

        val subjectChips = mutableListOf<TextView>()
        val lengthChips = mutableListOf<TextView>()
        fun select() {
            subjectChips.forEachIndexed { i, c -> paint(c, i == subject) }
            lengthChips.forEachIndexed { i, c -> paint(c, i == length) }
            refresh()
        }
        SUBJECTS.forEachIndexed { i, s -> subjectChips += chip(s) { if (!store.running) { subject = i; select() } } }
        LENGTHS.forEachIndexed { i, m -> lengthChips += chip("${m}m") { if (!store.running) { length = i; select() } } }
        timerPage.row(subjectChips)
        timerPage.row(lengthChips)

        timerPage.add(chip("Start studying") { begin(false, "") }.also { paint(it, true) })
        timerPage.add(chip("Stop session") { store.settle(stop = true); refresh() })

        val link = EditText(this).apply {
            hint = "YouTube class link"; setSingleLine(); textSize = 14f
            setTextColor(INK); setHintTextColor(MUTED)
            background = shape(CARD); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        timerPage.add(link)
        timerPage.add(chip("Join YouTube class") { begin(true, link.text.toString().trim()) }.also { paint(it, true) })
        timerPage.add(chip("Blocker settings") { openSettings() })

        today = label("", 14f)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(COLORS[0])
        }
        timerPage.add(today); timerPage.add(progress)

        // Charts page
        chart = Chart(this, store).apply { background = shape(CARD) }
        chartPage.add(label("Last 7 days", 18f))
        chartPage.add(chart, dp(260))
        balance = label("", 15f).apply { background = shape(CARD); setPadding(dp(12), dp(16), dp(12), dp(16)) }
        chartPage.add(label("Subject balance", 18f))
        chartPage.add(balance)

        root.add(timerPage); root.add(chartPage)
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); isFillViewport = true; addView(root) })
        show(0)
        select()
    }

    private fun begin(isClass: Boolean, link: String) {
        if (!blockerOn()) { toast("Turn on Study Focus in Accessibility first"); openSettings(); return }
        if (store.running) { toast("A session is already running"); return }
        var open: Intent? = null
        if (isClass) {
            val url = Uri.parse(link)
            val host = url.host.orEmpty()
            val youtube = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
            open = Intent(Intent.ACTION_VIEW, url).setPackage("com.google.android.youtube")
            if (!youtube || open.resolveActivity(packageManager) == null) {
                toast("Paste a full https YouTube link (YouTube app needed)"); return
            }
        }
        store.settle()
        store.begin(SUBJECTS[subject], LENGTHS[length], isClass)
        refresh()
        open?.let { startActivity(it) }
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun refresh() {
        store.settle()
        val left = if (store.running) (store.end - System.currentTimeMillis()) / 1000 else LENGTHS[length] * 60L
        clock.text = "%02d:%02d".format(left / 60, left % 60)
        status.text = if (store.running) "Studying: " + store.p.getString("subject", "") else "Ready"

        val date = LocalDate.now()
        val target = when (date.dayOfWeek.value) { 6 -> 7; 7 -> 5; else -> 4 } * 60
        val done = SUBJECTS.sumOf { store.minutes(date, it) }
        today.text = "Today: ${hours(done)} of ${hours(target)}"
        progress.max = target
        progress.progress = done

        val week = SUBJECTS.map { s -> (0L..6L).sumOf { store.minutes(date.minusDays(it), s) } }
        val all = week.sum()
        balance.text = SUBJECTS.indices.joinToString("\n\n") {
            "${SUBJECTS[it]}:  ${if (all > 0) week[it] * 100 / all else 0}%  (${hours(week[it])})"
        }
        chart.invalidate()
    }

    private fun blockerOn() = Settings.Secure.getString(contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("$packageName/") == true

    private fun openSettings() = startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}

/** Seven days of study time, stacked by subject. */
class Chart(context: Context, private val store: Store) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val dates = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
        val most = maxOf(60, dates.maxOf { day -> SUBJECTS.sumOf { store.minutes(day, it) } })
        val slot = width / 7f
        val base = height - 28 * d
        brush.textSize = 11 * d
        dates.forEachIndexed { i, day ->
            var bottom = base
            var total = 0
            SUBJECTS.forEachIndexed { s, name ->
                val m = store.minutes(day, name)
                val h = m * (base - 30 * d) / most
                brush.color = COLORS[s]
                canvas.drawRect(slot * i + slot * 0.22f, bottom - h, slot * i + slot * 0.78f, bottom, brush)
                bottom -= h
                total += m
            }
            brush.color = Color.WHITE
            if (total > 0) canvas.drawText("%.1fh".format(total / 60f), slot * i + slot / 2, bottom - 6 * d, brush)
            brush.color = MUTED
            canvas.drawText(day.dayOfWeek.name.take(3), slot * i + slot / 2, height - 9 * d, brush)
        }
    }
}
