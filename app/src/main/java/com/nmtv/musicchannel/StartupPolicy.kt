package com.nmtv.musicchannel

internal object StartupPolicy {
    const val TIMEOUT_MS = 15_000L
    enum class Resume { CONTINUE, CHECK, RESTART }

    fun canRest(path: String) = path != "/party" && !path.startsWith("/party/") &&
        path != "/remote" && !path.startsWith("/remote/")

    fun resume(elapsedMs: Long) = when {
        elapsedMs > 30 * 60_000L -> Resume.RESTART
        elapsedMs >= 5 * 60_000L -> Resume.CHECK
        else -> Resume.CONTINUE
    }

    // Check the rendered route, not page load completion or backend readiness.
    // Legacy hosted builds have no nmtv-boot panel.
    const val PROBE = """(function(){
        var panel = document.getElementById('nmtv-boot');
        if (panel && panel.dataset.failure) return 'failed';
        if (panel && panel.style.display !== 'none') return 'loading';
        var screen = document.querySelector('.power-button, .video-player-container, app-party main, app-privacy-policy > *');
        return screen && screen.getClientRects().length ? 'ready' : 'loading';
    })()"""
}
