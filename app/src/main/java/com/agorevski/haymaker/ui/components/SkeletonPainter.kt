package com.agorevski.haymaker.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseIndex

/**
 * Draws a pose skeleton onto any android.graphics.Canvas (Compose overlay, SurfaceView fight
 * renderer, ...). Landmarks are PoseFrame mirror-view normalized coords; they are mapped into
 * [dst] (usually [fitRect] of the camera image inside the view). Allocation-free per call.
 */
class SkeletonPainter(
    var strokeWidth: Float = 8f,
    var jointRadius: Float = 7f,
    /** Joints/bones below this visibility are not drawn. */
    var minVisibility: Float = 0.15f,
    var goodColor: Int = 0xFF3CFF6E.toInt(),
    var okColor: Int = 0xFFFFD23F.toInt(),
    var badColor: Int = 0xFFFF4D4D.toInt(),
    var alpha: Int = 255,
) {
    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE }
    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun colorFor(visibility: Float): Int = when {
        visibility >= 0.8f -> goodColor
        visibility >= 0.5f -> okColor
        else -> badColor
    }

    fun draw(canvas: Canvas, landmarks: List<Landmark>, dst: RectF) {
        if (landmarks.size < PoseIndex.COUNT) return
        bonePaint.strokeWidth = strokeWidth
        for ((a, b) in PoseIndex.BONES) {
            val la = landmarks[a]; val lb = landmarks[b]
            val v = minOf(la.visibility, lb.visibility)
            if (v < minVisibility) continue
            bonePaint.color = colorFor(v); bonePaint.alpha = alpha
            canvas.drawLine(dst.left + la.x * dst.width(), dst.top + la.y * dst.height(), dst.left + lb.x * dst.width(), dst.top + lb.y * dst.height(), bonePaint)
        }
        for (i in 0 until PoseIndex.COUNT) {
            val l = landmarks[i]
            if (l.visibility < minVisibility) continue
            jointPaint.color = colorFor(l.visibility); jointPaint.alpha = alpha
            val r = if (i == PoseIndex.LEFT_WRIST || i == PoseIndex.RIGHT_WRIST || i == PoseIndex.NOSE) jointRadius * 1.6f else jointRadius
            canvas.drawCircle(dst.left + l.x * dst.width(), dst.top + l.y * dst.height(), r, jointPaint)
        }
    }

    companion object {
        /** FIT_CENTER rect of an image of size [imgW]x[imgH] inside a [viewW]x[viewH] view. */
        fun fitRect(viewW: Float, viewH: Float, imgW: Int, imgH: Int, out: RectF = RectF()): RectF {
            if (imgW <= 0 || imgH <= 0) return out.apply { set(0f, 0f, viewW, viewH) }
            val s = minOf(viewW / imgW, viewH / imgH)
            val w = imgW * s; val h = imgH * s
            out.set((viewW - w) / 2f, (viewH - h) / 2f, (viewW + w) / 2f, (viewH + h) / 2f)
            return out
        }
    }
}
