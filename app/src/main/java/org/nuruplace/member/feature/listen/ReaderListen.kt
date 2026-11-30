// Brian everywhere — the Compose half (ReaderNarration.kt is the pure half).
// A narrated reader calls rememberNarratedListen(deviceWords, reading) where it
// called rememberListen(deviceWords): it fetches the server's script the way
// the plan reader does (PlanPartReaderScreen), reads it in Brian's voice, and
// keeps the reader's own paragraphs for the device voice when the script can't
// be had. Same controller, same ListenIcon and ListenBar, same player.
package org.nuruplace.member.feature.listen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.nuruplace.member.data.net.Net

/** A narrated reader's Listen: its [controller], and whether Brian's script
 *  is loaded ([brianReady]) — the liturgy card chooses its voice by it. */
@Stable
class ReaderListen internal constructor(val controller: ListenController, val brianReady: Boolean)

/** rememberListen for a reader the server narrates. [reading] null (nothing
 *  loaded yet) asks for no script. */
@Composable
fun rememberNarratedListen(deviceWords: List<String>, reading: NarratedReading?): ListenController =
    rememberReaderListen(deviceWords, reading).controller

@Composable
fun rememberReaderListen(deviceWords: List<String>, reading: NarratedReading?): ReaderListen {
    val context = LocalContext.current
    var script by remember(reading) { mutableStateOf<NarrationScript?>(null) }
    // Fetched again when the reader's own words change (a refreshed liturgy);
    // a new reading starts from nothing (remember(reading) above).
    LaunchedEffect(reading, deviceWords) {
        if (reading == null) return@LaunchedEffect
        val loaded = loadReaderNarration(reading) { Net.client.api.narrationManifest(reading) }
        // Do not change the active player's words while it is reading.
        if (loaded != null && ReadAloud.state.value.key == null) script = loaded
    }
    val words = script?.words ?: deviceWords
    val source = script?.source
    // The base controller binds the engine, stops the reading when the reader
    // leaves, and reports this reading's state — under the same key the
    // narrated toggle below loads it with.
    val base = rememberListen(words)
    val key = remember(words) { narratedListenKey(words) }
    val controller = ListenController(
        available = base.available,
        active = base.active,
        playing = base.playing,
        index = base.index,
        total = base.total,
        speed = base.speed,
        deviceFallback = base.deviceFallback,
        onToggle = { ReadAloud.toggleNarrated(context, key, words, source) },
        onSkip = { delta -> ReadAloud.skip(context, delta) },
        onSpeed = { ReadAloud.cycleSpeed() },
        onStop = { ReadAloud.stop() },
    )
    return ReaderListen(controller, brianReady = source != null)
}
