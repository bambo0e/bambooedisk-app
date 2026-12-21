// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.common

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramConnectionState
import com.drdisagree.teledrive.core.telegram.TelegramUser
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TelegramAuthRepository.accountProfile(): Flow<TelegramUser?> =
    authState.flatMapLatest { auth ->
        if (auth != TelegramAuthState.Ready) return@flatMapLatest flowOf(null)
        merge(
            profileChanges.map { true },
            connectionState.filter { it == TelegramConnectionState.READY }.map { false }
        ).onStart { if (connectionState.value != TelegramConnectionState.READY) emit(false) }
            .transformLatest<Boolean, TelegramUser?> { changed ->
                if (changed) emit(null)
                emit((getCurrentUser() as? AppResult.Success<TelegramUser>)?.value)
            }
    }.onStart { emit(null) }
