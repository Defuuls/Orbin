package com.orbin.uipulse

/** One line of the stream, already formatted for display. The screens never see domain types. */
data class PulseLineUi(
    val id: String,
    val age: String,
    val title: String,
    val sub: String,
    val trailing: String = "",
    val unread: Boolean = false,
    /** The post number this line shows, so a reference to it can scroll here. Zero for other lines. */
    val number: Long = 0L,
    /** The text of a post. When present it is shown in place of [title], line by line. */
    val body: List<PulseBodyLine> = emptyList(),
    /** The post's attachments, drawn under its text in this order. */
    val media: List<PulseMediaUi> = emptyList(),
    /** Actions revealed in place when this line is tapped open. */
    val actions: List<PulseLineAction> = emptyList(),
)

/** An action shown in place when a stream line is tapped open. */
data class PulseLineAction(
    val label: String,
    val onClick: () -> Unit,
)

/**
 * One attachment, already decided for display. The module never fetches anything itself: it hands
 * this to the host's loader, and only when the attachment is not [covered] (or has been revealed).
 */
data class PulseMediaUi(
    /** Unique within the stream, so the viewer can page across every post's media. */
    val id: String,
    /** What the inline view loads. The host picks it, honouring data saver and sharp previews. */
    val previewUrl: String,
    /** The full file, loaded only by the viewer. */
    val sourceUrl: String,
    val video: Boolean = false,
    /** Spoilered or covered by a content setting. Nothing is loaded until the reader reveals it. */
    val covered: Boolean = false,
    /** Width over height, or 0 when unknown. */
    val aspectRatio: Float = 0f,
    /** Format, size and dimensions, for the viewer and screen readers. */
    val details: String = "",
)

/** One line of a post's text. Greentext is [quote]. */
data class PulseBodyLine(
    val parts: List<PulsePart>,
    val quote: Boolean = false,
)

/** A piece of a body line. Never markup: it is always drawn as plain text. */
sealed interface PulsePart {
    data class Text(
        val value: String,
    ) : PulsePart

    /** A reference such as `>>123` to another line of the same stream, tappable. */
    data class Ref(
        val label: String,
        val postNo: Long,
    ) : PulsePart

    /** A well-formed `https` link. It is drawn as text; only the host's clip action acts on it. */
    data class Link(
        val url: String,
    ) : PulsePart
}

/** The word on a link's clip button and what choosing it does. A stream without one draws links as text. */
data class PulseClipAction(
    val label: String,
    val onClip: (String) -> Unit,
)

/** One view the person can switch to from the controls. */
data class PulseLensUi(
    val id: String,
    val label: String,
    val selected: Boolean,
)

/** One suggestion under the command line. */
data class PulseCommandUi(
    val id: String,
    val label: String,
)

/** Every word the controls show, supplied by the host so the screens stay free of resources. */
data class PulseControlsLabels(
    val title: String,
    val refresh: String,
    val back: String,
    val commandHint: String,
    val close: String,
)
