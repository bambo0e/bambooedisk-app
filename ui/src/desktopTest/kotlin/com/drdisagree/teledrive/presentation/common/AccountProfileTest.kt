package com.drdisagree.teledrive.presentation.common

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.*
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountProfileTest {
    @Test fun replacementRemovalAndLogoutClearPreviousImage() = runTest {
        var user = TelegramUser(1, "Test", "", null, "", false, "first.png")
        val repository = object : TelegramAuthRepository by unused() {
            override val authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Ready)
            override val connectionState = MutableStateFlow(TelegramConnectionState.READY)
            override val profileChanges = MutableSharedFlow<Unit>()
            override suspend fun getCurrentUser() = AppResult.Success(user)
        }
        val profiles = mutableListOf<TelegramUser?>()
        backgroundScope.launch { repository.accountProfile().toList(profiles) }
        runCurrent()
        assertEquals("first.png", profiles.last()?.photoPath)
        for (path in listOf("second.png", null)) {
            user = user.copy(photoPath = path)
            repository.profileChanges.emit(Unit)
            runCurrent()
            assertEquals(user, profiles.last())
        }
        repository.authState.value = TelegramAuthState.LoggingOut
        runCurrent()
        assertNull(profiles.last())
    }
}
