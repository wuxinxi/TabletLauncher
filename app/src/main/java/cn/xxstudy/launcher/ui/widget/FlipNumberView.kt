package cn.xxstudy.launcher.ui.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R

class FlipNumberView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.settings_bg)
        strokeWidth = 4f * context.resources.displayMetrics.density
    }

    private val bgPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.settings_bg)
        style = Paint.Style.FILL
    }

    private val camera = Camera()
    
    var currentText: String = "00"
        private set
    var nextText: String = "00"
        private set
        
    private var animProgress = 0f
    private var animator: ValueAnimator? = null

    init {
        attrs?.let {
            val attrsArray = intArrayOf(
                android.R.attr.textSize,
                android.R.attr.textColor,
                android.R.attr.text,
                android.R.attr.fontFamily
            ).apply { sort() }
            
            val typedArray = context.obtainStyledAttributes(it, attrsArray)
            
            val tSize = typedArray.getDimension(attrsArray.indexOf(android.R.attr.textSize), 100f)
            textPaint.textSize = tSize
            textPaint.color = typedArray.getColor(
                attrsArray.indexOf(android.R.attr.textColor),
                ContextCompat.getColor(context, R.color.launcher_clock)
            )
            
            val fFamily = typedArray.getString(attrsArray.indexOf(android.R.attr.fontFamily))
            if (fFamily != null) {
                textPaint.typeface = Typeface.create(fFamily, Typeface.BOLD)
            } else {
                textPaint.typeface = Typeface.DEFAULT_BOLD
            }
            
            val initialText = typedArray.getString(attrsArray.indexOf(android.R.attr.text)) ?: "00"
            currentText = initialText
            nextText = initialText
            
            typedArray.recycle()
        }
        
        // Setup Camera Z location to avoid clipping during 3D rotation
        val scale = resources.displayMetrics.density
        camera.setLocation(0f, 0f, -12f * scale)
    }

    fun updateText(newText: String) {
        if (newText == currentText || newText == nextText) return
        
        // If animation is running, jump to end
        animator?.cancel()
        
        currentText = nextText
        nextText = newText
        animProgress = 0f
        
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                animProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    currentText = nextText
                    animProgress = 0f
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val cx = width / 2f
        val cy = height / 2f
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f

        if (animProgress == 0f || currentText == nextText) {
            // Static mode: explicitly draw background to clear any ghosting from previous animations
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            canvas.drawText(currentText, cx, textY, textPaint)
            drawSeparator(canvas, cy)
            return
        }

        // Draw static parts
        if (animProgress < 0.5f) {
            // Draw Next Top (hidden behind Current Top)
            drawHalf(canvas, nextText, cx, cy, textY, isTop = true)
            // Draw Current Bottom (visible)
            drawHalf(canvas, currentText, cx, cy, textY, isTop = false)
            
            // Flipped Current Top
            val degree = animProgress * 180f // 0 to 90
            drawFlippedHalf(canvas, currentText, cx, cy, textY, degree, isTop = true)
        } else {
            // Draw Next Top (visible)
            drawHalf(canvas, nextText, cx, cy, textY, isTop = true)
            // Draw Current Bottom (hidden behind Next Bottom)
            drawHalf(canvas, currentText, cx, cy, textY, isTop = false)
            
            // Flipped Next Bottom
            val degree = (animProgress - 1f) * 180f // -90 to 0
            drawFlippedHalf(canvas, nextText, cx, cy, textY, degree, isTop = false)
        }
        
        drawSeparator(canvas, cy)
    }
    
    private fun drawSeparator(canvas: Canvas, cy: Float) {
        canvas.drawLine(0f, cy, width.toFloat(), cy, linePaint)
    }

    private fun drawHalf(canvas: Canvas, text: String, cx: Float, cy: Float, textY: Float, isTop: Boolean) {
        canvas.save()
        if (isTop) {
            canvas.clipRect(0f, 0f, width.toFloat(), cy)
        } else {
            canvas.clipRect(0f, cy, width.toFloat(), height.toFloat())
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.drawText(text, cx, textY, textPaint)
        canvas.restore()
    }

    private fun drawFlippedHalf(canvas: Canvas, text: String, cx: Float, cy: Float, textY: Float, degree: Float, isTop: Boolean) {
        camera.save()
        camera.rotateX(degree)
        
        canvas.save()
        canvas.translate(cx, cy)
        camera.applyToCanvas(canvas)
        canvas.translate(-cx, -cy)
        
        if (isTop) {
            canvas.clipRect(0f, 0f, width.toFloat(), cy)
        } else {
            canvas.clipRect(0f, cy, width.toFloat(), height.toFloat())
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.drawText(text, cx, textY, textPaint)
        
        canvas.restore()
        camera.restore()
    }
    
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Measure using '88' which is typically the widest 2-digit combination
        val text = "88"
        val textWidth = textPaint.measureText(text)
        val textHeight = textPaint.descent() - textPaint.ascent()
        
        val desiredWidth = (textWidth + paddingLeft + paddingRight).toInt()
        val desiredHeight = (textHeight + paddingTop + paddingBottom).toInt()
        
        val width = resolveSize(desiredWidth, widthMeasureSpec)
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        
        setMeasuredDimension(width, height)
    }
}
