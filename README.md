# Liano

Liano is an Android music practice app that helps beginners connect what they see on screen with the notes they play or sing. It combines simple song exercises, real-time note detection, and a visual note lane so practice feels immediate and easy to follow.

The app is designed for landscape use and supports both microphone pitch detection and USB MIDI piano input.

## Za začetek

Na zaslonu s skladbami izberi **Jezik → Slovenščina**, če je aplikacija v angleščini, pa **Language → Slovenščina**. Pri nastavitvi **Jezik naprave** Liano na slovenski napravi samodejno uporabi slovenščino.

1. V razdelku **Igralci** izberi svoj profil. Vsak igralec ima svoj napredek.
2. Odpri **Učenje** in izberi igrivo ali poglobljeno učenje. Začni od začetka ali preveri svoje znanje.
3. Izberi **Poslušaj**, nato **Začni vajo**. Na zaslonu lahko vadiš brez mikrofona ali zunanjega klavirja.
4. Izberi **Poskusi samostojno**. Za zvezdico opravi celoten izziv brez namigov. Pod **Moj napredek** najdeš rezultate in vaje za ponovitev.

## Liano Learn

Choose **Language** to switch between Slovenian and English. From **Songs**, select a player under **Users**, then open **Learn**. Choose Playful or Focused coaching, start at middle C, take a short level check or browse by skill. The 24 lessons cover keyboard geography, ear training, rhythm, notation, coordination, chords, fluency and independent study. Both teaching styles cover the same skills.

- **Listen** plays the exercise. **Read aloud** uses an installed offline voice for the selected language. Visual instructions work without speech.
- Use touch or USB MIDI for the full course. Microphone input is for single pitches. Use a short silence between repetitions and switch to touch for timing, holds or chords.
- The four-beat count-in precedes timed challenges. Use **Settings** to adjust timing. Pitch-only exercises wait for each correct note.
- Full independent challenges earn progress. Guided attempts, demos, isolated hands, excerpts and transpositions are for practice. A due review uses a different phrase. The learning journal is separate from free-play song history.
- Open a song or import MIDI and select **Practice loop** to hear and repeat a section. Imported hand assignments use middle C as the dividing point. Drills follow note attacks. Fingering, phrasing, balance and pedal use are self-reviewed.
- Course data and player history are local. The learning module does not save microphone recordings.

See [language and course authoring](docs/localization.md).

## Features

- Real-time microphone pitch detection for vocal or acoustic note practice
- USB MIDI piano input support on compatible Android devices
- Visual note lanes that show the current exercise and detected note
- Built-in beginner-friendly practice songs loaded from JSON assets
- MIDI file import for creating playable exercises from your own songs
- Piano test screen with highlighted pressed keys
- Hideable one-octave touch keyboard for testing songs without USB MIDI hardware
- Fullscreen landscape interface for focused practice

## Song difficulty

Each song card shows an estimated difficulty from 1 (easiest) to 10 (hardest). The calculation uses the pace of note changes, rhythmic variation, jumps within each hand, simultaneous notes, two-hand coordination, and the number of steps. Notes below middle C count as left-hand notes.

The rating covers the full arrangement at its original tempo or the tempo assigned during MIDI import. The BPM on the card reflects the player's speed setting, so slowing down practice leaves the rating unchanged.

## Screens

- Song selection: choose a built-in exercise or import a MIDI file.
- Practice view: follow the note lane, pause or resume playback, and see detected notes.
- Piano test: check USB piano or microphone input and view currently pressed notes.

## Tech Stack

- Kotlin
- Android SDK 36
- AndroidX and Material Components
- Jetpack Compose dependencies enabled
- TarsosDSP for audio pitch detection
- JUnit for unit testing

## Requirements

- Android Studio
- Java 11
- Android SDK with compile SDK 36
- Android device or emulator running Android 5.0 or newer
- Microphone permission for audio pitch detection
- Android 6.0 or newer for USB MIDI piano input

## Build

Clone the repository and build the debug APK:

```powershell
.\gradlew.bat :app:assembleDebug
```

Run unit tests:

```powershell
.\gradlew.bat testDebugUnitTest
```

Install on a connected device or emulator:

```powershell
.\gradlew.bat :app:installDebug
```

The debug APK is generated in:

```text
app/build/outputs/apk/debug/
```

## Checking for updates

Choose **Check for updates** on the main menu to compare your installed version with the latest stable [Liano release](https://github.com/rokx/Liano/releases). When an update is available, choose **Download** to open the APK link in your browser or **GitHub releases** to review the release notes. If the APK is still being published, the release page remains available.

Liano also checks at startup and only prompts when a newer version is available.

## Publishing releases

Release APKs are signed with a persistent key so Android can install each newer
version over the previous one. Configure these GitHub Actions repository secrets:

- `ANDROID_SIGNING_KEY`: the release keystore encoded as a single-line Base64 value
- `ANDROID_KEYSTORE_PASSWORD`: the keystore password
- `ANDROID_KEY_ALIAS`: the signing key alias
- `ANDROID_KEY_PASSWORD`: the signing key password

Keep the keystore and its passwords backed up securely. Losing or replacing the key
prevents future APKs from updating installations signed with the old key. Before
publishing, increment `versionCode` and `versionName` in `app/build.gradle.kts`, then
push a matching `v<versionName>` tag. Release assets use the consistent name
`Liano-v<versionName>.apk`.

## Project Structure

```text
app/src/main/java/com/rokx/liano/     App source code
app/src/main/res/                     Android resources and layouts
app/src/main/assets/songs/            Built-in song exercises
app/src/main/assets/lessons.json      Language-independent learning path
app/src/main/res/values-sl/           Slovenian prompts and interface text
app/src/test/java/                    Unit tests
app/libs/                             Local libraries
```

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
