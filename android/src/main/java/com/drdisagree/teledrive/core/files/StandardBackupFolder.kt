package com.drdisagree.teledrive.core.files

import android.os.Environment
import com.drdisagree.teledrive.presentation.platform.StandardFolderOption
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.backup_folder_camera
import com.drdisagree.teledrive.resources.backup_folder_screen_recordings
import com.drdisagree.teledrive.resources.backup_folder_screenshots
import java.io.File

object StandardBackupFolder {
    fun options(): List<StandardFolderOption> = buildList {
        val dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val camera = File(dcim, "Camera")
        if (camera.isDirectory && camera.canRead()) {
            add(StandardFolderOption(Res.string.backup_folder_camera, camera.absolutePath))
        }
        // Keep OEM variants as separate options with the paths reported by the filesystem.
        for (root in listOf(dcim, pictures, movies)) {
            for (folder in root.listFiles().orEmpty().sortedBy { it.name }) {
                if (!folder.isDirectory || !folder.canRead()) continue
                val label = when (folder.name.lowercase().filter(Char::isLetter)) {
                    "screenshot", "screenshots" -> Res.string.backup_folder_screenshots
                    "screenrecord", "screenrecording", "screenrecordings", "screenrecorder" ->
                        Res.string.backup_folder_screen_recordings
                    else -> continue
                }
                add(StandardFolderOption(label, folder.absolutePath))
            }
        }
    }
}
