package com.drdisagree.teledrive.core.telegram

import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Keeps the application identity out of plain strings and constants in packaged builds.
 * The matching app resource and both library inputs ship with the app.
 * This obfuscation provides no security boundary against a full client owner.
 * Do not cache the returned credentials in a singleton or log the payload on failure.
 */
fun openBuildIdentity(part: ByteArray, block: ByteArray): TelegramCredentials? {
    if (part.size != 32 || block.size != 12 + 36 + 16) return null
    val key = buildKey(part) ?: return null
    return try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, block, 0, 12))
        val payload = cipher.doFinal(block, 12, block.size - 12)
        try {
            if (payload.size != 36) return null
            val id = ByteBuffer.wrap(payload).int
            if (id <= 0) return null
            TelegramCredentials(id, String(payload, 4, 32, Charsets.US_ASCII))
        } finally {
            payload.fill(0)
        }
    } catch (_: GeneralSecurityException) {
        null
    } finally {
        key.fill(0)
    }
}

private fun buildKey(part: ByteArray): ByteArray? {
    val seed = buildSeed()
    val binding = ByteArray(32)
    return try {
        if (seed.size != 32) return null
        val stream = TelegramCredentials::class.java.getResourceAsStream("/bambooedisk/app.bin")
            ?: return null
        DataInputStream(stream).use {
            it.readFully(binding)
            if (it.read() != -1) return null
        }
        MessageDigest.getInstance("SHA-256").apply {
            update(seed)
            update(binding)
        }.digest(part)
    } catch (_: IOException) {
        null
    } finally {
        seed.fill(0)
        binding.fill(0)
        part.fill(0)
    }
}
