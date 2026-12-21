package com.drdisagree.teledrive.desktop.files

import com.drdisagree.teledrive.core.files.FileNameUtils
import com.drdisagree.teledrive.core.files.PartialDownload
import java.io.IOException
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*

internal class DesktopPartialDownload(
    private val path: Path,
    private val fileName: String
) : PartialDownload {
    override val token: String get() = path.toString()

    override fun length(): Long = Files.size(path)

    override fun truncate(size: Long) {
        Files.newByteChannel(path, WRITE, NOFOLLOW_LINKS).use { it.truncate(size) }
    }

    override fun append(body: (OutputStream) -> Unit) {
        Files.newOutputStream(path, APPEND, NOFOLLOW_LINKS).use(body)
    }

    override fun read() = Files.newInputStream(path, NOFOLLOW_LINKS)

    override fun finish(): String? {
        check(path.parent.toRealPath() == path.parent)
        var published: Path? = null
        FileNameUtils.uniqueName(fileName) { candidate ->
            val destination = path.resolveSibling(candidate)
            try {
                publish(destination)
                published = destination
                false
            } catch (_: FileAlreadyExistsException) {
                true
            } catch (_: IOException) {
                false
            }
        }
        val destination = published ?: return null
        runCatching { discard() }
        return destination.toString()
    }

    private fun publish(destination: Path) {
        try {
            Files.createLink(destination, path)
            return
        } catch (e: FileAlreadyExistsException) {
            throw e
        } catch (_: IOException) {
            // Some filesystems disallow hard links. Reserve the destination atomically before copying.
        } catch (_: UnsupportedOperationException) {
            // The provider does not implement hard links.
        }
        val output = Files.newOutputStream(destination, CREATE_NEW, WRITE)
        try {
            output.use { stream -> read().use { it.copyTo(stream) } }
        } catch (e: Exception) {
            runCatching { Files.deleteIfExists(destination) }
            throw e
        }
    }

    override fun discard() {
        Files.deleteIfExists(path)
    }

    companion object {
        const val PREFIX = ".bamboo-download-"
        const val SUFFIX = ".part"
    }
}
