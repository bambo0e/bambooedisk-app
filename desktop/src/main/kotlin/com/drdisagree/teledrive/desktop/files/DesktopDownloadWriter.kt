// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.desktop.files

import com.drdisagree.teledrive.core.files.DesktopDownloadLayout
import com.drdisagree.teledrive.core.files.DownloadWriter
import com.drdisagree.teledrive.core.files.FileCopyFinder
import com.drdisagree.teledrive.core.files.FileNameUtils
import com.drdisagree.teledrive.core.files.PartialDownload
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class DesktopDownloadWriter(
    private val settingsRepository: SettingsRepository
) : DownloadWriter {

    override fun needsFolderPath(preferences: UserPreferences): Boolean = true

    override fun write(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        val partial = openPartial(fileName, mimeType, folderPath, token = null) ?: return null
        return try {
            attempt {
                partial.append(body)
                partial.finish()
            }
        } finally {
            attempt { partial.discard() }
        }
    }

    override fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload? = attempt {
        val name = DesktopDownloadLayout.safeName(fileName)
        // The queue already stores the partial's path. Resume there even after a settings change.
        val existing = token?.let { resumePath(it, fileName) }
        val path = existing ?: Files.createTempFile(
            directoryFor(fileName, mimeType, folderPath, create = true),
            DesktopPartialDownload.PREFIX,
            DesktopPartialDownload.SUFFIX
        )
        DesktopPartialDownload(path, name)
    }

    override fun freeBytes(target: PartialDownload, folderPath: String?): Long? = attempt {
        Files.getFileStore(File(target.token).toPath().parent).usableSpace
    }

    override fun freeBytes(folderPath: String?): Long? = attempt {
        val root = DesktopDownloadLayout.root(preferences())
        Files.getFileStore(root.toPath().toRealPath()).usableSpace
    }

    override fun findCopy(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = attempt {
        val directory = directoryFor(fileName, mimeType, folderPath, create = false)
        FileCopyFinder.find(
            directory.toFile(),
            DesktopDownloadLayout.safeName(fileName),
            sizeBytes,
            contentHash
        ) { Files.isRegularFile(it.toPath(), NOFOLLOW_LINKS) }
    }

    private fun preferences(): UserPreferences = runBlocking {
        settingsRepository.preferences.first()
    }

    private fun directoryFor(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        create: Boolean
    ): Path {
        val prefs = preferences()
        val root = DesktopDownloadLayout.root(prefs).toPath()
        val base = if (prefs.desktopDownloadRoot == null) root.parent else root
        if (create) Files.createDirectories(base)
        val start = base.toRealPath()
        val folders = DesktopDownloadLayout.folders(prefs, fileName, mimeType, folderPath)
        val segments = if (base == root) folders else listOf(root.fileName.toString()) + folders

        return segments.fold(start) { parent, segment ->
            val child = parent.resolve(segment)
            if (create) {
                try {
                    Files.createDirectory(child)
                } catch (_: FileAlreadyExistsException) {
                    // Another download may already have created this folder.
                }
            }
            check(Files.isDirectory(child, NOFOLLOW_LINKS) && child.toRealPath() == child)
            child
        }
    }

    private fun resumePath(token: String, fileName: String): Path? = attempt {
        val path = File(token).toPath()
        if (!path.isAbsolute || path != path.normalize()) return@attempt null
        val name = path.fileName.toString()
        val isPartial = name.endsWith(DesktopPartialDownload.SUFFIX) && (
            name.startsWith(DesktopPartialDownload.PREFIX) ||
                FileNameUtils.isCopyOf(
                    name.removeSuffix(DesktopPartialDownload.SUFFIX),
                    FileNameUtils.sanitize(fileName)
                )
            )
        path.takeIf {
            isPartial && Files.isRegularFile(it, NOFOLLOW_LINKS) && it.toRealPath() == it
        }
    }

    private inline fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
