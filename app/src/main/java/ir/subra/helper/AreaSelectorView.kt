package ir.subra.helper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class AreaSelectorView(
    context: Context,
    private val layoutSpec: GridLayoutSpec,
    initialRawRect: RectF?,
    private val onSelected: (RectF) -> Unit,
    private val onCancel: () -> Unit
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val handleRadius = 18f * density
    private val touchSlop = 38f * density

    private val box = RectF()
    private var initialized = false
    private val pendingInitialRawRect = initialRawRect

    private val confirmBtnRect = RectF()
    private val cancelBtnRect = RectF()

    private enum class DragMode { NONE, MOVE, TL, TR, BL, BR }
    private var dragMode = DragMode.NONE
    private var lastX = 0f
    private var lastY = 0f

    private val bgPaint = Paint().apply {
        color = Color.argb(115, 0, 0, 0)
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676")
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 41, 182, 246)
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676")
        style = Paint.Style.FILL
    }

    private val handleInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val confirmBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4CAF50")
    }

    private val cancelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E53935")
    }

    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 15f * density
        textAlign = Paint.Align.CENTER
    }

    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized && w > 0 && h > 0) {
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            if (pendingInitialRawRect != null) {
                box.set(
                    pendingInitialRawRect.left - loc[0],
                    pendingInitialRawRect.top - loc[1],
                    pendingInitialRawRect.right - loc[0],
                    pendingInitialRawRect.bottom - loc[1]
                )
            } else {
                val marginX = w * 0.08f
                val boxW = w - 2 * marginX
                val boxH = boxW * (layoutSpec.rows.toFloat() / layoutSpec.cols.toFloat())
                val top = (h - boxH) / 2f
                box.set(marginX, top, w - marginX, top + boxH)
            }
            initialized = true
        }

        val btnW = 120f * density
        val btnH = 44f * density
        val bottomY = h - 42f * density
        val centerX = w / 2f
        val gap = 14f * density

        confirmBtnRect.set(centerX + gap / 2f, bottomY - btnH, centerX + gap / 2f + btnW, bottomY)
        cancelBtnRect.set(centerX - gap / 2f - btnW, bottomY - btnH, centerX - gap / 2f, bottomY)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        canvas.drawText(
            "گوشه‌های سبز را بکشید تا مربع‌های آبی دقیق روی کارت‌ها بیفتند (${layoutSpec.mode} تایی)",
            width / 2f,
            52f * density,
            hintTextPaint
        )

        // Draw cells preview
        val cellW = box.width() / layoutSpec.cols
        val cellH = box.height() / layoutSpec.rows
        for (cell in layoutSpec.cells) {
            val cx1 = box.left + cell.colPos * cellW + cellW * 0.08f
            val cy1 = box.top + cell.row * cellH + cellH * 0.08f
            val cx2 = box.left + (cell.colPos + 1f) * cellW - cellW * 0.08f
            val cy2 = box.top + (cell.row + 1) * cellH - cellH * 0.08f
            canvas.drawRect(cx1, cy1, cx2, cy2, cellPaint)
        }

        // Draw outer border
        canvas.drawRect(box, borderPaint)

        // Draw 4 corner handles
        val corners = arrayOf(
            box.left to box.top,
            box.right to box.top,
            box.left to box.bottom,
            box.right to box.bottom
        )
        for ((cx, cy) in corners) {
            canvas.drawCircle(cx, cy, handleRadius, handlePaint)
            canvas.drawCircle(cx, cy, handleRadius * 0.45f, handleInnerPaint)
        }

        // Draw Confirm & Cancel buttons
        val r = 10f * density
        canvas.drawRoundRect(confirmBtnRect, r, r, confirmBgPaint)
        canvas.drawRoundRect(cancelBtnRect, r, r, cancelBgPaint)

        val textOffset = 5.5f * density
        canvas.drawText("تایید کادر", confirmBtnRect.centerX(), confirmBtnRect.centerY() + textOffset, btnTextPaint)
        canvas.drawText("انصراف", cancelBtnRect.centerX(), cancelBtnRect.centerY() + textOffset, btnTextPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (confirmBtnRect.contains(x, y)) {
                    val loc = IntArray(2)
                    getLocationOnScreen(loc)
                    val rawRect = RectF(
                        box.left + loc[0],
                        box.top + loc[1],
                        box.right + loc[0],
                        box.bottom + loc[1]
                    )
                    onSelected(rawRect)
                    return true
                }
                if (cancelBtnRect.contains(x, y)) {
                    onCancel()
                    return true
                }

                dragMode = when {
                    hypot(x - box.left, y - box.top) <= touchSlop -> DragMode.TL
                    hypot(x - box.right, y - box.top) <= touchSlop -> DragMode.TR
                    hypot(x - box.left, y - box.bottom) <= touchSlop -> DragMode.BL
                    hypot(x - box.right, y - box.bottom) <= touchSlop -> DragMode.BR
                    box.contains(x, y) -> DragMode.MOVE
                    else -> DragMode.NONE
                }
                lastX = x
                lastY = y
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = x - lastX
                val dy = y - lastY
                val minSize = 120f * density

                when (dragMode) {
                    DragMode.TL -> {
                        box.left = min(box.right - minSize, max(0f, box.left + dx))
                        box.top = min(box.bottom - minSize, max(0f, box.top + dy))
                    }
                    DragMode.TR -> {
                        box.right = max(box.left + minSize, min(width.toFloat(), box.right + dx))
                        box.top = min(box.bottom - minSize, max(0f, box.top + dy))
                    }
                    DragMode.BL -> {
                        box.left = min(box.right - minSize, max(0f, box.left + dx))
                        box.bottom = max(box.top + minSize, min(height.toFloat(), box.bottom + dy))
                    }
                    DragMode.BR -> {
                        box.right = max(box.left + minSize, min(width.toFloat(), box.right + dx))
                        box.bottom = max(box.top + minSize, min(height.toFloat(), box.bottom + dy))
                    }
                    DragMode.MOVE -> {
                        val newLeft = max(0f, min(width - box.width(), box.left + dx))
                        val newTop = max(0f, min(height - box.height(), box.top + dy))
                        box.offsetTo(newLeft, newTop)
                    }
                    DragMode.NONE -> {}
                }

                lastX = x
                lastY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragMode = DragMode.NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
