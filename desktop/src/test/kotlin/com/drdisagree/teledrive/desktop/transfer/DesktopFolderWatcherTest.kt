package com.drdisagree.teledrive.desktop.transfer

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopFolderWatcherTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun newFileInSelectedPhotoSubfolderTriggersBackupScan() = runBlocking {
        val root = temp.newFolder("Фото iCloud")
        val nested = root.resolve("2026").apply { mkdir() }
        val watcher = DesktopFolderWatcher()
        withTimeout(20_000L) {
            val changed = async { watcher.changes(setOf(root.absolutePath)).first() }
            // Registration happens inside callbackFlow. Don't assume a fixed delay for
            // watch-service startup or file-system polling on different platforms.
            var index = 0
            while (!changed.isCompleted) {
                nested.resolve("IMG_${index++}.HEIC").writeText("fixture")
                delay(200)
            }
            changed.await()
        }
    }
}
