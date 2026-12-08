plugins {
    alias(libs.plugins.orbin.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

// User-facing copy lives in messages.xml. This task writes the lookup the common code reads, so
// neither target hardcodes the sentences and no Compose resource runtime is required.
val generateMessages =
    tasks.register("generatePresentationMessages") {
        val input = layout.projectDirectory.file("src/commonMain/resources/copy/messages.xml")
        val keys = layout.projectDirectory.file("src/commonMain/kotlin/com/orbin/presentation/copy/MessageKey.kt")
        val outputDir = layout.buildDirectory.dir("generated/presentationMessages/kotlin")
        inputs.file(input)
        inputs.file(keys)
        outputs.dir(outputDir)
        doLast {
            val xml = input.asFile.readText()
            val entries =
                Regex("""<message id="([a-z0-9_]+)">(.*?)</message>""")
                    .findAll(xml)
                    .map { it.groupValues[1] to it.groupValues[2].trim() }
                    .toList()
            require(entries.isNotEmpty()) { "messages.xml has no <message> entries" }
            val xmlIds = entries.map { it.first }
            require(xmlIds.distinct().size == xmlIds.size) { "duplicate message id" }
            val keyIds =
                Regex("""[A-Z0-9_]+\("([a-z0-9_]+)"\)""")
                    .findAll(keys.asFile.readText())
                    .map { it.groupValues[1] }
                    .toList()
            require(keyIds.toSet() == xmlIds.toSet()) {
                "MessageKey ids $keyIds do not match messages.xml ids $xmlIds"
            }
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

                    fun ids(): Set<String> = values.keys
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
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// The XML is what each target packages. Fail the build when the JVM resource or either iOS
// resource drifts from MessageKey, including an id that exists on only one side.
val verifyMessages =
    tasks.register("verifyPresentationMessageResources") {
        dependsOn("jvmProcessResources", "iosArm64ProcessResources", "iosSimulatorArm64ProcessResources")
        val keys = layout.projectDirectory.file("src/commonMain/kotlin/com/orbin/presentation/copy/MessageKey.kt")
        val packaged =
            listOf(
                "jvm" to "processedResources/jvm/main/copy/messages.xml",
                "iosArm64" to "processedResources/iosArm64/main/copy/messages.xml",
                "iosSimulatorArm64" to "processedResources/iosSimulatorArm64/main/copy/messages.xml",
            ).map { (target, path) -> target to layout.buildDirectory.file(path) }
        inputs.file(keys)
        packaged.forEach { (_, file) -> inputs.file(file) }
        doLast {
            val keyIds =
                Regex("""[A-Z0-9_]+\("([a-z0-9_]+)"\)""")
                    .findAll(keys.asFile.readText())
                    .map { it.groupValues[1] }
                    .toSet()
            packaged.forEach { (target, file) ->
                val xml = file.get().asFile.readText()
                val ids =
                    Regex("""<message id="([a-z0-9_]+)">""")
                        .findAll(xml)
                        .map { it.groupValues[1] }
                        .toSet()
                require(ids == keyIds) { "$target messages.xml ids $ids do not match MessageKey $keyIds" }
            }
        }
    }

tasks
    .matching {
        it.name == "compileKotlinJvm" ||
            it.name.startsWith("compileKotlinIos") ||
            it.name.startsWith("compileTestKotlin")
    }.configureEach { dependsOn(verifyMessages) }
