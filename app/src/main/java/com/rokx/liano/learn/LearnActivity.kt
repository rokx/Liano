package com.rokx.liano.learn

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import be.tarsos.dsp.AudioDispatcher
import be.tarsos.dsp.io.android.AudioDispatcherFactory
import be.tarsos.dsp.pitch.PitchProcessor
import com.rokx.liano.R
import com.rokx.liano.TestPianoSound
import com.rokx.liano.UsbMidiPianoInput
import kotlin.math.log2
import kotlin.math.roundToInt

class LearnActivity : AppCompatActivity() {
    private lateinit var session: LearnSession
    private var microphone: AudioDispatcher? = null
    private var midi: UsbMidiPianoInput? = null
    private var generation = 0
    private var voice: TextToSpeech? = null
    private var speechReady = false
    private val piano = TestPianoSound()
    private val click by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull() }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (session.source == Source.MIC) {
            if (granted) connect() else fallback(getString(R.string.mic_denied))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val history = History(getSharedPreferences("learn_${intent.getStringExtra("player")}", MODE_PRIVATE))
        val course = readCourse(resources)
        session = LearnSession(
            resources, intent.getStringExtra("nickname").orEmpty(), course, history, lifecycleScope, piano,
            click = { click?.startTone(ToneGenerator.TONE_PROP_BEEP, 55) },
            silence = { voice?.stop() },
            changeInput = { connect(request = true) }
        )
        studioLesson()?.let { session.open(it) }
        voice = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = voice ?: return@TextToSpeech
                val language = getString(R.string.voice_language)
                val local = engine.voices?.firstOrNull {
                    it.locale.language == language && !it.isNetworkConnectionRequired
                }
                speechReady = local != null && engine.setVoice(local) == TextToSpeech.SUCCESS
            }
        }
        setContent {
            LearnScreen(session, exit = { finish() }, read = { text ->
                if (!speechReady) session.feedback = getString(R.string.voice_missing)
                else voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lesson")
            }, playSong = { name ->
                setResult(RESULT_OK, Intent().putExtra("song", name))
                finish()
            })
        }
    }

    private fun studioLesson(): Lesson? {
        val title = intent.getStringExtra("piece") ?: return null
        val keys = intent.getIntArrayExtra("keys") ?: return null
        val starts = intent.getFloatArrayExtra("starts") ?: return null
        val lengths = intent.getFloatArrayExtra("lengths") ?: return null
        val steps = phraseFromAttacks(keys.indices.map { Attack(keys[it], starts[it], lengths[it]) })
        if (steps.isEmpty()) return null
        return Lesson("studio", 8, title, Skill.STUDY,
            getString(R.string.studio_kids),
            getString(R.string.studio_adult),
            getString(R.string.studio_help),
            intent.getIntExtra("tempo", 60), steps, steps,
            reflection = getString(R.string.studio_review))
    }

    override fun onResume() {
        super.onResume()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        connect()
    }

    private fun disconnect() {
        generation++
        microphone?.stop()
        microphone = null
        if (Build.VERSION.SDK_INT >= 23) midi?.stop()
        midi = null
    }

    private fun fallback(reason: String) {
        disconnect()
        session.interrupt()
        session.source = Source.TOUCH
        session.deviceReady = true
        session.device = getString(R.string.fallback, reason)
    }

    private fun connect(request: Boolean = false) {
        disconnect()
        session.deviceReady = session.source == Source.TOUCH
        val token = generation
        when (session.source) {
            Source.TOUCH -> session.device = getString(R.string.touch_ready)
            Source.MIDI -> {
                if (Build.VERSION.SDK_INT < 23) return fallback(getString(R.string.usb_version))
                runCatching {
                    midi = UsbMidiPianoInput(this, object : UsbMidiPianoInput.Listener {
                        override fun onConnectionChanged(connected: Boolean) = runOnUiThread {
                            if (generation == token) {
                                session.deviceReady = connected
                                if (!connected) session.interrupt()
                            }
                        }
                        override fun onMidiStatusChanged(status: String) = runOnUiThread {
                            if (generation == token) session.device = status
                        }
                        override fun onMidiNoteOn(noteNumber: Int, noteName: String) {
                            val time = SystemClock.elapsedRealtime()
                            runOnUiThread { if (generation == token) session.press(noteNumber, time) }
                        }
                        override fun onMidiNoteOff(noteNumber: Int, noteName: String) {
                            val time = SystemClock.elapsedRealtime()
                            runOnUiThread { if (generation == token) session.release(noteNumber, time) }
                        }
                        override fun onVelocity(value: Int) = runOnUiThread {
                            if (generation == token) session.velocity = value
                        }
                        override fun onPedal(down: Boolean) = runOnUiThread {
                            if (generation == token) session.pedal = down
                        }
                    })
                    midi?.start()
                }.onFailure { fallback(getString(R.string.usb_unavailable)) }
            }
            Source.MIC -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    if (request) permission.launch(Manifest.permission.RECORD_AUDIO)
                    return
                }
                runCatching {
                    val gate = PitchGate()
                    val audio = AudioDispatcherFactory.fromDefaultMicrophone(22050, 1024, 0)
                    microphone = audio
                    session.deviceReady = true
                    session.device = getString(R.string.mic_listen)
                    audio.addAudioProcessor(PitchProcessor(PitchProcessor.PitchEstimationAlgorithm.YIN, 22050f, 1024) { result, event ->
                        val pitch = if (result.isPitched && result.pitch > 0 && result.probability >= 0.75f && event.rms >= 0.015)
                            (69 + 12 * log2(result.pitch / 440.0)).roundToInt().takeIf { it in 0..127 } else null
                        val now = SystemClock.elapsedRealtime()
                        gate.frame(pitch, { key ->
                            runOnUiThread { if (token == generation) session.press(key, now) }
                        }, { key ->
                            runOnUiThread { if (token == generation) session.release(key, now) }
                        })
                    })
                    Thread {
                        runCatching { audio.run() }
                        runOnUiThread { if (generation == token) fallback(getString(R.string.mic_stop)) }
                    }.start()
                }.onFailure { fallback(getString(R.string.mic_missing)) }
            }
        }
    }

    override fun onPause() {
        session.interrupt()
        disconnect()
        super.onPause()
    }

    override fun onDestroy() {
        voice?.shutdown()
        voice = null
        piano.release()
        click?.release()
        super.onDestroy()
    }
}
