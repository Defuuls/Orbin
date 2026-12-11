package com.orbin.presentation.media

import com.orbin.core.model.PermanentContentFilter

/**
 * What a media-viewer or immersive save should do next.
 * Private app storage is the default. A photo or video leaves the app only after [Ask] is confirmed,
 * whether or not the ask-before-Photos setting is on. Turning that setting off does not count as a yes.
 */
sealed interface LibrarySaveChoice {
    data object Private : LibrarySaveChoice

    /** Show the prompt. [promptedBySetting] is the stored ask-before-Photos switch. */
    data class Ask(
        val promptedBySetting: Boolean,
    ) : LibrarySaveChoice

    data object Photos : LibrarySaveChoice

    data object Refused : LibrarySaveChoice
}

/**
 * [sourceAccepted] is the platform's https check. [photoOrVideo] is true only for a file the system
 * Photos library can hold. [permitted] is false when the permanent filter matches the name.
 */
fun librarySaveChoice(
    fileName: String,
    sourceAccepted: Boolean,
    photoOrVideo: Boolean,
    privateSavedFiles: Boolean,
    askBeforePhotos: Boolean,
    permitted: Boolean,
    consented: Boolean,
): LibrarySaveChoice =
    when {
        fileName.isBlank() || !sourceAccepted || !permitted || PermanentContentFilter.matches(fileName) ->
            LibrarySaveChoice.Refused
        privateSavedFiles || !photoOrVideo -> LibrarySaveChoice.Private
        !consented -> LibrarySaveChoice.Ask(promptedBySetting = askBeforePhotos)
        else -> LibrarySaveChoice.Photos
    }
