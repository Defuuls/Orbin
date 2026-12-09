package com.orbin.data.deletedarchive

import com.google.common.truth.Truth.assertThat
import com.orbin.network.archive.DeletedThreadArchiveHosts
import org.junit.Test
import java.io.File

/** The committed board list is a build input, not a packaged resource, and it is what ships. */
class DeletedThreadArchiveCatalogFileTest {
    @Test
    fun theCommittedFileMatchesTheCatalogTheAppUses() {
        val file = committedBoardList()
        val parsed = parseDeletedThreadArchiveCatalog(file.readText())
        val shipped = ShippedDeletedThreadArchiveCatalogs.all.single()

        assertThat(shipped).isEqualTo(parsed)
        assertThat(parsed.id).isEqualTo("4plebs")
        assertThat(parsed.fetched).isEqualTo("2026-12-09")
        assertThat(parsed.source).isEqualTo("https://archive.4plebs.org/")
        assertThat(parsed.retrievedFrom).startsWith("https://")
        assertThat(parsed.mediaHosts).isEqualTo(DeletedThreadArchiveHosts.names)
        assertThat(file.path).doesNotContain("/resources/")
    }

    private fun committedBoardList(): File =
        listOf(
            File("archive-boards/4plebs.json"),
            File("core/data/archive-boards/4plebs.json"),
        ).firstOrNull { it.isFile }
            ?: error("Board list not found from ${File(".").absolutePath}")
}
