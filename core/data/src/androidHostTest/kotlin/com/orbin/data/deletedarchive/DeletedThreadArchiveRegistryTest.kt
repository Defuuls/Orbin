package com.orbin.data.deletedarchive

import com.google.common.truth.Truth.assertThat
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.network.archive.DeletedThreadArchiveHosts
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

class DeletedThreadArchiveRegistryTest {
    @Test
    fun shippedArchivesAreOffAndAreNotAProviderRegistry() {
        val registry = ShippedDeletedThreadArchiveRegistry(failingTransport())

        assertThat(registry).isNotInstanceOf(ProviderRegistry::class.java)
        assertThat(registry.all()).hasSize(3)
        assertThat(registry.all().map { it.host }).containsExactly(
            "archive.4plebs.org",
            "archived.moe",
            "desuarchive.org",
        )
        registry.all().forEach { source ->
            assertThat(source.enabled).isFalse()
            assertThat(source).isNotInstanceOf(ImageBoardProvider::class.java)
            assertThat(source.boards).isNotEmpty()
        }
        assertThat(registry.all().single { it.id == "4plebs" }.boards).containsExactly(
            "adv",
            "f",
            "hr",
            "o",
            "pol",
            "s4s",
            "sp",
            "tg",
            "trv",
            "tv",
            "x",
        )
        assertThat(registry.all().single { it.id == "desuarchive" }.boards).containsExactlyElementsIn(DESU_BOARDS)
        assertThat(registry.all().single { it.id == "archived-moe" }.boards)
            .containsExactlyElementsIn(ARCHIVED_MOE_BOARDS)
    }

    @Test
    fun boardListsMatchTheCommittedFilesAndDoNotAskTheNetwork() {
        val files = committedBoardLists()
        val catalogs = ShippedDeletedThreadArchiveCatalogs.all

        assertThat(files.map { it.name }).containsExactly(
            "4plebs.json",
            "archived-moe.json",
            "desuarchive.json",
        )
        files.forEach { file ->
            val parsed = parseDeletedThreadArchiveCatalog(file.readText())
            val shipped = catalogs.single { it.id == parsed.id }
            assertThat(shipped).isEqualTo(parsed)
            assertThat(parsed.fetched).isEqualTo("2026-12-09")
            assertThat(parsed.source).startsWith("https://${parsed.host}")
            assertThat(parsed.retrievedFrom).startsWith("https://")
        }
        val mediaHosts = catalogs.flatMap { it.mediaHosts }.toSet()
        assertThat(mediaHosts).isEqualTo(DeletedThreadArchiveHosts.names)
    }

    @Test
    fun nothingIsRequestedUntilAnEnabledArchiveIsAsked() =
        runTest {
            var calls = 0
            val transport =
                ArchiveTransport {
                    calls += 1
                    ArchiveHttpResult(HTTP_OK, fixture("error.json"))
                }
            val shipped = ShippedDeletedThreadArchiveRegistry(transport)
            shipped.all().forEach { it.boards.size }
            val untouched = DeletedThreadArchiveLookup(shipped).lookup("adv", 100L)
            assertThat(untouched.errorOrNull()).isInstanceOf(DataError.NotFound::class.java)
            assertThat(calls).isEqualTo(0)

            val disabled = shipped.all().single { it.id == "4plebs" }
            disabled.thread("adv", 100L)
            assertThat(calls).isEqualTo(0)

            val enabled = ShippedDeletedThreadArchiveRegistry(transport, enabled = setOf("4plebs"))
            enabled.all().single { it.id == "4plebs" }.thread("g", 100L)
            assertThat(calls).isEqualTo(0)

            val urls = mutableListOf<String>()
            val recording =
                ArchiveTransport { url ->
                    urls += url
                    calls += 1
                    ArchiveHttpResult(HTTP_OK, fixture("normal.json"))
                }
            val asking = ShippedDeletedThreadArchiveRegistry(recording, enabled = setOf("4plebs"))
            val thread = DeletedThreadArchiveLookup(asking).lookup("adv", 100L)
            assertThat(thread).isInstanceOf(OrbinResult.Success::class.java)
            assertThat(urls).containsExactly(
                "https://archive.4plebs.org/_/api/chan/thread/?board=adv&num=100",
            )
        }

    @Test
    fun aRateLimitStopsTheWalkAndAMissTriesTheNextArchive() =
        runTest {
            var calls = 0
            val limited =
                ArchiveTransport {
                    calls += 1
                    ArchiveHttpResult(HTTP_TOO_MANY, fixture("rate-limited.json"), retryAfterSeconds = 5)
                }
            val both = ShippedDeletedThreadArchiveRegistry(limited, enabled = setOf("4plebs", "archived-moe"))
            val rateLimited = DeletedThreadArchiveLookup(both).lookup("adv", 1L)
            assertThat((rateLimited as OrbinResult.Failure).error).isInstanceOf(DataError.RateLimited::class.java)
            assertThat(calls).isEqualTo(1)

            val walking =
                ArchiveTransport {
                    calls += 1
                    if (calls == 1) {
                        ArchiveHttpResult(HTTP_OK, fixture("error.json"))
                    } else {
                        ArchiveHttpResult(HTTP_OK, fixture("normal.json"))
                    }
                }
            calls = 0
            val walked = ShippedDeletedThreadArchiveRegistry(walking, enabled = setOf("4plebs", "archived-moe"))
            val found = DeletedThreadArchiveLookup(walked).lookup("adv", 100L)
            assertThat((found as OrbinResult.Success).data.subject).isEqualTo("Daily check")
            assertThat(calls).isEqualTo(2)
        }

    private fun failingTransport(): ArchiveTransport =
        ArchiveTransport { error("board lists and a disabled archive must not send a request") }

    private fun committedBoardLists(): List<File> {
        val dir =
            listOf(
                File("src/commonMain/resources/deleted-thread-archives"),
                File("core/data/src/commonMain/resources/deleted-thread-archives"),
            ).firstOrNull { it.isDirectory }
        return checkNotNull(dir) { "Board list directory not found from ${File(".").absolutePath}" }
            .listFiles()
            .orEmpty()
            .filter { it.extension == "json" }
            .sortedBy { it.name }
    }

    private fun OrbinResult<*>.errorOrNull(): DataError? = (this as? OrbinResult.Failure)?.error

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_TOO_MANY = 429

        val DESU_BOARDS =
            setOf(
                "a",
                "aco",
                "an",
                "c",
                "cgl",
                "co",
                "d",
                "desu",
                "fit",
                "g",
                "his",
                "int",
                "k",
                "m",
                "meta",
                "mlp",
                "mu",
                "q",
                "qa",
                "r9k",
                "tg",
                "trash",
                "vr",
                "wsg",
            )

        val ARCHIVED_MOE_BOARDS =
            setOf(
                "aco",
                "adv",
                "an",
                "asp",
                "b",
                "bant",
                "biz",
                "c",
                "can",
                "cgl",
                "ck",
                "cm",
                "cock",
                "con",
                "d",
                "de",
                "diy",
                "e",
                "f",
                "fap",
                "fitlit",
                "gd",
                "gif",
                "h",
                "hc",
                "his",
                "hm",
                "hr",
                "i",
                "ic",
                "lgbt",
                "lit",
                "mlpol",
                "mo",
                "mtv",
                "n",
                "news",
                "o",
                "out",
                "outsoc",
                "p",
                "po",
                "pw",
                "q",
                "qa",
                "qst",
                "r",
                "rp",
                "s",
                "soc",
                "spa",
                "talk",
                "trv",
                "u",
                "vint",
                "vip",
                "vrpg",
                "w",
                "wg",
                "wsg",
                "wsr",
                "x",
                "y",
            )
    }
}
