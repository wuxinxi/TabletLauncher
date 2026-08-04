package cn.xxstudy.launcher.ui.floatball

import android.animation.ValueAnimator
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import cn.xxstudy.launcher.databinding.ViewFloatBallBinding
import cn.xxstudy.launcher.utils.KeySimulator
import kotlin.math.abs

class FloatBallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    val binding = ViewFloatBallBinding.inflate(LayoutInflater.from(context), this, true)

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipeThreshold = 30 * context.resources.displayMetrics.density
    private val swipeTimeout = 400L

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false
    private var touchDownTime = 0L
    private var edgeAnimator: ValueAnimator? = null

    var layoutParamsSupplier: (() -> WindowManager.LayoutParams)? = null
    var onBallClickListener: (() -> Unit)? = null

    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleRunnable = Runnable {
        animateToIdleState()
    }

    init {
        setOnTouchListener { _, event -> handleTouchEvent(event) }
        resetIdleTimer()
    }

    private fun handleTouchEvent(event: MotionEvent): Boolean {
        val params = layoutParamsSupplier?.invoke() ?: return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                edgeAnimator?.cancel()
                restoreActiveState()
                idleHandler.removeCallbacks(idleRunnable)

                initialX = params.x
                initialY = params.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                touchDownTime = SystemClock.uptimeMillis()
                isDragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - initialTouchX).toInt()
                val dy = (event.rawY - initialTouchY).toInt()

                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    isDragging = true
                    edgeAnimator?.cancel()
                }

                if (isDragging) {
                    params.x = initialX + dx
                    params.y = initialY + dy
                    updateWindowParams(params)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetIdleTimer()
                
                val duration = SystemClock.uptimeMillis() - touchDownTime
                val totalDx = event.rawX - initialTouchX
                val totalDy = event.rawY - initialTouchY
                
                if (duration < swipeTimeout && (abs(totalDx) > swipeThreshold || abs(totalDy) > swipeThreshold)) {
                    // It's a swipe
                    restorePosition(params)
                    if (abs(totalDx) > abs(totalDy)) {
                        KeySimulator.sendBackKey()
                    } else {
                        if (totalDy < 0) {
                            KeySimulator.sendHomeKey(context)
                        } else {
                            KeySimulator.sendRecentKey()
                        }
                    }
                } else if (!isDragging) {
                    onBallClickListener?.invoke()
                } else {
                    snapToEdge(params)
                }
                return true
            }
        }
        return false
    }

    private fun snapToEdge(params: WindowManager.LayoutParams) {
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val ballWidth = width.takeIf { it > 0 } ?: 150

        val currentX = params.x
        val targetX = if (currentX + ballWidth / 2 < screenWidth / 2) {
            0
        } else {
            screenWidth - ballWidth
        }

        edgeAnimator?.cancel()
        edgeAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 250
            interpolator = android.view.animation.DecelerateInterpolator(1.5f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                updateWindowParams(params)
            }
        }
        edgeAnimator?.start()
    }

    private fun restorePosition(params: WindowManager.LayoutParams) {
        val currentX = params.x
        val currentY = params.y
        
        edgeAnimator?.cancel()
        edgeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 150
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { anim ->
                val fraction = anim.animatedFraction
                params.x = currentX + ((initialX - currentX) * fraction).toInt()
                params.y = currentY + ((initialY - currentY) * fraction).toInt()
                updateWindowParams(params)
            }
        }
        edgeAnimator?.start()
    }

    fun restoreActiveState() {
        animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(150).start()
        
        val params = layoutParamsSupplier?.invoke() ?: return
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val ballWidth = width.takeIf { it > 0 } ?: 150
        
        val currentX = params.x
        var targetX = currentX
        if (currentX < 0) {
            targetX = 0
        } else if (currentX > screenWidth - ballWidth) {
            targetX = screenWidth - ballWidth
        }
        
        if (targetX != currentX) {
            edgeAnimator?.cancel()
            edgeAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
                duration = 150
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { anim ->
                    params.x = anim.animatedValue as Int
                    updateWindowParams(params)
                }
            }
            edgeAnimator?.start()
        }
    }

    private fun animateToIdleState() {
        animate().alpha(0.25f).scaleX(0.85f).scaleY(0.85f).setDuration(300).start()
        
        val params = layoutParamsSupplier?.invoke() ?: return
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val ballWidth = width.takeIf { it > 0 } ?: 150
        
        val currentX = params.x
        var targetX = currentX
        if (currentX <= 0) {
            targetX = -ballWidth / 2
        } else if (currentX >= screenWidth - ballWidth) {
            targetX = screenWidth - ballWidth / 2
        }
        
        if (targetX != currentX) {
            edgeAnimator?.cancel()
            edgeAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
                duration = 300
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { anim ->
                    params.x = anim.animatedValue as Int
                    updateWindowParams(params)
                }
            }
            edgeAnimator?.start()
        }
    }

    fun resetIdleTimer() {
        idleHandler.removeCallbacks(idleRunnable)
        idleHandler.postDelayed(idleRunnable, 3000) // 3 seconds idle
    }

    private fun updateWindowParams(params: WindowManager.LayoutParams) {
        try {
            windowManager.updateViewLayout(this, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        idleHandler.removeCallbacksAndMessages(null)
    }
}
