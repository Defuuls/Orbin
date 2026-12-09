package com.orbin.presentation.settings

import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings

internal fun playbackRows(): List<ToggleSpec> =
    listOf(
        playbackFlag("autoplay", SettingsCopy.AUTOPLAY) { copy(autoplay = it) },
        playbackFlag("startMuted", SettingsCopy.START_MUTED) { copy(startMuted = it) },
        playbackFlag("loopVideos", SettingsCopy.LOOP) { copy(loopVideos = it) },
        playbackFlag("preloadNextClip", SettingsCopy.PRELOAD_CLIP) { copy(preloadNextClip = it) },
        ownPlayback(),
    )

private fun playbackFlag(
    id: String,
    label: SettingsCopy,
    block: PlaybackSettings.(Boolean) -> PlaybackSettings,
): ToggleSpec =
    ToggleSpec(
        id = id,
        section = SettingsSection.PLAYBACK,
        label = label,
        field = "playbackPreferences",
        read = { snap -> snap.playback(id) },
        write = { repo, snap, on ->
            val current = snap.settings.playbackPreferences.forScope(snap.playbackScope)
            repo.setPlaybackSettings(snap.playbackScope, current.block(on))
        },
    )

private fun ownPlayback(): ToggleSpec =
    ToggleSpec(
        id = "ownPlayback",
        section = SettingsSection.PLAYBACK,
        label = SettingsCopy.OWN_PLAYBACK,
        field = "playbackPreferences",
        enabled = { !it.playbackScope.isApp },
        read = { snap -> snap.settings.playbackPreferences.hasOverride(snap.playbackScope) },
        write = { repo, snap, on ->
            val scope = snap.playbackScope
            val value =
                if (on) {
                    snap.settings.playbackPreferences.forScope(scope)
                } else {
                    null
                }
            repo.setPlaybackSettings(scope, value)
        },
    )

internal fun playbackScopeChoice(): ChoiceSpec =
    ChoiceSpec(
        id = "playbackScope",
        section = SettingsSection.PLAYBACK,
        label = SettingsCopy.PLAYBACK_SCOPE,
        field = "playbackPreferences",
        options = { snap -> snap.playbackScopes.map { it.label } },
        selected = { snap ->
            snap.playbackScopes.indexOfFirst { it.scope == snap.playbackScope }.coerceAtLeast(0)
        },
        write = { _, _, _ -> },
    )

internal fun resetScope(scope: PlaybackScope): PlaybackSettings? = if (scope.isApp) PlaybackSettings() else null

private fun SettingsSnapshot.playback(id: String): Boolean {
    val playback = settings.playbackPreferences.forScope(playbackScope)
    return when (id) {
        "autoplay" -> playback.autoplay
        "startMuted" -> playback.startMuted
        "loopVideos" -> playback.loopVideos
        else -> playback.preloadNextClip
    }
}
