package com.orbin.data.deletedarchive

import com.orbin.domain.archive.DeletedThreadArchiveRegistry
import com.orbin.domain.archive.DeletedThreadArchiveSource

/**
 * 4plebs, desuarchive and archived.moe, each off unless [enabled] names its id.
 *
 * The default set is empty, which is how the archives ship. Building this reads the committed
 * board lists and does not open a connection. [ArchiveTransport.get] runs only from
 * [FoolFuukaArchiveSource.thread] after a reader has turned an archive on and asked for a thread.
 */
class ShippedDeletedThreadArchiveRegistry(
    transport: ArchiveTransport,
    enabled: Set<String> = emptySet(),
) : DeletedThreadArchiveRegistry {
    private val sources: List<DeletedThreadArchiveSource> =
        ShippedDeletedThreadArchiveCatalogs.all.map { catalog ->
            FoolFuukaArchiveSource(
                catalog = catalog,
                transport = transport,
                enabled = catalog.id in enabled,
            )
        }

    override fun all(): List<DeletedThreadArchiveSource> = sources
}
