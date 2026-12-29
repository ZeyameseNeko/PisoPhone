package com.projectserahpisorent.launcher.activities

import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.ArrayAdapter
import android.widget.HorizontalScrollView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.projectserahpisorent.launcher.R
import com.projectserahpisorent.launcher.db.AppDatabase
import com.projectserahpisorent.launcher.db.TransactionEntity
import com.projectserahpisorent.launcher.utils.EarningsPeriod
import com.projectserahpisorent.launcher.utils.EarningsPeriod.Type
import com.projectserahpisorent.launcher.views.EarningsChartView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** Filter, chart and transaction list on the Earnings tab. */
class EarningsSection(
    private val activity: AppCompatActivity,
    private val list: ListView,
    private val scope: CoroutineScope
) {
    private var type = Type.WEEK
    private var date: LocalDate = LocalDate.now()
    private var job: Job? = null

    private val header: View = activity.layoutInflater.inflate(R.layout.header_earnings, list, false)
    private val tabs = mapOf(
        Type.WEEK to text(R.id.filter_week),
        Type.MONTH to text(R.id.filter_month), Type.YEAR to text(R.id.filter_year)
    )
    private val chart: EarningsChartView = header.findViewById(R.id.chart_earnings)

    private val chartScroll: HorizontalScrollView = header.findViewById(R.id.scroll_chart)
    private var shownPeriod = ""
    private var oldest: LocalDate = LocalDate.now()

    private fun text(id: Int): TextView = header.findViewById(id)

    init {
        list.addHeaderView(header, null, false)
        tabs.forEach { (t, view) -> view.setOnClickListener { type = t; load() } }
        text(R.id.btn_period_prev).setOnClickListener { date = EarningsPeriod.shift(type, date, -1); load() }
        text(R.id.btn_period_next).setOnClickListener { date = EarningsPeriod.shift(type, date, 1); load() }
        // Tap the title to pick a week, month or year
        text(R.id.tv_period_title).setOnClickListener {
            PeriodPicker.show(activity, type, date, oldest) { picked ->
                date = picked
                load()
            }
        }
    }

    fun load() {
        job?.cancel()
        job = scope.launch {
            val dao = AppDatabase.get(activity).transactionDao()
            limitDate(dao.firstTimestamp())
            val (from, to) = EarningsPeriod.range(type, date)
            val prevDate = EarningsPeriod.shift(type, date, -1)
            val (prevFrom, prevTo) = EarningsPeriod.range(type, prevDate)
            val rows = dao.getBetween(from, to)
            val prevRows = dao.getBetween(prevFrom, prevTo)
            show(rows, prevRows, prevDate)
        }
    }

    /** No future periods, and nothing older than the records (but last period is always allowed). */
    private fun limitDate(firstTimestamp: Long?) {
        val today = LocalDate.now()
        val first = firstTimestamp?.let {
            java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        }
        oldest = EarningsPeriod.oldestStart(type, today, first)
        if (date.isAfter(today)) date = today
        if (date.isBefore(oldest)) date = oldest

        val start = EarningsPeriod.start(type, date)
        setArrow(R.id.btn_period_prev, start.isAfter(oldest))
        setArrow(R.id.btn_period_next, start.isBefore(EarningsPeriod.start(type, today)))
    }

    private fun setArrow(id: Int, enabled: Boolean) {
        val arrow = text(id)
        arrow.isEnabled = enabled
        arrow.alpha = if (enabled) 1f else 0.25f
    }

    private fun buckets(rows: List<TransactionEntity>, size: Int): IntArray {
        val out = IntArray(size)
        // A shorter previous month has fewer days, so extra slots simply stay at zero
        rows.forEach {
            val i = EarningsPeriod.bucketIndex(type, it.timestamp)
            if (i < size) out[i] += it.amountPeso
        }
        return out
    }

    private fun show(rows: List<TransactionEntity>, prevRows: List<TransactionEntity>, prevDate: LocalDate) {
        val on = activity.getColor(R.color.brand_primary)
        val off = activity.getColor(R.color.text_secondary)
        tabs.forEach { (t, view) ->
            view.setTextColor(if (t == type) on else off)
            view.setBackgroundColor(if (t == type) android.graphics.Color.WHITE else 0)
        }

        val labels = EarningsPeriod.bucketLabels(type, date)
        chart.setData(labels, buckets(rows, labels.size), buckets(prevRows, labels.size))

        val isNow = EarningsPeriod.start(type, date) == EarningsPeriod.start(type, LocalDate.now())
        val unit = type.name.lowercase(Locale.US)
        text(R.id.tv_legend_current).text = if (isNow) "This $unit" else "Selected $unit"
        text(R.id.tv_legend_previous).text = if (isNow) "Last $unit" else "${unit.replaceFirstChar { it.uppercase() }} before"

        // On a new month or year, jump to today (or back to the start for other periods)
        val period = "$type ${EarningsPeriod.start(type, date)}"
        if (period != shownPeriod) {
            shownPeriod = period
            val isCurrent = EarningsPeriod.start(type, date) == EarningsPeriod.start(type, LocalDate.now())
            val today = EarningsPeriod.bucketIndex(type, System.currentTimeMillis())
            chartScroll.post {
                chartScroll.scrollTo(if (isCurrent) chart.scrollFor(today, chartScroll.width) else 0, 0)
            }
        }

        // The chart drops the extra days of a longer previous month,
        // but the totals below still count every sale.
        val total = rows.sumOf { it.amountPeso }
        val prevTotal = prevRows.sumOf { it.amountPeso }

        text(R.id.tv_period_title).text = EarningsPeriod.title(type, date) + "  ▾"
        text(R.id.tv_period_total).text =
            "₱$total  •  ${rows.size} ${if (rows.size == 1) "session" else "sessions"}"
        val compare = SpannableStringBuilder("vs ₱$prevTotal in ${EarningsPeriod.title(type, prevDate)}")
        if (prevTotal > 0) {
            val percent = (total - prevTotal) * 100 / prevTotal
            val color = when {
                percent > 0 -> R.color.green_500
                percent < 0 -> R.color.red_400
                else -> R.color.text_secondary
            }
            val from = compare.length
            compare.append("  (%+d%%)".format(percent))
            compare.setSpan(ForegroundColorSpan(activity.getColor(color)), from, compare.length, 0)
        }
        text(R.id.tv_period_compare).text = compare
        text(R.id.tv_period_empty).visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE

        val sdf = SimpleDateFormat("MMM d  h:mm a", Locale.getDefault())
        val lines = rows.map {
            "₱${it.amountPeso}  •  ${it.durationMinutes}min  •  ${sdf.format(Date(it.timestamp))}"
        }
        // Keep the scroll position when only the filter changes
        val position = list.firstVisiblePosition
        val offset = list.getChildAt(0)?.top ?: 0
        list.adapter = ArrayAdapter(activity, R.layout.item_transaction, R.id.tv_tx_label, lines)
        list.setSelectionFromTop(position, offset)
    }
}
