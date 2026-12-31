package cn.xxstudy.launcher.ui.gesture

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import cn.xxstudy.launcher.R

/**
 * 边缘返回手势的视觉反馈。窗口本身不接收触摸。
 * 水滴贴在左右屏幕边缘，用贝塞尔曲线鼓起；跟手阶段按滑动距离线性变化。
 */
class EdgeBackIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onFullyHidden: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val appearInterpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    private val finishInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.edge_drop_fill)
        style = Paint.Style.FILL
    }
    private val dropPath = Path()

    private var fromLeft = true
    private var rawY = 0f
    private var progress = 0f
    private var contentAlpha = 1f
    private var showing = false
    private var animator: Animator? = null
    private var dropHeightPx = 200f * density
    private var maxPullPx = 48f * density

    val isSettling: Boolean
        get() = animator?.isRunning == true

    fun applyConfig(heightDp: Int, pullDp: Int) {
        dropHeightPx = heightDp * density
        maxPullPx = pullDp * density
        if (showing) invalidate()
    }

    fun show(fromLeft: Boolean, rawY: Float) {
        cancelAnimator()
        this.fromLeft = fromLeft
        this.rawY = rawY
        progress = 0f
        contentAlpha = 0f
        showing = true
        visibility = VISIBLE
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = APPEAR_DURATION_MS
            interpolator = appearInterpolator
            addUpdateListener { animation ->
                val fraction = animation.animatedValue as Float
                progress = APPEAR_PEEK_PROGRESS * fraction
                contentAlpha = fraction
                invalidate()
            }
            start()
        }
        invalidate()
    }

    fun update(fromLeft: Boolean, distance: Float, rawY: Float, triggerDistance: Float) {
        cancelAnimator()
        this.fromLeft = fromLeft
        this.rawY = rawY
        progress = (distance / triggerDistance).coerceIn(0f, 1f)
        contentAlpha = 1f
        showing = true
        visibility = VISIBLE
        invalidate()
    }

    fun playCancelAnimation() {
        if (!showing) {
            hideNow()
            return
        }
        cancelAnimator()
        val startProgress = progress
        val startAlpha = contentAlpha
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = CANCEL_DURATION_MS
            interpolator = appearInterpolator
            addUpdateListener { animation ->
                val fraction = animation.animatedValue as Float
                progress = startProgress * (1f - fraction)
                contentAlpha = startAlpha * (1f - fraction)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator === animation) {
                        hideNow()
                    }
                }
            })
            start()
        }
    }

    fun playCommitAnimation() {
        if (!showing) {
            hideNow()
            return
        }
        cancelAnimator()
        val startProgress = progress
        animator = ValueAnimator.ofFloat(startProgress, 1f).apply {
            duration = COMMIT_EXPAND_DURATION_MS
            interpolator = finishInterpolator
            addUpdateListener { animation ->
                progress = animation.animatedValue as Float
                contentAlpha = 1f
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator === animation) {
                        playCommitFadeOut()
                    }
                }
            })
            start()
        }
    }

    fun hide() {
        cancelAnimator()
        hideNow()
    }

    override fun onDetachedFromWindow() {
        cancelAnimator()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showing) return

        val half = dropHeightPx / 2f
        val centerY = rawY.coerceIn(half + 8f * density, height - half - 8f * density)
        val bulge = (maxPullPx * progress).coerceAtLeast(0.5f)
        buildDropPath(centerY, half, bulge)

        val alpha = ((0.55f + 0.35f * progress) * contentAlpha * 255f).toInt().coerceIn(0, 255)
        dropPaint.alpha = alpha
        canvas.drawPath(dropPath, dropPaint)
    }

    private fun buildDropPath(centerY: Float, half: Float, bulge: Float) {
        val edge = if (fromLeft) 0f else width.toFloat()
        val peak = if (fromLeft) bulge else width - bulge
        dropPath.reset()
        dropPath.moveTo(edge, centerY - half)
        dropPath.cubicTo(
            edge,
            centerY - half * 0.52f,
            peak,
            centerY - half * 0.34f,
            peak,
            centerY
        )
        dropPath.cubicTo(
            peak,
            centerY + half * 0.34f,
            edge,
            centerY + half * 0.52f,
            edge,
            centerY + half
        )
        dropPath.close()
    }

    private fun playCommitFadeOut() {
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = COMMIT_FADE_DURATION_MS
            interpolator = finishInterpolator
            addUpdateListener { animation ->
                contentAlpha = animation.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator === animation) {
                        hideNow()
                    }
                }
            })
            start()
        }
    }

    private fun hideNow() {
        animator = null
        showing = false
        progress = 0f
        contentAlpha = 1f
        visibility = GONE
        invalidate()
        onFullyHidden?.invoke()
    }

    private fun cancelAnimator() {
        val current = animator ?: return
        animator = null
        current.removeAllListeners()
        current.cancel()
    }

    companion object {
        private const val APPEAR_PEEK_PROGRESS = 0.18f
        private const val APPEAR_DURATION_MS = 100L
        private const val CANCEL_DURATION_MS = 180L
        private const val COMMIT_EXPAND_DURATION_MS = 90L
        private const val COMMIT_FADE_DURATION_MS = 140L
    }
}
