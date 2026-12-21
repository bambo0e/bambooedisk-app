package com.drdisagree.teledrive.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.telegram.ApplicationIdentity
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramConnectionState
import com.drdisagree.teledrive.domain.repository.ProxyRepository
import com.drdisagree.teledrive.testing.unused
import com.drdisagree.teledrive.core.telegram.TelegramCredentials
import com.drdisagree.teledrive.data.local.preferences.PreferenceKeys
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledIdentityPreferencesTest {
    private val bundled = TelegramCredentials(12345, "synthetic-bundled-hash")
    private val custom = bundled.copy(apiHash = "synthetic-custom-hash")
    private val marker = PreferenceKeys.USE_BUNDLED_TELEGRAM_IDENTITY
    private val idKey = PreferenceKeys.API_ID_ENCRYPTED
    private val hashKey = PreferenceKeys.API_HASH_ENCRYPTED

    @Test
    fun savesOnlyMarkerForBundledIdentityAndNeverEncryptsIt() = runBlocking {
        val store = MemoryStore(legacy(custom))
        val rejectingCipher = object : CredentialCipher by TestCipher {
            override fun encrypt(plaintext: ByteArray): ByteArray = error("Unexpected encryption")
        }
        val repository = SettingsRepositoryImpl(store, rejectingCipher, ApplicationIdentity { bundled })

        repository.setTelegramCredentials(bundled.copy())

        assertEquals(preferencesOf(marker to true), store.data.value)
        assertTrue(repository.hasStoredTelegramCredentials())
        assertEquals(bundled, repository.getTelegramCredentials())
    }

    @Test
    fun migratesMatchingLegacyCredentialsAndKeepsOtherPreferences() = runBlocking {
        val store = MemoryStore(
            preferencesOf(
                idKey to encode(bundled.apiId.toString()),
                hashKey to encode(bundled.apiHash),
                PreferenceKeys.ONBOARDING_COMPLETE to true
            )
        )
        val repository = repository(store)

        assertEquals(bundled, repository.getTelegramCredentials())
        assertEquals(preferencesOf(marker to true, PreferenceKeys.ONBOARDING_COMPLETE to true), store.data.value)
    }

    @Test
    fun markerReadsCurrentIdentityAndDoesNotFallBackToLegacyFields() = runBlocking {
        val store = MemoryStore(
            preferencesOf(marker to true, idKey to encode(custom.apiId.toString()), hashKey to encode(custom.apiHash))
        )
        var current: TelegramCredentials? = bundled
        val repository = SettingsRepositoryImpl(store, TestCipher, ApplicationIdentity { current })
        val replacement = TelegramCredentials(54321, "synthetic-replacement-hash")

        current = replacement
        assertEquals(replacement, repository.getTelegramCredentials())
        current = null
        assertNull(repository.getTelegramCredentials())
        assertTrue(repository.hasStoredTelegramCredentials())
        assertEquals(true, store.data.value[marker])
        assertEquals(encode(custom.apiHash), store.data.value[hashKey])
    }

    @Test
    fun customIdentityUsesLegacyStorageEvenWhenApiIdMatches() = runBlocking {
        val store = MemoryStore(preferencesOf(marker to true))
        val repository = repository(store)

        repository.setTelegramCredentials(custom)

        assertEquals(legacy(custom), store.data.value)
        assertEquals(custom, repository.getTelegramCredentials())
        assertEquals(legacy(custom), store.data.value)
    }

    @Test
    fun defaultProviderKeepsLegacyIdentity() = runBlocking {
        val store = MemoryStore(legacy(bundled))
        val repository = SettingsRepositoryImpl(store, TestCipher)

        assertEquals(bundled, repository.getTelegramCredentials())
        assertEquals(legacy(bundled), store.data.value)
    }

    @Test
    fun logoutClearsAllCredentialFieldsAndEmptyStoreDoesNotUseBundledPair() = runBlocking {
        val store = MemoryStore(
            preferencesOf(
                marker to true,
                idKey to encode(custom.apiId.toString()),
                hashKey to encode(custom.apiHash),
                PreferenceKeys.ONBOARDING_COMPLETE to true
            )
        )
        val repository = repository(store)

        repository.clearTelegramCredentials()

        assertFalse(repository.hasStoredTelegramCredentials())
        assertNull(repository.getTelegramCredentials())
        assertEquals(preferencesOf(PreferenceKeys.ONBOARDING_COMPLETE to true), store.data.value)
    }

    @Test
    fun preservesCorruptAndIncompleteLegacyData() = runBlocking {
        val corrupt = preferencesOf(idKey to encode(bundled.apiId.toString()), hashKey to "!!invalid-base64!!")
        val store = MemoryStore(corrupt)
        val repository = repository(store)

        assertTrue(repository.hasStoredTelegramCredentials())
        assertNull(repository.getTelegramCredentials())
        assertEquals(corrupt, store.data.value)

        val incomplete = preferencesOf(idKey to encode(bundled.apiId.toString()))
        store.updateData { incomplete }
        assertFalse(repository.hasStoredTelegramCredentials())
        assertNull(repository.getTelegramCredentials())
        assertEquals(incomplete, store.data.value)
    }

    @Test
    fun migrationCannotRestoreCredentialsAfterLogout() = runBlocking {
        val store = MemoryStore(legacy(bundled))
        val repository = repository(store)
        store.beforeNextUpdate = { repository.clearTelegramCredentials() }

        assertNull(repository.getTelegramCredentials())
        assertFalse(repository.hasStoredTelegramCredentials())
        assertEquals(preferencesOf(), store.data.value)
    }

    @Test
    fun migrationCannotOverwriteNewCredentials() = runBlocking {
        val store = MemoryStore(legacy(bundled))
        val repository = repository(store)
        store.beforeNextUpdate = { repository.setTelegramCredentials(custom) }

        assertEquals(custom, repository.getTelegramCredentials())
        assertEquals(legacy(custom), store.data.value)
    }

    @Test
    fun backgroundRestartResolvesLiveIdentityAndLogoutInvalidatesExistingSource() = runBlocking {
        val store = MemoryStore(preferencesOf())
        var current: TelegramCredentials? = bundled
        val settings = SettingsRepositoryImpl(store, TestCipher, ApplicationIdentity { current })
        val starts = mutableListOf<suspend () -> TelegramCredentials?>()
        val client = object : TelegramClient by unused() {
            override val authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Uninitialized)
            override val connectionState = MutableStateFlow(TelegramConnectionState.CONNECTING)
            override suspend fun start(credentialSource: suspend () -> TelegramCredentials?) {
                starts.add(credentialSource)
            }
        }
        val proxy = object : ProxyRepository by unused() {
            override suspend fun applyActive() = Unit
        }
        val auth = TelegramAuthRepositoryImpl(client, settings, proxy)
        assertEquals(false, auth.startFromStoredCredentials().getOrNull())
        assertTrue(auth.configure(bundled).isSuccess)
        assertEquals(bundled, starts.single()())
        current = bundled.copy(apiId = 98765)
        assertEquals(true, auth.startFromStoredCredentials().getOrNull())
        assertEquals(2, starts.size)
        for (read in starts) assertEquals(current, read())
        current = null
        assertFalse(auth.startFromStoredCredentials().isSuccess)
        assertEquals(2, starts.size)
        current = bundled
        settings.clearTelegramCredentials()
        for (read in starts) assertNull(read())
        assertEquals(false, auth.startFromStoredCredentials().getOrNull())
    }

    private fun repository(store: MemoryStore) =
        SettingsRepositoryImpl(store, TestCipher, ApplicationIdentity { bundled })

    private fun legacy(credentials: TelegramCredentials) = preferencesOf(
        idKey to encode(credentials.apiId.toString()),
        hashKey to encode(credentials.apiHash)
    )

    private fun encode(value: String) = Base64.encode(TestCipher.encrypt(value.encodeToByteArray()))

    private object TestCipher : CredentialCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray =
            plaintext.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()

        override fun decrypt(ciphertext: ByteArray): ByteArray = encrypt(ciphertext)
    }

    private class MemoryStore(initial: Preferences) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial)
        var beforeNextUpdate: (suspend () -> Unit)? = null

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val before = beforeNextUpdate
            beforeNextUpdate = null
            before?.invoke()
            return transform(data.value).also { data.value = it }
        }
    }
}
