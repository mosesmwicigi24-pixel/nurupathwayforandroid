// Brian everywhere (owner, 2026-11-30: "search everywhere there is text to
// speech… make it Brian's voice"). The lesson, the devotional, the Sunday
// Letter and the liturgy are narrated by the server exactly as plan readings
// are (Codex's PlanNarration, #158): a script of paragraphs `{ words, version }`
// built from the member's own authorized read, then one audio/mpeg per
// paragraph, and the clearly labelled device voice on any failure. Codex's
// plan path is left exactly as it is (owner rule: his work passes through
// whole); this file adds the other four sources beside it, and ReadAloud plays
// them through the same player (state, controls, speed, focus, fallback).
//
// The pure half lives here so plain JUnit covers it (ReaderNarrationTest):
// which path each reader asks for, which scripts are accepted, and that every
// refusal ends on the device voice.
package org.nuruplace.member.feature.listen

import java.io.File
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.ResponseBody
import org.nuruplace.member.data.net.MemberApi
import org.nuruplace.member.data.net.NarrationManifest

/** Which reading to narrate — what the server authorizes and builds its script
 *  from. Never the words themselves: the script is always the server's. */
sealed interface NarratedReading {
    fun valid(): Boolean

    /** A lesson. The server refuses it exactly as it refuses the lesson itself
     *  to a member below the module's level (the hard-lock invariant). */
    data class Lesson(val moduleId: String) : NarratedReading {
        override fun valid(): Boolean = isUuid(moduleId)
    }

    /** Today's devotional. */
    data object Devotional : NarratedReading {
        override fun valid(): Boolean = true
    }

    /** One of the member's own Sunday Letters (anyone else's is a 404). */
    data class Letter(val letterId: String) : NarratedReading {
        override fun valid(): Boolean = isUuid(letterId)
    }

    /** Today's liturgy as composed for this member (the /home/liturgy read). */
    data object Liturgy : NarratedReading {
        override fun valid(): Boolean = true
    }
}

/** One loaded script of [reading]: the revision its paragraph audio is asked for by. */
data class ReaderNarration(val reading: NarratedReading, val version: String) {
    fun valid(): Boolean = reading.valid() && VERSION.matches(version)
}

/** An accepted script: the paragraphs the player reads and counts, and its source. */
data class NarrationScript(val words: List<String>, val source: ReaderNarration)

/** GET the script of [reading] — each reader's own route (the brief's contract table). */
internal suspend fun MemberApi.narrationManifest(reading: NarratedReading): NarrationManifest = when (reading) {
    is NarratedReading.Lesson -> moduleNarration(reading.moduleId)
    NarratedReading.Devotional -> devotionalNarration()
    is NarratedReading.Letter -> letterNarration(reading.letterId)
    NarratedReading.Liturgy -> liturgyNarration()
}

/** POST for paragraph [index]'s audio of [source]. */
internal suspend fun MemberApi.narrationAudio(source: ReaderNarration, index: Int): ResponseBody = when (val r = source.reading) {
    is NarratedReading.Lesson -> moduleNarrationAudio(r.moduleId, source.version, index)
    NarratedReading.Devotional -> devotionalNarrationAudio(source.version, index)
    is NarratedReading.Letter -> letterNarrationAudio(r.letterId, source.version, index)
    NarratedReading.Liturgy -> liturgyNarrationAudio(source.version, index)
}

/** The script for [reading], or null for the device voice: an invalid id asks
 *  for nothing, and any failure — a refusal (GATE_LOCKED, NOT_FOUND,
 *  RATE_LIMITED, UPSTREAM_UNAVAILABLE…), no network, a body that is not the
 *  contract — leaves the reader on its own device voice. A cancellation (the
 *  reader left) is never swallowed. */
internal suspend fun loadReaderNarration(reading: NarratedReading, fetch: suspend () -> NarrationManifest): NarrationScript? {
    if (!reading.valid()) return null
    val manifest = try {
        fetch()
    } catch (error: Exception) {
        if (!fallsBackToDeviceVoice(error)) throw error
        return null
    }
    return acceptNarration(reading, manifest)
}

/** The plan reader's own acceptance rule (PlanPartReaderScreen): a 64-hex
 *  revision, 1–100 paragraphs, none empty or longer than 1,200 characters. */
internal fun acceptNarration(reading: NarratedReading, manifest: NarrationManifest): NarrationScript? {
    val source = ReaderNarration(reading, manifest.version)
    val words = manifest.words
    if (!source.valid() || words.isEmpty() || words.size > MAX_PARAGRAPHS || words.any { it.isEmpty() || it.length > MAX_PARAGRAPH_CHARS }) return null
    return NarrationScript(words, source)
}

/** A narrated reader whose script did not load reads in the device voice from
 *  the first word, and says so — as a plan does (ReadAloud.play's isPlan). */
internal fun startsOnDeviceVoice(source: ReaderNarration?): Boolean = source?.valid() != true

/** Every failure fetching or playing Brian's audio hands the reading to the
 *  device voice — only a cancellation (pause, skip, leaving) does not. */
internal fun fallsBackToDeviceVoice(error: Throwable): Boolean = error !is kotlinx.coroutines.CancellationException

/** Streams one paragraph's audio into [file] with the plan path's checks:
 *  audio/mpeg, not empty, at most 10 MB. Anything else throws, and the player
 *  falls back to the device voice. */
internal suspend fun writeNarrationAudio(body: ResponseBody, file: File) {
    body.use {
        require(it.contentType()?.toString()?.substringBefore(';')?.trim()?.lowercase() == "audio/mpeg")
        var count = 0L
        it.byteStream().use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    count += n
                    require(count <= MAX_AUDIO_BYTES)
                    output.write(buffer, 0, n)
                }
            }
        }
        require(count > 0)
    }
}

/** The key rememberListen gives a reading with no plan source — the narrated
 *  readers share its controller, so they must name the reading the same way. */
internal fun narratedListenKey(words: List<String>): String = ListenScript.key(words)

private const val MAX_PARAGRAPHS = 100
private const val MAX_PARAGRAPH_CHARS = 1200
private const val MAX_AUDIO_BYTES = 10L * 1024 * 1024
private val VERSION = Regex("[a-f0-9]{64}")

private fun isUuid(id: String): Boolean = runCatching { UUID.fromString(id) }.isSuccess && id.length == 36
