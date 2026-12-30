package com.pdfly.editor

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

enum class ToolMode { VIEW, TEXT, HIGHLIGHT, DRAW }
data class Mark(val mode: ToolMode, val points: MutableList<PointF>, val text: String = "")

class PdfPageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    var pageBitmap: Bitmap? = null
        set(value) { field = value; invalidate() }
    var mode: ToolMode = ToolMode.VIEW
    var textToPlace: String = ""
    val marks = mutableListOf<Mark>()
    private var active: Mark? = null
    private var scale = 1f
    private var left = 0f
    private var top = 0f
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = pageBitmap ?: return
        scale = min(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val w = bmp.width * scale; val h = bmp.height * scale
        left = (width - w) / 2f; top = (height - h) / 2f
        canvas.drawColor(Color.rgb(221, 227, 237))
        canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), pagePaint)
        marks.forEach { drawMark(canvas, it) }
        active?.let { drawMark(canvas, it) }
    }

    private fun drawMark(canvas: Canvas, mark: Mark) {
        if (mark.points.isEmpty()) return
        val p = mark.points.map { PointF(left + it.x * pageBitmap!!.width * scale, top + it.y * pageBitmap!!.height * scale) }
        when (mark.mode) {
            ToolMode.TEXT -> {
                markPaint.color = Color.rgb(25, 45, 80); markPaint.textSize = 20f; markPaint.style = Paint.Style.FILL
                canvas.drawText(mark.text, p[0].x, p[0].y, markPaint)
            }
            ToolMode.HIGHLIGHT -> {
                markPaint.color = 0x66FFDE59; markPaint.strokeWidth = 18f; markPaint.style = Paint.Style.STROKE
                if (p.size > 1) canvas.drawLine(p.first().x, p.first().y, p.last().x, p.last().y, markPaint)
                else canvas.drawCircle(p[0].x, p[0].y, 10f, markPaint)
            }
            ToolMode.DRAW -> {
                markPaint.color = Color.rgb(30, 75, 160); markPaint.strokeWidth = 3.5f; markPaint.style = Paint.Style.STROKE
                if (p.size == 1) canvas.drawCircle(p[0].x, p[0].y, 1.8f, markPaint)
                else { val path = Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) } }; canvas.drawPath(path, markPaint) }
            }
            else -> Unit
        }
        markPaint.style = Paint.Style.FILL
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val bmp = pageBitmap ?: return false
        val x = ((event.x - left) / (bmp.width * scale)).coerceIn(0f, 1f)
        val y = ((event.y - top) / (bmp.height * scale)).coerceIn(0f, 1f)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { if (mode == ToolMode.TEXT) { marks.add(Mark(ToolMode.TEXT, mutableListOf(PointF(x, y)), textToPlace)); mode = ToolMode.VIEW; invalidate(); return true }; if (mode != ToolMode.VIEW) { active = Mark(mode, mutableListOf(PointF(x, y))); invalidate(); return true } }
            MotionEvent.ACTION_MOVE -> { active?.points?.add(PointF(x, y)); invalidate(); return true }
            MotionEvent.ACTION_UP -> { active?.let { it.points.add(PointF(x, y)); marks.add(it) }; active = null; invalidate(); return true }
        }
        return mode != ToolMode.VIEW
    }
}
