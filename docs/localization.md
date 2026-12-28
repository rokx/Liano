# Languages and music notation

Liano follows the device language by default. Choose **Jezik / Language** on the song screen to set Slovenščina or English, or to return to the device preference. The setting is per app. Children and adults can use either teaching style in either language.

## Add a language

1. Copy the translatable resources from `app/src/main/res/values` into the new locale's Android resource directory. Use `values-sl` as a reference. Keep the same keys, format placeholders, array order and punctuation needed for pitch names. Use numbered placeholders to change the order of information.
2. In `course.xml` each lesson array contains the title, playful prompt, focused explanation, hint and optionally a reflection. Lesson IDs in `assets/lessons.json` map to arrays through `learn/Course.kt`. Translate the text once. Do not copy the lesson data or songs.
3. Add the BCP 47 tag in `res/xml/locales_config.xml` and the picker in `MainActivity.chooseLanguage`. The app requests an offline device voice matching the selected language. Text stays available without a voice.
4. Check staff labels, spoken prompts, navigation, narrow layouts and the learning journal. Add locale checks alongside `CourseTest`. Run the full suite when evaluating a release.

## Music and progress

The player, MIDI and exercise engines use numeric MIDI pitches. Authored note names use English letter names with a scientific octave number. In lesson phrases lowercase letters indicate the left hand, uppercase the right hand, a plus joins simultaneous notes, a dash is a rest, and a colon introduces a duration in beats. Slovenian displays H for B natural. A translated title must never replace a song's saved identifier.

Liano stores learning results by player and lesson IDs. Changing language keeps the same exercises, recommendations and history. Imported MIDI titles are supplied by the learner.
