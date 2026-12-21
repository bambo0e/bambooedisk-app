// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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
// Obfuscation only. All inputs to the key derivation ship with the application.
// Never give Gradle tasks the original credentials or generate a plaintext Kotlin literal.
fun packedSources(credentials: List<String>?, binding: ByteArray): Pair<String, String> {
    val random = SecureRandom()
    fun bytes(size: Int) = ByteArray(size).also(random::nextBytes)
    fun literal(data: ByteArray) = data.joinToString(", ", "byteArrayOf(", ")")
    val seed = if (credentials == null) byteArrayOf() else bytes(32)
    val sharedSource = """
        package com.drdisagree.teledrive.core.telegram
        internal fun buildSeed(): ByteArray = ${literal(seed)}
    """.trimIndent()
    val expression = if (credentials == null) "null" else {
        val part = bytes(32)
        val nonce = bytes(12)
        val key = MessageDigest.getInstance("SHA-256").apply {
            update(seed)
            update(binding)
        }.digest(part)
        val payload = ByteBuffer.allocate(36).putInt(credentials[0].toInt())
            .put(credentials[1].toByteArray(Charsets.US_ASCII)).array()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            val block = nonce + cipher.doFinal(payload)
            "openBuildIdentity(${literal(part)}, ${literal(block)})"
        } finally {
            key.fill(0)
            payload.fill(0)
        }
    }
    val uiSource = """
        package com.drdisagree.teledrive.presentation.onboarding
        import com.drdisagree.teledrive.core.telegram.TelegramCredentials
        import com.drdisagree.teledrive.core.telegram.openBuildIdentity
        internal val bambooIdentity: TelegramCredentials? get() = $expression
        const val isBambooPreview: Boolean = ${credentials == null}
    """.trimIndent()
    return sharedSource to uiSource
}

fun identitySource(taskName: String, folder: String, fileName: String, source: String) {
    tasks.register(taskName) {
        val directory = layout.buildDirectory.dir("generated/$folder")
        outputs.dir(directory)
        outputs.upToDateWhen { false }
        doLast {
            val output = directory.get().file(fileName).asFile
            output.parentFile.mkdirs()
            if (!output.exists() || output.readText() != source) output.writeText(source)
        }
    }
}

// The two reusable libraries alone cannot resolve the identity. Bind them to this app build.
val packageBinding = if (bambooValues == null) byteArrayOf() else ByteArray(32).also(SecureRandom()::nextBytes)
val identitySources = packedSources(bambooValues, packageBinding)
tasks.register("generateBambooBinding") {
    val directory = layout.buildDirectory.dir("generated/bambooBinding")
    val bytes = packageBinding
    outputs.dir(directory)
    outputs.upToDateWhen { false }
    doLast {
        val file = directory.get().file("bambooedisk/app.bin").asFile
        file.parentFile.mkdirs()
        if (bytes.isEmpty()) file.delete() else file.writeBytes(bytes)
    }
}
identitySource("generateBambooSeed", "bambooSeed", "BambooSeed.kt", identitySources.first)
identitySource("generateBambooIdentity", "bambooIdentity", "BambooIdentity.kt", identitySources.second)
