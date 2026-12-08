plugins {
    alias(libs.plugins.orbin.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

// User-facing copy lives in messages.xml. This task writes the lookup the common code reads, so
// neither target hardcodes the sentences and no Compose resource runtime is required.
val generateMessages =
    tasks.register("generatePresentationMessages") {
        val input = layout.projectDirectory.file("src/commonMain/resources/copy/messages.xml")
        val outputDir = layout.buildDirectory.dir("generated/presentationMessages/kotlin")
        inputs.file(input)
        outputs.dir(outputDir)
        doLast {
            val xml = input.asFile.readText()
            val entries =
                Regex("""<message id="([a-z0-9_]+)">(.*?)</message>""")
                    .findAll(xml)
                    .map { it.groupValues[1] to it.groupValues[2].trim() }
                    .toList()
            require(entries.isNotEmpty()) { "messages.xml has no <message> entries" }
            require(entries.map { it.first }.distinct().size == entries.size) { "duplicate message id" }
            val body =
                entries.joinToString(",\n") { (id, text) ->
                    val escaped =
                        text
                            .replace("\\", "\\\\")
                            .replace("\"", "\\\"")
                            .replace("$", "\\$")
                    "        \"$id\" to \"$escaped\""
                }
            val source =
                """
                package com.orbin.presentation.copy

                /** Generated from messages.xml. Edit the resource, not this file. */
                internal object MessageCatalog {
                    private val values: Map<String, String> = mapOf(
                $body
                    )

                    fun text(id: String): String = values.getValue(id)
                }
                """.trimIndent() + "\n"
            val out = outputDir.get().asFile.resolve("com/orbin/presentation/copy/MessageCatalog.kt")
            out.parentFile.mkdirs()
            out.writeText(source)
        }
    }

kotlin {
    sourceSets {
        named("commonMain") {
            kotlin.srcDir(generateMessages)
        }
        commonMain.dependencies {
            api(project(":domain"))
            api(libs.lifecycle.viewmodel)
            api(libs.lifecycle.viewmodel.savedstate)
            api(libs.androidx.navigationevent)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
