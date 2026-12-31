package cn.xxstudy.launcher.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R
import kotlin.math.min

class WifiSignalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var level: Int = 0 // 0 to 4
    private var isConnected: Boolean = false

    private val activeColor = ContextCompat.getColor(context, R.color.status_icon)
    private val inactiveColor = ContextCompat.getColor(context, R.color.status_icon_inactive)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = activeColor
    }

    private val arcRect = RectF()

    fun setSignalState(connected: Boolean, level: Int) {
        this.isConnected = connected
        this.level = level.coerceIn(0, 4)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isConnected) {
            // Draw a cross or just grayed out dot
            paint.color = inactiveColor
            paint.style = Paint.Style.FILL
            val cx = width / 2f
            val cy = height - paddingBottom - paint.strokeWidth
            canvas.drawCircle(cx, cy, paint.strokeWidth * 1.5f, paint)
            return
        }

        val w = width.toFloat() - paddingLeft - paddingRight
        val h = height.toFloat() - paddingTop - paddingBottom
        val size = min(w, h)
        
        paint.strokeWidth = size * 0.12f
        val cx = paddingLeft + w / 2f
        val cy = paddingTop + h - paint.strokeWidth // Bottom aligned

        val arcSpacing = size * 0.22f
        
        // Draw Dot (Level 1)
        paint.style = Paint.Style.FILL
        paint.color = if (level >= 1) activeColor else inactiveColor
        canvas.drawCircle(cx, cy, paint.strokeWidth / 2f, paint)

        // Draw Arcs (Level 2, 3, 4)
        paint.style = Paint.Style.STROKE
        for (i in 1..3) {
            val radius = i * arcSpacing
            arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            paint.color = if (level >= i + 1) activeColor else inactiveColor
            // Draw a 90-degree arc from 225 to 315 (-135 to -45)
            canvas.drawArc(arcRect, -135f, 90f, false, paint)
        }
    }
}
