package com.projectserahpisorent.launcher.activities

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.projectserahpisorent.launcher.R
import com.projectserahpisorent.launcher.utils.EarningsPeriod
import com.projectserahpisorent.launcher.utils.EarningsPeriod.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Picks a whole week, month or year. Nothing before [oldest] or after today can be chosen. */
object PeriodPicker {

    fun show(
        activity: AppCompatActivity, type: Type, selected: LocalDate,
        oldest: LocalDate, onPick: (LocalDate) -> Unit
    ) {
        val view = activity.layoutInflater.inflate(R.layout.dialog_period_picker, null)
        val title: TextView = view.findViewById(R.id.tv_picker_title)
        val page: TextView = view.findViewById(R.id.tv_picker_page)
        val prev: TextView = view.findViewById(R.id.btn_picker_prev)
        val next: TextView = view.findViewById(R.id.btn_picker_next)
        val grid: LinearLayout = view.findViewById(R.id.picker_grid)

        val first = EarningsPeriod.start(type, oldest)
        val last = EarningsPeriod.start(type, LocalDate.now())
        val chosen = EarningsPeriod.start(type, selected)
        // Weeks are listed one month at a time, months one year at a time
        var shown = if (type == Type.WEEK) chosen.withDayOfMonth(1) else chosen.withDayOfYear(1)

        val dialog = AlertDialog.Builder(activity).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        fun format(pattern: String, d: LocalDate) = DateTimeFormatter.ofPattern(pattern, Locale.US).format(d)
        val dp = activity.resources.displayMetrics.density

        fun cell(label: String, start: LocalDate) = TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 15f
            val isChosen = start == chosen
            setBackgroundResource(if (isChosen) R.drawable.bg_btn_amber else R.drawable.bg_input)
            setTextColor(if (isChosen) android.graphics.Color.WHITE else activity.getColor(R.color.text_primary))
            val allowed = !start.isBefore(first) && !start.isAfter(last)
            isEnabled = allowed
            alpha = if (allowed) 1f else 0.3f
            setOnClickListener { dialog.dismiss(); onPick(start) }
        }

        fun arrow(button: TextView, enabled: Boolean) {
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.25f
        }

        fun draw() {
            val cells: List<View>
            val columns: Int
            when (type) {
                Type.WEEK -> {
                    title.text = "Select week"
                    page.text = format("MMMM yyyy", shown)
                    var monday = EarningsPeriod.start(Type.WEEK, shown)
                    if (monday.isBefore(shown)) monday = monday.plusWeeks(1)
                    cells = generateSequence(monday) { it.plusWeeks(1) }
                        .takeWhile { it.month == shown.month }
                        .map { cell("${format("MMM d", it)} – ${format("MMM d", it.plusDays(6))}", it) }
                        .toList()
                    columns = 1
                    arrow(prev, shown.isAfter(first.withDayOfMonth(1)))
                    arrow(next, shown.isBefore(last.withDayOfMonth(1)))
                }
                Type.MONTH -> {
                    title.text = "Select month"
                    page.text = shown.year.toString()
                    cells = (1..12).map { cell(format("MMM", shown.withMonth(it)), shown.withMonth(it)) }
                    columns = 3
                    arrow(prev, shown.year > first.year)
                    arrow(next, shown.year < last.year)
                }
                else -> {
                    title.text = "Select year"
                    cells = (first.year..last.year).map { cell(it.toString(), LocalDate.of(it, 1, 1)) }
                    columns = 3
                    listOf(page, prev, next).forEach { (it.parent as View).visibility = View.GONE }
                }
            }
            grid.removeAllViews()
            cells.chunked(columns).forEach { items ->
                val row = LinearLayout(activity)
                for (i in 0 until columns) {
                    val params = LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f)
                    params.setMargins((4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
                    row.addView(items.getOrNull(i) ?: View(activity), params)
                }
                grid.addView(row)
            }
        }

        fun turn(step: Long) {
            shown = if (type == Type.WEEK) shown.plusMonths(step) else shown.plusYears(step)
            draw()
        }
        prev.setOnClickListener { turn(-1) }
        next.setOnClickListener { turn(1) }
        view.findViewById<View>(R.id.btn_picker_cancel).setOnClickListener { dialog.dismiss() }

        draw()
        dialog.show()
    }
}
