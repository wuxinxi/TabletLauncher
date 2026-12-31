package cn.xxstudy.launcher.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R
import kotlin.math.roundToInt

class SettingsSliderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var minValue: Int = 0
        private set

    var maxValue: Int = 100
        private set

    var progress: Int = 0
        set(value) {
            val next = value.coerceIn(minValue, maxValue.coerceAtLeast(minValue))
            if (field != next) {
                field = next
                invalidate()
            } else {
                field = next
            }
        }

    var onUserProgressChanged: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val trackHeight = 10f * density
    private val thumbRadius = 13f * density
    private val thumbStroke = 1.5f * density
    private val trackRect = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.settings_slider_track)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.settings_slider_fill)
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.settings_slider_thumb)
        setShadowLayer(4f * density, 0f, 1.5f * density, 0x40000000)
    }
    private val thumbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = thumbStroke
        color = ContextCompat.getColor(context, R.color.settings_slider_thumb_stroke)
    }

    private var dragging = false

    init {
        isClickable = true
        isFocusable = true
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        context.theme.obtainStyledAttributes(
            attrs,
            intArrayOf(android.R.attr.min, android.R.attr.max, android.R.attr.progress),
            0,
            0
        ).apply {
            setRange(getInt(0, 0), getInt(1, 100), getInt(2, getInt(0, 0)))
            recycle()
        }
    }

    fun setRange(minValue: Int, maxValue: Int, progress: Int = this.progress) {
        this.minValue = minValue
        this.maxValue = maxValue.coerceAtLeast(minValue)
        this.progress = progress
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val minHeight = (40 * density).toInt() + paddingTop + paddingBottom
        val height = resolveSize(minHeight, heightMeasureSpec)
        val width = resolveSize(suggestedMinimumWidth, widthMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = paddingLeft + thumbRadius
        val right = width - paddingRight - thumbRadius
        if (right <= left) return

        val cy = height / 2f
        val radius = trackHeight / 2f
        trackRect.set(left, cy - radius, right, cy + radius)
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        val cx = thumbCenterX(left, right)
        if (cx > left) {
            trackRect.right = cx
            canvas.drawRoundRect(trackRect, radius, radius, fillPaint)
        }

        val drawRadius = if (dragging) thumbRadius + density else thumbRadius
        canvas.drawCircle(cx, cy, drawRadius, thumbPaint)
        canvas.drawCircle(cx, cy, drawRadius - thumbStroke / 2f, thumbStrokePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                isPressed = true
                updateFromTouch(event.x)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateFromTouch(event.x)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                isPressed = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isEnabled) return super.onKeyDown(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MINUS -> {
                updateFromUser(progress - 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PLUS -> {
                updateFromUser(progress + 1)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun updateFromTouch(x: Float) {
        val left = paddingLeft + thumbRadius
        val right = width - paddingRight - thumbRadius
        if (right <= left) return
        val ratio = ((x - left) / (right - left)).coerceIn(0f, 1f)
        val span = (maxValue - minValue).coerceAtLeast(0)
        updateFromUser(minValue + (ratio * span).roundToInt())
    }

    private fun updateFromUser(value: Int) {
        val next = value.coerceIn(minValue, maxValue.coerceAtLeast(minValue))
        if (next == progress) return
        progress = next
        onUserProgressChanged?.invoke(progress)
    }

    private fun thumbCenterX(left: Float, right: Float): Float {
        val span = (maxValue - minValue).coerceAtLeast(1)
        val ratio = (progress - minValue).toFloat() / span
        return left + ratio.coerceIn(0f, 1f) * (right - left)
    }
}
