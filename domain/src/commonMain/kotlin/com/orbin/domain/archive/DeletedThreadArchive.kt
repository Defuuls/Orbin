package com.orbin.domain.archive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Thread
import com.orbin.provider.api.ProviderException

/**
 * One deleted-thread archive.
 *
 * An archive is not a site. It does not implement the provider SPI, it is not registered with
 * [com.orbin.provider.api.ProviderRegistry], and nothing in the app may browse it. [thread] is the
 * only call that may open a connection, and only for an archive the reader has turned on. Every
 * archive this app ships has [enabled] false, so constructing one sends nothing.
 */
interface DeletedThreadArchiveSource {
    val id: String

    val displayName: String

    /** The host the thread request is sent to, with no scheme and no path. */
    val host: String

    /**
     * Whether the reader has asked this archive to be used. False for every shipped archive.
     * A false value means [thread] must not open a connection.
     */
    val enabled: Boolean

    /** Board codes this archive publishes, lowercase, from its own board list. */
    val boards: Set<String>

    suspend fun thread(
        board: String,
        number: Long,
    ): OrbinResult<Thread>
}

/**
 * The deleted-thread archives the app knows about.
 *
 * This is not a [com.orbin.provider.api.ProviderRegistry]. Archives are never browsable sites, and
 * a registry of them must not be installed as one.
 */
interface DeletedThreadArchiveRegistry {
    fun all(): List<DeletedThreadArchiveSource>

    /** Archives that are on and that publish [board]. Empty when nothing should be contacted. */
    fun enabledCovering(board: String): List<DeletedThreadArchiveSource> =
        all().filter { it.enabled && board in it.boards }
}

/**
 * Whether a failed thread load may offer a deleted-thread archive.
 *
 * A thread the live site no longer has is [DataError.NotFound]. So is a thread the content filter
 * caught, and a thread whose site was removed: both are reported as [DataError.NotFound] with the
 * original failure on [DataError.cause]. The offer looks at that cause. A blocked thread and an
 * unknown site are never offered an archive. Any other failure means the thread may still be
 * there, so an archive is not offered either.
 */
fun DataError.offersDeletedThreadArchive(): Boolean {
    if (this !is DataError.NotFound) return false
    return when (cause) {
        is ProviderException.Blocked -> false
        is ProviderException.UnknownSite -> false
        else -> true
    }
}
