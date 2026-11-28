package com.orbin.core.model.stream

import com.orbin.core.model.Clip

/**
 * Turns links into [Clip]s and clips into text. Everything here is pure, so what leaves the app —
 * the clipboard text a person pastes elsewhere — is tested rather than trusted.
 */
object ClipExport {
    private const val TITLE_MAX = 120
    private const val SCHEME = "https://"

    /**
     * The clip for [url], or `null` when it is not a well-formed `https` link. [source] is a short
     * label for where the link was seen.
     */
    fun clipFor(
        url: String,
        source: String,
        nowMillis: Long,
    ): Clip? =
        if (PostText.isSafeLink(url)) {
            Clip(url = url, title = titleFor(url), source = source.trim(), createdAtMillis = nowMillis)
        } else {
            null
        }

    /** The host and path of [url] without its scheme, shortened, so a clip reads without opening it. */
    fun titleFor(url: String): String {
        val withoutScheme = url.removePrefix(SCHEME)
        val withoutFragment = withoutScheme.substringBefore('#')
        val withoutQuery = withoutFragment.substringBefore('?')
        val bare = withoutQuery.trimEnd('/')
        return StreamText.clip(bare.ifEmpty { url }, TITLE_MAX)
    }

    /** One clip per paragraph: its title, then its link. A clip whose title is its link is one line. */
    fun plainText(clips: List<Clip>): String =
        clips.joinToString("\n\n") { clip ->
            val title = oneLine(clip.title)
            if (title.isEmpty() || title == clip.url) clip.url else "$title\n${clip.url}"
        }

    /** A Markdown list, one `- [title](url)` per clip, with anything that could end the link early escaped. */
    fun markdown(clips: List<Clip>): String =
        clips.joinToString("\n") { clip ->
            val title = oneLine(clip.title).ifEmpty { clip.url }
            "- [${escapeTitle(title)}](${escapeUrl(clip.url)})"
        }

    private fun oneLine(text: String): String =
        text
            .split('\n', '\r')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private fun escapeTitle(title: String): String =
        buildString {
            for (char in title) {
                if (char == '\\' || char == '[' || char == ']') append('\\')
                append(char)
            }
        }

    private fun escapeUrl(url: String): String =
        buildString {
            for (char in url) {
                when (char) {
                    '(' -> append("%28")
                    ')' -> append("%29")
                    ' ' -> append("%20")
                    else -> append(char)
                }
            }
        }
}
