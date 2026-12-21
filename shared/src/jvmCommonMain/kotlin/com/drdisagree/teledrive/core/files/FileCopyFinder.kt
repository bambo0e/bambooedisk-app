package com.drdisagree.teledrive.core.files

import java.io.File

object FileCopyFinder {

    fun find(
        directory: File,
        fileName: String,
        sizeBytes: Long,
        contentHash: String,
        accept: (File) -> Boolean = { true }
    ): String? =
        directory.listFiles().orEmpty()
            .filter { accept(it) && it.isFile && it.length() == sizeBytes && FileNameUtils.isCopyOf(it.name, fileName) }
            .sortedBy { it.name.length }
            .firstOrNull { Hashing.sha256(it) == contentHash }
            ?.absolutePath
}
