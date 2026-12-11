package com.orbin.core.model

import kotlinx.serialization.Serializable

/** Broad classification of an attachment, used to pick the right renderer/player. */
@Serializable
enum class MediaType {
    IMAGE,
    ANIMATED_IMAGE, // gif / apng
    VIDEO,
    AUDIO,
    UNKNOWN,
}

/**
 * A single file attached to a post. Image boards typically attach one file per post, but the
 * model allows several so providers that support multi-file posts map cleanly.
 *
 * URLs are absolute and ready to load; resolving relative engine paths is the provider's job.
 */
data class MediaAttachment(
    val id: String,
    /** Original filename as uploaded, for display and downloads. */
    val originalFileName: String,
    val extension: String,
    val type: MediaType,
    /** Full-resolution media URL. */
    val sourceUrl: String,
    /** Thumbnail URL for grids and inline previews. */
    val thumbnailUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnailWidth: Int = 0,
    val thumbnailHeight: Int = 0,
    val sizeBytes: Long = 0,
    /** Marked as a spoiler by the poster; UI should blur until tapped. */
    val isSpoiler: Boolean = false,
    /** Duration in milliseconds for audio/video, when known. */
    val durationMs: Long? = null,
    /**
     * File digest the provider sent, when it sent one. Imageboards use base64 or hex of the MD5;
     * the value is kept as received. Post filters compare it exactly and never as a substring
     * or a regular expression.
     */
    val md5: String? = null,
) {
    val isPlayable: Boolean get() = type == MediaType.VIDEO || type == MediaType.AUDIO

    /** Aspect ratio (width/height) guarding against divide-by-zero for layout placeholders. */
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 1f

    /**
     * Aspect ratio (width/height) of the media, falling back to the thumbnail's dimensions, or 0
     * when neither is known — so callers can tell "unknown" apart from a square image.
     */
    val previewAspectRatio: Float
        get() =
            when {
                width > 0 && height > 0 -> width.toFloat() / height.toFloat()
                thumbnailWidth > 0 && thumbnailHeight > 0 -> thumbnailWidth.toFloat() / thumbnailHeight.toFloat()
                else -> 0f
            }
}

/**
 * The file a catalog card draws. A later picture is used when the first file is not one, so a
 * post that leads with a video still draws the picture when it has one. With no picture, the
 * first file is the one on the card, including a video-only post.
 */
fun List<MediaAttachment>.shownOnCard(): MediaAttachment? =
    firstOrNull { it.type == MediaType.IMAGE || it.type == MediaType.ANIMATED_IMAGE } ?: firstOrNull()

/** A video badge belongs on the card when the post has a video, including one that leads. */
fun List<MediaAttachment>.showsVideoBadge(): Boolean = any { it.type == MediaType.VIDEO }

/** Actual format, dimensions and byte size for compact attachment metadata. */
fun MediaAttachment.attachmentDetails(): String =
    buildList {
        extension
            .trim()
            .removePrefix(".")
            .takeIf(String::isNotBlank)
            ?.let { add(it.uppercase()) }
        if (width > 0 && height > 0) add("${width}x$height")
        if (sizeBytes > 0) add(readableFileSize(sizeBytes))
    }.joinToString(" ")

private fun readableFileSize(bytes: Long): String =
    when {
        bytes < BYTES_PER_KIB -> "$bytes B"
        bytes < BYTES_PER_MIB -> "${bytes / BYTES_PER_KIB} KB"
        else -> "${bytes / BYTES_PER_MIB} MB"
    }

private const val BYTES_PER_KIB = 1_024L
private const val BYTES_PER_MIB = 1_048_576L
