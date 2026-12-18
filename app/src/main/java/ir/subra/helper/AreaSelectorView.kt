package ir.subra.helper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AreaSelectorView(
    context: Context,
    private val layoutSpec: GridLayoutSpec,
    private val onSelected: (RectF) -> Unit,
    private val onCancel: () -> Unit
) : View(context) {

    private var startX = 0f
    private var startY = 0f
    private var curX = 0f
    private var curY = 0f
    private var dragging = false

    private val bgPaint = Paint().apply {
        color = Color.argb(110, 0, 0, 0)
    }

    private val borderPaint = Paint().apply {
        color = Color.parseColor("#00E676")
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    private val cellPaint = Paint().apply {
        color = Color.argb(170, 41, 182, 246)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 42f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        canvas.drawText(
            "انگشت را از گوشه بالا-چپ تا پایین-راست جدول بکشید (${layoutSpec.mode} تایی)",
            width / 2f,
            130f,
            textPaint
        )

        if (dragging) {
            val left = min(startX, curX)
            val top = min(startY, curY)
            val right = max(startX, curX)
            val bottom = max(startY, curY)
            val rect = RectF(left, top, right, bottom)
            canvas.drawRect(rect, borderPaint)

            val w = rect.width()
            val h = rect.height()
            if (w > 40f && h > 40f) {
                val cellW = w / layoutSpec.cols
                val cellH = h / layoutSpec.rows
                for (cell in layoutSpec.cells) {
                    val cx1 = left + cell.colPos * cellW + cellW * 0.08f
                    val cy1 = top + cell.row * cellH + cellH * 0.08f
                    val cx2 = left + (cell.colPos + 1f) * cellW - cellW * 0.08f
                    val cy2 = top + (cell.row + 1) * cellH - cellH * 0.08f
                    canvas.drawRect(cx1, cy1, cx2, cy2, cellPaint)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                curX = startX
                curY = startY
                dragging = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                curX = event.rawX
                curY = event.rawY
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                dragging = false
                val left = min(startX, curX)
                val top = min(startY, curY)
                val right = max(startX, curX)
                val bottom = max(startY, curY)
                if (abs(right - left) > 80f && abs(bottom - top) > 80f) {
                    onSelected(RectF(left, top, right, bottom))
                } else {
                    onCancel()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
