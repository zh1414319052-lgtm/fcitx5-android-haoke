/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.handwriting

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.utils.alpha
import splitties.dimensions.dp
import kotlin.math.hypot

/**
 * Smooth quadratic-Bezier handwriting canvas with subtle Mi-zi-ge guide lines,
 * finger + active stylus (S-Pen) pressure tuning, undo-last-stroke and instant stroke callbacks.
 */
@SuppressLint("ViewConstructor")
class HandwritingCanvasView(
    context: Context,
    private val theme: Theme
) : View(context) {

    var onStrokesChanged: ((strokes: List<List<PointF>>, width: Float, height: Float) -> Unit)? = null

    private data class VisualStroke(
        val points: MutableList<PointF>,
        val path: Path,
        val baseWidthPx: Float
    )

    private val strokes = ArrayList<VisualStroke>()
    private var activeStroke: VisualStroke? = null
    private var lastX = 0f
    private var lastY = 0f

    private val boardRect = RectF()
    private val cornerRadiusPx = dp(10f)
    private val baseStrokeWidthPx = dp(4.5f)
    private val minMoveDistPx = dp(1.5f)
    private val hintText = context.getString(R.string.handwriting_canvas_hint)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = theme.keyBackgroundColor
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = theme.dividerColor
    }

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = theme.altKeyTextColor.alpha(0.22f)
        pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(5f)), 0f)
    }

    private val diagGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.8f)
        color = theme.altKeyTextColor.alpha(0.12f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(6f)), 0f)
    }

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.altKeyTextColor.alpha(0.45f)
        textSize = dp(14f)
        textAlign = Paint.Align.CENTER
    }

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = theme.keyTextColor
        strokeWidth = baseStrokeWidthPx
    }

    val hasStrokes: Boolean
        get() = strokes.isNotEmpty()

    fun undoLastStroke() {
        if (strokes.isEmpty()) return
        strokes.removeAt(strokes.lastIndex)
        activeStroke = null
        invalidate()
        emitSnapshot()
    }

    fun clear() {
        if (strokes.isEmpty() && activeStroke == null) return
        strokes.clear()
        activeStroke = null
        invalidate()
        emitSnapshot()
    }

    private fun emitSnapshot() {
        val snapshot = strokes.map { st ->
            st.points.map { PointF(it.x, it.y) }
        }
        onStrokesChanged?.invoke(snapshot, width.toFloat(), height.toFloat())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = dp(2f)
        boardRect.set(inset, inset, (w - inset).coerceAtLeast(inset), (h - inset).coerceAtLeast(inset))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRoundRect(boardRect, cornerRadiusPx, cornerRadiusPx, bgPaint)
        canvas.drawRoundRect(boardRect, cornerRadiusPx, cornerRadiusPx, borderPaint)

        // Subtle Mi-zi-ge reference crosshairs and diagonals inside the writing area
        val cx = boardRect.centerX()
        val cy = boardRect.centerY()
        val pad = dp(8f)
        canvas.drawLine(boardRect.left + pad, boardRect.top + pad, boardRect.right - pad, boardRect.bottom - pad, diagGuidePaint)
        canvas.drawLine(boardRect.right - pad, boardRect.top + pad, boardRect.left + pad, boardRect.bottom - pad, diagGuidePaint)
        canvas.drawLine(boardRect.left + pad, cy, boardRect.right - pad, cy, guidePaint)
        canvas.drawLine(cx, boardRect.top + pad, cx, boardRect.bottom - pad, guidePaint)

        if (strokes.isEmpty()) {
            val fm = hintPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(hintText, cx, baseline, hintPaint)
            return
        }

        for (st in strokes) {
            inkPaint.strokeWidth = st.baseWidthPx
            if (st.points.size == 1) {
                canvas.drawPoint(st.points[0].x, st.points[0].y, inkPaint)
            } else {
                canvas.drawPath(st.path, inkPaint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x.coerceIn(boardRect.left, boardRect.right)
        val y = event.y.coerceIn(boardRect.top, boardRect.bottom)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
                val pressureFactor = if (isStylus && event.pressure > 0.05f) {
                    (0.75f + event.pressure * 0.55f).coerceIn(0.75f, 1.35f)
                } else {
                    1.0f
                }
                val path = Path().apply { moveTo(x, y) }
                val pts = mutableListOf(PointF(x, y))
                val st = VisualStroke(pts, path, baseStrokeWidthPx * pressureFactor)
                strokes.add(st)
                activeStroke = st
                lastX = x
                lastY = y
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val st = activeStroke ?: return true
                // Process historical high-refresh stylus/touch samples for crisp curves
                val historySize = event.historySize
                for (h in 0 until historySize) {
                    val hx = event.getHistoricalX(h).coerceIn(boardRect.left, boardRect.right)
                    val hy = event.getHistoricalY(h).coerceIn(boardRect.top, boardRect.bottom)
                    appendPoint(st, hx, hy)
                }
                appendPoint(st, x, y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val st = activeStroke
                if (st != null) {
                    appendPoint(st, x, y)
                    st.path.lineTo(x, y)
                }
                activeStroke = null
                invalidate()
                emitSnapshot()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun appendPoint(st: VisualStroke, x: Float, y: Float) {
        if (hypot((x - lastX).toDouble(), (y - lastY).toDouble()) < minMoveDistPx) return
        val midX = (lastX + x) * 0.5f
        val midY = (lastY + y) * 0.5f
        st.path.quadTo(lastX, lastY, midX, midY)
        st.points.add(PointF(x, y))
        lastX = x
        lastY = y
    }
}
