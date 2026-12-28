package com.rokx.liano

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.style.RelativeSizeSpan
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import be.tarsos.dsp.AudioDispatcher
import be.tarsos.dsp.io.android.AudioDispatcherFactory
import be.tarsos.dsp.pitch.PitchProcessor
import com.rokx.liano.learn.LearnActivity
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private data class UserProfile(
        val id: String,
        var name: String,
        var speedPercent: Int = DEFAULT_USER_SPEED_PERCENT,
        val playedSongs: MutableSet<String> = mutableSetOf()
    )

    private data class MetronomeSettings(
        val beatsPerMinute: Int = DEFAULT_BEATS_PER_MINUTE
    )

    private data class SheetSong(
        val title: String,
        val notes: List<String>,
        val metronomeSettings: MetronomeSettings = MetronomeSettings(),
        val visualNotes: List<NoteBandView.SongNote> = notes.mapIndexed { index, note ->
            NoteBandView.SongNote(
                name = note,
                startBeat = index * DEFAULT_NOTE_SPACING_BEATS,
                lengthBeats = DEFAULT_NOTE_LENGTH_BEATS,
                lane = notes.distinct().indexOf(note)
            )
        }
    ) {
        val difficulty = songDifficulty(visualNotes, metronomeSettings.beatsPerMinute)
    }

    private enum class HandSelection(val label: Int) {
        BOTH(R.string.both),
        LEFT(R.string.left_hand),
        RIGHT(R.string.right_hand)
    }

    private val RECORD_AUDIO_PERMISSION = Manifest.permission.RECORD_AUDIO
    private val REQUEST_MIC = 100

    private enum class InputMode {
        MICROPHONE,
        USB_PIANO
    }

    private enum class SheetPlaybackMode {
        FLOW,
        WAIT_FOR_NOTE
    }

    private lateinit var exercise: SimpleNoteExercise
    private var dispatcher: AudioDispatcher? = null
    private var usbMidiInput: UsbMidiPianoInput? = null
    private var inputMode = InputMode.MICROPHONE
    private var sheetPlaybackMode = SheetPlaybackMode.FLOW
    private val pressedMidiNotes = mutableSetOf<Int>()
    private var currentSong: SheetSong? = null
    private var hintTargetNote: String? = null
    private val showHintRunnable = Runnable {
        showPracticeHintIfStillWaiting()
    }

    private lateinit var pitchText: TextView

    private val mainHandler = Handler(Looper.getMainLooper())
    private val metronomeTone = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
    private val testPianoSound = TestPianoSound()
    private var currentBpm = DEFAULT_BEATS_PER_MINUTE
    private var isMetronomePlaying = false
    private var bpmHoldRunnable: Runnable? = null

    private lateinit var greatWorkText: TextView
    private lateinit var taskText: TextView
    private lateinit var metronomeSpeedText: TextView
    private lateinit var sheetMetronomeSoundButton: Button
    private lateinit var sheetDecreaseBpmButton: Button
    private lateinit var sheetIncreaseBpmButton: Button
    private lateinit var sheetBpmValueText: TextView
    private lateinit var sheetMetronomeControls: View
    private lateinit var noteBand: NoteBandView
    private lateinit var playContainer: View
    private lateinit var sheetSelectionContainer: View
    private lateinit var sheetButtonContainer: ButtonGrid
    private lateinit var backToMenuButton: Button
    private lateinit var pausePlaybackButton: Button
    private lateinit var handSelectionButton: Button
    private lateinit var uploadMidiButton: Button
    private lateinit var inputModeButton: Button
    private lateinit var playInputModeButton: Button
    private lateinit var noteGateModeButton: Button
    private lateinit var testKeyboardToggleButton: Button
    private lateinit var testKeyboardView: PianoKeyboardView
    private lateinit var pianoTestButton: Button
    private lateinit var openMetronomeButton: Button
    private lateinit var openUserSettingsButton: Button
    private lateinit var appVersionText: TextView
    private lateinit var updateButton: Button
    private var checkingUpdates = false
    private var manualUpdateCheck = false
    private lateinit var activeUserText: TextView
    private lateinit var activeUserProgress: ProgressBar
    private lateinit var metronomeContainer: View
    private lateinit var backFromMetronomeButton: Button
    private lateinit var metronomeStartStopButton: Button
    private lateinit var decreaseBpmButton: Button
    private lateinit var increaseBpmButton: Button
    private lateinit var bpmValueText: TextView
    private lateinit var keepMetronomeInBackgroundCheckBox: CheckBox
    private lateinit var pianoTestContainer: View
    private lateinit var backFromPianoTestButton: Button
    private lateinit var testInputModeButton: Button
    private lateinit var pianoTestStatusText: TextView
    private lateinit var pianoKeyboardView: PianoKeyboardView
    private lateinit var practiceHintKeyboardView: PianoKeyboardView
    private lateinit var pressedNotesText: TextView
    private var handSelection = HandSelection.BOTH
    private var isSheetMetronomeSoundEnabled = false
    private val userProfiles = mutableListOf<UserProfile>()
    private lateinit var activeUserId: String
    private var bundledTitles = emptySet<String>()
    private val availableSongCount: Int get() = bundledTitles.size
    private val keyboardHiddenViewVisibilities = mutableMapOf<View, Int>()

    private val midiPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::importMidiSong)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterFullscreen()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainRoot)) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }

        pitchText = findViewById(R.id.pitchText)

        greatWorkText = findViewById(R.id.greatWorkText)
        taskText = findViewById(R.id.taskText)
        metronomeSpeedText = findViewById(R.id.metronomeSpeedText)
        sheetMetronomeSoundButton = findViewById(R.id.sheetMetronomeSoundButton)
        sheetDecreaseBpmButton = findViewById(R.id.sheetDecreaseBpmButton)
        sheetIncreaseBpmButton = findViewById(R.id.sheetIncreaseBpmButton)
        sheetBpmValueText = findViewById(R.id.sheetBpmValueText)
        sheetMetronomeControls = findViewById(R.id.sheetMetronomeControls)
        noteBand = findViewById(R.id.noteBand)
        playContainer = findViewById(R.id.playContainer)
        sheetSelectionContainer = findViewById(R.id.sheetSelectionContainer)
        sheetButtonContainer = findViewById(R.id.sheetButtonContainer)
        backToMenuButton = findViewById(R.id.backToMenuButton)
        pausePlaybackButton = findViewById(R.id.pausePlaybackButton)
        handSelectionButton = findViewById(R.id.handSelectionButton)
        uploadMidiButton = findViewById(R.id.uploadMidiButton)
        inputModeButton = findViewById(R.id.inputModeButton)
        playInputModeButton = findViewById(R.id.playInputModeButton)
        noteGateModeButton = findViewById(R.id.noteGateModeButton)
        testKeyboardToggleButton = findViewById(R.id.testKeyboardToggleButton)
        testKeyboardView = findViewById(R.id.testKeyboardView)
        pianoTestButton = findViewById(R.id.pianoTestButton)
        openMetronomeButton = findViewById(R.id.openMetronomeButton)
        openUserSettingsButton = findViewById(R.id.openUserSettingsButton)
        appVersionText = findViewById(R.id.appVersionText)
        activeUserText = findViewById(R.id.activeUserText)
        activeUserProgress = findViewById(R.id.activeUserProgress)
        metronomeContainer = findViewById(R.id.metronomeContainer)
        backFromMetronomeButton = findViewById(R.id.backFromMetronomeButton)
        metronomeStartStopButton = findViewById(R.id.metronomeStartStopButton)
        decreaseBpmButton = findViewById(R.id.decreaseBpmButton)
        increaseBpmButton = findViewById(R.id.increaseBpmButton)
        bpmValueText = findViewById(R.id.bpmValueText)
        keepMetronomeInBackgroundCheckBox = findViewById(R.id.keepMetronomeInBackgroundCheckBox)
        pianoTestContainer = findViewById(R.id.pianoTestContainer)
        backFromPianoTestButton = findViewById(R.id.backFromPianoTestButton)
        testInputModeButton = findViewById(R.id.testInputModeButton)
        pianoTestStatusText = findViewById(R.id.pianoTestStatusText)
        pianoKeyboardView = findViewById(R.id.pianoKeyboardView)
        practiceHintKeyboardView = findViewById(R.id.practiceHintKeyboardView)
        pressedNotesText = findViewById(R.id.pressedNotesText)

        backToMenuButton.setOnClickListener {
            showSheetSelection()
        }
        pausePlaybackButton.setOnClickListener {
            toggleSheetPlayback()
        }
        handSelectionButton.setOnClickListener {
            cycleHandSelection()
        }
        uploadMidiButton.setOnClickListener {
            midiPicker.launch(arrayOf(MIDI_MIME_TYPE, LEGACY_MIDI_MIME_TYPE, OCTET_STREAM_MIME_TYPE, ANY_FILE_MIME_TYPE))
        }
        inputModeButton.setOnClickListener {
            toggleInputMode()
        }
        playInputModeButton.setOnClickListener {
            toggleInputMode()
        }
        noteGateModeButton.setOnClickListener {
            toggleSheetPlaybackMode()
        }
        testKeyboardView.setNoteRange(TEST_KEYBOARD_FIRST_NOTE, TEST_KEYBOARD_LAST_NOTE)
        testKeyboardView.onNotePressed = ::onTestKeyboardNoteOn
        testKeyboardView.onNoteReleased = ::onTestKeyboardNoteOff
        testKeyboardToggleButton.setOnClickListener { toggleTestKeyboard() }
        sheetMetronomeSoundButton.setOnClickListener {
            toggleSheetMetronomeSound()
        }
        sheetDecreaseBpmButton.setOnClickListener {
            changeBpm(-BPM_STEP)
        }
        sheetIncreaseBpmButton.setOnClickListener {
            changeBpm(BPM_STEP)
        }
        sheetDecreaseBpmButton.setOnTouchListener { _, event ->
            handleBpmHold(event, -BPM_STEP)
        }
        sheetIncreaseBpmButton.setOnTouchListener { _, event ->
            handleBpmHold(event, BPM_STEP)
        }
        testInputModeButton.setOnClickListener {
            toggleInputMode()
        }
        pianoTestButton.setOnClickListener {
            showPianoTest()
        }
        openMetronomeButton.setOnClickListener {
            showMetronomeSettings()
        }
        openUserSettingsButton.setOnClickListener {
            showUserSettings()
        }
        backFromMetronomeButton.setOnClickListener {
            showSheetSelection()
        }
        metronomeStartStopButton.setOnClickListener {
            toggleMetronome()
        }
        decreaseBpmButton.setOnClickListener {
            changeBpm(-BPM_STEP)
        }
        increaseBpmButton.setOnClickListener {
            changeBpm(BPM_STEP)
        }
        decreaseBpmButton.setOnTouchListener { _, event ->
            handleBpmHold(event, -BPM_STEP)
        }
        increaseBpmButton.setOnTouchListener { _, event ->
            handleBpmHold(event, BPM_STEP)
        }
        backFromPianoTestButton.setOnClickListener {
            showSheetSelection()
        }
        noteBand.onPlaybackFinished = {
            stopSheetMetronomeSound()
            pausePlaybackButton.text = getString(R.string.finished)
            pausePlaybackButton.isEnabled = false
            markCurrentSongPlayed()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (
                    playContainer.visibility == View.VISIBLE ||
                    pianoTestContainer.visibility == View.VISIBLE ||
                    metronomeContainer.visibility == View.VISIBLE
                ) {
                    showSheetSelection()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        findViewById<Button>(R.id.languageButton).setOnClickListener { chooseLanguage() }
        findViewById<Button>(R.id.learnButton).setOnClickListener { openLearn(null) }
        findViewById<Button>(R.id.studyButton).setOnClickListener { openLearn(currentSong) }
        loadUserProfiles()
        setupSheetButtons()
        updateActiveUserUi()
        updateMetronomeUi()
        updateSheetMetronomeSoundButton()
        updateInputModeButtons()
        updateSheetPlaybackModeButton()
        appVersionText.text = currentVersionName()
        updateButton = findViewById(R.id.checkUpdatesButton)
        val startupCheck = lifecycleScope.launch {
            delay(UPDATE_CHECK_DELAY_MS)
            checkForAppUpdate(manual = false)
        }
        updateButton.setOnClickListener {
            startupCheck.cancel()
            checkForAppUpdate(manual = true)
        }
    }

    private fun chooseLanguage() {
        val tags = listOf("", "sl", "en")
        val labels = arrayOf(getString(R.string.system_language), "Slovenščina", "English")
        val selected = tags.indexOf(AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty())
        AlertDialog.Builder(this).setTitle(R.string.language)
            .setSingleChoiceItems(labels, selected) { dialog, index ->
                dialog.dismiss()
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[index]))
            }.show()
    }

    private val learner = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (playContainer.visibility == View.VISIBLE) startSelectedInputIfAllowed()
        val asset = result.data?.getStringExtra("song") ?: return@registerForActivityResult
        val song = assets.open("songs/$asset.json").bufferedReader().use { parseSheetSong(JSONObject(it.readText())) }
        openSong(song)
    }

    private fun startSelectedInputIfAllowed() {
        if (inputMode == InputMode.USB_PIANO ||
            ContextCompat.checkSelfPermission(this, RECORD_AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED
        ) startSelectedInput()
    }

    private fun openLearn(song: SheetSong?) {
        noteBand.pausePlayback()
        stopSheetMetronomeSound()
        stopMetronome()
        hidePracticeHint()
        dispatcher?.stop()
        dispatcher = null
        stopUsbPianoInput()
        setPressedMidiNotes(emptySet())
        if (song != null) {
            pausePlaybackButton.text = getString(R.string.resume)
        }
        val intent = Intent(this, LearnActivity::class.java)
            .putExtra("player", activeUser().id)
            .putExtra("nickname", activeUser().name)
        if (song != null) {
            val notes = visualNotesForSelection(song)
            intent.putExtra("piece", song.displayTitle)
                .putExtra("tempo", currentBpm)
                .putExtra("keys", notes.map { midiNoteNumberForName(it.name) ?: 60 }.toIntArray())
                .putExtra("starts", notes.map { it.startBeat }.toFloatArray())
                .putExtra("lengths", notes.map { it.lengthBeats }.toFloatArray())
        }
        learner.launch(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enterFullscreen()
        }
    }

    private fun enterFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun setupSheetButtons() {
        val songs = loadSongsFromAssets()
        bundledTitles = songs.map { it.title }.toSet()
        songs.forEach(::addSongButton)
    }

    private fun addSongButton(song: SheetSong, addToTop: Boolean = false) {
        val button = Button(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_song_button)
            setTextColor(ContextCompat.getColor(this@MainActivity, android.R.color.black))
            tag = song
            updateSongLabel(song)
            textSize = 18f
            isAllCaps = false
            val padding = (12 * resources.displayMetrics.density).toInt()
            minimumHeight = padding * 5
            setPadding(padding, padding, padding, padding)
            setOnClickListener {
                openSong(song)
            }
        }

        sheetButtonContainer.addView(button, if (addToTop) 0 else -1)
    }

    private fun Button.updateSongLabel(song: SheetSong) {
        val played = song.title in activeUser().playedSongs
        text = buildSpannedString {
            append(song.displayTitle)
            append("\n")
            inSpans(RelativeSizeSpan(0.76f)) {
                append(getString(defaultHandSelection(song).label))
                append(" · ${playbackBpmFor(song)} BPM")
                append("\n")
                append(getString(R.string.difficulty, song.difficulty))
                if (played) append(" · " + getString(R.string.played))
            }
        }
    }

    private val SheetSong.displayTitle: String get() = songTitle(this@MainActivity, title)

    private fun loadSongsFromAssets(): List<SheetSong> {
        val songFiles = assets.list("songs")
            ?.filter { it.endsWith(".json") }
            ?.sorted()
            .orEmpty()

        return songFiles.map { fileName ->
            assets.open("songs/$fileName").bufferedReader().use { reader ->
                val json = JSONObject(reader.readText())
                parseSheetSong(json)
            }
        }
    }

    private fun parseSheetSong(json: JSONObject): SheetSong {
        val title = json.getString("title")
        if (json.has("timedNotes")) {
            return parseTimedSheetSong(title, json)
        }

        val notesJson = json.getJSONArray("notes")
        val notes = List(notesJson.length()) { index -> notesJson.getString(index) }
        return SheetSong(
            title = title,
            notes = notes,
            metronomeSettings = parseMetronomeSettings(json)
        )
    }

    private fun parseTimedSheetSong(title: String, json: JSONObject): SheetSong {
        val notesJson = json.getJSONArray("timedNotes")
        val timedNotes = List(notesJson.length()) { index ->
            val noteJson = notesJson.getJSONObject(index)
            TimedJsonNote(
                name = noteJson.getString("name"),
                startBeat = noteJson.getDouble("startBeat").toFloat(),
                lengthBeats = noteJson.optDouble("lengthBeats", DEFAULT_NOTE_LENGTH_BEATS.toDouble()).toFloat()
            )
        }.sortedWith(compareBy<TimedJsonNote> { it.startBeat }.thenBy { midiNoteNumberForName(it.name) ?: Int.MAX_VALUE })

        val lanes = timedNotes.map { it.name }.distinct()
        val visualNotes = timedNotes.map { note ->
            NoteBandView.SongNote(
                name = note.name,
                startBeat = note.startBeat,
                lengthBeats = note.lengthBeats,
                lane = lanes.indexOf(note.name)
            )
        }

        return SheetSong(
            title = title,
            notes = timedNotes.map { it.name },
            metronomeSettings = parseMetronomeSettings(json),
            visualNotes = visualNotes
        )
    }

    private fun parseMetronomeSettings(json: JSONObject): MetronomeSettings =
        MetronomeSettings(
            beatsPerMinute = json.optJSONObject("metronome")
                ?.optInt("beatsPerMinute", DEFAULT_BEATS_PER_MINUTE)
                ?.coerceToValidBpm()
                ?: DEFAULT_BEATS_PER_MINUTE
        )

    private fun openSong(song: SheetSong) {
        if (dispatcher == null && usbMidiInput == null) startSelectedInput()
        currentSong = song
        handSelection = defaultHandSelection(song)
        isSheetMetronomeSoundEnabled = false
        updateSheetMetronomeSoundButton()
        setBpm(playbackBpmFor(song))
        showSongWithCurrentHandSelection(restartPlayback = true)

        sheetSelectionContainer.visibility = View.GONE
        playContainer.visibility = View.VISIBLE
    }

    private fun showSongWithCurrentHandSelection(restartPlayback: Boolean) {
        val song = currentSong ?: return
        val visibleVisualNotes = visualNotesForSelection(song)
        val visibleSteps = stepsForVisualNotes(visibleVisualNotes)

        exercise = SimpleNoteExercise.fromSteps(visibleSteps)
        taskText.text = getString(R.string.play_notes, displaySteps(visibleSteps))
        metronomeSpeedText.text = getString(R.string.metro_bpm, currentBpm)
        noteBand.setSongNotes(
            visibleVisualNotes,
            restartPlayback = restartPlayback && sheetPlaybackMode == SheetPlaybackMode.FLOW
        )
        updateHandSelectionButton(song)
        pausePlaybackButton.text = getString(R.string.pause)
        pausePlaybackButton.isEnabled = true
        hidePracticeHint()
        if (restartPlayback && sheetPlaybackMode == SheetPlaybackMode.WAIT_FOR_NOTE) {
            startWaitForNotePlayback()
        }
    }

    private fun cycleHandSelection() {
        val song = currentSong ?: return
        val availableSelections = availableHandSelections(song)
        val currentIndex = availableSelections.indexOf(handSelection).takeIf { it >= 0 } ?: 0
        handSelection = availableSelections[(currentIndex + 1) % availableSelections.size]
        showSongWithCurrentHandSelection(restartPlayback = true)
    }

    private fun updateHandSelectionButton(song: SheetSong) {
        val availableSelections = availableHandSelections(song)
        handSelectionButton.visibility = if (availableSelections.size > 1) View.VISIBLE else View.GONE
        handSelectionButton.text = getString(R.string.play_hand, getString(handSelection.label))
    }

    private fun defaultHandSelection(song: SheetSong): HandSelection {
        val hands = song.visualNotes.map { handForNoteName(it.name) }.toSet()
        return when {
            hands == setOf(HandSelection.LEFT) -> HandSelection.LEFT
            hands == setOf(HandSelection.RIGHT) -> HandSelection.RIGHT
            else -> HandSelection.BOTH
        }
    }

    private fun availableHandSelections(song: SheetSong): List<HandSelection> {
        val hasLeft = song.visualNotes.any { handForNoteName(it.name) == HandSelection.LEFT }
        val hasRight = song.visualNotes.any { handForNoteName(it.name) == HandSelection.RIGHT }
        return when {
            hasLeft && hasRight -> listOf(HandSelection.BOTH, HandSelection.LEFT, HandSelection.RIGHT)
            hasLeft -> listOf(HandSelection.LEFT)
            hasRight -> listOf(HandSelection.RIGHT)
            else -> listOf(HandSelection.BOTH)
        }
    }

    private fun visualNotesForSelection(song: SheetSong): List<NoteBandView.SongNote> =
        song.visualNotesForCurrentSelection()

    private fun SheetSong.visualNotesForCurrentSelection(): List<NoteBandView.SongNote> =
        when (handSelection) {
            HandSelection.BOTH -> visualNotes
            HandSelection.LEFT -> visualNotes.filter { handForNoteName(it.name) == HandSelection.LEFT }
            HandSelection.RIGHT -> visualNotes.filter { handForNoteName(it.name) == HandSelection.RIGHT }
        }

    private fun handForNoteName(noteName: String): HandSelection {
        val noteNumber = midiNoteNumberForName(noteName) ?: return HandSelection.RIGHT
        return if (noteNumber < MIDDLE_C_MIDI_NOTE) HandSelection.LEFT else HandSelection.RIGHT
    }

    private fun stepsForVisualNotes(notes: List<NoteBandView.SongNote>): List<Set<String>> =
        notes
            .groupBy { it.startBeat }
            .toSortedMap()
            .values
            .map { notesAtBeat ->
                notesAtBeat
                    .sortedBy { midiNoteNumberForName(it.name) ?: Int.MAX_VALUE }
                    .map { it.name }
                    .toSet()
            }

    private fun displaySteps(steps: List<Set<String>>): String =
        steps.joinToString(" ") { step ->
            step.joinToString("+") { noteName -> displayPitch(resources, noteName).replace(NOTE_OCTAVE_SUFFIX_PATTERN, "") }
        }

    private fun importMidiSong(uri: Uri) {
        val song = runCatching {
            val bytes = contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.readBytes()
            } ?: error(getString(R.string.midi_read))

            createSongFromMidi(
                title = displayNameForUri(uri),
                midiSong = MidiNoteExtractor.extractNotes(bytes)
            )
        }.getOrElse { error ->
            Toast.makeText(this, getString(R.string.midi_error, error.message), Toast.LENGTH_LONG).show()
            return
        }

        addSongButton(song, addToTop = true)
        Toast.makeText(this, getString(R.string.imported_count, song.notes.size), Toast.LENGTH_SHORT).show()
        openSong(song)
    }

    private fun createSongFromMidi(title: String, midiSong: MidiNoteExtractor.MidiSong): SheetSong {
        require(midiSong.notes.isNotEmpty()) { getString(R.string.no_midi_notes) }

        val notesToImport = midiSong.notes.take(MAX_IMPORTED_MIDI_NOTES)
        val firstTick = notesToImport.first().startTick
        val ticksPerBeat = midiSong.ticksPerQuarterNote.toFloat()
        val lanes = notesToImport.map { it.name }.distinct()
        val visualNotes = notesToImport.map { note ->
            NoteBandView.SongNote(
                name = note.name,
                startBeat = max(0f, (note.startTick - firstTick) / ticksPerBeat),
                lengthBeats = max(MIN_IMPORTED_NOTE_LENGTH_BEATS, note.durationTicks / ticksPerBeat),
                lane = lanes.indexOf(note.name)
            )
        }

        return SheetSong(
            title = getString(R.string.imported, title),
            notes = notesToImport.map { it.name },
            metronomeSettings = MetronomeSettings(currentBpm),
            visualNotes = visualNotes
        )
    }

    private fun displayNameForUri(uri: Uri): String {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor: Cursor ->
                if (cursor.moveToFirst()) {
                    val displayNameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (displayNameIndex >= 0) {
                        return cursor.getString(displayNameIndex)
                    }
                }
            }

        return uri.lastPathSegment ?: getString(R.string.midi_song)
    }

    private fun showSheetSelection() {
        dispatcher?.stop()
        dispatcher = null
        stopUsbPianoInput()
        setPressedMidiNotes(emptySet())
        greatWorkText.animate().cancel()
        greatWorkText.alpha = 0f
        noteBand.pausePlayback()
        stopSheetMetronomeSound()
        hidePracticeHint()
        playContainer.visibility = View.GONE
        pianoTestContainer.visibility = View.GONE
        metronomeContainer.visibility = View.GONE
        sheetSelectionContainer.visibility = View.VISIBLE
    }

    private fun showPianoTest() {
        noteBand.pausePlayback()
        stopSheetMetronomeSound()
        hidePracticeHint()
        sheetSelectionContainer.visibility = View.GONE
        playContainer.visibility = View.GONE
        metronomeContainer.visibility = View.GONE
        pianoTestContainer.visibility = View.VISIBLE
        setInputMode(InputMode.USB_PIANO)
    }

    private fun showMetronomeSettings() {
        noteBand.pausePlayback()
        stopSheetMetronomeSound()
        sheetSelectionContainer.visibility = View.GONE
        playContainer.visibility = View.GONE
        pianoTestContainer.visibility = View.GONE
        metronomeContainer.visibility = View.VISIBLE
        updateMetronomeUi()
    }

    private fun toggleSheetPlayback() {
        if (sheetPlaybackMode == SheetPlaybackMode.WAIT_FOR_NOTE) {
            startWaitForNotePlayback()
            startSheetMetronomeSoundIfNeeded()
            return
        }

        if (noteBand.hasPlaybackFinished()) {
            pausePlaybackButton.text = getString(R.string.finished)
            pausePlaybackButton.isEnabled = false
            return
        }

        if (noteBand.isPlaybackPaused()) {
            noteBand.resumePlayback()
            pausePlaybackButton.text = getString(R.string.pause)
            startSheetMetronomeSoundIfNeeded()
        } else {
            noteBand.pausePlayback()
            pausePlaybackButton.text = getString(R.string.resume)
            stopSheetMetronomeSound()
        }
    }

    private val metronomeTickRunnable = object : Runnable {
        override fun run() {
            if (!isMetronomePlaying) return

            metronomeTone.startTone(ToneGenerator.TONE_PROP_BEEP, METRONOME_TICK_MS)
            mainHandler.postDelayed(this, 60_000L / currentBpm)
        }
    }

    private fun toggleMetronome() {
        if (isMetronomePlaying) {
            stopMetronome()
        } else {
            startMetronome()
        }
    }

    private fun startMetronome() {
        if (isMetronomePlaying) return

        isMetronomePlaying = true
        updateMetronomeUi()
        metronomeTickRunnable.run()
    }

    private fun stopMetronome() {
        isMetronomePlaying = false
        mainHandler.removeCallbacks(metronomeTickRunnable)
        metronomeTone.stopTone()
        updateMetronomeUi()
    }

    private fun toggleSheetMetronomeSound() {
        if (isSheetMetronomeSoundEnabled) {
            stopSheetMetronomeSound()
            isSheetMetronomeSoundEnabled = false
        } else {
            isSheetMetronomeSoundEnabled = true
            startSheetMetronomeSoundIfNeeded()
        }
        updateSheetMetronomeSoundButton()
    }

    private fun startSheetMetronomeSoundIfNeeded() {
        if (!isSheetMetronomeSoundEnabled || playContainer.visibility != View.VISIBLE) return
        if (sheetPlaybackMode == SheetPlaybackMode.FLOW && noteBand.isPlaybackPaused()) return
        startMetronome()
    }

    private fun stopSheetMetronomeSound() {
        if (isSheetMetronomeSoundEnabled) {
            stopMetronome()
        }
    }

    private fun updateSheetMetronomeSoundButton() {
        if (!::sheetMetronomeSoundButton.isInitialized) return
        sheetMetronomeSoundButton.text = if (isSheetMetronomeSoundEnabled) {
            getString(R.string.sound_on)
        } else {
            getString(R.string.sound_off)
        }
    }

    private fun setBpm(bpm: Int) {
        currentBpm = bpm.coerceToValidBpm()
        noteBand.setBeatsPerMinute(currentBpm)
        updateMetronomeUi()
    }

    private fun changeBpm(delta: Int) {
        setBpm(currentBpm + delta)
    }

    private fun handleBpmHold(event: MotionEvent, delta: Int): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startBpmHold(delta)
                return false
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                stopBpmHold()
                return false
            }
        }

        return false
    }

    private fun startBpmHold(delta: Int) {
        stopBpmHold()
        var repeatCount = 0
        val runnable = object : Runnable {
            override fun run() {
                changeBpm(delta)
                repeatCount++
                mainHandler.postDelayed(this, bpmHoldDelay(repeatCount))
            }
        }
        bpmHoldRunnable = runnable
        mainHandler.postDelayed(runnable, INITIAL_BPM_HOLD_DELAY_MS)
    }

    private fun stopBpmHold() {
        bpmHoldRunnable?.let(mainHandler::removeCallbacks)
        bpmHoldRunnable = null
    }

    private fun bpmHoldDelay(repeatCount: Int): Long = when {
        repeatCount < 4 -> 180L
        repeatCount < 10 -> 100L
        else -> 55L
    }

    private fun updateMetronomeUi() {
        if (::bpmValueText.isInitialized) {
            bpmValueText.text = getString(R.string.bpm_readout, currentBpm)
            decreaseBpmButton.isEnabled = currentBpm > MIN_BEATS_PER_MINUTE
            increaseBpmButton.isEnabled = currentBpm < MAX_BEATS_PER_MINUTE
            metronomeStartStopButton.text = if (isMetronomePlaying) getString(R.string.stop) else getString(R.string.start)
        }

        if (::metronomeSpeedText.isInitialized) {
            metronomeSpeedText.text = getString(R.string.metro_bpm, currentBpm)
        }

        if (::sheetBpmValueText.isInitialized) {
            sheetBpmValueText.text = getString(R.string.bpm_readout, currentBpm)
            sheetDecreaseBpmButton.isEnabled = currentBpm > MIN_BEATS_PER_MINUTE
            sheetIncreaseBpmButton.isEnabled = currentBpm < MAX_BEATS_PER_MINUTE
        }
    }

    private fun toggleSheetPlaybackMode() {
        sheetPlaybackMode = when (sheetPlaybackMode) {
            SheetPlaybackMode.FLOW -> SheetPlaybackMode.WAIT_FOR_NOTE
            SheetPlaybackMode.WAIT_FOR_NOTE -> SheetPlaybackMode.FLOW
        }
        updateSheetPlaybackModeButton()

        if (currentSong == null) return
        hidePracticeHint()
        showSongWithCurrentHandSelection(restartPlayback = true)
    }

    private fun updateSheetPlaybackModeButton() {
        noteGateModeButton.text = when (sheetPlaybackMode) {
            SheetPlaybackMode.FLOW -> getString(R.string.flow)
            SheetPlaybackMode.WAIT_FOR_NOTE -> getString(R.string.wait_mode)
        }
    }

    private fun startWaitForNotePlayback() {
        if (!::exercise.isInitialized) return
        if (exercise.isFinished()) {
            finishWaitForNotePlayback()
            return
        }

        hidePracticeHint()
        pausePlaybackButton.text = getString(R.string.waiting)
        pausePlaybackButton.isEnabled = true
        noteBand.scrollToNote(exercise.currentIndex()) {
            schedulePracticeHint()
        }
    }

    private fun finishWaitForNotePlayback() {
        hidePracticeHint()
        noteBand.scrollToNote(Int.MAX_VALUE) {
            pausePlaybackButton.text = getString(R.string.finished)
            pausePlaybackButton.isEnabled = false
            markCurrentSongPlayed()
        }
    }

    private fun playbackBpmFor(song: SheetSong): Int =
        (song.metronomeSettings.beatsPerMinute * activeUser().speedPercent / 100f)
            .roundToInt()
            .coerceToValidBpm()

    private fun activeUser(): UserProfile =
        userProfiles.firstOrNull { it.id == activeUserId } ?: userProfiles.first()

    private fun markCurrentSongPlayed() {
        val songTitle = currentSong?.title ?: return
        if (activeUser().playedSongs.add(songTitle)) {
            saveUserProfiles()
            updateActiveUserUi()
        }
    }

    private fun updateActiveUserUi() {
        if (!::activeUserText.isInitialized || userProfiles.isEmpty()) return
        val user = activeUser()
        val played = bundledTitles.count { it in user.playedSongs }
        val progress = if (availableSongCount == 0) 0 else played * 100 / availableSongCount
        activeUserText.text = getString(R.string.player_progress, user.name, played, availableSongCount, user.speedPercent)
        activeUserProgress.progress = progress
        for (index in 0 until sheetButtonContainer.childCount) {
            val button = sheetButtonContainer.getChildAt(index) as Button
            button.updateSongLabel(button.tag as SheetSong)
        }
    }

    private fun showUserSettings() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 16, 40, 8)
        }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(rows)

        fun rebuildRows() {
            rows.removeAllViews()
            userProfiles.forEach { user ->
                val header = RadioButton(this).apply {
                    text = user.name
                    isChecked = user.id == activeUserId
                    setOnClickListener {
                        activeUserId = user.id
                        saveUserProfiles()
                        updateActiveUserUi()
                        rebuildRows()
                    }
                }
                rows.addView(header)
                val played = bundledTitles.count { it in user.playedSongs }
                rows.addView(TextView(this).apply {
                    text = getString(R.string.knowledge, played, availableSongCount)
                })
                rows.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = availableSongCount.coerceAtLeast(1)
                    progress = played
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 24))
                val speedLabel = TextView(this).apply { text = getString(R.string.play_speed, user.speedPercent) }
                rows.addView(speedLabel)
                rows.addView(SeekBar(this).apply {
                    max = MAX_USER_SPEED_PERCENT - MIN_USER_SPEED_PERCENT
                    progress = user.speedPercent - MIN_USER_SPEED_PERCENT
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            user.speedPercent = MIN_USER_SPEED_PERCENT + progress
                            speedLabel.text = getString(R.string.play_speed, user.speedPercent)
                            saveUserProfiles()
                            updateActiveUserUi()
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                        override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                    })
                })
            }
        }
        rebuildRows()

        val nameInput = EditText(this).apply { hint = getString(R.string.new_player) }
        content.addView(nameInput)
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.player_settings))
            .setView(ScrollView(this).apply { addView(content) })
            .setNegativeButton(getString(R.string.close), null)
            .setPositiveButton(getString(R.string.add_player), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                if (name.isBlank()) {
                    nameInput.error = getString(R.string.enter_name)
                } else {
                    val user = UserProfile(System.currentTimeMillis().toString(), name)
                    userProfiles += user
                    activeUserId = user.id
                    nameInput.text.clear()
                    saveUserProfiles()
                    updateActiveUserUi()
                    rebuildRows()
                }
            }
        }
        dialog.show()
    }

    private fun loadUserProfiles() {
        val preferences = getSharedPreferences(USER_PREFERENCES, Context.MODE_PRIVATE)
        val saved = preferences.getString(USER_PROFILES_KEY, null)
        if (saved != null) runCatching {
            val array = JSONArray(saved)
            repeat(array.length()) { index ->
                val json = array.getJSONObject(index)
                val played = json.optJSONArray("playedSongs") ?: JSONArray()
                userProfiles += UserProfile(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    speedPercent = json.optInt("speedPercent", DEFAULT_USER_SPEED_PERCENT)
                        .coerceIn(MIN_USER_SPEED_PERCENT, MAX_USER_SPEED_PERCENT),
                    playedSongs = MutableList(played.length()) { played.getString(it) }.toMutableSet()
                )
            }
        }
        if (userProfiles.isEmpty()) userProfiles += UserProfile("default", getString(R.string.player))
        activeUserId = preferences.getString(ACTIVE_USER_KEY, userProfiles.first().id)
            ?.takeIf { id -> userProfiles.any { it.id == id } }
            ?: userProfiles.first().id
    }

    private fun saveUserProfiles() {
        val array = JSONArray()
        userProfiles.forEach { user ->
            array.put(JSONObject().apply {
                put("id", user.id)
                put("name", user.name)
                put("speedPercent", user.speedPercent)
                put("playedSongs", JSONArray(user.playedSongs.toList()))
            })
        }
        getSharedPreferences(USER_PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(USER_PROFILES_KEY, array.toString())
            .putString(ACTIVE_USER_KEY, activeUserId)
            .apply()
    }

    private fun checkForAppUpdate(manual: Boolean) {
        // A tap during the automatic request should reuse its result.
        if (manual) {
            manualUpdateCheck = true
            updateButton.isEnabled = false
            updateButton.setText(R.string.checking_updates)
        }
        if (checkingUpdates) return
        checkingUpdates = true
        val installed = currentVersionName()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { fetchLatestRelease(installed) }
            }
            if (isFinishing || isDestroyed) return@launch
            val showStatus = manualUpdateCheck
            checkingUpdates = false
            manualUpdateCheck = false
            updateButton.isEnabled = true
            updateButton.setText(R.string.check_updates)

            val release = result.getOrNull()
            if (release == null && !showStatus) return@launch
            val dialog = AlertDialog.Builder(this@MainActivity)
                .setNeutralButton(R.string.github_releases) { _, _ ->
                    openWebAddress(release?.pageUrl ?: RELEASES_PAGE)
                }
            when {
                result.isFailure -> dialog
                    .setTitle(R.string.update_check_failed)
                    .setMessage(R.string.update_retry)
                    .setPositiveButton(R.string.retry) { _, _ -> checkForAppUpdate(manual = true) }
                    .setNegativeButton(android.R.string.cancel, null)
                release == null -> dialog
                    .setTitle(R.string.up_to_date)
                    .setMessage(getString(R.string.installed_version, installed))
                    .setPositiveButton(android.R.string.ok, null)
                else -> {
                    dialog.setTitle(R.string.update_available)
                        .setMessage(getString(R.string.update_versions, installed, release.tag))
                        .setNegativeButton(R.string.later, null)
                    release.apkUrl?.let { url ->
                        dialog.setPositiveButton(R.string.download_update) { _, _ -> openWebAddress(url) }
                    }
                }
            }
            dialog.show()
        }
    }

    private fun openWebAddress(address: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        }.onFailure {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun currentVersionName(): String = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    private fun requestMicPermission() {
        stopUsbPianoInput()
        if (ContextCompat.checkSelfPermission(this, RECORD_AUDIO_PERMISSION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pitchText.text = getString(R.string.mic_permission)
            pianoTestStatusText.text = getString(R.string.mic_permission)
            ActivityCompat.requestPermissions(
                this,
                arrayOf(RECORD_AUDIO_PERMISSION),
                REQUEST_MIC
            )
        } else {
            startPitchDetection()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_MIC &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            if (inputMode == InputMode.MICROPHONE) {
                startPitchDetection()
            }
        } else if (requestCode == REQUEST_MIC) {
            pitchText.text = getString(R.string.mic_denied)
            pianoTestStatusText.text = getString(R.string.mic_denied)
        }
    }

    private fun startPitchDetection() {
        stopUsbPianoInput()
        dispatcher?.stop()
        val audio = AudioDispatcherFactory.fromDefaultMicrophone(22050, 1024, 0)
        dispatcher = audio

        val pitchDetector = PitchProcessor(
            PitchProcessor.PitchEstimationAlgorithm.YIN,
            22050f,
            1024
        ) { pitchDetectionResult, audioEvent ->
            val pitchInHz = pitchDetectionResult.pitch
            val isVoiceLevel = audioEvent.rms >= MIN_VOICE_RMS
            val isConfidentPitch = pitchDetectionResult.isPitched &&
                pitchDetectionResult.probability >= MIN_PITCH_PROBABILITY

            runOnUiThread {
                if (dispatcher !== audio) return@runOnUiThread
                if (pitchInHz > 0 && isVoiceLevel && isConfidentPitch) {

                    val noteName = frequencyToNoteName(pitchInHz)
                    val noteNumber = midiNoteNumberForName(noteName)
                    pitchText.text = getString(R.string.mic_pitch, displayPitch(resources, noteName), pitchInHz.toInt())
                    pianoTestStatusText.text = getString(R.string.mic_pitch, displayPitch(resources, noteName), pitchInHz.toInt())
                    setPressedMidiNotes(noteNumber?.let(::setOf).orEmpty())
                    handleDetectedNote(noteName)
                } else {
                    pitchText.text = getString(R.string.mic_wait)
                    pianoTestStatusText.text = getString(R.string.mic_wait)
                    noteBand.clearDetectedNote()
                    setPressedMidiNotes(emptySet())
                }
            }
        }

        audio.addAudioProcessor(pitchDetector)

        Thread {
            audio.run()
        }.start()
    }

    private fun toggleInputMode() {
        setInputMode(
            when (inputMode) {
                InputMode.MICROPHONE -> InputMode.USB_PIANO
                InputMode.USB_PIANO -> InputMode.MICROPHONE
            }
        )
    }

    private fun setInputMode(mode: InputMode) {
        if (inputMode == mode && (dispatcher != null || usbMidiInput != null)) return
        inputMode = mode
        updateInputModeButtons()
        setPressedMidiNotes(emptySet())
        noteBand.clearDetectedNote()
        startSelectedInput()
    }

    private fun updateInputModeButtons() {
        val text = when (inputMode) {
            InputMode.MICROPHONE -> getString(R.string.input_mic)
            InputMode.USB_PIANO -> getString(R.string.usb_input)
        }
        inputModeButton.text = text
        playInputModeButton.text = text
        testInputModeButton.text = text
    }

    private fun startSelectedInput() {
        when (inputMode) {
            InputMode.MICROPHONE -> requestMicPermission()
            InputMode.USB_PIANO -> startUsbPianoInput()
        }
    }

    private fun startUsbPianoInput() {
        dispatcher?.stop()
        dispatcher = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            pitchText.text = getString(R.string.usb_version)
            pianoTestStatusText.text = getString(R.string.usb_version)
            return
        }

        stopUsbPianoInput()
        usbMidiInput = UsbMidiPianoInput(this, object : UsbMidiPianoInput.Listener {
            override fun onMidiStatusChanged(status: String) {
                runOnUiThread {
                    pitchText.text = status
                    pianoTestStatusText.text = status
                }
            }

            override fun onMidiNoteOn(noteNumber: Int, noteName: String) {
                runOnUiThread {
                    pressedMidiNotes += noteNumber
                    updatePressedNotes()
                    pitchText.text = getString(R.string.usb_pitch, displayPitch(resources, noteName))
                    pianoTestStatusText.text = getString(R.string.usb_pitch, displayPitch(resources, noteName))
                    handleDetectedNote(noteName)
                }
            }

            override fun onMidiNoteOff(noteNumber: Int, noteName: String) {
                runOnUiThread {
                    pressedMidiNotes -= noteNumber
                    updatePressedNotes()
                    if (pressedMidiNotes.isEmpty()) {
                        noteBand.clearDetectedNote()
                    }
                }
            }
        }).also { it.start() }
    }

    private fun stopUsbPianoInput() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) usbMidiInput?.stop()
        usbMidiInput = null
    }

    private fun toggleTestKeyboard() {
        val show = testKeyboardView.visibility != View.VISIBLE
        testKeyboardView.visibility = if (show) View.VISIBLE else View.GONE
        testKeyboardToggleButton.text = if (show) getString(R.string.hide_keys) else getString(R.string.show_test)
        setKeyboardFocusedLayout(show)
        if (hintTargetNote != null) {
            val showingHint = practiceHintKeyboardView.isShown || testKeyboardView.hasSuggestion()
            if (showingHint) showPracticeHintIfStillWaiting()
        }
        if (!show) {
            pressedMidiNotes.toList().forEach(testPianoSound::noteOff)
            setPressedMidiNotes(emptySet())
        }
    }

    private fun setKeyboardFocusedLayout(enabled: Boolean) {
        val views = listOf(sheetMetronomeControls, taskText, metronomeSpeedText, pitchText)
        if (enabled) {
            views.forEach { view ->
                keyboardHiddenViewVisibilities[view] = view.visibility
                view.visibility = View.GONE
            }
        } else {
            views.forEach { view ->
                view.visibility = keyboardHiddenViewVisibilities.remove(view) ?: view.visibility
            }
        }
    }

    private fun onTestKeyboardNoteOn(noteNumber: Int) {
        val noteName = MidiNoteExtractor.noteName(noteNumber)
        testPianoSound.noteOn(noteNumber)
        pressedMidiNotes += noteNumber
        updatePressedNotes()
        pitchText.text = getString(R.string.test_pitch, displayPitch(resources, noteName))
        handleDetectedNote(noteName)
    }

    private fun onTestKeyboardNoteOff(noteNumber: Int) {
        testPianoSound.noteOff(noteNumber)
        pressedMidiNotes -= noteNumber
        updatePressedNotes()
        if (pressedMidiNotes.isEmpty()) noteBand.clearDetectedNote()
    }

    private fun handleDetectedNote(noteName: String) {
        noteBand.setDetectedNote(noteName)

        if (playContainer.visibility != View.VISIBLE || !::exercise.isInitialized) return

        val nowMs = SystemClock.elapsedRealtime()
        if (sheetPlaybackMode == SheetPlaybackMode.WAIT_FOR_NOTE) {
            if (exercise.matchesCurrentNote(noteName, nowMs)) {
                showGreatWork()
                hidePracticeHint()
                if (exercise.isFinished()) {
                    finishWaitForNotePlayback()
                } else {
                    startWaitForNotePlayback()
                }
            }
        } else if (exercise.onNoteDetected(noteName, nowMs)) {
            showGreatWork()
        }
    }

    private fun setPressedMidiNotes(notes: Set<Int>) {
        pressedMidiNotes.clear()
        pressedMidiNotes += notes
        updatePressedNotes()
    }

    private fun updatePressedNotes() {
        pianoKeyboardView.setPressedNotes(pressedMidiNotes)
        practiceHintKeyboardView.setPressedNotes(pressedMidiNotes)
        testKeyboardView.setPressedNotes(pressedMidiNotes)
        val pressedText = pressedMidiNotes
            .sorted()
            .joinToString(" ") { displayPitch(resources, MidiNoteExtractor.noteName(it)) }
            .ifBlank { getString(R.string.none) }
        pressedNotesText.text = getString(R.string.pressed, pressedText)
    }

    private fun schedulePracticeHint() {
        hintTargetNote = exercise.currentNote()
        practiceHintKeyboardView.removeCallbacks(showHintRunnable)
        practiceHintKeyboardView.postDelayed(showHintRunnable, NOTE_HINT_DELAY_MS)
    }

    private fun showPracticeHintIfStillWaiting() {
        val targetNote = hintTargetNote ?: return
        if (playContainer.visibility != View.VISIBLE) return
        if (sheetPlaybackMode != SheetPlaybackMode.WAIT_FOR_NOTE) return
        if (targetNote != exercise.currentNote()) return

        val targetNoteNumber = midiNoteNumberForName(targetNote) ?: return
        if (testKeyboardView.isShown && targetNoteNumber in TEST_KEYBOARD_FIRST_NOTE..TEST_KEYBOARD_LAST_NOTE) {
            testKeyboardView.setSuggestedNotes(setOf(targetNoteNumber))
            practiceHintKeyboardView.visibility = View.GONE
            return
        }
        testKeyboardView.clearSuggestedNotes()
        practiceHintKeyboardView.setSuggestedNotes(setOf(targetNoteNumber))
        practiceHintKeyboardView.visibility = View.VISIBLE
    }

    private fun hidePracticeHint() {
        practiceHintKeyboardView.removeCallbacks(showHintRunnable)
        hintTargetNote = null
        testKeyboardView.clearSuggestedNotes()
        practiceHintKeyboardView.clearSuggestedNotes()
        practiceHintKeyboardView.visibility = View.GONE
    }

    private fun showGreatWork() {
        greatWorkText.animate().cancel()
        greatWorkText.alpha = 0f

        greatWorkText.animate()
            .alpha(1f)
            .setDuration(500L)
            .withEndAction {
                greatWorkText.animate()
                    .alpha(0f)
                    .setStartDelay(900L)
                    .setDuration(700L)
                    .start()
            }
            .start()
    }

    private fun frequencyToNoteName(freq: Float): String {
        val noteNames = arrayOf(
            "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
        )

        val a4 = 440.0
        val noteNumber = (12 * (log2(freq / a4)) + 69).roundToInt()
        val name = noteNames[noteNumber % 12]
        val octave = noteNumber / 12 - 1

        return "$name$octave"
    }

    override fun onDestroy() {
        dispatcher?.stop()
        stopUsbPianoInput()
        stopBpmHold()
        stopMetronome()
        metronomeTone.release()
        testPianoSound.release()
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        if (
            ::keepMetronomeInBackgroundCheckBox.isInitialized &&
            !keepMetronomeInBackgroundCheckBox.isChecked
        ) {
            stopMetronome()
        }
    }

    private fun Int.coerceToValidBpm(): Int {
        val roundedToStep = ((this + BPM_STEP / 2) / BPM_STEP) * BPM_STEP
        return roundedToStep.coerceIn(MIN_BEATS_PER_MINUTE, MAX_BEATS_PER_MINUTE)
    }

    companion object {
        private data class TimedJsonNote(
            val name: String,
            val startBeat: Float,
            val lengthBeats: Float
        )

        private const val DEFAULT_BEATS_PER_MINUTE = 60
        private const val MIN_BEATS_PER_MINUTE = 20
        private const val MAX_BEATS_PER_MINUTE = 150
        private const val BPM_STEP = 5
        private const val INITIAL_BPM_HOLD_DELAY_MS = 350L
        private const val METRONOME_TICK_MS = 70
        private const val MIN_VOICE_RMS = 0.015
        private const val MIN_PITCH_PROBABILITY = 0.75f
        private const val DEFAULT_NOTE_SPACING_BEATS = 1.4f
        private const val DEFAULT_NOTE_LENGTH_BEATS = 1f
        private const val MIN_IMPORTED_NOTE_LENGTH_BEATS = 0.25f
        private const val MAX_IMPORTED_MIDI_NOTES = 256
        private const val MIDI_MIME_TYPE = "audio/midi"
        private const val LEGACY_MIDI_MIME_TYPE = "audio/x-midi"
        private const val OCTET_STREAM_MIME_TYPE = "application/octet-stream"
        private const val ANY_FILE_MIME_TYPE = "*/*"
        private const val NOTE_HINT_DELAY_MS = 5_000L
        private const val DEFAULT_USER_SPEED_PERCENT = 50
        private const val MIN_USER_SPEED_PERCENT = 25
        private const val MAX_USER_SPEED_PERCENT = 100
        private const val USER_PREFERENCES = "user_profiles"
        private const val USER_PROFILES_KEY = "profiles"
        private const val ACTIVE_USER_KEY = "active_user"
        private const val UPDATE_CHECK_DELAY_MS = 1_500L
        private const val TEST_KEYBOARD_FIRST_NOTE = 60
        private const val TEST_KEYBOARD_LAST_NOTE = 72
        private val NOTE_OCTAVE_SUFFIX_PATTERN = Regex("-?\\d+$")
    }
}
