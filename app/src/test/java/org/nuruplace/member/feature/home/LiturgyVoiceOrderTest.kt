package org.nuruplace.member.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test
import org.nuruplace.member.feature.home.LiturgyVoiceChoice.BRIAN
import org.nuruplace.member.feature.home.LiturgyVoiceChoice.DEVICE
import org.nuruplace.member.feature.home.LiturgyVoiceChoice.RECORDING

/** Brian everywhere on the liturgy card: the pastor's recording first, then
 *  Brian for today's words, then the device voice. */
class LiturgyVoiceOrderTest {
    private val recording = "https://cdn.nuru.test/liturgy/morning.m4a"

    @Test fun `the order is recording, then Brian, then the device voice`() {
        assertEquals(listOf(RECORDING, BRIAN, DEVICE), liturgyVoiceOrder(recording, brianReady = true))
    }

    @Test fun `with no recording this hour Brian leads`() {
        assertEquals(listOf(BRIAN, DEVICE), liturgyVoiceOrder(null, brianReady = true))
        assertEquals(listOf(BRIAN, DEVICE), liturgyVoiceOrder("   ", brianReady = true))
        assertEquals(listOf(BRIAN, DEVICE), liturgyVoiceOrder("not a url", brianReady = true))
    }

    @Test fun `without Brian's script the device voice follows the recording`() {
        assertEquals(listOf(RECORDING, DEVICE), liturgyVoiceOrder(recording, brianReady = false))
        assertEquals(listOf(DEVICE), liturgyVoiceOrder(null, brianReady = false))
    }

    @Test fun `Listen reads today's words in Brian's voice, never the recording`() {
        assertEquals(BRIAN, liturgyListenVoice(liturgyVoiceOrder(recording, brianReady = true)))
        assertEquals(BRIAN, liturgyListenVoice(liturgyVoiceOrder(null, brianReady = true)))
    }

    @Test fun `Listen falls back to the device voice when Brian can't be had`() {
        assertEquals(DEVICE, liturgyListenVoice(liturgyVoiceOrder(recording, brianReady = false)))
        assertEquals(DEVICE, liturgyListenVoice(liturgyVoiceOrder(null, brianReady = false)))
        assertEquals(DEVICE, liturgyListenVoice(listOf(RECORDING)))
    }
}
