package cn.xxstudy.launcher.ui.widget

import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import cn.xxstudy.launcher.R
import cn.xxstudy.launcher.server.LanServerManager
import cn.xxstudy.launcher.utils.SystemStatusManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SystemActionBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val viewScope = CoroutineScope(Dispatchers.Main + Job())

    private val btnBack: ImageButton
    private val tvBarTitle: TextView
    private val tvClock: TextView
    private val ivLanServer: ImageView
    private val ivBluetooth: ImageView
    private val wifiView: WifiSignalView
    private val batteryView: BatteryIndicatorView
    private val tvBatteryPct: TextView

    var onBackClickListener: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_system_action_bar, this, true)

        btnBack = findViewById(R.id.btnBack)
        tvBarTitle = findViewById(R.id.tvBarTitle)
        tvClock = findViewById(R.id.tvClock)
        ivLanServer = findViewById(R.id.ivLanServer)
        ivBluetooth = findViewById(R.id.ivBluetooth)
        wifiView = findViewById(R.id.wifiView)
        batteryView = findViewById(R.id.batteryView)
        tvBatteryPct = findViewById(R.id.tvBatteryPct)

        context.theme.obtainStyledAttributes(
            attrs,
            R.styleable.SystemActionBar,
            0, 0
        ).apply {
            try {
                val leftAction = getInt(R.styleable.SystemActionBar_leftAction, 0)
                when (leftAction) {
                    1 -> btnBack.visibility = View.VISIBLE
                    2 -> tvClock.visibility = View.VISIBLE
                }
                val title = getString(R.styleable.SystemActionBar_barTitle)
                if (!title.isNullOrBlank()) {
                    tvBarTitle.text = title
                    tvBarTitle.visibility = View.VISIBLE
                }
            } finally {
                recycle()
            }
        }

        btnBack.setOnClickListener {
            debounceClick { onBackClickListener?.invoke() }
        }
    }

    private var lastClickTime = 0L
    private fun debounceClick(action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTime > 500L) {
            lastClickTime = now
            action()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        SystemStatusManager.init(context)
        
        job = viewScope.launch {
            launch {
                SystemStatusManager.statusFlow.collectLatest { status ->
                    tvClock.text = status.timeString
                    tvBatteryPct.text = "${status.batteryPercent}%"

                    batteryView.setBatteryState(status.batteryPercent, status.isCharging)
                    wifiView.setSignalState(status.isWifiConnected, status.wifiSignalLevel)

                    ivBluetooth.visibility = if (status.isBluetoothEnabled) View.VISIBLE else View.GONE
                }
            }
            launch {
                LanServerManager.runningFlow.collectLatest { running ->
                    ivLanServer.visibility = if (running) View.VISIBLE else View.GONE
                }
            }
        }
    }

    // Usually we should cancel coroutine when detached, but viewScope Job will need to be cancelled and recreated.
    // To keep it simple, we can just use a new Job on attach.
    private var job: Job? = null
    
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        job?.cancel()
    }
}
