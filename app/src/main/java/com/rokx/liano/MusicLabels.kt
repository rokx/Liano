package com.rokx.liano

import android.content.Context
import android.content.res.Resources

// Use presentation names only at the UI boundary. Song history and pitches keep stable IDs.
internal fun songTitle(context: Context, original: String): String = when (original) {
    "C Major Climb" -> context.getString(R.string.song_c_major_climb)
    "Gentle Harmony" -> context.getString(R.string.song_gentle_harmony)
    "Steps and Skips" -> context.getString(R.string.song_steps_and_skips)
    "Bright Ladder" -> context.getString(R.string.song_bright_ladder)
    "Calm Cadence" -> context.getString(R.string.song_calm_cadence)
    "Two Hand Echo" -> context.getString(R.string.song_two_hand_echo)
    "Paper Boats" -> context.getString(R.string.song_paper_boats)
    "Lantern Walk" -> context.getString(R.string.song_lantern_walk)
    "Meadow Bells" -> context.getString(R.string.song_meadow_bells)
    "Rain on Glass" -> context.getString(R.string.song_rain_on_glass)
    "Hilltop Postcard" -> context.getString(R.string.song_hilltop_postcard)
    "Clockwork Finch" -> context.getString(R.string.song_clockwork_finch)
    "Harbor Lights" -> context.getString(R.string.song_harbor_lights)
    "Orchard Dance" -> context.getString(R.string.song_orchard_dance)
    "Windmill Reel" -> context.getString(R.string.song_windmill_reel)
    "Midnight Carousel" -> context.getString(R.string.song_midnight_carousel)
    else -> original
}

internal fun displayPitch(resources: Resources, name: String): String = when {
    name.startsWith("B") -> resources.getString(R.string.note_b) + name.drop(1)
    name.startsWith("A#") -> resources.getString(R.string.note_asharp) + name.drop(2)
    else -> name
}
