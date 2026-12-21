// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.common.runCatchingCancellable
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.domain.model.LinkMetadata
import it.tdlight.ClientFactory
import it.tdlight.ExceptionHandler
import it.tdlight.Init
import it.tdlight.TelegramClient as TdNativeClient
import it.tdlight.UpdatesHandler
import it.tdlight.jni.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Twin of the Android TdLibTelegramClient; a behavior change made to one belongs in the other. */
class DesktopTelegramClient(
    private val storagePaths: AppStoragePaths,
    private val databaseKeyProvider: TdlibDatabaseKeyProvider,
    private val pacer: TelegramPacer,
    private val applicationVersion: String
) : TelegramClient {

    private val clientFactory by lazy {
        Init.init()
        ClientFactory.acquireCommonClientFactory()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clientMutex = Mutex()

    @Volatile
    private var client: TdNativeClient? = null

    @Volatile
    private var credentialSource: (suspend () -> TelegramCredentials?)? = null

    @Volatile
    private var parametersReady = false

    @Volatile
    private var databaseDropped = false
    @Volatile
    private var clientGeneration = 0

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Uninitialized)
    override val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val _sessionRevoked = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val sessionRevoked: Flow<Unit> = _sessionRevoked.asSharedFlow()

    @Volatile
    private var signingOut = false

    private val _connectionState = MutableStateFlow(TelegramConnectionState.CONNECTING)
    override val connectionState: StateFlow<TelegramConnectionState> =
        _connectionState.asStateFlow()

    private val updates = MutableSharedFlow<TdApi.Object>(
        extraBufferCapacity = 4096,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val ownWrites = OwnWrites()
    private val activeClaims = ConcurrentHashMap<Int, Int>()
    private val claimCounts = ConcurrentHashMap<Int, Long>()

    override suspend fun start(credentialSource: suspend () -> TelegramCredentials?) {
        clientMutex.withLock {
            this.credentialSource = credentialSource
            val failed = _authState.value is TelegramAuthState.Failed
            if (client == null || failed || _authState.value == TelegramAuthState.Closed) {
                if (failed) {
                    client?.let { stale -> runCatching { stale.send(TdApi.Close()) { } } }
                    client = null
                }
                _authState.value = TelegramAuthState.Initializing
                parametersReady = false
                client = createClient()
            }
        }
    }

    private fun createClient(): TdNativeClient {
        val generation = ++clientGeneration
        val created = clientFactory.createClient()
        created.initialize(
            UpdatesHandler { batch ->
                batch.forEach { update ->
                    handleUpdate(
                        generation,
                        update
                    )
                }
            },
            ExceptionHandler { throwable -> SafeLog.e(TAG, "Update handler error", throwable) },
            ExceptionHandler { throwable -> SafeLog.e(TAG, "TDLib exception", throwable) }
        )
        runCatching { created.execute(TdApi.SetLogVerbosityLevel(1)) }
        return created
    }

    private fun handleUpdate(generation: Int, update: TdApi.Object) {
        if (generation != clientGeneration) return
        if (update is TdApi.UpdateMessageSendSucceeded) {
            ownWrites.wroteCaption(update.message.id, update.message.content.captionText().orEmpty())
        }
        updates.tryEmit(update)
        when (update) {
            is TdApi.UpdateAuthorizationState ->
                handleAuthorizationState(generation, update.authorizationState)

            is TdApi.UpdateConnectionState -> if (generation == clientGeneration) {
                _connectionState.value = when (update.state) {
                    is TdApi.ConnectionStateWaitingForNetwork ->
                        TelegramConnectionState.WAITING_FOR_NETWORK

                    is TdApi.ConnectionStateConnecting,
                    is TdApi.ConnectionStateConnectingToProxy -> TelegramConnectionState.CONNECTING

                    is TdApi.ConnectionStateUpdating -> TelegramConnectionState.UPDATING
                    else -> TelegramConnectionState.READY
                }
            }
        }
    }

    private fun handleAuthorizationState(generation: Int, state: TdApi.AuthorizationState) {
        SafeLog.d(TAG, "Auth state ${state::class.simpleName} gen=$generation/$clientGeneration")
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters ->
                scope.launch { sendTdlibParameters(generation) }

            is TdApi.AuthorizationStateWaitPhoneNumber ->
                _authState.value = TelegramAuthState.WaitingForPhoneNumber

            is TdApi.AuthorizationStateWaitCode -> {
                val info = state.codeInfo
                _authState.value = TelegramAuthState.WaitingForCode(
                    phoneNumber = info.phoneNumber,
                    channel = info.type.toChannel(),
                    codeLength = info.type.codeLength(),
                    resendTimeoutSeconds = info.timeout
                )
            }

            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                SafeLog.d(TAG, "QR login token refreshed")
                _authState.value = TelegramAuthState.WaitingForQrScan(state.link)
            }

            is TdApi.AuthorizationStateWaitEmailAddress ->
                _authState.value = TelegramAuthState.WaitingForEmailAddress

            is TdApi.AuthorizationStateWaitEmailCode -> {
                val info = state.codeInfo
                _authState.value = TelegramAuthState.WaitingForEmailCode(
                    emailPattern = info.emailAddressPattern,
                    codeLength = info.length.takeIf { it > 0 }
                )
            }

            is TdApi.AuthorizationStateWaitPassword ->
                _authState.value = TelegramAuthState.WaitingForPassword(
                    state.passwordHint?.takeIf { it.isNotEmpty() }
                )

            is TdApi.AuthorizationStateWaitRegistration ->
                _authState.value = TelegramAuthState.RegistrationRequired

            is TdApi.AuthorizationStateReady -> {
                signingOut = false
                _authState.value = TelegramAuthState.Ready
            }

            is TdApi.AuthorizationStateLoggingOut -> {
                if (!signingOut) _sessionRevoked.tryEmit(Unit)
                _authState.value = TelegramAuthState.LoggingOut
            }

            is TdApi.AuthorizationStateClosing ->
                _authState.value = TelegramAuthState.Initializing

            is TdApi.AuthorizationStateClosed -> {
                if (generation == clientGeneration) {
                    client = null
                    parametersReady = false
                    _authState.value = TelegramAuthState.Closed
                }
            }

            else -> SafeLog.w(TAG, "Unhandled authorization state: ${state::class.simpleName}")
        }
    }

    private suspend fun sendTdlibParameters(generation: Int) {
        var activeClient = client
        var waitedMs = 0
        while (activeClient == null && waitedMs < CLIENT_WAIT_LIMIT_MS) {
            delay(CLIENT_WAIT_STEP_MS.milliseconds)
            waitedMs += CLIENT_WAIT_STEP_MS.toInt()
            activeClient = client
        }
        if (generation != clientGeneration) return
        if (activeClient == null) {
            _authState.value = TelegramAuthState.Failed("Telegram client did not start")
            return
        }
        val base = File(storagePaths.filesDir, "tdlib")
        val source = credentialSource ?: return
        val creds = try {
            source()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (generation != clientGeneration || credentialSource == null) return
        if (creds == null) {
            _authState.value = TelegramAuthState.Failed("Telegram configuration unavailable")
            return
        }
        val parameters = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = File(base, "db").absolutePath
            filesDirectory = File(base, "files").absolutePath
            databaseEncryptionKey = databaseKeyProvider.databaseKey()
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            apiId = creds.apiId
            apiHash = creds.apiHash
            systemLanguageCode = Locale.getDefault().toLanguageTag()
            deviceModel = System.getProperty("os.name") ?: "Desktop"
            systemVersion = System.getProperty("os.version") ?: ""
            applicationVersion = this@DesktopTelegramClient.applicationVersion
        }
        activeClient.send(parameters) { result ->
            if (generation != clientGeneration) return@send
            if (result is TdApi.Error) {
                SafeLog.e(TAG, "SetTdlibParameters failed: ${result.code}")
                if (result.code == WRONG_DATABASE_KEY_CODE && !databaseDropped) {
                    databaseDropped = true
                    SafeLog.w(TAG, "Dropping a session database this device cannot open")
                    base.deleteRecursively()
                    scope.launch { sendTdlibParameters(generation) }
                } else {
                    // A native error can include request parameters. Keep only the status code.
                    _authState.value = TelegramAuthState.Failed("Telegram setup failed (${result.code})")
                }
            } else {
                parametersReady = true
            }
        }
    }

    /**
     * TDLib answers a queued request only when it reconnects, which can be never, so every request
     * has a deadline.
     */
    private suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T {
        val activeClient = client ?: throw TelegramException(500, "Telegram client not started")
        return sendVia(activeClient, function)
    }

    private suspend fun <T : TdApi.Object> sendVia(
        target: TdNativeClient,
        function: TdApi.Function<T>
    ): T {
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS.milliseconds) {
            suspendCancellableCoroutine { continuation ->
                target.send(function) { result ->
                    if (result is TdApi.Error) {
                        continuation.resumeWithException(
                            TelegramException.from(result.code, result.message)
                        )
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        continuation.resume(result as T)
                    }
                }
            }
        } ?: throw TelegramException(
            REQUEST_TIMEOUT_CODE,
            "Telegram did not answer ${function::class.java.simpleName}"
        ).also { SafeLog.w(TAG, "Request timed out: ${function::class.java.simpleName}") }
    }

    override suspend fun countries(): List<Country> =
        send(TdApi.GetCountries()).countries
            .filterNot { it.isHidden }
            .flatMap { info ->
                info.callingCodes.map { code ->
                    Country(
                        isoCode = info.countryCode,
                        name = info.name,
                        callingCode = code
                    )
                }
            }
            .sortedBy { it.name }

    override suspend fun detectedCountryCode(): String? =
        send(TdApi.GetCountryCode()).text.takeIf { it.isNotBlank() }

    override suspend fun submitPhoneNumber(phoneNumber: String) {
        send(
            TdApi.SetAuthenticationPhoneNumber(
                phoneNumber,
                TdApi.PhoneNumberAuthenticationSettings()
            )
        )
    }

    override suspend fun requestQrCodeAuthentication() {
        send(TdApi.RequestQrCodeAuthentication(LongArray(0)))
    }

    override suspend fun restartAuthentication() {
        val current = credentialSource ?: return
        clientMutex.withLock {
            // Close alone restores the pending QR on the next launch. Only reset a
            // pre-login attempt. A scanned code may already have advanced the session.
            val state = _authState.value
            if (state != TelegramAuthState.WaitingForPhoneNumber &&
                state !is TelegramAuthState.WaitingForQrScan
            ) return
            // Destroy emits LoggingOut even though no signed-in session was revoked.
            signingOut = true
            try {
                withTimeoutOrNull(CLOSE_WAIT_LIMIT_MS.milliseconds) {
                    send(TdApi.Destroy())
                    _authState.first { it == TelegramAuthState.Closed }
                } ?: throw TelegramException(REQUEST_TIMEOUT_CODE, "Telegram login reset timed out")
            } finally {
                signingOut = false
            }
        }
        start(current)
    }

    override suspend fun submitEmailAddress(email: String) {
        send(TdApi.SetAuthenticationEmailAddress(email))
    }

    override suspend fun submitEmailCode(code: String) {
        send(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code)))
    }

    override suspend fun submitCode(code: String) {
        send(TdApi.CheckAuthenticationCode(code))
    }

    override suspend fun submitPassword(password: String) {
        send(TdApi.CheckAuthenticationPassword(password))
    }

    override suspend fun resendCode() {
        send(TdApi.ResendAuthenticationCode())
    }

    /**
     * Signing out is local: a client that never started or a silent server must not leave the
     * account stuck.
     */
    override suspend fun logout() {
        signingOut = true
        runCatching { send(TdApi.LogOut()) }
            .onFailure { SafeLog.w(TAG, "Remote sign out failed, dropping session locally") }
        runCatching { send(TdApi.Close()) }
        withTimeoutOrNull(CLOSE_WAIT_LIMIT_MS.milliseconds) {
            _authState.first { it == TelegramAuthState.Closed }
        }
        clientMutex.withLock {
            client = null
            credentialSource = null
            _authState.value = TelegramAuthState.Closed
        }
        File(storagePaths.filesDir, "tdlib").deleteRecursively()
    }

    @Volatile private var ownAccountId: Long? = null

    override val profileChanges: Flow<Unit>
        get() = updates.filterIsInstance<TdApi.UpdateUser>()
            .filter { it.user.id == ownAccountId }
            .distinctUntilChangedBy { it.user.id to it.user.profilePhoto?.id }
            .map { Unit }

    override suspend fun getCurrentUser(): TelegramUser {
        val generation = clientGeneration
        val user = send(TdApi.GetMe())
        if (generation == clientGeneration) ownAccountId = user.id
        return TelegramUser(
            id = user.id,
            firstName = user.firstName,
            lastName = user.lastName,
            username = user.usernames?.editableUsername?.takeIf { it.isNotEmpty() }
                ?: user.usernames?.activeUsernames?.firstOrNull(),
            phoneNumber = user.phoneNumber,
            isPremium = user.isPremium,
            photoPath = user.profilePhoto?.small?.let { runCatching { downloadedPhoto(it) }.getOrNull() }
        )
    }

    /** Replaces every TDLib proxy, so one removed here cannot keep being used. */
    override suspend fun applyProxy(proxy: TelegramProxy?) {
        if (client == null) return
        val route = withContext(Dispatchers.IO) { DesktopTelegramRoute.resolve(proxy) }
        awaitAuthorizedOrParameters()
        runCatching {
            val existing = send<TdApi.AddedProxies>(TdApi.GetProxies())
            existing.proxies.forEach { send<TdApi.Ok>(TdApi.RemoveProxy(it.id)) }
        }
        if (route == null) {
            runCatching { send<TdApi.Ok>(TdApi.DisableProxy()) }
            return
        }
        send<TdApi.AddedProxy>(
            TdApi.AddProxy(TdApi.Proxy(route.host, route.port, route.toTdType()), true, "")
        )
    }

    override suspend fun testProxy(proxy: TelegramProxy) {
        val request = TdApi.TestProxy(
            TdApi.Proxy(proxy.host, proxy.port, proxy.toTdType()),
            PROXY_TEST_DC,
            PROXY_TEST_TIMEOUT_SECONDS
        )
        val active = client?.takeIf { parametersReady } ?: throw TelegramException(
            PROXY_NEEDS_CLIENT_CODE,
            "Telegram is not initialized yet"
        )
        awaitAuthorizedOrParameters()
        sendVia(active, request)
    }

    /**
     * TDLib keeps its existing sockets; re-declaring the network type forces them through the new
     * route.
     */
    override suspend fun reconnect() {
        if (client == null || !parametersReady) return
        runCatching { send<TdApi.Ok>(TdApi.SetNetworkType(currentNetworkType())) }
            .onFailure { SafeLog.w(TAG, "Could not force a reconnect", it) }
    }

    private fun currentNetworkType(): TdApi.NetworkType = TdApi.NetworkTypeOther()

    private fun TelegramProxy.toTdType(): TdApi.ProxyType = when (type) {
        TelegramProxyType.SOCKS5 -> TdApi.ProxyTypeSocks5(username.orEmpty(), password.orEmpty())
        TelegramProxyType.MTPROTO -> TdApi.ProxyTypeMtproto(mtprotoSecret(secret.orEmpty()))
        TelegramProxyType.HTTP ->
            TdApi.ProxyTypeHttp(username.orEmpty(), password.orEmpty(), false)
    }

    /**
     * Shared links carry base64url secrets while TDLib expects hex, so anything not hex is
     * re-encoded.
     */
    private fun mtprotoSecret(raw: String): String {
        val secret = raw.trim()
        val isHex = secret.isNotEmpty() &&
                secret.length % 2 == 0 &&
                secret.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        if (isHex) return secret.lowercase()
        return runCatching {
            Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
                .decode(secret)
                .joinToString("") { "%02x".format(it) }
        }.getOrDefault(secret)
    }

    /**
     * Proxy calls are accepted before sign in, since without a route there is nothing to sign in
     * through.
     */
    private suspend fun awaitAuthorizedOrParameters() {
        if (_authState.value == TelegramAuthState.Ready) return
        withTimeoutOrNull(PROXY_READY_WAIT_MS.milliseconds) {
            authState.first { it != TelegramAuthState.Initializing }
        }
    }

    override suspend fun getLimits(): TelegramLimits =
        TelegramLimits.forPremium(send<TdApi.User>(TdApi.GetMe()).isPremium)

    override suspend fun ensureStorageChat(knownChatId: Long?): Long =
        StorageChannelPolicy.requireSelected(knownChatId) { chatId ->
            awaitStorageConnection()
            personalDrive(chatId) != null
        }

    override suspend fun createStorageChannel(label: String): StorageChannel {
        awaitStorageConnection()
        val title = driveTitle(label)
        val chat = send(
            TdApi.CreateNewSupergroupChat(
                title,
                false,
                true,
                StorageChannelPolicy.MARKER,
                null,
                0,
                false
            )
        )
        SafeLog.d(TAG, "Created a personal storage channel")
        return StorageChannel(chatId = chat.id, title = title, documentCount = 0)
    }

    override suspend fun editDocument(
        chatId: Long,
        messageId: Long,
        localPath: String,
        caption: String
    ): RemoteDocument {
        val edited = writeToDrive(chatId) {
            send<TdApi.Message>(
                TdApi.EditMessageMedia(
                    chatId,
                    messageId,
                    null,
                    TdApi.InputMessageDocument(
                        TdApi.InputDocument(TdApi.InputFileLocal(localPath), null, true),
                        TdApi.FormattedText(caption, emptyArray())
                    )
                )
            )
        }
        return edited.toRemoteDocument()
            ?: throw TelegramException(500, "Edited message is not a document")
    }

    override suspend fun linkPreview(url: String, withImage: Boolean): LinkMetadata? = runCatching {
        awaitAuthorized()
        val preview = send<TdApi.LinkPreview>(
            TdApi.GetLinkPreview(TdApi.FormattedText(url, emptyArray()), null)
        )
        LinkMetadata(
            url = url,
            siteName = preview.siteName.takeIf { it.isNotEmpty() },
            title = preview.title.takeIf { it.isNotEmpty() },
            description = preview.description?.text?.takeIf { it.isNotEmpty() },
            imagePath = if (withImage) previewImagePath(preview) else null
        )
    }.getOrNull()

    private suspend fun previewImagePath(preview: TdApi.LinkPreview): String? {
        val photo = when (val type = preview.type) {
            is TdApi.LinkPreviewTypeArticle -> type.photo
            is TdApi.LinkPreviewTypePhoto -> type.photo
            else -> null
        } ?: return null
        val size = photo.sizes.lastOrNull() ?: return null
        val local = size.photo.local
        if (local?.isDownloadingCompleted == true) return local.path
        val file = send<TdApi.File>(
            TdApi.DownloadFile(size.photo.id, PREVIEW_PRIORITY, 0, 0, true)
        )
        return file.local?.path?.takeIf { it.isNotEmpty() }
    }

    override suspend fun renameStorageChannel(chatId: Long, label: String): String {
        ensureStorageChat(chatId)
        val title = driveTitle(label)
        send<TdApi.Ok>(TdApi.SetChatTitle(chatId, title))
        return title
    }

    override suspend fun setChannelPhoto(chatId: Long, path: String?): String? {
        ensureStorageChat(chatId)
        val before = send<TdApi.Chat>(TdApi.GetChat(chatId)).photo?.small?.id
        val photo = path?.let { TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(it)) }
        send<TdApi.Ok>(TdApi.SetChatPhoto(chatId, photo))
        if (path == null) return null
        val changed = withTimeoutOrNull(PHOTO_UPDATE_WAIT_MS.milliseconds) {
            while (send<TdApi.Chat>(TdApi.GetChat(chatId)).photo?.small?.id == before) {
                delay(PHOTO_UPDATE_POLL_MS.milliseconds)
            }
            true
        } ?: false
        return if (changed) fetchChannelPhoto(chatId) else null
    }

    override suspend fun fetchChannelPhoto(chatId: Long): String? {
        awaitAuthorized()
        val chat = send<TdApi.Chat>(TdApi.GetChat(chatId))
        val photo = chat.photo?.small ?: return null
        return downloadedPhoto(photo)
    }

    private suspend fun downloadedPhoto(photo: TdApi.File): String? {
        photo.local?.path?.takeIf { it.isNotEmpty() && File(it).exists() }?.let { return it }
        val downloaded = send<TdApi.File>(
            TdApi.DownloadFile(photo.id, PHOTO_PRIORITY, 0, 0, true)
        )
        return downloaded.local?.path?.takeIf { it.isNotEmpty() && File(it).exists() }
    }

    override suspend fun chatExists(chatId: Long): Boolean? = try {
        awaitAuthorized()
        val chat = send<TdApi.Chat>(TdApi.GetChat(chatId))
        val type = chat.type as? TdApi.ChatTypeSupergroup
        if (type == null) {
            true
        } else {
            val status = send<TdApi.Supergroup>(TdApi.GetSupergroup(type.supergroupId)).status
            if (status is TdApi.ChatMemberStatusLeft || status is TdApi.ChatMemberStatusBanned) {
                false
            } else {
                send<TdApi.SupergroupFullInfo>(TdApi.GetSupergroupFullInfo(type.supergroupId))
                true
            }
        }
    } catch (e: TelegramException) {
        if (e.isMissingChat()) false else null
    }

    override suspend fun deleteStorageChannel(chatId: Long) {
        ensureStorageChat(chatId)
        send<TdApi.Ok>(TdApi.DeleteChat(chatId))
        SafeLog.d(TAG, "Deleted a storage channel")
    }


    private fun driveTitle(label: String): String {
        val trimmed = label.trim()
            .removePrefix(STORAGE_CHAT_TITLE)
            .trim()
            .take(MAX_LABEL_LENGTH)
        return if (trimmed.isEmpty()) STORAGE_CHAT_TITLE else "$STORAGE_CHAT_TITLE $trimmed"
    }

    private suspend fun awaitAuthorized() {
        if (_authState.value == TelegramAuthState.Ready) return
        withTimeoutOrNull(AUTH_WAIT_MS.milliseconds) {
            authState.first { it == TelegramAuthState.Ready }
        } ?: throw TelegramException(REQUEST_TIMEOUT_CODE, "Не удалось дождаться входа в Telegram")
    }

    private suspend fun awaitStorageConnection() {
        awaitAuthorized()
        withTimeoutOrNull(AUTH_WAIT_MS.milliseconds) {
            connectionState.first { it == TelegramConnectionState.READY }
        } ?: throw TelegramException(REQUEST_TIMEOUT_CODE, "Нет соединения с Telegram")
    }

    /** The title helps locate drives after login. It never grants permission to use a chat. */
    override suspend fun listStorageChannels(knownChatIds: List<Long>): List<StorageChannel> {
        awaitStorageConnection()
        val candidates = knownChatIds.toMutableSet()
        val matches = send(TdApi.SearchChatsOnServer(STORAGE_CHAT_TITLE, null, CHAT_SEARCH_LIMIT))
        candidates.addAll(matches.chatIds.asList())
        for (chatList in listOf(TdApi.ChatListMain(), TdApi.ChatListArchive())) {
            loadEveryChat(chatList)
            val chats = send(TdApi.GetChats(chatList, CHAT_LIST_LIMIT))
            candidates.addAll(chats.chatIds.asList())
        }
        return candidates.mapNotNull { chatId ->
            val chat = try {
                personalDrive(chatId)
            } catch (e: TelegramException) {
                if (e.isMissingChat()) null else throw e
            } ?: return@mapNotNull null
            StorageChannel(
                chatId = chatId,
                title = chat.title,
                photoPath = chat.photo?.small?.local?.path?.takeIf { it.isNotEmpty() },
                documentCount = documentCount(chatId)
            )
        }.sortedByDescending { it.documentCount }
    }

    private fun TelegramException.isMissingChat(): Boolean =
        code == 400 && (message.equals("Chat not found", ignoreCase = true) ||
                message.equals("Supergroup not found", ignoreCase = true))

    private suspend fun personalDrive(chatId: Long): TdApi.Chat? {
        val chat = send(TdApi.GetChat(chatId))
        val type = chat.type as? TdApi.ChatTypeSupergroup ?: return null
        if (!type.isChannel) return null
        val group = send(TdApi.GetSupergroup(type.supergroupId))
        val owner = group.status as? TdApi.ChatMemberStatusCreator
        val eligible = StorageChannelPolicy.accepts(
            isChannel = group.isChannel,
            ownerIsMember = owner?.isMember == true,
            hasPublicUsername = !group.usernames?.activeUsernames.isNullOrEmpty(),
            hasLinkedChat = group.hasLinkedChat,
            memberCount = group.memberCount
        ) {
            val info = send(TdApi.GetSupergroupFullInfo(type.supergroupId))
            StorageChannelPolicy.Details(
                description = info.description,
                memberCount = info.memberCount,
                administratorCount = info.administratorCount,
                linkedChatId = info.linkedChatId
            )
        }
        return chat.takeIf { eligible }
    }

    /** User files only: the folder state and key backup documents are not counted. */
    private suspend fun documentCount(chatId: Long): Int = runCatchingCancellable {
        val total = searchCount(chatId, "")
        val internal = INTERNAL_DOCUMENT_NAMES.sumOf { name -> searchCount(chatId, name) }
        (total - internal).coerceAtLeast(0)
    }.getOrDefault(0)

    private suspend fun searchCount(chatId: Long, query: String): Int = send(
        TdApi.SearchChatMessages(
            chatId,
            null,
            query,
            null,
            0,
            0,
            1,
            TdApi.SearchMessagesFilterDocument()
        )
    ).totalCount

    /** TDLib uses 404 for the end of pagination. Other errors mean discovery is incomplete. */
    private suspend fun loadEveryChat(chatList: TdApi.ChatList) {
        repeat(MAX_CHAT_LIST_PAGES) {
            try {
                send(TdApi.LoadChats(chatList, CHAT_LIST_PAGE))
            } catch (e: TelegramException) {
                if (e.code == 404) return
                throw e
            }
            delay(CHAT_LIST_SETTLE_MS.milliseconds)
        }
        throw TelegramException(REQUEST_TIMEOUT_CODE, "Не удалось загрузить весь список чатов")
    }

    override fun uploadDocument(
        chatId: Long,
        localPath: String,
        fileName: String,
        mimeType: String,
        caption: String,
        thumbnailPath: String?
    ): Flow<TelegramUploadEvent> = callbackFlow<TelegramUploadEvent> {
        val thumbnail = thumbnailPath?.let {
            TdApi.InputThumbnail(TdApi.InputFileLocal(it), THUMBNAIL_EDGE, THUMBNAIL_EDGE)
        }
        val content = TdApi.InputMessageDocument(
            TdApi.InputDocument(TdApi.InputFileLocal(localPath), thumbnail, true),
            TdApi.FormattedText(caption, emptyArray())
        )
        var finished = false
        var sentMessageId: Long
        val subscribed = CompletableDeferred<Unit>()
        val pendingMessageId = CompletableDeferred<Long>()
        val pendingFile = CompletableDeferred<Int?>()

        val job = launch {
            updates.onSubscription { subscribed.complete(Unit) }.collect { update ->
                val pendingId = pendingMessageId.await()
                val pendingFileId = pendingFile.await()
                when (update) {
                    is TdApi.UpdateFile -> {
                        if (pendingFileId != null && update.file.id == pendingFileId) {
                            val total = update.file.size.takeIf { it > 0 }
                                ?: update.file.expectedSize
                            trySend(
                                TelegramUploadEvent.Progress(
                                    update.file.remote?.uploadedSize ?: 0,
                                    total
                                )
                            )
                        }
                    }

                    is TdApi.UpdateMessageSendSucceeded -> {
                        if (update.oldMessageId == pendingId) {
                            sentMessageId = update.message.id
                            val document = update.message.toRemoteDocument()
                            if (document != null) {
                                finished = true
                                trySend(TelegramUploadEvent.Completed(document))
                                close()
                            } else {
                                finished = true
                                close(
                                    TelegramException(500, "Sent message is not a document")
                                )
                            }
                        }
                    }

                    is TdApi.UpdateMessageSendFailed -> {
                        if (update.oldMessageId == pendingId) {
                            finished = true
                            close(
                                TelegramException.from(update.error.code, update.error.message)
                            )
                        }
                    }
                }
            }
        }

        subscribed.await()
        val pending: TdApi.Message =
            writeToDrive(chatId) { send(TdApi.SendMessage(chatId, null, null, null, null, content)) }
        sentMessageId = pending.id
        pendingFile.complete((pending.content as? TdApi.MessageDocument)?.document?.document?.id)
        pendingMessageId.complete(pending.id)
        trySend(TelegramUploadEvent.Started(pending.id))

        awaitClose {
            job.cancel()
            if (!finished) {
                client?.send(
                    TdApi.DeleteMessages(chatId, longArrayOf(sentMessageId), true)
                ) { }
            }
        }
    }.buffer(capacity = 64)

    override suspend fun copyDocument(
        chatId: Long,
        remoteFileId: String,
        fileName: String,
        mimeType: String,
        caption: String
    ): RemoteDocument {
        val content = TdApi.InputMessageDocument(
            TdApi.InputDocument(TdApi.InputFileRemote(remoteFileId), null, false),
            TdApi.FormattedText(caption, emptyArray())
        )
        val subscribed = CompletableDeferred<Unit>()
        val pendingMessageId = CompletableDeferred<Long>()

        val sent = coroutineScope {
            val outcome = async {
                withTimeoutOrNull(COPY_TIMEOUT_MS.milliseconds) {
                    updates.onSubscription { subscribed.complete(Unit) }.first { update ->
                        val pendingId = pendingMessageId.await()
                        (update is TdApi.UpdateMessageSendSucceeded &&
                                update.oldMessageId == pendingId) ||
                                (update is TdApi.UpdateMessageSendFailed &&
                                        update.oldMessageId == pendingId)
                    }
                }
            }
            subscribed.await()
            val pending: TdApi.Message =
                writeToDrive(chatId) { send(TdApi.SendMessage(chatId, null, null, null, null, content)) }
            pendingMessageId.complete(pending.id)
            outcome.await() ?: pending
        }
        return when (sent) {
            is TdApi.UpdateMessageSendSucceeded ->
                sent.message.toRemoteDocument()
                    ?: throw TelegramException(500, "Copied message is not a document")

            is TdApi.UpdateMessageSendFailed ->
                throw TelegramException.from(sent.error.code, sent.error.message)

            is TdApi.Message -> sent.toRemoteDocument()
                ?: throw TelegramException(500, "Copy did not complete")

            else -> throw TelegramException(500, "Copy did not complete")
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun downloadDocument(remoteFileId: String): Flow<TelegramDownloadEvent> =
        callbackFlow<TelegramDownloadEvent> {
            val subscribed = CompletableDeferred<Unit>()
            val downloadedFileId = CompletableDeferred<Int>()

            val job = launch {
                updates.onSubscription { subscribed.complete(Unit) }
                    .filterIsInstance<TdApi.UpdateFile>()
                    .filter { it.file.id == downloadedFileId.await() }
                    .collect { update ->
                        val local = update.file.local
                        val readyPath = update.file.readyPath()
                        if (readyPath != null) {
                            trySend(
                                TelegramDownloadEvent.Completed(readyPath, update.file.size)
                            )
                            close()
                        } else {
                            trySend(
                                TelegramDownloadEvent.Progress(
                                    local?.downloadedSize ?: 0,
                                    update.file.size.takeIf { it > 0 }
                                        ?: update.file.expectedSize
                                )
                            )
                        }
                    }
            }

            subscribed.await()
            val file: TdApi.File = remoteFile(remoteFileId)
            val fileId = file.id
            downloadedFileId.complete(fileId)
            claimFile(fileId)
            try {
                file.readyPath()?.let { path ->
                    trySend(TelegramDownloadEvent.Completed(path, file.size))
                    close()
                }

                if (!isClosedForSend) {
                    if (file.local?.isDownloadingCompleted == true) {
                        send<TdApi.Ok>(TdApi.DeleteFile(fileId))
                    }
                    val started: TdApi.File =
                        send(TdApi.DownloadFile(fileId, DOWNLOAD_PRIORITY, 0, 0, false))
                    started.readyPath()?.let { path ->
                        trySend(TelegramDownloadEvent.Completed(path, started.size))
                        close()
                    }
                }

                val resumer = launch {
                    while (true) {
                        delay(DOWNLOAD_RESUME_INTERVAL_MS)
                        val current = runCatching {
                            send<TdApi.File>(TdApi.GetFile(fileId))
                        }.getOrNull() ?: continue
                        if (current.local?.isDownloadingCompleted == true) break
                        if (current.local?.isDownloadingActive != true) {
                            SafeLog.w(
                                TAG,
                                "Download of file $fileId stalled at " +
                                        "${current.local?.downloadedSize ?: 0} of ${current.size}, restarting"
                            )
                            runCatching {
                                send<TdApi.File>(
                                    TdApi.DownloadFile(fileId, DOWNLOAD_PRIORITY, 0, 0, false)
                                )
                            }.onFailure { SafeLog.w(TAG, "Download restart of file $fileId failed", it) }
                        }
                    }
                }

                awaitClose {
                    resumer.cancel()
                    job.cancel()
                    client?.send(TdApi.CancelDownloadFile(fileId, true)) { }
                }
            } finally {
                releaseFile(fileId)
            }
        }.buffer(capacity = 64)

    override suspend fun fetchThumbnail(chatId: Long, messageId: Long): ByteArray? {
        val message = runCatching { send(TdApi.GetMessage(chatId, messageId)) }.getOrNull()
            ?: return null
        val content = message.content

        content.thumbnailFile()?.let { thumbnailFile ->
            val downloaded = runCatching {
                send(TdApi.DownloadFile(thumbnailFile.id, THUMBNAIL_PRIORITY, 0, 0, true))
            }.getOrNull()
            val path = downloaded?.local?.path?.takeIf { it.isNotEmpty() }
            if (path != null) {
                runCatching { File(path).readBytes() }.getOrNull()?.let { return it }
            }
        }
        return content.miniThumbnailData()
    }

    private suspend fun remoteFile(remoteFileId: String): TdApi.File = try {
        send(TdApi.GetRemoteFile(remoteFileId, TdApi.FileTypeDocument()))
    } catch (documentFailure: TelegramException) {
        try {
            send(TdApi.GetRemoteFile(remoteFileId, TdApi.FileTypePhoto()))
        } catch (_: TelegramException) {
            throw documentFailure
        }
    }

    override suspend fun resolveFile(remoteFileId: String): TelegramFileInfo =
        remoteFile(remoteFileId).toInfo()

    override suspend fun getFileInfo(fileId: Int): TelegramFileInfo =
        send(TdApi.GetFile(fileId)).toInfo()

    override suspend fun requestFileRange(fileId: Int, offset: Long, limit: Long) {
        send(TdApi.DownloadFile(fileId, STREAM_PRIORITY, offset, limit, false))
    }

    override suspend fun readFilePart(fileId: Int, offset: Long, count: Long): ByteArray =
        send(TdApi.ReadFilePart(fileId, offset, count)).data

    override suspend fun cancelFileDownload(fileId: Int) {
        send(TdApi.CancelDownloadFile(fileId, false))
    }

    override fun claimFile(fileId: Int) {
        activeClaims.merge(fileId, 1, Int::plus)
        claimCounts.merge(fileId, 1L, Long::plus)
    }

    override fun releaseFile(fileId: Int) {
        activeClaims.computeIfPresent(fileId) { _, count -> (count - 1).takeIf { it > 0 } }
    }

    override fun isFileClaimed(fileId: Int): Boolean = activeClaims.containsKey(fileId)

    override fun fileClaimCount(fileId: Int): Long = claimCounts[fileId] ?: 0

    override suspend fun clearDownloadedFiles() {
        if (client == null) {
            File(File(storagePaths.filesDir, "tdlib"), "files").deleteRecursively()
            return
        }
        send(TdApi.OptimizeStorage(0, 0, 0, 0, null, null, null, false, 0))
    }

    override suspend fun deleteLocalCopy(remoteFileId: String) {
        send(TdApi.DeleteFile(remoteFile(remoteFileId).id))
    }

    override fun fileUpdates(fileId: Int): Flow<TelegramFileInfo> =
        updates.filterIsInstance<TdApi.UpdateFile>()
            .filter { it.file.id == fileId }
            .map { it.file.toInfo() }

    /**
     * Search rather than getChatHistory: history answers from TDLib's cache, which on a fresh
     * session is nearly empty.
     */
    override suspend fun fetchDocuments(
        chatId: Long,
        fromMessageId: Long,
        limit: Int
    ): RemoteDocumentPage {
        if (fromMessageId == 0L) {
            runCatching { send<TdApi.Ok>(TdApi.OpenChat(chatId)) }
        }

        var found = searchMessages(chatId, fromMessageId, limit)
        var attempts = 0
        while (fromMessageId == 0L && found.messages.isEmpty() && attempts++ < HISTORY_RETRIES) {
            delay(HISTORY_RETRY_MS.milliseconds)
            found = searchMessages(chatId, fromMessageId, limit)
        }

        val documents = found.messages.mapNotNull { it.toRemoteDocument() }
        val oldest = found.messages.lastOrNull()?.id ?: 0L
        SafeLog.d(
            TAG,
            "Page from=$fromMessageId messages=${found.messages.size} " +
                    "mapped=${documents.size} next=$oldest"
        )
        return RemoteDocumentPage(
            documents = documents,
            nextFromMessageId = if (found.messages.isEmpty()) 0L else oldest
        )
    }

    private suspend fun searchMessages(
        chatId: Long,
        fromMessageId: Long,
        limit: Int
    ): TdApi.FoundChatMessages = send(
        TdApi.SearchChatMessages(
            chatId,
            null,
            "",
            null,
            fromMessageId,
            0,
            limit,
            null
        )
    )

    override suspend fun getDocument(chatId: Long, messageId: Long): RemoteDocument? =
        runCatching { send(TdApi.GetMessage(chatId, messageId)).toRemoteDocument() }
            .getOrNull()

    override suspend fun editCaption(chatId: Long, messageId: Long, caption: String) {
        ownWrites.wroteCaption(messageId, caption)
        writeToDrive(chatId) {
            send(
                TdApi.EditMessageCaption(
                    chatId,
                    messageId,
                    null,
                    TdApi.FormattedText(caption, emptyArray()),
                    false
                )
            )
        }
    }

    override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        ownWrites.deleted(messageIds)
        messageIds.chunked(DELETE_BATCH).forEach { batch ->
            writeToDrive(chatId) { send(TdApi.DeleteMessages(chatId, batch.toLongArray(), true)) }
        }
    }

    override fun messageChanges(chatId: Long): Flow<MessageChange> = updates.mapNotNull { update ->
        when (update) {
            is TdApi.UpdateNewMessage -> update.message
                .takeIf { it.chatId == chatId && it.sendingState == null }
                ?.takeUnless { ownWrites.isOwnContent(it.id, it.content.captionText()) }
                ?.let { MessageChange.Updated(it.id) }

            is TdApi.UpdateMessageContent ->
                if (update.chatId == chatId &&
                    !ownWrites.isOwnContent(update.messageId, update.newContent.captionText())
                ) {
                    MessageChange.Updated(update.messageId)
                } else {
                    null
                }

            is TdApi.UpdateDeleteMessages ->
                if (update.chatId == chatId && update.isPermanent && !update.fromCache) {
                    ownWrites.deletedElsewhere(update.messageIds.toList())
                        .takeIf { it.isNotEmpty() }
                        ?.let { MessageChange.Deleted(it) }
                } else {
                    null
                }

            else -> null
        }
    }

    override suspend fun openChat(chatId: Long) {
        send<TdApi.Ok>(TdApi.OpenChat(chatId))
    }

    override suspend fun closeChat(chatId: Long) {
        send<TdApi.Ok>(TdApi.CloseChat(chatId))
    }

    private fun TdApi.MessageContent.captionText(): String? = when (this) {
        is TdApi.MessageDocument -> caption?.text
        is TdApi.MessageAudio -> caption?.text
        is TdApi.MessageVideo -> caption?.text
        is TdApi.MessagePhoto -> caption?.text
        is TdApi.MessageAnimation -> caption?.text
        else -> null
    }

    /** Recheck after pacing, including every attempt following a flood wait. */
    private suspend fun <T> writeToDrive(chatId: Long, block: suspend () -> T): T =
        pacer.paced {
            withRateLimitRetry {
                ensureStorageChat(chatId)
                block()
            }
        }

    private suspend fun <T> withRateLimitRetry(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: TelegramException) {
                if (!e.isRateLimit || attempt++ >= RATE_LIMIT_RETRIES) throw e
                delay(
                    (((e.retryAfterSeconds
                        ?: RATE_LIMIT_FALLBACK_SECONDS) + 1) * 1000L).milliseconds
                )
            }
        }
    }

    private fun TdApi.File.toInfo(): TelegramFileInfo = TelegramFileInfo(
        fileId = id,
        sizeBytes = size.takeIf { it > 0 } ?: expectedSize,
        localPath = local?.path?.takeIf { it.isNotEmpty() },
        isDownloadingCompleted = local?.isDownloadingCompleted == true,
        isDownloadingActive = local?.isDownloadingActive == true,
        downloadOffset = local?.downloadOffset ?: 0,
        downloadedPrefixSize = local?.downloadedPrefixSize ?: 0
    )

    private fun TdApi.Message.toRemoteDocument(): RemoteDocument? = when (val body = content) {
        is TdApi.MessageDocument -> remoteDocument(
            file = body.document.document,
            fileName = body.document.fileName,
            mimeType = body.document.mimeType,
            caption = body.caption?.text.orEmpty(),
            miniThumbnail = body.document.minithumbnail?.data
        )

        is TdApi.MessageAudio -> remoteDocument(
            file = body.audio.audio,
            fileName = body.audio.fileName,
            mimeType = body.audio.mimeType,
            caption = body.caption?.text.orEmpty(),
            miniThumbnail = body.audio.albumCoverMinithumbnail?.data
        )

        is TdApi.MessageVideo -> remoteDocument(
            file = body.video.video,
            fileName = body.video.fileName,
            mimeType = body.video.mimeType,
            caption = body.caption?.text.orEmpty(),
            miniThumbnail = body.video.minithumbnail?.data
        )

        is TdApi.MessagePhoto -> body.photo.sizes.maxByOrNull { it.photo.size }?.let { size ->
            remoteDocument(
                file = size.photo,
                fileName = "photo_$id.jpg",
                mimeType = "image/jpeg",
                caption = body.caption?.text.orEmpty(),
                miniThumbnail = body.photo.minithumbnail?.data
            )
        }

        else -> null
    }

    private fun TdApi.Message.remoteDocument(
        file: TdApi.File,
        fileName: String,
        mimeType: String,
        caption: String,
        miniThumbnail: ByteArray?
    ): RemoteDocument? {
        val remote = file.remote ?: return null
        if (remote.id.isNullOrEmpty()) return null
        return RemoteDocument(
            chatId = chatId,
            messageId = id,
            remoteFileId = remote.id,
            uniqueFileId = remote.uniqueId,
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = file.size,
            caption = caption,
            dateSeconds = date,
            miniThumbnail = miniThumbnail
        )
    }

    private fun TdApi.AuthenticationCodeType.toChannel(): CodeDeliveryChannel = when (this) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> CodeDeliveryChannel.TELEGRAM_APP
        is TdApi.AuthenticationCodeTypeSms -> CodeDeliveryChannel.SMS
        is TdApi.AuthenticationCodeTypeSmsWord -> CodeDeliveryChannel.SMS_WORD
        is TdApi.AuthenticationCodeTypeSmsPhrase -> CodeDeliveryChannel.SMS_PHRASE
        is TdApi.AuthenticationCodeTypeCall -> CodeDeliveryChannel.CALL
        is TdApi.AuthenticationCodeTypeFlashCall -> CodeDeliveryChannel.FLASH_CALL
        is TdApi.AuthenticationCodeTypeMissedCall -> CodeDeliveryChannel.MISSED_CALL
        is TdApi.AuthenticationCodeTypeFragment -> CodeDeliveryChannel.FRAGMENT
        is TdApi.AuthenticationCodeTypeFirebaseAndroid -> CodeDeliveryChannel.FIREBASE
        else -> CodeDeliveryChannel.OTHER
    }

    private fun TdApi.AuthenticationCodeType.codeLength(): Int? = when (this) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> length
        is TdApi.AuthenticationCodeTypeSms -> length
        is TdApi.AuthenticationCodeTypeCall -> length
        is TdApi.AuthenticationCodeTypeMissedCall -> length
        is TdApi.AuthenticationCodeTypeFragment -> length
        is TdApi.AuthenticationCodeTypeFirebaseAndroid -> length
        else -> null
    }

    companion object {
        private const val TAG = "DesktopTelegramClient"
        private const val CLIENT_WAIT_LIMIT_MS = 5_000
        private const val REQUEST_TIMEOUT_MS = 45_000L
        private const val PROXY_TEST_DC = 2
        private const val PROXY_NEEDS_CLIENT_CODE = 401
        private const val PROXY_TEST_TIMEOUT_SECONDS = 20.0
        private const val PROXY_READY_WAIT_MS = 10_000L
        private const val REQUEST_TIMEOUT_CODE = 408
        private const val COPY_TIMEOUT_MS = 30_000L
        private const val CLIENT_WAIT_STEP_MS = 10L
        private const val DOWNLOAD_PRIORITY = 16
        const val DOWNLOAD_RESUME_INTERVAL_MS = 15_000L
        private const val THUMBNAIL_PRIORITY = 24
        private const val THUMBNAIL_EDGE = 320
        private const val DELETE_BATCH = 100
        private const val RATE_LIMIT_RETRIES = 5
        private const val RATE_LIMIT_FALLBACK_SECONDS = 5
        private const val STREAM_PRIORITY = 32
        private const val AUTH_WAIT_MS = 30_000L
        private const val CHAT_SEARCH_LIMIT = 50
        private const val CHAT_LIST_SETTLE_MS = 150L
        private const val CHAT_LIST_PAGE = 100
        private const val MAX_CHAT_LIST_PAGES = 100
        private const val CHAT_LIST_LIMIT = CHAT_LIST_PAGE * MAX_CHAT_LIST_PAGES
        private val INTERNAL_DOCUMENT_NAMES = listOf(
            "teledrive.folders.json",
            "teledrive.keybackup"
        )
        private const val HISTORY_RETRIES = 3
        private const val HISTORY_RETRY_MS = 400L
        private const val PHOTO_PRIORITY = 16
        private const val PHOTO_UPDATE_WAIT_MS = 15_000L
        private const val PHOTO_UPDATE_POLL_MS = 500L
        private const val MAX_LABEL_LENGTH = 48
        private const val STORAGE_CHAT_TITLE = "bambooedisk"
        private const val WRONG_DATABASE_KEY_CODE = 401
        private const val CLOSE_WAIT_LIMIT_MS = 5_000L
        private const val PREVIEW_PRIORITY = 1
    }
}

/**
 * TDLib keeps reporting a completed copy after its cache file is removed, so the bytes must still
 * be on disk.
 */
private fun TdApi.File.readyPath(): String? {
    val local = this.local ?: return null
    if (!local.isDownloadingCompleted) return null
    val path = local.path
    if (path.isNullOrEmpty()) return null
    return path.takeIf { File(it).exists() }
}
