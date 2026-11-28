package com.orbin.app.pulse

import com.orbin.core.model.stream.StreamLens
import com.orbin.uinext.components.NextDestination

/** The lenses Pulse shows as lines in its own stream, so choosing one never leaves the stream. */
internal val PulseStreamLenses: Set<StreamLens> =
    setOf(StreamLens.Watched, StreamLens.Saved, StreamLens.History, StreamLens.Clips)

/** The existing screen a lens opens, or `null` for a lens Pulse shows itself. */
internal fun StreamLens.destination(): NextDestination? =
    when (this) {
        StreamLens.Home -> NextDestination.FEED
        StreamLens.Feeds -> NextDestination.BOARDS
        StreamLens.Settings -> NextDestination.SETTINGS
        StreamLens.Watched,
        StreamLens.Saved,
        StreamLens.History,
        StreamLens.Clips,
        -> null
    }
