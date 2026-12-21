// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.CodeDeliveryChannel
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramCredentials
import com.drdisagree.teledrive.core.transfer.MaintenanceScheduler
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_enter_phone
import com.drdisagree.teledrive.resources.onboarding_no_account
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class OnboardingViewModel(
    private val telegramAuthRepository: TelegramAuthRepository,
    private val settingsRepository: SettingsRepository,
    private val maintenanceScheduler: MaintenanceScheduler,
    private val channelRepository: ChannelRepository,
    private val platformCapabilities: PlatformCapabilities
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnboardingUiState(
            backupConditionsAvailable = platformCapabilities.supportsBackupConditions
        )
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()
    private var authAttempt = 0

    init {
        telegramAuthRepository.authState
            .onEach(::onAuthStateChanged)
            .launchIn(viewModelScope)
        viewModelScope.launch {
            val prefs = request { AppResult.Success(settingsRepository.preferences.first()) }
                .getOrNull() ?: return@launch
            if (!prefs.quickGuideSeen && !prefs.onboardingComplete) {
                _uiState.update { it.copy(quickGuidePending = true) }
            }
        }
    }

    fun dismissQuickGuide() {
        if (!_uiState.value.showQuickGuide) return
        _uiState.update { it.copy(quickGuidePending = false) }
        // A failed preference write must not block sign-in or dismiss a pending auth step.
        viewModelScope.launch {
            request {
                settingsRepository.update { it.copy(quickGuideSeen = true) }
                AppResult.Success(Unit)
            }
        }
    }

    private fun onAuthStateChanged(state: TelegramAuthState) {
        val currentState = _uiState.value
        if (currentState.step >= OnboardingStep.CHANNEL_SELECT) return
        if (state == TelegramAuthState.Ready) {
            _uiState.update {
                it.copy(
                    step = OnboardingStep.CHANNEL_SELECT,
                    working = true,
                    error = null,
                    qrLink = null,
                    qrMode = false
                )
            }
            viewModelScope.launch { findDrive() }
            return
        }
        _uiState.update { current ->
            when (state) {
                // Falling back from a QR wait means the token died, so the cached link is dropped.
                is TelegramAuthState.WaitingForPhoneNumber -> when {
                    current.qrLink != null -> current.copy(working = false, qrMode = false, qrLink = null)
                    else -> current
                }

                is TelegramAuthState.WaitingForCode -> current.copy(
                    step = OnboardingStep.CODE,
                    working = false,
                    error = null,
                    codePhoneNumber = state.phoneNumber,
                    codeChannel = state.channel,
                    codeLength = state.codeLength
                )
                // A late QR update during the switch to phone login belongs to the old client.
                is TelegramAuthState.WaitingForQrScan ->
                    if (current.qrMode || current.step == OnboardingStep.WELCOME) {
                        current.copy(
                            step = OnboardingStep.PHONE,
                            working = false,
                            error = null,
                            qrMode = true,
                            qrLink = state.link
                        )
                    } else current

                is TelegramAuthState.WaitingForEmailAddress -> current.copy(
                    step = OnboardingStep.EMAIL_ADDRESS,
                    working = false,
                    error = null
                )

                is TelegramAuthState.WaitingForEmailCode -> current.copy(
                    step = OnboardingStep.EMAIL_CODE,
                    working = false,
                    error = null,
                    codePhoneNumber = state.emailPattern,
                    codeChannel = CodeDeliveryChannel.EMAIL,
                    codeLength = state.codeLength
                )

                is TelegramAuthState.WaitingForPassword -> current.copy(
                    step = OnboardingStep.PASSWORD,
                    working = false,
                    error = null,
                    qrMode = false,
                    qrLink = null,
                    passwordHint = state.passwordHint
                )

                is TelegramAuthState.RegistrationRequired -> current.copy(
                    working = false,
                    registrationRequired = true,
                    error = UiText.Resource(Res.string.onboarding_no_account)
                )

                is TelegramAuthState.Failed -> current.copy(
                    step = OnboardingStep.WELCOME,
                    working = false,
                    error = AppError.AuthenticationFailed().toUiText(),
                    qrMode = false,
                    qrLink = null
                )

                else -> current
            }
        }
    }

    /** Both entry points use the same build identity. The session belongs to this device. */
    fun start(useQr: Boolean, identity: TelegramCredentials? = bambooIdentity) {
        if (_uiState.value.working || _uiState.value.step != OnboardingStep.WELCOME) return
        if (identity == null) {
            _uiState.update { it.copy(error = UiText.Plain(
                if (isBambooPreview) {
                    "В этой тестовой сборке подключение к Telegram не настроено. Обновите приложение до подключённой версии."
                } else {
                    "Не удалось загрузить параметры входа. Установите приложение заново из проверенного источника."
                }
            )) }
            return
        }
        _uiState.update { it.copy(qrMode = useQr, registrationRequired = false) }
        runAction {
            val result = telegramAuthRepository.configure(identity)
            // TDLib may signal readiness before configure returns, or after it returns.
            // Only this coroutine starts the QR request, including on an already running client.
            if (result.isSuccess && awaitLoginState() == TelegramAuthState.WaitingForPhoneNumber &&
                _uiState.value.step == OnboardingStep.WELCOME
            ) {
                _uiState.update { it.copy(step = OnboardingStep.PHONE, working = false) }
                if (useQr) startQrLogin()
            }
            result
        }
    }

    private suspend fun awaitLoginState(switchingToPhone: Boolean = false) =
        telegramAuthRepository.authState.first {
            it != TelegramAuthState.Uninitialized && it != TelegramAuthState.Initializing &&
                it != TelegramAuthState.Closed && it != TelegramAuthState.LoggingOut &&
                !(switchingToPhone && it is TelegramAuthState.WaitingForQrScan)
        }

    /**
     * A failure is not surfaced: the field still takes a full number, and whatever broke this
     * breaks login too.
     */
    fun loadCountries() {
        if (_uiState.value.countries.isNotEmpty()) return
        _uiState.update { it.copy(countryLoadState = CountryLoadState.LOADING) }
        viewModelScope.launch {
            val fetched = withTimeoutOrNull(COUNTRY_LOAD_TIMEOUT_MS.milliseconds) {
                telegramAuthRepository.countries()
            }
            if (fetched == null) {
                _uiState.update { it.copy(countryLoadState = CountryLoadState.FAILED) }
                return@launch
            }
            when (fetched) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(
                        countries = fetched.value.countries,
                        selectedCountry = current.selectedCountry ?: fetched.value.detected,
                        countryLoadState = if (fetched.value.countries.isEmpty()) {
                            CountryLoadState.FAILED
                        } else {
                            CountryLoadState.READY
                        }
                    )
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(countryLoadState = CountryLoadState.FAILED)
                }
            }
        }
    }

    fun selectCountry(country: Country) {
        _uiState.update { it.copy(selectedCountry = country) }
    }

    fun submitPhone(phone: String) {
        val state = _uiState.value
        if (state.step != OnboardingStep.PHONE || state.qrMode || state.working) return
        if (phone.isBlank()) {
            _uiState.update { it.copy(error = UiText.Resource(Res.string.onboarding_enter_phone)) }
            return
        }
        runAction { telegramAuthRepository.submitPhoneNumber(phone.trim()) }
    }

    /**
     * TDLib stays in the QR state and repeating the request there is an error, so a link in hand
     * just reopens the page.
     */
    fun startQrLogin() {
        val state = _uiState.value
        if (state.step != OnboardingStep.PHONE || state.working) return
        val retry = state.qrMode && state.error != null
        _uiState.update { it.copy(qrMode = true, error = null) }
        if (state.qrLink != null) return
        runAction {
            if (retry) {
                val reset = telegramAuthRepository.restartAuthentication()
                if (!reset.isSuccess || awaitLoginState(switchingToPhone = true) !=
                    TelegramAuthState.WaitingForPhoneNumber
                ) return@runAction reset
            }
            telegramAuthRepository.requestQrCodeAuthentication()
        }
    }

    /**
     * TDLib rejects a phone number while waiting for another device, so the session restarts to
     * reach the phone step.
     */
    fun cancelQrLogin() {
        val state = _uiState.value
        if (state.step != OnboardingStep.PHONE || !state.qrMode) return
        val auth = telegramAuthRepository.authState.value
        if (auth != TelegramAuthState.WaitingForPhoneNumber &&
            auth !is TelegramAuthState.WaitingForQrScan
        ) return
        _uiState.update { it.copy(qrMode = false, qrLink = null, working = false, error = null) }
        // A timed-out request can still return a QR token on the native client.
        // Cancel it before accepting a phone number, even if the UI stopped waiting.
        runAction(waitForTransition = false) {
            val result = telegramAuthRepository.restartAuthentication()
            if (result.isSuccess) awaitLoginState(switchingToPhone = true)
            result
        }
    }

    fun submitEmailAddress(email: String) {
        if (email.isBlank() || _uiState.value.step != OnboardingStep.EMAIL_ADDRESS) return
        runAction { telegramAuthRepository.submitEmailAddress(email.trim()) }
    }

    fun submitEmailCode(code: String) {
        if (code.isBlank() || _uiState.value.step != OnboardingStep.EMAIL_CODE) return
        runAction { telegramAuthRepository.submitEmailCode(code.trim()) }
    }

    fun submitCode(code: String) {
        if (code.isBlank() || _uiState.value.step != OnboardingStep.CODE) return
        runAction { telegramAuthRepository.submitCode(code.trim()) }
    }

    fun submitPassword(password: String) {
        if (password.isEmpty() || _uiState.value.step != OnboardingStep.PASSWORD) return
        runAction { telegramAuthRepository.submitPassword(password) }
    }

    fun resendCode() {
        if (_uiState.value.step != OnboardingStep.CODE) return
        // A resent code can have exactly the same state, so StateFlow emits nothing.
        runAction(waitForTransition = false) { telegramAuthRepository.resendCode() }
    }

    fun retryDriveSetup() {
        val state = _uiState.value
        if (state.step != OnboardingStep.CHANNEL_SELECT || state.working || state.error == null) return
        _uiState.update { it.copy(working = true, error = null) }
        viewModelScope.launch { findDrive() }
    }

    private suspend fun findDrive() {
        when (val result = request { channelRepository.refresh() }) {
            is AppResult.Failure -> showDriveFailure(result.error)
            is AppResult.Success -> {
                val channels = result.value
                _uiState.update {
                    it.copy(
                        step = OnboardingStep.CHANNEL_SELECT,
                        channels = channels,
                        selectedChatId = channels.firstOrNull { drive -> drive.isActive }?.chatId
                            ?: channels.firstOrNull()?.chatId,
                        channelCreated = false,
                        working = false,
                        error = null
                    )
                }
                if (channels.size == 1) confirmChannel()
            }
        }
    }

    // Only the explicit create button can reach this path. Never create on a failed search.
    fun createDrive() {
        val state = _uiState.value
        if (state.step != OnboardingStep.CHANNEL_SELECT || state.working ||
            state.error != null || state.channels.isNotEmpty()) return
        _uiState.update { it.copy(working = true) }
        viewModelScope.launch {
            when (val result = request { channelRepository.create(DEFAULT_DRIVE_LABEL) }) {
                is AppResult.Failure -> showDriveFailure(result.error)
                is AppResult.Success -> {
                    val drive = result.value
                    _uiState.update {
                        it.copy(channels = listOf(drive), selectedChatId = drive.chatId,
                            channelCreated = true)
                    }
                    openDrive(drive.chatId)
                }
            }
        }
    }

    /**
     * A failed lookup must not fall through to drive creation: that is how a
     * slow or offline sign-in used to leave a duplicate bambooedisk channel
     * behind. Show the error and let the drive step retry instead.
     */
    private fun showDriveFailure(error: AppError) {
        _uiState.update {
            it.copy(
                step = OnboardingStep.CHANNEL_SELECT,
                channels = emptyList(),
                selectedChatId = null,
                channelCreated = false,
                error = error.toUiText(),
                working = false
            )
        }
    }

    fun selectChannel(chatId: Long) {
        val state = _uiState.value
        if (state.step != OnboardingStep.CHANNEL_SELECT || state.working ||
            state.channels.none { it.chatId == chatId }) return
        _uiState.update { it.copy(selectedChatId = chatId, error = null) }
    }

    fun confirmChannel() {
        val state = _uiState.value
        val chatId = state.selectedChatId ?: return
        if (state.step != OnboardingStep.CHANNEL_SELECT || state.working ||
            state.channels.none { it.chatId == chatId }) return
        _uiState.update { it.copy(working = true, error = null) }
        viewModelScope.launch { openDrive(chatId) }
    }

    private suspend fun openDrive(chatId: Long) {
        when (val result = request { channelRepository.switchTo(chatId, index = false) }) {
            is AppResult.Failure -> _uiState.update {
                it.copy(working = false, error = result.error.toUiText())
            }
            is AppResult.Success -> advancePastChannel()
        }
    }

    private fun advancePastChannel() {
        val state = _uiState.value
        val drive = state.channels.first { it.chatId == state.selectedChatId }
        if (!platformCapabilities.supportsAutoBackup ||
            ((drive.ownKey || drive.encryptUploads) && !drive.keyReady)
        ) {
            finishSetup(enableBackup = false)
            return
        }
        _uiState.update {
            it.copy(
                step = OnboardingStep.BACKUP_SETUP,
                working = false,
                autoBackupEnabled = false,
                backupFolders = emptySet(),
                backupAccessReady = !platformCapabilities.requiresPermissions,
                wifiOnly = platformCapabilities.supportsBackupConditions
            )
        }
    }

    private fun updateBackup(transform: (OnboardingUiState) -> OnboardingUiState) {
        _uiState.update {
            if (it.step == OnboardingStep.BACKUP_SETUP && !it.finishing) transform(it) else it
        }
    }

    fun setBackupFolder(path: String, selected: Boolean) = updateBackup {
        if (!it.backupAccessReady || !it.autoBackupEnabled) it
        else it.copy(backupFolders = if (selected) it.backupFolders + path else it.backupFolders - path)
    }

    fun setAutoBackup(enabled: Boolean) = updateBackup { it.copy(autoBackupEnabled = enabled) }

    fun setWifiOnly(enabled: Boolean) = updateBackup { it.copy(wifiOnly = enabled) }

    fun chooseBackup(accessGranted: Boolean = true) {
        val state = _uiState.value
        if (state.step != OnboardingStep.BACKUP_SETUP || state.finishing) return
        if (state.autoBackupEnabled && (!state.backupAccessReady || !accessGranted)) {
            _uiState.update { it.copy(step = OnboardingStep.PERMISSIONS, backupAccessReady = false) }
        } else if (!state.autoBackupEnabled || state.backupFolders.isNotEmpty()) {
            finishSetup(enableBackup = state.autoBackupEnabled)
        }
    }

    fun skipBackup() {
        if (_uiState.value.step == OnboardingStep.PERMISSIONS) finishSetup(enableBackup = false)
    }

    fun onPermissionsResolved() {
        val state = _uiState.value
        if (state.step == OnboardingStep.PERMISSIONS && !state.finishing && state.autoBackupEnabled) {
            _uiState.update { it.copy(step = OnboardingStep.BACKUP_SETUP, backupAccessReady = true) }
        }
    }

    private fun finishSetup(enableBackup: Boolean) {
        val state = _uiState.value
        if (state.finishing) return
        val chatId = state.selectedChatId ?: return
        _uiState.update { it.copy(finishing = true, working = true, autoBackupEnabled = enableBackup) }
        viewModelScope.launch {
            val result = request {
                if (enableBackup) channelRepository.setBackupFolders(chatId, state.backupFolders)
                // Register workers before publishing onboardingComplete, which starts the first sync.
                val prefs = settingsRepository.preferences.first()
                val wifiOnly = if (enableBackup) state.wifiOnly else prefs.backupWifiOnly
                maintenanceScheduler.scheduleAll(
                    backupEnabled = enableBackup && prefs.backupIntervalHours > 0,
                    backupIntervalHours = prefs.backupIntervalHours,
                    wifiOnly = wifiOnly,
                    chargingOnly = prefs.backupChargingOnly,
                    instantBackup = enableBackup && prefs.instantBackupEnabled,
                    updateChecks = prefs.updateCheckEnabled
                )
                settingsRepository.update {
                    it.copy(
                        onboardingComplete = true,
                        quickGuideSeen = true,
                        autoBackupEnabled = enableBackup,
                        backupWifiOnly = wifiOnly,
                        deleteAfterUpload = !enableBackup && it.deleteAfterUpload
                    )
                }
                AppResult.Success(Unit)
            }
            _uiState.update {
                it.copy(
                    step = if (result.isSuccess) OnboardingStep.DONE else OnboardingStep.CHANNEL_SELECT,
                    error = result.errorOrNull()?.toUiText(),
                    finishing = false,
                    working = false
                )
            }
        }
    }

    private fun runAction(
        waitForTransition: Boolean = true,
        block: suspend () -> AppResult<Unit>
    ) {
        val initial = _uiState.value
        if (initial.working) return
        val attempt = ++authAttempt
        fun pending(state: OnboardingUiState) = attempt == authAttempt && state.working &&
            state.step == initial.step && state.qrMode == initial.qrMode
        _uiState.update { it.copy(working = true, error = null) }
        viewModelScope.launch {
            val response = request(LOGIN_TIMEOUT) {
                val result = block()
                if (result.isSuccess && waitForTransition) {
                    uiState.first { !pending(it) }
                }
                result
            }
            _uiState.update {
                if (!pending(it)) return@update it
                val error = when (val failure = response.errorOrNull()) {
                    is AppError.Timeout, AppError.NetworkUnavailable -> UiText.Plain(
                        "Telegram не отвечает. Проверьте подключение к интернету и настройки прокси."
                    )
                    else -> failure?.toUiText()
                }
                it.copy(working = false, error = error)
            }
        }
    }

    private suspend fun <T> request(
        timeout: Duration = REQUEST_TIMEOUT,
        block: suspend () -> AppResult<T>
    ): AppResult<T> = try {
        withTimeoutOrNull(timeout) { block() } ?: AppResult.Failure(AppError.Timeout())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        AppResult.Failure(AppError.Unknown())
    }

    private companion object {
        val LOGIN_TIMEOUT = 20.seconds
        val REQUEST_TIMEOUT = 90.seconds
        const val COUNTRY_LOAD_TIMEOUT_MS = 8_000L
        const val DEFAULT_DRIVE_LABEL = ""
    }
}
