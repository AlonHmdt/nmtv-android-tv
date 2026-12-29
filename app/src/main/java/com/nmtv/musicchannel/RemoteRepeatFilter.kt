package com.nmtv.musicchannel

// Real taps and direction changes always go through. Only coalesce auto-repeat
// from a held arrow, so a slow TV doesn't keep switching after release.
internal class RemoteRepeatFilter {
    private var key: Int? = null
    private var sentAt = 0L

    fun accept(code: Int, repeat: Int, time: Long): Boolean {
        if (repeat > 0 && key == code && time - sentAt in 0L until 90L) return false
        key = code
        sentAt = time
        return true
    }

    fun reset() { key = null }
}
