package com.nmtv.musicchannel

import com.nmtv.musicchannel.StartupPolicy.Resume
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupPolicyTest {
    @Test fun leavePartyAndRemoteTimersAlone() {
        for (path in listOf("/party", "/party/host", "/remote", "/remote/")) {
            assertEquals(false, StartupPolicy.canRest(path))
        }
        assertEquals(true, StartupPolicy.canRest("/"))
        assertEquals(true, StartupPolicy.canRest("/rock"))
    }

    @Test fun fastTapsAreNeverCoalesced() {
        val filter = RemoteRepeatFilter()
        assertEquals(true, filter.accept(19, 0, 100))
        assertEquals(true, filter.accept(19, 0, 130))
        assertEquals(false, filter.accept(19, 1, 170))
        assertEquals(true, filter.accept(19, 2, 220))
        assertEquals(true, filter.accept(20, 1, 230))
        filter.reset()
        assertEquals(true, filter.accept(20, 2, 240))
    }

    @Test fun shortPauseKeepsPlayback() {
        assertEquals(Resume.CONTINUE, StartupPolicy.resume(0))
        assertEquals(Resume.CONTINUE, StartupPolicy.resume(299_999))
    }

    @Test fun mediumPauseProbesPageAndPlayer() {
        assertEquals(Resume.CHECK, StartupPolicy.resume(300_000))
        assertEquals(Resume.CHECK, StartupPolicy.resume(1_800_000))
    }

    @Test fun overnightRestartsAtPower() {
        assertEquals(Resume.RESTART, StartupPolicy.resume(1_800_001))
        assertEquals(Resume.RESTART, StartupPolicy.resume(13 * 3_600_000L))
    }
}
