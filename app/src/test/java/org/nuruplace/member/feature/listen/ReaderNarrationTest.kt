package org.nuruplace.member.feature.listen

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.nuruplace.member.data.net.MemberApi
import org.nuruplace.member.data.net.MemberWireJson
import org.nuruplace.member.data.net.NarrationManifest
import retrofit2.Retrofit

/** Brian everywhere, against the contract (the server is not deployed yet):
 *  the verbatim manifest decodes with the app's own JSON settings, each reader
 *  asks for its own route, and every refusal ends on the device voice. Real
 *  Retrofit + the real MemberApi; the wire is a local interceptor, so no
 *  network and no ElevenLabs. */
class ReaderNarrationTest {
    private val moduleId = "4c5fbfa1-d7e7-4d8f-8a89-a2970a95c904"
    private val letterId = "0f8e2a52-9b1c-4b9e-8f7e-3d2a1c0b9a87"
    private val version = "ab".repeat(32)

    /** The contract's body, verbatim: `{ "words": [...], "version": "…" }`. */
    private val manifestBody = """{ "words": ["Grace in the waiting.", "Philippians 1, verse 6.", "With grace, Pastor Moses"], "version": "$version" }"""

    private class Wire(val respond: (Request) -> Response) {
        val requests = mutableListOf<Request>()
        val api: MemberApi = Retrofit.Builder()
            .baseUrl("https://api.nuru.test/v1/")
            .client(OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                requests += chain.request()
                respond(chain.request())
            }).build())
            .addConverterFactory(MemberWireJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MemberApi::class.java)
    }

    private fun reply(req: Request, code: Int, body: String, type: String = "application/json"): Response =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody(type.toMediaType())).build()

    private fun audio(req: Request, bytes: ByteArray = byteArrayOf(0x49, 0x44, 0x33, 4)): Response =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .header("Cache-Control", "private, no-store")
            .body(bytes.toResponseBody("audio/mpeg".toMediaType())).build()

    private fun errorBody(code: String) = """{ "error": { "code": "$code", "message": "No", "request_id": "r1" } }"""

    private val readers = listOf(
        NarratedReading.Lesson(moduleId) to "/v1/modules/$moduleId/narration",
        NarratedReading.Devotional to "/v1/growth/devotional/narration",
        NarratedReading.Letter(letterId) to "/v1/me/letters/$letterId/narration",
        NarratedReading.Liturgy to "/v1/home/liturgy/narration",
    )

    // ---- The manifest ----

    @Test fun `the verbatim manifest decodes with the app's real JSON settings`() {
        val m = MemberWireJson.decodeFromString(NarrationManifest.serializer(), manifestBody)
        assertEquals(listOf("Grace in the waiting.", "Philippians 1, verse 6.", "With grace, Pastor Moses"), m.words)
        assertEquals(version, m.version)
        // Unknown fields the server may add later are ignored, as everywhere.
        val extra = MemberWireJson.decodeFromString(NarrationManifest.serializer(), """{"words":["A."],"version":"$version","voice":"brian"}""")
        assertEquals(listOf("A."), extra.words)
    }

    @Test fun `each reader GETs its own script route and decodes it`() = runTest {
        val wire = Wire { reply(it, 200, manifestBody) }
        for ((reading, path) in readers) {
            val script = loadReaderNarration(reading) { wire.api.narrationManifest(reading) }
            assertNotNull("$reading", script)
            assertEquals(3, script!!.words.size)
            assertEquals(ReaderNarration(reading, version), script.source)
            val req = wire.requests.last()
            assertEquals("GET", req.method)
            assertEquals(path, req.url.encodedPath)
        }
        assertEquals(4, wire.requests.size)
    }

    @Test fun `each reader POSTs its own paragraph audio route and gets the mp3`() = runTest {
        val bytes = byteArrayOf(0x49, 0x44, 0x33, 4, 0, 0, 7)
        val wire = Wire { audio(it, bytes) }
        for ((reading, path) in readers) {
            val file = File.createTempFile("brian-", ".mp3")
            try {
                writeNarrationAudio(wire.api.narrationAudio(ReaderNarration(reading, version), 3), file)
                assertArrayEquals(bytes, file.readBytes())
            } finally {
                file.delete()
            }
            val req = wire.requests.last()
            assertEquals("POST", req.method)
            assertEquals("$path/$version/3/audio", req.url.encodedPath)
        }
    }

    @Test fun `an invalid id asks for nothing and reads in the device voice`() = runTest {
        val wire = Wire { reply(it, 200, manifestBody) }
        assertNull(loadReaderNarration(NarratedReading.Lesson("../admin")) { wire.api.narrationManifest(NarratedReading.Lesson("../admin")) })
        assertNull(loadReaderNarration(NarratedReading.Letter("")) { wire.api.narrationManifest(NarratedReading.Letter("")) })
        assertNull(loadReaderNarration(NarratedReading.Letter("1-1-1-1-1")) { wire.api.narrationManifest(NarratedReading.Letter("1-1-1-1-1")) })
        assertTrue(wire.requests.isEmpty())
    }

    @Test fun `a script off the contract is refused, as the plan reader refuses one`() {
        val r = NarratedReading.Devotional
        assertNull(acceptNarration(r, NarrationManifest(listOf("A."), "../bad")))
        assertNull(acceptNarration(r, NarrationManifest(emptyList(), version)))
        assertNull(acceptNarration(r, NarrationManifest(listOf("A.", ""), version)))
        assertNull(acceptNarration(r, NarrationManifest(listOf("x".repeat(1201)), version)))
        assertNull(acceptNarration(r, NarrationManifest(List(101) { "A." }, version)))
        assertNotNull(acceptNarration(r, NarrationManifest(List(100) { "x".repeat(1200) }, version)))
    }

    // ---- Every refusal ends on the device voice ----

    private val refusals = listOf(
        "GATE_LOCKED" to 409,
        "NOT_FOUND" to 404,
        "VERSION_STALE" to 409,
        "RATE_LIMITED" to 429,
        "UPSTREAM_UNAVAILABLE" to 503,
    )

    @Test fun `each error code on the script leaves the reader on the device voice, labelled`() = runTest {
        for ((code, status) in refusals) {
            val wire = Wire { reply(it, status, errorBody(code)) }
            for ((reading, _) in readers) {
                val script = loadReaderNarration(reading) { wire.api.narrationManifest(reading) }
                assertNull("$code $reading", script)
                // The player then starts on the device voice with its label up.
                assertTrue(startsOnDeviceVoice(script?.source))
            }
        }
    }

    @Test fun `each error code on a paragraph's audio falls back to the device voice`() = runTest {
        for ((code, status) in refusals) {
            val wire = Wire { reply(it, status, errorBody(code)) }
            for ((reading, _) in readers) {
                val error = audioFailure(wire, ReaderNarration(reading, version))
                assertTrue("$code $reading", fallsBackToDeviceVoice(error))
            }
        }
    }

    @Test fun `no network, a wrong body or an empty mp3 all fall back to the device voice`() = runTest {
        val offline = Wire { throw IOException("offline") }
        assertNull(loadReaderNarration(NarratedReading.Devotional) { offline.api.narrationManifest(NarratedReading.Devotional) })
        assertTrue(fallsBackToDeviceVoice(audioFailure(offline, ReaderNarration(NarratedReading.Devotional, version))))

        val garbled = Wire { reply(it, 200, """{"words":"not a list"}""") }
        assertNull(loadReaderNarration(NarratedReading.Liturgy) { garbled.api.narrationManifest(NarratedReading.Liturgy) })

        val json200 = Wire { reply(it, 200, "{}") }
        assertTrue(fallsBackToDeviceVoice(audioFailure(json200, ReaderNarration(NarratedReading.Liturgy, version))))

        val empty = Wire { audio(it, ByteArray(0)) }
        assertTrue(fallsBackToDeviceVoice(audioFailure(empty, ReaderNarration(NarratedReading.Liturgy, version))))
    }

    @Test fun `a cancellation is never mistaken for a failure`() = runTest {
        assertFalse(fallsBackToDeviceVoice(CancellationException("left the reader")))
        try {
            loadReaderNarration(NarratedReading.Devotional) { throw CancellationException("left") }
            fail("a cancellation must propagate")
        } catch (_: CancellationException) {
        }
    }

    @Test fun `a loaded script plays Brian, a missing one the device voice`() {
        assertFalse(startsOnDeviceVoice(ReaderNarration(NarratedReading.Devotional, version)))
        assertTrue(startsOnDeviceVoice(null))
        assertTrue(startsOnDeviceVoice(ReaderNarration(NarratedReading.Lesson("nope"), version)))
    }

    @Test fun `narrated readers name their reading as rememberListen does`() {
        val words = listOf("Grace.", "Peace.")
        assertEquals(ListenScript.key(words), narratedListenKey(words))
    }

    private suspend fun audioFailure(wire: Wire, source: ReaderNarration): Throwable {
        val file = File.createTempFile("brian-", ".mp3")
        try {
            writeNarrationAudio(wire.api.narrationAudio(source, 0), file)
        } catch (e: Exception) {
            return e
        } finally {
            file.delete()
        }
        fail("expected the audio fetch to fail")
        error("unreachable")
    }
}
