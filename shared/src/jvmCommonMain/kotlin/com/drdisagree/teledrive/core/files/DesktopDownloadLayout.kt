package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.UserPreferences
import java.io.File

object DesktopDownloadLayout {
    private const val ROOT_NAME = "bambooedisk"
    private val reservedName = Regex(
        "CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³]",
        RegexOption.IGNORE_CASE
    )

    fun root(preferences: UserPreferences): File =
        (preferences.desktopDownloadRoot?.let(::File) ?: File(
            preferences.downloadDirectory?.let(::File)
                ?: File(System.getProperty("user.home"), "Downloads"),
            ROOT_NAME
        )).absoluteFile.normalize()

    fun folders(
        preferences: UserPreferences,
        fileName: String,
        mimeType: String,
        folderPath: String?
    ): List<String> = buildList {
        if (preferences.desktopGroupDownloads) {
            add(categoryFolder(FileCategory.fromMimeType(mimeType, fileName)))
        }
        if (preferences.desktopKeepFolderStructure) {
            folderPath?.split('/')?.filter(String::isNotBlank)?.map(::safeName)?.let(::addAll)
        }
    }

    fun example(preferences: UserPreferences): File {
        val fileName = "Лес.jpg"
        return folders(preferences, fileName, "image/jpeg", "Поездки/Алтай")
            .fold(root(preferences), File::resolve)
            .resolve(fileName)
    }

    fun safeName(name: String): String {
        val trimmed = FileNameUtils.sanitize(name).trimEnd('.', ' ')
        val usable = trimmed.ifEmpty { "_" }
        val safe = if (reservedName.matches(usable.substringBefore('.').trimEnd())) "_$usable" else usable
        // Leave room for numbered copies within the filesystem's name limit.
        return FileNameUtils.fitBytes(safe, 230)
    }

    private fun categoryFolder(category: FileCategory): String = when (category) {
        FileCategory.IMAGE -> "Фото"
        FileCategory.VIDEO -> "Видео"
        FileCategory.DOCUMENT -> "Документы"
        FileCategory.AUDIO -> "Аудио"
        FileCategory.ARCHIVE -> "Архивы"
        FileCategory.BOOK -> "Книги"
        FileCategory.APP -> "Приложения"
        FileCategory.OTHER -> "Другое"
    }
}
