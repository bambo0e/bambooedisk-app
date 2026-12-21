package com.drdisagree.teledrive.core.telegram

/** Both TDLib bindings must apply the same checks to discovery, selection and writes. */
object StorageChannelPolicy {
    const val MARKER = "#bambooedisk-storage-v1"

    private const val LEGACY_MARKER = "#bamboodisk-storage-v1"

    data class Details(
        val description: String,
        val memberCount: Int,
        val administratorCount: Int,
        val linkedChatId: Long
    )

    /** Fetch full info only for private channels owned by the current account. */
    suspend fun accepts(
        isChannel: Boolean,
        ownerIsMember: Boolean,
        hasPublicUsername: Boolean,
        hasLinkedChat: Boolean,
        memberCount: Int,
        details: suspend () -> Details
    ): Boolean {
        if (!isChannel || !ownerIsMember || hasPublicUsername || hasLinkedChat) return false
        // The abbreviated supergroup has a count of zero when unknown. Require positive
        // confirmation in the full info and reject any conflicting count or discussion group.
        if (memberCount !in 0..1) return false
        val info = details()
        return info.memberCount == 1 && info.administratorCount in 0..1 &&
                info.linkedChatId == 0L && info.description.lineSequence().any { line ->
                    val marker = line.trim()
                    marker == MARKER || marker == LEGACY_MARKER
                }
    }

    /** Background work can only resume the explicitly selected drive. */
    suspend fun requireSelected(chatId: Long?, isEligible: suspend (Long) -> Boolean): Long {
        if (chatId == null) throw TelegramException(400, "Сначала выберите личный диск")
        if (!isEligible(chatId)) {
            throw TelegramException(
                403,
                "Не удалось подтвердить, что это ваш личный канал bambooedisk. " +
                        "Проверьте описание, приватность канала и список подписчиков в Telegram."
            )
        }
        return chatId
    }
}
