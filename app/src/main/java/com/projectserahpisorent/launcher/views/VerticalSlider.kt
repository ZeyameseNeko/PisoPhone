package com.projectserahpisorent.launcher.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/** Tall rounded slider with an icon at the bottom, like the MIUI control centre. */
class VerticalSlider @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var max = 100
    var progress = 0
        set(value) { field = value.coerceIn(0, max); invalidate() }
    var icon = 0
    var onChange: (Int) -> Unit = {}

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#66000000") }
    private val level = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val clip = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = w * 0.34f
        clip.reset()
        clip.addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(0f, 0f, w, h, track)
        val fillTop = h - h * progress / max.coerceAtLeast(1)
        canvas.drawRect(0f, fillTop, w, h, level)
        canvas.restore()

        val drawable = context.getDrawable(icon)?.mutate() ?: return
        val size = (w * 0.42f).toInt()
        val left = (width - size) / 2
        val top = height - size - (w * 0.26f).toInt()
        // Dark icon on the white fill, white icon on the dark track
        drawable.setTint(if (fillTop < top + size / 2) Color.parseColor("#0288D1") else Color.WHITE)
        drawable.setBounds(left, top, left + size, top + size)
        drawable.draw(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val value = Math.round((1 - event.y / height).coerceIn(0f, 1f) * max)
            if (value != progress) {
                progress = value
                onChange(progress)
            }
        }
        return true
    }
}
