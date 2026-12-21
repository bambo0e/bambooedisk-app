package com.drdisagree.teledrive.core.telegram

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageChannelPolicyTest {
    private val personal = StorageChannelPolicy.Details(
        description = StorageChannelPolicy.MARKER,
        memberCount = 1,
        administratorCount = 1,
        linkedChatId = 0
    )

    private suspend fun accepted(
        details: StorageChannelPolicy.Details = personal,
        isChannel: Boolean = true,
        creator: Boolean = true,
        isPublic: Boolean = false,
        linked: Boolean = false,
        members: Int = 0
    ) = StorageChannelPolicy.accepts(isChannel, creator, isPublic, linked, members) { details }

    @Test
    fun `a standalone marker works even if the owner changed the title or added notes`() = runBlocking {
        assertTrue(accepted())
        assertEquals("#bambooedisk-storage-v1", StorageChannelPolicy.MARKER)
        assertTrue(accepted(personal.copy(description = "#bamboodisk-storage-v1")))
        assertFalse(accepted(personal.copy(description = "#bamboodisk-storage-v1"), creator = false))
        assertTrue(accepted(personal.copy(description = "Notes\n" + personal.description), members = 1))
        assertFalse(accepted(personal.copy(description = "")))
        assertFalse(accepted(personal.copy(description = personal.description + "0")))
        assertFalse(accepted(personal.copy(description = "Example " + personal.description)))
    }

    @Test
    fun `a marker alone cannot authorize public linked or other peoples chats`() = runBlocking {
        assertFalse(accepted(isChannel = false))
        assertFalse(accepted(creator = false))
        assertFalse(accepted(isPublic = true))
        assertFalse(accepted(linked = true))
        assertFalse(accepted(personal.copy(linkedChatId = 42)))
    }

    @Test
    fun `additional subscribers or uncertain counts block the drive`() = runBlocking {
        assertFalse(accepted(members = 2))
        assertFalse(accepted(personal.copy(memberCount = 2)))
        assertFalse(accepted(personal.copy(memberCount = 0)))
        assertFalse(accepted(personal.copy(administratorCount = 2)))
    }

    @Test
    fun `missing or rejected selections cannot fall through to another chat`() = runBlocking {
        val missing = runCatching { StorageChannelPolicy.requireSelected(null) { error("Unexpected lookup") } }
        assertEquals(400, (missing.exceptionOrNull() as TelegramException).code)
        val rejected = runCatching { StorageChannelPolicy.requireSelected(23) { false } }
        assertEquals(403, (rejected.exceptionOrNull() as TelegramException).code)
        assertEquals(23L, StorageChannelPolicy.requireSelected(23) { it == 23L })
    }

    @Test
    fun `network errors during validation propagate to the caller`() = runBlocking {
        val failure = TelegramException(408, "Timeout")
        val result = runCatching {
            StorageChannelPolicy.requireSelected(23) {
                StorageChannelPolicy.accepts(true, true, false, false, 1) { throw failure }
            }
        }
        assertSame(failure, result.exceptionOrNull())
    }
}
