package ph.tundra.translate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View

/** A translated label: a blurred patch of what was on screen, with English on top. */
class Label(val box: Box, val patch: Bitmap, val averageColor: Int, val lineHeight: Int, val english: String) {
    var layout: StaticLayout? = null
}

class OverlayView(context: Context) : View(context) {
    private var labels: List<Label> = emptyList()
    private val patchPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val location = IntArray(2)
    private val clip = Path()
    private val rect = RectF()
    private val minText = 7f * resources.displayMetrics.scaledDensity

    val isShowing get() = labels.isNotEmpty()

    fun show(new: List<Label>) {
        new.forEach { if (it.layout == null) it.layout = fit(it) }
        labels = new
        invalidate()
    }

    fun clear() {
        if (labels.isEmpty()) return
        labels = emptyList()
        invalidate()
    }

    private fun fit(l: Label): StaticLayout {
        val c = l.averageColor
        val light = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c) > 140
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (light) Color.rgb(20, 20, 20) else Color.WHITE
        }
        val width = (l.box.width - 4).coerceAtLeast(1)
        var size = maxOf(l.lineHeight * 0.82f, minText)
        while (true) {
            paint.textSize = size
            val layout = build(l.english, paint, width, Int.MAX_VALUE)
            if (layout.height <= l.box.height) return layout
            if (size <= minText) {
                val lines = (l.box.height / (layout.height / layout.lineCount)).coerceAtLeast(1)
                return build(l.english, paint, width, lines)
            }
            size = maxOf(size * 0.92f, minText)
        }
    }

    private fun build(text: String, paint: TextPaint, width: Int, maxLines: Int) =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(location)
        canvas.translate(-location[0].toFloat(), -location[1].toFloat())
        for (l in labels) {
            rect.set(l.box.left.toFloat(), l.box.top.toFloat(), l.box.right.toFloat(), l.box.bottom.toFloat())
            val r = l.lineHeight * 0.18f
            canvas.save()
            clip.rewind()
            clip.addRoundRect(rect, r, r, Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawBitmap(l.patch, null, rect, patchPaint)
            tint.color = (l.averageColor and 0xFFFFFF) or (0xD2 shl 24)
            canvas.drawRect(rect, tint)
            canvas.restore()
            val t = l.layout ?: continue
            canvas.save()
            canvas.translate(rect.left + 2, rect.top + ((rect.height() - t.height) / 2f).coerceAtLeast(0f))
            t.draw(canvas)
            canvas.restore()
        }
    }
}
