package cn.xxstudy.launcher.ui.widget

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R
import kotlin.math.max
import kotlin.math.min

class VerticalSliderView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var maxProgress = 100
    private var currentProgress = 50

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.overlay_slider_track)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.overlay_slider_fill)
    }

    private val iconColor = ContextCompat.getColor(context, R.color.overlay_slider_icon)
    private val iconFilledColor = ContextCompat.getColor(context, R.color.overlay_slider_icon_filled)

    private var iconDrawable: Drawable? = null
    private val iconSize = (24 * resources.displayMetrics.density).toInt()
    private val cornerRadius = (16 * resources.displayMetrics.density)

    private val rectF = RectF()
    private val clipPath = Path()

    interface OnSliderChangeListener {
        fun onProgressChanged(slider: VerticalSliderView, progress: Int, fromUser: Boolean)
        fun onStartTrackingTouch(slider: VerticalSliderView)
        fun onStopTrackingTouch(slider: VerticalSliderView)
    }

    var listener: OnSliderChangeListener? = null

    fun setProgress(progress: Int) {
        val p = min(maxProgress, max(0, progress))
        if (p != currentProgress) {
            currentProgress = p
            invalidate()
            listener?.onProgressChanged(this, currentProgress, false)
        }
    }

    fun getProgress(): Int = currentProgress

    fun setMax(max: Int) {
        maxProgress = max
        invalidate()
    }

    fun setIcon(drawable: Drawable?) {
        iconDrawable = drawable
        iconDrawable?.setTint(iconColor)
        invalidate()
    }

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val inversePath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        rectF.set(0f, 0f, width.toFloat(), height.toFloat())
        
        // Use saveLayer to create an off-screen bitmap for smooth clipping
        val layerId = canvas.saveLayer(rectF, null)
        
        // 1. Draw track normally
        canvas.drawRect(rectF, trackPaint)
        
        // 2. Draw fill normally
        val fillHeight = height * (currentProgress.toFloat() / maxProgress.toFloat())
        val fillTop = height - fillHeight
        canvas.drawRect(0f, fillTop, width.toFloat(), height.toFloat(), fillPaint)
        
        // 3. Clear the corners using an inverse path
        inversePath.reset()
        inversePath.addRect(rectF, Path.Direction.CW)
        inversePath.addRoundRect(rectF, cornerRadius, cornerRadius, Path.Direction.CCW)
        canvas.drawPath(inversePath, clearPaint)
        
        canvas.restoreToCount(layerId)
        
        // Draw icon at bottom
        iconDrawable?.let {
            val cx = width / 2
            val cy = height - iconSize // bottom aligned with some margin
            
            // If the fill level covers the icon, we can change its tint to dark
            if (fillHeight > iconSize * 1.5f) {
                it.setTint(iconFilledColor)
            } else {
                it.setTint(iconColor)
            }
            
            val left = cx - iconSize / 2
            val top = cy - iconSize / 2
            val right = cx + iconSize / 2
            val bottom = cy + iconSize / 2
            it.setBounds(left, top, right, bottom)
            it.draw(canvas)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                listener?.onStartTrackingTouch(this)
                updateProgressFromTouch(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateProgressFromTouch(event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                listener?.onStopTrackingTouch(this)
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateProgressFromTouch(y: Float) {
        // height = max, 0 = max
        val ratio = 1f - (y / height)
        val p = (ratio * maxProgress).toInt()
        val clamped = min(maxProgress, max(0, p))
        
        if (clamped != currentProgress) {
            currentProgress = clamped
            invalidate()
            listener?.onProgressChanged(this, currentProgress, true)
        }
    }
}
