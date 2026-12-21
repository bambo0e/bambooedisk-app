// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
import java.util.Properties

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}
// Read an application identity as a pair so values from different sources never get mixed.
val bambooMode = providers.gradleProperty("bambooMode").orElse("auto").get()
require(bambooMode in setOf("auto", "preview", "connected")) { "Expected -PbambooMode=auto, preview or connected" }
val bambooFile = providers.fileContents(layout.projectDirectory.file("local.properties")).asText.orElse("")
val bambooValues = if (bambooMode == "preview") null else {
    val keys = listOf("BAMBOO_API_ID", "BAMBOO_API_HASH")
    val local by lazy { Properties().apply { load(bambooFile.get().reader()) } }
    sequenceOf<(String) -> String?>(
        { providers.environmentVariable(it).orNull },
        { providers.gradleProperty(it).orNull },
        { local.getProperty(it) }
    ).map { source -> keys.map { source(it).orEmpty().trim() } }
        .firstOrNull { values -> values.any(String::isNotEmpty) }
}
require(bambooMode != "connected" || bambooValues != null) {
    "Connected build requires BAMBOO_API_ID and BAMBOO_API_HASH in local.properties or the environment."
}
if (bambooValues != null) {
    require((bambooValues[0].toIntOrNull() ?: 0) > 0 && bambooValues[1].matches(Regex("[a-fA-F0-9]{32}"))) {
        "Invalid bambooedisk application identity. Configure both values together."
    }
}
extra["bambooPreview"] = bambooValues == null
// Never log the identity or place it in a tracked file.
val generateBambooIdentity = tasks.register("generateBambooIdentity") {
    val directory = layout.buildDirectory.dir("generated/bambooIdentity")
    outputs.dir(directory)
    outputs.upToDateWhen { false }
    val credentials = bambooValues
    doLast {
        val expression = credentials?.let { (id, hash) ->
            "TelegramCredentials(" + id.toInt() + ", \"" + hash + "\")"
        } ?: "null"
        val output = directory.get().file("BambooIdentity.kt").asFile
        val code = """
            package com.drdisagree.teledrive.presentation.onboarding
            import com.drdisagree.teledrive.core.telegram.TelegramCredentials
            internal val bambooIdentity: TelegramCredentials? = $expression
            const val isBambooPreview: Boolean = ${credentials == null}
        """.trimIndent()
        output.parentFile.mkdirs()
        if (!output.exists() || output.readText() != code) output.writeText(code)
    }
}
