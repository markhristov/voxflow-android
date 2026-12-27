package com.voxflow.android.overlay

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.voxflow.android.R
import com.voxflow.android.VoxFlowApplication
import com.voxflow.android.domain.PipelineStage
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.pipeline.VoicePipelineController
import com.voxflow.android.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Draggable system-wide Floating Voice Bubble (TYPE_APPLICATION_OVERLAY).
 * Runs as a microphone foreground service on Android 14–16 with strict permission guards.
 */
class FloatingVoiceOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "voxflow_overlay_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.voxflow.android.overlay.STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return
            }
            val intent = Intent(context, FloatingVoiceOverlayService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var pipeline: VoicePipelineController
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var overlayView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var showingRaw = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            !Settings.canDrawOverlays(this)
        ) {
            stopSelf()
            return
        }

        isRunning = true
        pipeline = (application as VoxFlowApplication).pipelineController
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        attachOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_floating_pill, null)
        overlayView = view

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 280
        }
        params = lp

        val btnBubble: ImageButton = view.findViewById(R.id.btn_overlay_bubble)
        val expandedCard: LinearLayout = view.findViewById(R.id.layout_overlay_expanded)
        val tvStatus: TextView = view.findViewById(R.id.tv_overlay_status)
        val tvTranscript: TextView = view.findViewById(R.id.tv_overlay_transcript)
        val btnLang: Button = view.findViewById(R.id.btn_overlay_lang)
        val btnMode: Button = view.findViewById(R.id.btn_overlay_mode)
        val btnCollapse: Button = view.findViewById(R.id.btn_overlay_collapse)
        val btnRecord: Button = view.findViewById(R.id.btn_overlay_record)
        val btnCopy: Button = view.findViewById(R.id.btn_overlay_copy)
        val btnRaw: Button = view.findViewById(R.id.btn_overlay_raw)

        // Drag + Tap handling on collapsed bubble
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var isClick = false

        btnBubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) isClick = false
                    lp.x = startX + dx
                    lp.y = startY + dy
                    runCatching { windowManager.updateViewLayout(view, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        expanded = true
                        btnBubble.visibility = View.GONE
                        expandedCard.visibility = View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }

        btnCollapse.setOnClickListener {
            expanded = false
            expandedCard.visibility = View.GONE
            btnBubble.visibility = View.VISIBLE
        }

        btnLang.setOnClickListener {
            pipeline.toggleLanguage()
        }

        btnMode.setOnClickListener {
            val modes = RefinementMode.entries
            val next = modes[(pipeline.state.value.activeMode.ordinal + 1) % modes.size]
            pipeline.setMode(next)
        }

        btnRecord.setOnClickListener {
            if (pipeline.state.value.stage == PipelineStage.LISTENING) {
                pipeline.stopAndRefine { _, refined ->
                    if (refined.isNotBlank()) {
                        copyText(refined)
                        Toast.makeText(this, "Refined text copied!", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                showingRaw = false
                pipeline.startListening()
            }
        }

        btnCopy.setOnClickListener {
            val st = pipeline.state.value
            val text = if (showingRaw) st.rawFinalText else st.refinedText.ifBlank { st.liveCombinedText }
            if (text.isNotBlank()) {
                copyText(text)
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
            }
        }

        btnRaw.setOnClickListener {
            showingRaw = !showingRaw
            val st = pipeline.state.value
            tvTranscript.text = if (showingRaw) st.rawFinalText else st.refinedText
            btnRaw.text = if (showingRaw) "Refined" else "Raw"
        }

        windowManager.addView(view, lp)

        scope.launch {
            pipeline.state.collectLatest { st ->
                btnLang.text = st.activeLanguage.nativeLabel
                btnMode.text = st.activeMode.shortLabel
                when (st.stage) {
                    PipelineStage.IDLE -> {
                        btnBubble.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnBubble.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus.text = "VoxFlow • Ready"
                        btnRecord.text = "Speak"
                        btnRaw.visibility = View.GONE
                        tvTranscript.text = "Tap Speak to dictate..."
                    }
                    PipelineStage.LOADING_ASR -> {
                        tvStatus.text = "Warming up..."
                    }
                    PipelineStage.LISTENING -> {
                        btnBubble.setBackgroundResource(R.drawable.bg_mic_active)
                        btnBubble.setImageResource(R.drawable.ic_vox_stop)
                        tvStatus.text = "Listening..."
                        btnRecord.text = "Stop & Polish"
                        btnRaw.visibility = View.GONE
                        tvTranscript.text = st.liveCombinedText.ifBlank { "Speak now..." }
                    }
                    PipelineStage.REFINING -> {
                        btnBubble.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnBubble.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus.text = "Polishing..."
                        btnRecord.text = "Polishing"
                        tvTranscript.text = st.streamingRefinedPreview.ifBlank { st.rawFinalText }
                    }
                    PipelineStage.DONE -> {
                        btnBubble.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnBubble.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus.text = "Done • ${st.metrics.refinementTotalMs ?: 0}ms"
                        btnRecord.text = "Speak"
                        tvTranscript.text = if (showingRaw) st.rawFinalText else st.refinedText
                        btnRaw.visibility = if (st.rawFinalText.isNotBlank() && st.rawFinalText != st.refinedText) View.VISIBLE else View.GONE
                    }
                    PipelineStage.ERROR -> {
                        btnBubble.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnBubble.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus.text = "Error"
                        btnRecord.text = "Speak"
                        tvTranscript.text = st.errorMessage ?: "Unknown error"
                    }
                }
            }
        }
    }

    private fun copyText(text: String) {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("VoxFlow", text))
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "VoxFlow Floating Voice",
            NotificationManager.IMPORTANCE_LOW
        )
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingVoiceOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("VoxFlow Floating Voice")
            .setContentText("On-device dictation bubble is active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        scope.cancel()
        overlayView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        overlayView = null
        super.onDestroy()
    }
}
