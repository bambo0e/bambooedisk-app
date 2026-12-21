package com.drdisagree.teledrive.desktop.files

import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.core.telegram.TelegramCredentials
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopDownloadWriterTest {
    @get:Rule val temporary = TemporaryFolder()

    private val settings = TestSettings()
    private val writer = DesktopDownloadWriter(settings)

    @Test
    fun ordinarySaveAndCopyLookupUseTypeAndDriveFolders() {
        val root = temporary.newFolder()
        settings.preferences.value = UserPreferences(
            desktopDownloadRoot = root.path,
            desktopKeepFolderStructure = true
        )
        val target = File(checkNotNull(writer.write("trip.mp4", "video/mp4", "Trips/2026") {
            it.write(byteArrayOf(1, 2, 3))
        }))
        assertEquals(root.resolve("Видео/Trips/2026/trip.mp4").canonicalFile, target)
        assertEquals(target.path, writer.findCopy(
            "trip.mp4", "video/mp4", "Trips/2026", 3, checkNotNull(Hashing.sha256(target))
        ))
        assertNull(writer.findCopy(
            "trip.mp4", "video/mp4", "Trips/2025", 3, checkNotNull(Hashing.sha256(target))
        ))
    }

    @Test
    fun partialResumesAtItsOriginalDestinationAndDoesNotReplaceNewCopy() {
        val root = temporary.newFolder()
        settings.preferences.value = UserPreferences(desktopDownloadRoot = root.path)
        val partial = checkNotNull(writer.openPartial("book.epub", "application/epub+zip", null, null))
        partial.append { it.write(1) }
        val destination = root.resolve("Книги/book.epub")
        destination.writeBytes(byteArrayOf(9))

        settings.preferences.value = UserPreferences(
            desktopDownloadRoot = temporary.newFolder().path,
            desktopGroupDownloads = false
        )
        val resumed = checkNotNull(writer.openPartial("book.epub", "application/epub+zip", null, partial.token))
        assertEquals(partial.token, resumed.token)
        assertEquals(1L, resumed.length())
        resumed.append { it.write(2) }
        val completed = File(checkNotNull(resumed.finish()))
        assertEquals(destination.parentFile.canonicalFile, completed.parentFile)
        assertEquals("book (1).epub", completed.name)
        assertArrayEquals(byteArrayOf(1, 2), completed.readBytes())
        assertArrayEquals(byteArrayOf(9), destination.readBytes())
        assertFalse(File(resumed.token).exists())
    }

    @Test
    fun legacyBaseAndLegacyPartialArePreserved() {
        val base = temporary.newFolder()
        settings.preferences.value = UserPreferences(
            downloadDirectory = base.path,
            desktopGroupDownloads = false,
            desktopKeepFolderStructure = true
        )
        val directory = base.resolve("bambooedisk/Works").apply { mkdirs() }
        val oldPartial = directory.resolve("notes.txt.part").apply { writeText("hello") }
        val target = checkNotNull(writer.openPartial("notes.txt", "text/plain", "Works", oldPartial.canonicalPath))
        assertEquals(oldPartial.canonicalPath, target.token)
        assertEquals(5L, target.length())
        assertEquals(directory.resolve("notes.txt").canonicalPath, target.finish())
    }

    @Test
    fun fileAndFolderNamesStayInsideRootAndFailedWriteLeavesNoCopy() {
        val root = temporary.newFolder()
        settings.preferences.value = UserPreferences(
            desktopDownloadRoot = root.path,
            desktopGroupDownloads = false,
            desktopKeepFolderStructure = true
        )
        assertNull(writer.write("failed.pdf", "application/pdf", null) {
            it.write(42)
            error("Interrupted write")
        })
        assertTrue(root.list().orEmpty().isEmpty())

        val path = File(checkNotNull(writer.write("NUL.txt", "text/plain", "../CON/work") {
            it.write(42)
        }))
        assertEquals(root.resolve("_/_CON/work/_NUL.txt").canonicalFile, path)
        assertTrue(Files.isRegularFile(path.toPath()))
    }

    @Test
    fun concurrentWritesKeepBothPayloads() {
        val root = temporary.newFolder()
        settings.preferences.value = UserPreferences(desktopDownloadRoot = root.path)
        val started = CountDownLatch(2)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val tasks = (1..2).map { value ->
                workers.submit<String?> {
                    writer.write("photo.jpg", "image/jpeg", null) {
                        started.countDown()
                        check(started.await(5, TimeUnit.SECONDS))
                        it.write(value)
                    }
                }
            }
            val files = tasks.map { File(checkNotNull(it.get(10, TimeUnit.SECONDS))) }
            assertEquals(setOf("photo.jpg", "photo (1).jpg"), files.map { it.name }.toSet())
            assertEquals(setOf(1, 2), files.map { it.inputStream().use { stream -> stream.read() } }.toSet())
        } finally {
            workers.shutdownNow()
        }
    }

    private class TestSettings : SettingsRepository {
        override val preferences = MutableStateFlow(UserPreferences())
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            preferences.value = transform(preferences.value)
        }
        override suspend fun getTelegramCredentials(): TelegramCredentials? = error("Unused")
        override suspend fun setTelegramCredentials(credentials: TelegramCredentials): Unit = error("Unused")
        override suspend fun hasStoredTelegramCredentials(): Boolean = error("Unused")
        override suspend fun clearTelegramCredentials(): Unit = error("Unused")
    }
}
