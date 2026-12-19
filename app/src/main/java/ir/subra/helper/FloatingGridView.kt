package ir.subra.helper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

class FloatingGridView(context: Context) : View(context) {

    var layoutSpec: GridLayoutSpec = GridLayouts.getLayout(18)
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var compactMode: Boolean = true
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    val thumbnails = mutableMapOf<Int, Bitmap>()
    val pairColors = mutableMapOf<Int, Int>()

    private val density = context.resources.displayMetrics.density

    private val closedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#29B6F6")
        style = Paint.Style.FILL
    }

    private val closedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0288D1")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val openFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val pairBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E1F5FE")
        textSize = 8f * density
        textAlign = Paint.Align.CENTER
    }

    private val cellPx: Float
        get() {
            val base = when (layoutSpec.mode) {
                18 -> if (compactMode) 23f else 33f
                24 -> if (compactMode) 21f else 30f
                else -> if (compactMode) 19f else 27f
            }
            return base * density
        }

    private val gapPx: Float
        get() = (if (compactMode) 2.5f else 3.5f) * density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = (layoutSpec.cols * cellPx + (layoutSpec.cols + 1) * gapPx).toInt()
        val h = (layoutSpec.rows * cellPx + (layoutSpec.rows + 1) * gapPx).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cSize = cellPx
        val gap = gapPx
        val radius = 4f * density

        for (cell in layoutSpec.cells) {
            val left = gap + cell.colPos * (cSize + gap)
            val top = gap + cell.row * (cSize + gap)
            val rect = RectF(left, top, left + cSize, top + cSize)

            val bmp = thumbnails[cell.index]
            if (bmp != null && !bmp.isRecycled) {
                canvas.drawRoundRect(rect, radius, radius, openFillPaint)
                val pad = (2f * density).toInt()
                val dst = Rect(
                    rect.left.toInt() + pad,
                    rect.top.toInt() + pad,
                    rect.right.toInt() - pad,
                    rect.bottom.toInt() - pad
                )
                canvas.drawBitmap(bmp, null, dst, null)
            } else {
                canvas.drawRoundRect(rect, radius, radius, closedFillPaint)
                canvas.drawText(
                    cell.index.toString(),
                    rect.centerX(),
                    rect.centerY() + 3f * density,
                    textPaint
                )
            }

            val pColor = pairColors[cell.index]
            if (pColor != null) {
                pairBorderPaint.color = pColor
                canvas.drawRoundRect(rect, radius, radius, pairBorderPaint)
            } else {
                canvas.drawRoundRect(rect, radius, radius, closedStrokePaint)
            }
        }
    }

    fun clearCards() {
        thumbnails.values.forEach { if (!it.isRecycled) it.recycle() }
        thumbnails.clear()
        pairColors.clear()
        invalidate()
    }
}
