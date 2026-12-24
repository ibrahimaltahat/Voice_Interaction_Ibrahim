package com.visionassist

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.visionassist.audio.AndroidTtsEngine
import com.visionassist.audio.AudioPriorityManager
import com.visionassist.audio.HapticFallbackController
import com.visionassist.audio.ObstacleAlert
import com.visionassist.audio.SpatialZone
import com.visionassist.ui.VoiceDebugPanel
import com.visionassist.voice.AndroidSttEngine
import com.visionassist.voice.IntentClassifier
import com.visionassist.voice.MicPermissionProvider
import com.visionassist.voice.VoiceController
import com.visionassist.voice.VoiceControllerEvent
import com.visionassist.voice.VoiceLocaleConfig
import com.visionassist.voice.VoskWakeWordEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Temporary host Activity wiring ONLY the modular `voice` and `audio` layers to
 * [VoiceDebugPanel] for hands-free verification on Samsung Galaxy M52.
 */
class MainActivity : ComponentActivity() {

    private lateinit var localeConfig: VoiceLocaleConfig
    private lateinit var ttsEngine: AndroidTtsEngine
    private lateinit var hapticController: HapticFallbackController
    private lateinit var audioPriorityManager: AudioPriorityManager
    private lateinit var wakeWordEngine: VoskWakeWordEngine
    private lateinit var sttEngine: AndroidSttEngine
    private lateinit var intentClassifier: IntentClassifier
    private lateinit var voiceController: VoiceController

    private val hasMicPermission = mutableStateOf(false)
    private val eventLog = mutableStateListOf<String>()

    private val requestMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission.value = granted
        appendLog(if (granted) "Mic permission granted" else "Mic permission denied")
        if (granted) {
            startVoiceEngine()
        } else {
            lifecycleScope.launch {
                ttsEngine.initialize(localeConfig.locale)
                audioPriorityManager.speakSystemPrompt(localeConfig.micPermissionRequiredPrompt)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        localeConfig = VoiceLocaleConfig.fromResources(this, Locale.US)
        ttsEngine = AndroidTtsEngine(this)
        hapticController = HapticFallbackController(this)
        audioPriorityManager = AudioPriorityManager(
            ttsEngine = ttsEngine,
            hapticFallbackController = hapticController
        )
        wakeWordEngine = VoskWakeWordEngine(
            context = this,
            localeConfig = localeConfig
        )
        sttEngine = AndroidSttEngine(this)
        intentClassifier = IntentClassifier(localeConfig)

        val micProvider = MicPermissionProvider {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }
        hasMicPermission.value = micProvider.isMicrophonePermissionGranted()

        voiceController = VoiceController(
            wakeWordEngine = wakeWordEngine,
            sttEngine = sttEngine,
            ttsEngine = ttsEngine,
            audioPriorityManager = audioPriorityManager,
            intentClassifier = intentClassifier,
            localeConfig = localeConfig,
            micPermissionProvider = micProvider
        )

        lifecycleScope.launch {
            voiceController.events.collect { event ->
                appendLog(formatEvent(event))
            }
        }

        if (hasMicPermission.value) {
            startVoiceEngine()
        } else {
            requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val voiceState by voiceController.state.collectAsState()
                val isVoskLoaded by wakeWordEngine.isModelLoaded.collectAsState()
                val isVoskListening by wakeWordEngine.isListening.collectAsState()
                val voskMode by wakeWordEngine.activeMode.collectAsState()
                val isTtsSpeaking by ttsEngine.isSpeaking.collectAsState()
                val isHighPriorityActive by audioPriorityManager.isHighPriorityActive.collectAsState()
                val lastTranscript by voiceController.lastTranscript.collectAsState()

                VoiceDebugPanel(
                    voiceState = voiceState,
                    hasMicPermission = hasMicPermission.value,
                    isVoskLoaded = isVoskLoaded,
                    isVoskListening = isVoskListening,
                    voskMode = voskMode,
                    isTtsSpeaking = isTtsSpeaking,
                    isHighPriorityActive = isHighPriorityActive,
                    lastTranscript = lastTranscript,
                    eventLog = eventLog,
                    onRequestMicPermission = {
                        requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onStartVoiceEngine = { startVoiceEngine() },
                    onStopVoiceEngine = {
                        lifecycleScope.launch {
                            voiceController.stop()
                            appendLog("Voice engine stopped")
                        }
                    },
                    onSimulateWakeWord = {
                        lifecycleScope.launch {
                            appendLog("Manual trigger: Hey Vision")
                            voiceController.onWakeWordTriggered()
                        }
                    },
                    onSimulateStopViaStt = {
                        lifecycleScope.launch {
                            appendLog("Manual trigger: Stop via STT (2 retries)")
                            voiceController.requestStopNavigationViaStt()
                        }
                    },
                    onTestPreemption = { testAudioPreemption() },
                    onTestHapticFallback = {
                        val fired = hapticController.triggerUrgentAlert()
                        appendLog("Haptic fallback triggered (dispatched=$fired)")
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceController.release()
    }

    private fun startVoiceEngine() {
        lifecycleScope.launch {
            appendLog("Starting voice engine (Vosk + TTS)...")
            val ok = voiceController.start(lifecycleScope)
            appendLog(if (ok) "Listening for \"Hey Vision\"" else "Voice engine failed to start")
        }
    }

    private fun testAudioPreemption() {
        lifecycleScope.launch {
            wakeWordEngine.pauseListening()
            ttsEngine.initialize(localeConfig.locale)
            appendLog("Dispatching Normal cue, preempting with High-Priority obstacle...")
            val normalJob = launch {
                val res = audioPriorityManager.speakNormal("Continue straight for twenty walking steps toward main gate")
                appendLog("Normal cue result: $res")
            }
            delay(350L)
            val obstacleText = localeConfig.formatObstacleAlert("car", SpatialZone.CENTER)
            val highRes = audioPriorityManager.speakObstacleAlert(
                ObstacleAlert(
                    obstacleClass = "car",
                    zone = SpatialZone.CENTER,
                    spokenText = obstacleText
                )
            )
            normalJob.join()
            appendLog("High-priority result: $highRes (\"$obstacleText\")")
            delay(VoiceController.DEFAULT_MIC_HANDOFF_DELAY_MS)
            wakeWordEngine.resumeListening()
        }
    }

    private fun formatEvent(event: VoiceControllerEvent): String = when (event) {
        is VoiceControllerEvent.WakeWordActivated -> "Wake-word activated (\"Hey Vision\")"
        is VoiceControllerEvent.TranscriptCaptured ->
            "STT: \"${event.transcript}\" -> ${event.intent::class.simpleName}"
        is VoiceControllerEvent.DestinationConfirmed ->
            "Confirmed destination: ${event.destination.displayName}"
        is VoiceControllerEvent.NavigationStopped -> "Navigation stopped: ${event.reason}"
        is VoiceControllerEvent.RepeatRequested -> "Event: Repeat requested"
        is VoiceControllerEvent.RetryRequested -> "Event: Retry requested"
        is VoiceControllerEvent.AbortedToIdle -> "Aborted to idle: ${event.reason}"
        is VoiceControllerEvent.Error -> "Error: ${event.reason}"
    }

    private fun appendLog(message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        eventLog.add(0, "[$ts] $message")
        while (eventLog.size > MAX_LOG_ITEMS) {
            eventLog.removeAt(eventLog.lastIndex)
        }
    }

    companion object {
        private const val MAX_LOG_ITEMS = 25
    }
}
