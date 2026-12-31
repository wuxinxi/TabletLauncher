package cn.xxstudy.launcher.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R

class BatteryIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var batteryPercent: Int = 100
    private var isCharging: Boolean = false

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.settings_muted)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.status_icon)
    }

    private val statusIconColor = ContextCompat.getColor(context, R.color.status_icon)
    private val statusContrastColor = ContextCompat.getColor(context, R.color.status_icon_contrast)

    private val lightningPath = Path()
    private val borderRect = RectF()
    private val fillRect = RectF()
    private val headRect = RectF()

    private var chargingAnimator: android.animation.ValueAnimator? = null
    private var chargingAnimProgress = 0f

    fun setBatteryState(percent: Int, charging: Boolean) {
        this.batteryPercent = percent.coerceIn(0, 100)
        this.isCharging = charging
        syncChargingAnimation()
        invalidate()
    }
    
    private fun startChargingAnimation() {
        if (chargingAnimator?.isRunning == true) return
        chargingAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500
            repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener {
                chargingAnimProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopChargingAnimation() {
        chargingAnimator?.cancel()
        chargingAnimator = null
        chargingAnimProgress = 0f
    }
    
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncChargingAnimation()
    }

    private fun syncChargingAnimation() {
        // 已充满时电量条不再变化，继续逐帧刷新只会让界面空转重绘
        if (isCharging && batteryPercent < 100) {
            startChargingAnimation()
        } else {
            stopChargingAnimation()
        }
    }
    
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopChargingAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat() - paddingLeft - paddingRight
        val h = height.toFloat() - paddingTop - paddingBottom

        // Body geometry
        val bodyWidth = w * 0.85f
        val bodyHeight = h * 0.55f
        val cx = paddingLeft + w / 2f
        val cy = paddingTop + h / 2f

        val stroke = h * 0.08f
        borderPaint.strokeWidth = stroke

        val left = cx - bodyWidth / 2f
        val top = cy - bodyHeight / 2f
        val right = left + bodyWidth
        val bottom = top + bodyHeight
        
        borderRect.set(left, top, right, bottom)
        
        // Head geometry (positive terminal)
        val headWidth = bodyWidth * 0.08f
        val headHeight = bodyHeight * 0.4f
        headRect.set(right, cy - headHeight / 2f, right + headWidth, cy + headHeight / 2f)

        // Draw border and head
        canvas.drawRoundRect(borderRect, stroke * 1.5f, stroke * 1.5f, borderPaint)
        canvas.drawRoundRect(headRect, stroke, stroke, fillPaint.apply { color = borderPaint.color })

        // Draw fill inside body
        val innerPadding = stroke * 1.5f
        val maxFillWidth = bodyWidth - innerPadding * 2f
        val baseFillWidth = maxFillWidth * (batteryPercent / 100f)
        
        val fillWidth = if (isCharging) {
            baseFillWidth + (maxFillWidth - baseFillWidth) * chargingAnimProgress
        } else {
            baseFillWidth
        }

        fillPaint.color = when {
            batteryPercent <= 20 && !isCharging -> Color.parseColor("#EF4444") // Red
            isCharging -> Color.parseColor("#10B981") // Green
            else -> statusIconColor
        }

        fillRect.set(left + innerPadding, top + innerPadding, left + innerPadding + fillWidth, bottom - innerPadding)
        canvas.drawRoundRect(fillRect, stroke * 0.5f, stroke * 0.5f, fillPaint)

        // Draw lightning bolt if charging
        if (isCharging) {
            val lx = cx
            val ly = cy
            val lHeight = bodyHeight * 0.8f
            val lWidth = bodyWidth * 0.3f
            
            lightningPath.reset()
            lightningPath.moveTo(lx + lWidth * 0.2f, ly - lHeight / 2f)
            lightningPath.lineTo(lx - lWidth * 0.4f, ly + lHeight * 0.1f)
            lightningPath.lineTo(lx, ly + lHeight * 0.1f)
            lightningPath.lineTo(lx - lWidth * 0.2f, ly + lHeight / 2f)
            lightningPath.lineTo(lx + lWidth * 0.4f, ly - lHeight * 0.1f)
            lightningPath.lineTo(lx, ly - lHeight * 0.1f)
            lightningPath.close()

            fillPaint.color = statusContrastColor
            canvas.drawPath(lightningPath, fillPaint)
        }
    }
}
