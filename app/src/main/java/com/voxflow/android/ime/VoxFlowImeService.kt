package com.voxflow.android.ime

import android.Manifest
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.voxflow.android.R
import com.voxflow.android.VoxFlowApplication
import com.voxflow.android.domain.PipelineStage
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.pipeline.VoicePipelineController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * System-Wide Voice Keyboard (InputMethodService).
 *
 * Streams live revising words directly into ANY app's text field using Android's
 * setComposingText() API, then swaps in the Pass 2 refined text via commitText()
 * when Stop is pressed — with a 1-tap Revert to Raw toolbar button.
 */
class VoxFlowImeService : InputMethodService() {

    private lateinit var pipeline: VoicePipelineController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    private var btnLang: Button? = null
    private var btnMode: Button? = null
    private var tvStatus: TextView? = null
    private var btnRevert: Button? = null
    private var pbLevel: ProgressBar? = null
    private var btnMic: ImageButton? = null

    private var lastRawText: String = ""
    private var lastRefinedText: String = ""
    private var lastInsertedLength: Int = 0
    private var showingRawInField: Boolean = false

    override fun onCreate() {
        super.onCreate()
        pipeline = (application as VoxFlowApplication).pipelineController
    }

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.ime_voice_keyboard, null)

        btnLang = view.findViewById(R.id.btn_ime_lang)
        btnMode = view.findViewById(R.id.btn_ime_mode)
        tvStatus = view.findViewById(R.id.tv_ime_status)
        btnRevert = view.findViewById(R.id.btn_ime_revert)
        pbLevel = view.findViewById(R.id.pb_ime_level)
        btnMic = view.findViewById(R.id.btn_ime_mic)

        val btnSwitch: ImageButton = view.findViewById(R.id.btn_ime_switch)
        val btnBackspace: Button = view.findViewById(R.id.btn_ime_backspace)
        val btnEnter: Button = view.findViewById(R.id.btn_ime_enter)

        btnLang?.setOnClickListener {
            pipeline.toggleLanguage()
        }

        btnMode?.setOnClickListener {
            val modes = RefinementMode.entries
            val next = modes[(pipeline.state.value.activeMode.ordinal + 1) % modes.size]
            pipeline.setMode(next)
        }

        btnMic?.setOnClickListener {
            when (pipeline.state.value.stage) {
                PipelineStage.LISTENING -> stopAndCommitRefined()
                PipelineStage.LOADING_ASR, PipelineStage.REFINING -> Unit
                else -> startDictatingIntoField()
            }
        }

        btnRevert?.setOnClickListener {
            toggleRawRefinedInField()
        }

        btnSwitch.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                switchToNextInputMethod(false)
            } else {
                imm.showInputMethodPicker()
            }
        }

        btnBackspace.setOnClickListener {
            val ic = currentInputConnection ?: return@setOnClickListener
            ic.finishComposingText()
            ic.deleteSurroundingText(1, 0)
            lastInsertedLength = 0
            btnRevert?.visibility = View.GONE
        }

        btnEnter.setOnClickListener {
            val ic = currentInputConnection ?: return@setOnClickListener
            ic.finishComposingText()
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            lastInsertedLength = 0
            btnRevert?.visibility = View.GONE
        }

        observePipeline()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        observePipeline()
    }

    private fun observePipeline() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            pipeline.state.collectLatest { st ->
                btnLang?.text = st.activeLanguage.nativeLabel
                btnMode?.text = st.activeMode.shortLabel
                pbLevel?.progress = (st.amplitude * 100).toInt().coerceIn(0, 100)

                when (st.stage) {
                    PipelineStage.IDLE -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnMic?.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus?.text = if (pipeline.isActiveAsrReady()) {
                            "Tap mic to speak"
                        } else {
                            "Open VoxFlow to download model"
                        }
                    }

                    PipelineStage.LOADING_ASR -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnMic?.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus?.text = "Warming up..."
                    }

                    PipelineStage.LISTENING -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_active)
                        btnMic?.setImageResource(R.drawable.ic_vox_stop)
                        tvStatus?.text = "Listening... tap to polish"
                        val combined = st.liveCombinedText
                        if (combined.isNotEmpty()) {
                            currentInputConnection?.setComposingText(combined, 1)
                        }
                    }

                    PipelineStage.REFINING -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnMic?.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus?.text = "Polishing..."
                    }

                    PipelineStage.DONE -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnMic?.setImageResource(R.drawable.ic_vox_mic)
                        val ms = st.metrics.refinementTotalMs ?: 0L
                        tvStatus?.text = "Polished in ${ms}ms"
                    }

                    PipelineStage.ERROR -> {
                        btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                        btnMic?.setImageResource(R.drawable.ic_vox_mic)
                        tvStatus?.text = st.errorMessage ?: "Error"
                    }
                }
            }
        }
    }

    private fun startDictatingIntoField() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            tvStatus?.text = "Grant mic permission in VoxFlow app"
            return
        }
        lastRawText = ""
        lastRefinedText = ""
        lastInsertedLength = 0
        showingRawInField = false
        btnRevert?.visibility = View.GONE
        pipeline.startListening()
    }

    private fun stopAndCommitRefined() {
        pipeline.stopAndRefine { raw, refined ->
            val ic = currentInputConnection ?: return@stopAndRefine
            if (refined.isBlank()) {
                ic.finishComposingText()
                return@stopAndRefine
            }
            val textToCommit = "$refined "
            ic.commitText(textToCommit, 1)
            lastRawText = "$raw "
            lastRefinedText = textToCommit
            lastInsertedLength = textToCommit.length
            showingRawInField = false
            btnRevert?.text = "Raw"
            btnRevert?.visibility = if (raw.trim() != refined.trim()) View.VISIBLE else View.GONE
        }
    }

    private fun toggleRawRefinedInField() {
        val ic = currentInputConnection ?: return
        if (lastInsertedLength <= 0 || lastRawText.isEmpty() || lastRefinedText.isEmpty()) return

        ic.deleteSurroundingText(lastInsertedLength, 0)
        if (showingRawInField) {
            ic.commitText(lastRefinedText, 1)
            lastInsertedLength = lastRefinedText.length
            showingRawInField = false
            btnRevert?.text = "Raw"
        } else {
            ic.commitText(lastRawText, 1)
            lastInsertedLength = lastRawText.length
            showingRawInField = true
            btnRevert?.text = "Refined"
        }
    }

    override fun onDestroy() {
        stateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
