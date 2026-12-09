plugins {
    alias(libs.plugins.orbin.kmp.android)
    alias(libs.plugins.kotlin.serialization)
}

// Board lists are committed JSON. This writes them into common code so neither platform fetches
// a list, and so iOS has the same bytes Android does without a resource loader.
val generateDeletedThreadArchiveCatalogs =
    tasks.register("generateDeletedThreadArchiveCatalogs") {
        val input = layout.projectDirectory.dir("archive-boards")
        val outputDir = layout.buildDirectory.dir("generated/deletedThreadArchives/kotlin")
        inputs.dir(input)
        outputs.dir(outputDir)
        doLast {
            val files =
                input.asFile
                    .listFiles()
                    ?.filter { it.extension == "json" }
                    ?.sortedBy { it.name }
                    .orEmpty()
            require(files.isNotEmpty()) { "No deleted-thread archive board lists in ${input.asFile}" }
            val chunks =
                files.joinToString(",\n") { file ->
                    val json = file.readText().trim().replace("$", "\${'$'}")
                    "        \"\"\"\n$json\n        \"\"\".trim()"
                }
            val source =
                """
                package com.orbin.data.deletedarchive

                /** Generated from the committed board lists. Edit the JSON files, not this file. */
                internal object DeletedThreadArchiveCatalogJson {
                    val documents: List<String> = listOf(
                $chunks
                    )
                }
                """.trimIndent() + "\n"
            val out =
                outputDir.get().asFile.resolve(
                    "com/orbin/data/deletedarchive/DeletedThreadArchiveCatalogJson.kt",
                )
            out.parentFile.mkdirs()
            out.writeText(source)
        }
    }

kotlin {
    android {
        namespace = "com.orbin.core.data"
    }

    sourceSets {
        named("commonMain") {
            kotlin.srcDir(generateDeletedThreadArchiveCatalogs)
        }
        commonMain.dependencies {
            api(project(":domain"))
            api(project(":storage"))
            api(project(":provider:api"))
            api(project(":core:common"))
            api(project(":core:model"))
            api(project(":core:network"))
            implementation(project(":provider:common"))
            api(libs.androidx.paging.common)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            api(libs.ktor.client.core)
            api(libs.androidx.datastore.preferences.core)
            api(libs.okio)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.truth)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
