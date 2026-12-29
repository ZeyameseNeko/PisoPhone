package com.projectserahpisorent.launcher.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View

/** Two bars per slot: previous period (light) and selected period (dark). Tap a bar to see its amount. */
class EarningsChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var labels = listOf<String>()
    private var current = IntArray(0)
    private var previous = IntArray(0)
    /** Tapped bar: slot number and whether it is the selected period's bar. */
    private var picked: Pair<Int, Boolean>? = null

    private val dp = resources.displayMetrics.density
    private fun fill(hex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
    private val currentPaint = fill("#0288D1")
    private val previousPaint = fill("#B3E5FC")
    private val popupPaint = fill("#263238")
    private val gridPaint = fill("#ECEFF1").apply { strokeWidth = dp }
    private val textPaint = fill("#607D8B").apply {
        textSize = 11 * dp
        textAlign = Paint.Align.CENTER
    }
    private val popupText = fill("#FFFFFF").apply {
        textSize = 13 * dp
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (labels.isEmpty()) return false
            val slot = width / labels.size.toFloat()
            val i = (e.x / slot).toInt().coerceIn(0, labels.size - 1)
            val tapped = i to (e.x >= slot * i + slot / 2)
            picked = if (picked == tapped) null else tapped
            val amount = if (tapped.second) current[i] else previous[i]
            announceForAccessibility("${labels[i]} ₱$amount")
            invalidate()
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent) = taps.onTouchEvent(event) || super.onTouchEvent(event)

    fun setData(labels: List<String>, current: IntArray, previous: IntArray) {
        this.labels = labels
        this.current = current
        this.previous = previous
        picked = null
        contentDescription = labels.indices.joinToString { "${labels[it]} ₱${current[it]}" }
        requestLayout()
        invalidate()
    }

    /** Width of one day or month. Month and year grow wider than the screen and scroll. */
    private fun minSlot() = if (labels.size > 12) 44 * dp else if (labels.size > 7) 56 * dp else 0f

    /** Scroll position that puts a bar near the middle of the screen. */
    fun scrollFor(index: Int, screenWidth: Int): Int =
        if (labels.isEmpty()) 0
        else (width / labels.size.toFloat() * (index + 0.5f) - screenWidth / 2f).toInt().coerceAtLeast(0)

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val wanted = (labels.size * minSlot()).toInt()
        val w = if (MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY)
            MeasureSpec.getSize(widthSpec) else wanted
        setMeasuredDimension(w, MeasureSpec.getSize(heightSpec))
    }

    override fun onDraw(canvas: Canvas) {
        if (labels.isEmpty()) return
        val top = 12 * dp
        val bottom = height - 24 * dp
        val peak = maxOf(current.maxOrNull() ?: 0, previous.maxOrNull() ?: 0, 1)
        val slot = width / labels.size.toFloat()
        val bar = minOf(slot * 0.36f, 18 * dp)
        val gap = dp
        fun barTop(value: Int) = bottom - (bottom - top) * value / peak

        for (line in 0..4) {
            val y = top + (bottom - top) * line / 4
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
        }

        fun drawBar(left: Float, value: Int, paint: Paint) {
            if (value <= 0) return
            val y = barTop(value)
            val r = minOf(4 * dp, (bottom - y) / 2)
            canvas.drawRoundRect(RectF(left, y, left + bar, bottom), r, r, paint)
            canvas.drawRect(left, bottom - r, left + bar, bottom, paint) // flat base
        }

        labels.indices.forEach { i ->
            val center = slot * i + slot / 2
            drawBar(center - bar - gap, previous[i], previousPaint)
            drawBar(center + gap, current[i], currentPaint)
            canvas.drawText(labels[i], center, height - 6 * dp, textPaint)
        }

        // Popup sits on the middle of the tapped bar, kept inside the chart
        val (i, isCurrent) = picked ?: return
        val value = if (isCurrent) current[i] else previous[i]
        val text = "₱$value"
        val half = popupText.measureText(text) / 2 + 10 * dp
        val barCenter = slot * i + slot / 2 + (if (isCurrent) 1 else -1) * (gap + bar / 2)
        val x = barCenter.coerceIn(half, maxOf(half, width - half))
        val y = ((barTop(value) + bottom) / 2).coerceIn(top + 13 * dp, bottom - 13 * dp)
        canvas.drawRoundRect(RectF(x - half, y - 13 * dp, x + half, y + 13 * dp), 13 * dp, 13 * dp, popupPaint)
        canvas.drawText(text, x, y + 4.5f * dp, popupText)
    }
}
