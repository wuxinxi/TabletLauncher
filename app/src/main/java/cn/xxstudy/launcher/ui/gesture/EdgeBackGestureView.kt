package cn.xxstudy.launcher.ui.gesture

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * 屏幕左右边缘的返回手势条。
 * 只识别从边缘向屏幕内侧的横向滑动，避免把竖直滚动误判成返回。
 */
class EdgeBackGestureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var fromLeft: Boolean = true
    var listener: Listener? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val triggerDistance = 64f * resources.displayMetrics.density

    private var downRawX = 0f
    private var downRawY = 0f
    private var dragging = false

    interface Listener {
        fun onGestureStart(fromLeft: Boolean, rawY: Float)
        fun onGestureProgress(fromLeft: Boolean, distance: Float, rawY: Float)
        fun onGestureEnd(fromLeft: Boolean, triggered: Boolean)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                dragging = false
                listener?.onGestureStart(fromLeft, downRawY)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val inward = inwardDistance(event.rawX)
                val dy = abs(event.rawY - downRawY)
                if (!dragging && inward > touchSlop && inward > dy) {
                    dragging = true
                }
                if (dragging) {
                    listener?.onGestureProgress(fromLeft, inward.coerceAtLeast(0f), event.rawY)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val inward = inwardDistance(event.rawX)
                val dy = abs(event.rawY - downRawY)
                val triggered = event.actionMasked == MotionEvent.ACTION_UP &&
                        dragging &&
                        inward >= triggerDistance &&
                        inward > dy
                listener?.onGestureEnd(fromLeft, triggered)
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun inwardDistance(rawX: Float): Float {
        return if (fromLeft) rawX - downRawX else downRawX - rawX
    }

    fun triggerDistancePx(): Float = triggerDistance
}
