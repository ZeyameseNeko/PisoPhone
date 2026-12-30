package com.projectserahpisorent.launcher.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.*
import android.widget.*
import com.projectserahpisorent.launcher.R

class AppGridAdapter(
    private val ctx: Context,
    private val apps: List<Triple<String, String, Drawable>>
) : BaseAdapter() {
    private val inflater = LayoutInflater.from(ctx)
    private val shaped = HashMap<String, Drawable>()

    /** Gives every app icon the same rounded-square shape and outline. */
    private fun sameShape(icon: Drawable): Drawable {
        val dp = ctx.resources.displayMetrics.density
        val size = (56 * dp).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(dp / 2, dp / 2, size - dp / 2, size - dp / 2)
        val path = Path().apply { addRoundRect(rect, 14 * dp, 14 * dp, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawColor(Color.WHITE)
        if (icon is AdaptiveIconDrawable) {
            // Adaptive layers are 1.5x the visible area
            listOfNotNull(icon.background, icon.foreground).forEach {
                it.setBounds(-size / 4, -size / 4, size + size / 4, size + size / 4)
                it.draw(canvas)
            }
        } else {
            val inset = size / 10
            icon.setBounds(inset, inset, size - inset, size - inset)
            icon.draw(canvas)
        }
        canvas.restore()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp
            color = Color.parseColor("#DDE3E6")
        })
        return BitmapDrawable(ctx.resources, bitmap)
    }
    override fun getCount() = apps.size
    override fun getItem(pos: Int) = apps[pos]
    override fun getItemId(pos: Int) = pos.toLong()
    override fun getView(pos: Int, convert: View?, parent: ViewGroup): View {
        val v = convert ?: inflater.inflate(R.layout.item_app, parent, false)
        val (label, pkg, icon) = apps[pos]
        v.findViewById<ImageView>(R.id.iv_app_icon).setImageDrawable(shaped.getOrPut(pkg) { sameShape(icon) })
        v.findViewById<TextView>(R.id.tv_app_label).text = label
        v.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.90f).scaleY(0.90f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
        return v
    }
}
