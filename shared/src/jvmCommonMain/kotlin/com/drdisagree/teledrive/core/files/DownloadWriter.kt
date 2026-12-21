package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.domain.model.UserPreferences
import java.io.OutputStream

interface DownloadWriter {

    fun write(
        fileName: String,
        mimeType: String,
        folderPath: String? = null,
        body: (OutputStream) -> Unit
    ): String?

    fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload?

    fun freeBytes(folderPath: String?): Long?

    fun freeBytes(target: PartialDownload, folderPath: String?): Long? = freeBytes(folderPath)

    fun needsFolderPath(preferences: UserPreferences): Boolean = preferences.keepFolderStructure

    fun findCopy(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = findCopy(fileName, folderPath, sizeBytes, contentHash)

    fun findCopy(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = null
}
