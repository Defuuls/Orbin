package com.orbin.data.deletedarchive

import java.io.File

internal fun fixture(name: String): String {
    val stream =
        Thread.currentThread().contextClassLoader?.getResourceAsStream("foolfuuka/$name")
            ?: FoolFuukaResponseTest::class.java.classLoader?.getResourceAsStream("foolfuuka/$name")
    if (stream != null) return stream.bufferedReader().use { it.readText() }
    val file =
        listOf(
            File("src/androidHostTest/resources/foolfuuka/$name"),
            File("core/data/src/androidHostTest/resources/foolfuuka/$name"),
        ).firstOrNull { it.isFile }
    return checkNotNull(file) { "Missing fixture $name from ${File(".").absolutePath}" }.readText()
}

internal fun fourplebs(): DeletedThreadArchiveCatalog =
    ShippedDeletedThreadArchiveCatalogs.all.single { it.id == "4plebs" }
