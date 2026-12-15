package com.buzbuz.smartautoclicker.core.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

class NeonBorderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val cornerRadius = 20f * density
    private val lineWidth = 2.5f * density
    private val haloWidth = 7f * density

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = lineWidth
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = haloWidth
        alpha = 70
    }

    private val bounds = RectF()
    private val shaderMatrix = Matrix()
    private var shader: SweepGradient? = null
    private var angle = 0f

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = haloWidth / 2f
        bounds.set(inset, inset, w - inset, h - inset)
        shader = SweepGradient(
            w / 2f, h / 2f,
            intArrayOf(
                Color.parseColor("#8B5CF6"),
                Color.parseColor("#F472B6"),
                Color.parseColor("#3B82F6"),
                Color.parseColor("#C084FC"),
                Color.parseColor("#8B5CF6"),
            ),
            null,
        )
        linePaint.shader = shader
        haloPaint.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
        val s = shader ?: return
        shaderMatrix.setRotate(angle, width / 2f, height / 2f)
        s.setLocalMatrix(shaderMatrix)
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, haloPaint)
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, linePaint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
