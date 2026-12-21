package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.telegram.StorageChannel
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.data.local.entity.StorageChannelEntity
import com.drdisagree.teledrive.domain.repository.ExclusionRepository
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveDiscoveryTest {
    private val harness = SyncHarness()
    private val channels = harness.database.storageChannelDao()
    private var verified = listOf(
        StorageChannel(1, "bambooedisk", 4),
        StorageChannel(2, "bambooedisk Photos", 12)
    )
    private var timeout = false

    private val repository = ChannelRepositoryImpl(
        channelDao = channels,
        telegramClient = object : TelegramClient by unused() {
            override suspend fun listStorageChannels(knownChatIds: List<Long>): List<StorageChannel> {
                if (timeout) throw TelegramException(408, "Timeout")
                return verified
            }

            override suspend fun ensureStorageChat(knownChatId: Long?): Long {
                if (verified.none { it.chatId == knownChatId }) throw TelegramException(403, "Private only")
                return requireNotNull(knownChatId)
            }

            override suspend fun chatExists(chatId: Long) = true
            override suspend fun deleteStorageChannel(chatId: Long) {
                verified = verified.filterNot { it.chatId == chatId }
            }
            override suspend fun fetchChannelPhoto(chatId: Long): String? = null
        },
        settingsRepository = harness.settings,
        syncRepository = unused(),
        channelOwnership = ChannelOwnership(
            harness.database.fileDao(),
            harness.database.folderDao(),
            harness.database.exclusionDao()
        ),
        exclusionRepository = object : ExclusionRepository by unused() {
            override suspend fun ensureDefaults(chatId: Long) = Unit
        },
        photoPreparer = unused(),
        storagePaths = harness.storagePaths,
        driveKeys = harness.driveKeys
    )

    @After
    fun tearDown() = harness.close()

    @Test
    fun `a new device offers verified choices and preserves unavailable entries for recovery`() = runBlocking {
        channels.upsert(StorageChannelEntity(TEST_CHAT, "bambooedisk", addedAt = 1, lastOpenedAt = 1))
        val found = repository.refresh().getOrNull().orEmpty()

        assertEquals(setOf(1L, 2L), found.map { it.chatId }.toSet())
        assertNotNull(channels.byId(TEST_CHAT))
        assertTrue(repository.switchTo(2, index = false).isSuccess)
        assertEquals(2L, harness.settings.preferences.first().storageChatId)
    }

    @Test
    fun `a channel no longer private at selection time does not replace the active drive`() = runBlocking {
        assertTrue(repository.refresh().isSuccess)
        verified = emptyList()

        assertTrue(repository.switchTo(2, index = false).errorOrNull() is AppError.TelegramError)
        assertEquals(TEST_CHAT, harness.settings.preferences.first().storageChatId)
        assertEquals(0L, channels.byId(2)?.lastOpenedAt)
    }

    @Test
    fun `deleting the active drive never selects an unavailable fallback`() = runBlocking {
        assertTrue(repository.refresh().isSuccess)
        assertTrue(repository.switchTo(1, index = false).isSuccess)
        verified = verified.filter { it.chatId == 1L }

        assertTrue(repository.deleteRemotely(1).isSuccess)
        assertTrue(repository.activeDriveMissing())
        assertNotNull(channels.byId(2))
    }

    @Test
    fun `a failed lookup differs from a confirmed empty account and neither creates a drive`() = runBlocking {
        timeout = true
        assertTrue(repository.refresh().errorOrNull() is AppError.Timeout)
        timeout = false
        verified = emptyList()
        assertTrue(repository.refresh().getOrNull()?.isEmpty() == true)
        assertTrue(channels.all().isEmpty())
    }
}
