package com.drdisagree.teledrive.presentation.platform

import com.drdisagree.teledrive.core.files.StandardBackupFolder

class AndroidStandardFolderPaths : StandardFolderPaths {
    override fun backupOptions(): List<StandardFolderOption> = StandardBackupFolder.options()
}
