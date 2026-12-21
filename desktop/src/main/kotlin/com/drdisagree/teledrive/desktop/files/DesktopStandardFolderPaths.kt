package com.drdisagree.teledrive.desktop.files

import com.drdisagree.teledrive.presentation.platform.StandardFolderPaths
import java.io.File

import com.drdisagree.teledrive.presentation.platform.StandardFolderOption
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.backup_folder_pictures
import com.drdisagree.teledrive.resources.common_category_videos

class DesktopStandardFolderPaths : StandardFolderPaths {
    override fun backupOptions(): List<StandardFolderOption> {
        val home = File(System.getProperty("user.home").orEmpty())
        return listOf(
            Res.string.backup_folder_pictures to "Pictures",
            Res.string.common_category_videos to "Videos",
            Res.string.common_category_videos to "Movies"
        ).mapNotNull { (label, name) ->
            File(home, name).takeIf { it.isDirectory && it.canRead() }
                ?.let { StandardFolderOption(label, it.absolutePath) }
        }
    }
}
