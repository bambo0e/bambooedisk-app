// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.CodeDeliveryChannel
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramCredentials
import com.drdisagree.teledrive.core.transfer.MaintenanceScheduler
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeAuth()
    private val settings = FakeSettings()
    private val scheduler = FakeScheduler()
    private val channels = FakeChannels()
    private val identity = TelegramCredentials(1, "0".repeat(32))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(android: Boolean = true) = OnboardingViewModel(
        telegramAuthRepository = auth,
        settingsRepository = settings,
        maintenanceScheduler = scheduler,
        channelRepository = channels,
        platformCapabilities = object : PlatformCapabilities by unused() {
            override val supportsAutoBackup = true
            override val requiresPermissions = android
            override val supportsBackupConditions = android
        }
    )

    @Test
    fun `dismissing the guide survives restart without signing in or enabling backup`() = runTest(dispatcher) {
        val initial = settings.preferences.value
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showQuickGuide)
        vm.dismissQuickGuide()
        vm.dismissQuickGuide()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showQuickGuide)
        assertEquals(initial.copy(quickGuideSeen = true), settings.preferences.value)
        val reopened = viewModel()
        advanceUntilIdle()
        assertFalse(reopened.uiState.value.showQuickGuide)
        assertEquals(OnboardingStep.WELCOME, reopened.uiState.value.step)
        assertEquals(0, auth.configurations)
        assertEquals(0, channels.refreshCalls)
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun `guide never covers a resumed sign-in`() = runTest(dispatcher) {
        auth.authState.value = TelegramAuthState.WaitingForPassword("hint")
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(OnboardingStep.PASSWORD, vm.uiState.value.step)
        assertFalse(vm.uiState.value.showQuickGuide)
    }

    @Test
    fun `guide write failure cannot prevent phone sign-in`() = runTest(dispatcher) {
        settings.failWrites = true
        val vm = viewModel()
        advanceUntilIdle()
        vm.dismissQuickGuide()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showQuickGuide)
        vm.start(useQr = false, identity = identity)
        advanceUntilIdle()
        assertEquals(OnboardingStep.PHONE, vm.uiState.value.step)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `preview does not configure Telegram or access channels`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.start(useQr = true, identity = null)
        advanceUntilIdle()

        assertEquals(OnboardingStep.WELCOME, vm.uiState.value.step)
        assertFalse(vm.uiState.value.working)
        assertNotNull(vm.uiState.value.error)
        assertEquals(0, auth.configurations)
        assertEquals(0, auth.qrRequests)
        assertEquals(0, channels.refreshCalls)
        assertEquals(0, channels.createCalls)
    }

    @Test
    fun `QR uses build credentials once even with two taps and delayed initialization`() = runTest(dispatcher) {
        val vm = viewModel()
        auth.deferPhone = true
        vm.start(useQr = true, identity = identity)
        vm.start(useQr = false, identity = identity)
        runCurrent()
        assertTrue(vm.uiState.value.working)
        assertEquals(0, auth.qrRequests)
        auth.authState.value = TelegramAuthState.WaitingForPhoneNumber
        advanceUntilIdle()
        vm.startQrLogin()
        advanceUntilIdle()

        assertEquals(identity, auth.identity)
        assertEquals(1, auth.configurations)
        assertEquals(1, auth.qrRequests)
        assertEquals(OnboardingStep.PHONE, vm.uiState.value.step)
        assertTrue(vm.uiState.value.qrMode)
        assertEquals("tg://test", vm.uiState.value.qrLink)
        assertFalse(vm.uiState.value.working)

        auth.authState.value = TelegramAuthState.WaitingForPassword("hint")
        advanceUntilIdle()
        assertEquals(OnboardingStep.PASSWORD, vm.uiState.value.step)
        assertNull(vm.uiState.value.qrLink)
        auth.authState.value = TelegramAuthState.Ready
        advanceUntilIdle()
        assertEquals(1, channels.refreshCalls)
    }

    @Test
    fun `a stalled initialization can be retried`() = runTest(dispatcher) {
        val vm = viewModel()
        auth.deferPhone = true
        vm.start(useQr = false, identity = identity)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.working)
        assertNotNull(vm.uiState.value.error)

        auth.deferPhone = false
        vm.start(useQr = false, identity = identity)
        advanceUntilIdle()
        assertEquals(OnboardingStep.PHONE, vm.uiState.value.step)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `phone entry skips QR and a resent code with unchanged state unlocks the form`() = runTest(dispatcher) {
        auth.authState.value = TelegramAuthState.WaitingForPhoneNumber
        val vm = viewModel()
        vm.start(useQr = false, identity = identity)
        advanceUntilIdle()
        assertEquals(OnboardingStep.PHONE, vm.uiState.value.step)
        assertFalse(vm.uiState.value.qrMode)
        assertEquals(0, auth.qrRequests)
        assertEquals(identity, auth.identity)

        vm.submitPhone(" +123 ")
        vm.submitPhone("+456")
        advanceUntilIdle()
        assertEquals(OnboardingStep.CODE, vm.uiState.value.step)
        assertEquals("+123", vm.uiState.value.codePhoneNumber)
        assertEquals(listOf("+123"), auth.phones)
        vm.resendCode()
        advanceUntilIdle()
        assertEquals(1, auth.resends)
        assertFalse(vm.uiState.value.working)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `switching to phone ignores stale QR errors and waits for a new client`() = runTest(dispatcher) {
        val vm = viewModel()
        val pending = CompletableDeferred<AppResult<Unit>>()
        auth.pendingQr = pending
        vm.start(useQr = true, identity = identity)
        runCurrent()
        assertTrue(vm.uiState.value.qrMode)
        vm.cancelQrLogin()
        vm.cancelQrLogin()
        runCurrent()
        auth.authState.value = TelegramAuthState.WaitingForQrScan("tg://old")
        runCurrent()
        vm.submitPhone("+123")
        assertTrue(auth.phones.isEmpty())
        assertEquals(1, auth.restarts)
        assertTrue(vm.uiState.value.working)
        assertFalse(vm.uiState.value.qrMode)
        auth.authState.value = TelegramAuthState.WaitingForPhoneNumber
        pending.complete(AppResult.Failure(AppError.NetworkUnavailable))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.working)
        assertNull(vm.uiState.value.qrLink)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `a failed refresh can be retried but cannot create another drive`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Failure(AppError.TelegramError(408, "timeout"))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        vm.createDrive()
        assertEquals(OnboardingStep.CHANNEL_SELECT, vm.uiState.value.step)
        assertNotNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.working)

        channels.refreshResult = AppResult.Success(listOf(drive(7)))
        vm.retryDriveSetup()
        vm.retryDriveSetup()
        advanceUntilIdle()
        assertEquals(0, channels.createCalls)
        assertEquals(2, channels.refreshCalls)
        assertEquals(listOf(7L), channels.opened)
        assertEquals(OnboardingStep.BACKUP_SETUP, vm.uiState.value.step)
    }

    @Test
    fun `an empty account waits for explicit creation and opens the new drive once`() = runTest(dispatcher) {
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(0, channels.createCalls)
        assertTrue(channels.opened.isEmpty())
        assertFalse(vm.uiState.value.working)

        vm.createDrive()
        vm.createDrive()
        advanceUntilIdle()
        vm.confirmChannel()
        advanceUntilIdle()
        assertEquals(1, channels.createCalls)
        assertEquals(1, channels.refreshCalls)
        assertEquals(listOf(11L), channels.opened)
        assertTrue(vm.uiState.value.channelCreated)
        assertEquals(OnboardingStep.BACKUP_SETUP, vm.uiState.value.step)
        assertFalse(vm.uiState.value.autoBackupEnabled)
        assertFalse(settings.preferences.value.onboardingComplete)
    }

    @Test
    fun `a failed open retries the existing channel without recreating it`() = runTest(dispatcher) {
        auth.authState.value = TelegramAuthState.Ready
        channels.openResult = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        advanceUntilIdle()
        vm.createDrive()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.error)
        assertEquals(11L, vm.uiState.value.selectedChatId)
        vm.createDrive()
        channels.openResult = AppResult.Success(Unit)
        vm.confirmChannel()
        advanceUntilIdle()
        assertEquals(1, channels.createCalls)
        assertEquals(listOf(11L, 11L), channels.opened)
        assertEquals(OnboardingStep.BACKUP_SETUP, vm.uiState.value.step)
    }

    @Test
    fun `several drives require a choice and the selection is fixed while opening`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(1), drive(2).copy(isActive = true)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(2L, vm.uiState.value.selectedChatId)
        assertTrue(channels.opened.isEmpty())
        vm.selectChannel(1)
        vm.confirmChannel()
        vm.selectChannel(2)
        vm.confirmChannel()
        advanceUntilIdle()
        assertEquals(1L, vm.uiState.value.selectedChatId)
        assertEquals(listOf(1L), channels.opened)
        assertEquals(0, channels.createCalls)
    }

    @Test
    fun `opening without backup never requests media access or selects folders`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(5)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(listOf(5L), channels.opened)
        assertFalse(vm.uiState.value.autoBackupEnabled)
        vm.chooseBackup()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertTrue(settings.preferences.value.onboardingComplete)
        assertFalse(settings.preferences.value.autoBackupEnabled)
        assertTrue(channels.folders.isEmpty())
        assertEquals(listOf(false), scheduler.scheduled)
    }

    @Test
    fun `skipping permission wins over a late result`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(5)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        vm.setAutoBackup(true)
        vm.chooseBackup()
        assertEquals(OnboardingStep.PERMISSIONS, vm.uiState.value.step)
        vm.skipBackup()
        vm.onPermissionsResolved()
        advanceUntilIdle()
        vm.onPermissionsResolved()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertFalse(settings.preferences.value.autoBackupEnabled)
        assertTrue(channels.folders.isEmpty())
        assertEquals(listOf(false), scheduler.scheduled)
    }

    @Test
    fun `Android asks for access before choosing and saves only explicitly selected albums`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(5)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        vm.setAutoBackup(true)
        assertTrue(vm.uiState.value.backupFolders.isEmpty())
        vm.chooseBackup()
        assertEquals(OnboardingStep.PERMISSIONS, vm.uiState.value.step)
        vm.setBackupFolder("/DCIM", true)
        vm.onPermissionsResolved()
        vm.onPermissionsResolved()
        vm.chooseBackup()
        advanceUntilIdle()
        assertEquals(OnboardingStep.BACKUP_SETUP, vm.uiState.value.step)
        assertTrue(vm.uiState.value.backupFolders.isEmpty())
        assertFalse(settings.preferences.value.onboardingComplete)
        assertTrue(channels.folders.isEmpty())
        assertTrue(scheduler.scheduled.isEmpty())

        vm.setBackupFolder("/DCIM/Camera", true)
        vm.setBackupFolder("/DCIM/Screenshots", true)
        vm.setBackupFolder("/Pictures/Screenshots", true)
        vm.setBackupFolder("/Pictures/Screenshots", false)
        vm.setBackupFolder("/Movies/Screen recordings", true)
        vm.setBackupFolder("/Pictures/Holiday", true)
        vm.chooseBackup()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertTrue(settings.preferences.value.autoBackupEnabled)
        assertTrue(settings.preferences.value.backupWifiOnly)
        assertEquals(listOf(5L to setOf(
            "/DCIM/Camera", "/DCIM/Screenshots", "/Movies/Screen recordings", "/Pictures/Holiday"
        )), channels.folders)
        assertEquals(listOf(true), scheduler.scheduled)
        assertTrue(scheduler.wifi)
    }

    @Test
    fun `Windows can enable backup for an explicitly chosen folder without Android permissions`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(5)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel(android = false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.backupFolders.isEmpty())
        assertFalse(vm.uiState.value.wifiOnly)
        vm.setAutoBackup(true)
        vm.chooseBackup()
        assertEquals(OnboardingStep.BACKUP_SETUP, vm.uiState.value.step)
        val album = "D:/Photos/Family"
        vm.setBackupFolder(album, true)
        vm.chooseBackup()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertEquals(listOf(5L to setOf(album)), channels.folders)
        assertEquals(listOf(true), scheduler.scheduled)
        assertFalse(scheduler.wifi)
    }

    @Test
    fun `turning off backup discards the unsaved folder selection`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(5)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel(android = false)
        advanceUntilIdle()
        vm.setAutoBackup(true)
        vm.setBackupFolder("D:/Photos/Family", true)
        vm.setAutoBackup(false)
        vm.chooseBackup()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertFalse(settings.preferences.value.autoBackupEnabled)
        assertTrue(channels.folders.isEmpty())
        assertEquals(listOf(false), scheduler.scheduled)
    }

    @Test
    fun `a drive awaiting key recovery stays out of automated backup`() = runTest(dispatcher) {
        channels.refreshResult = AppResult.Success(listOf(drive(7).copy(ownKey = true)))
        auth.authState.value = TelegramAuthState.Ready
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(OnboardingStep.DONE, vm.uiState.value.step)
        assertFalse(settings.preferences.value.autoBackupEnabled)
        assertTrue(channels.folders.isEmpty())
        assertEquals(listOf(false), scheduler.scheduled)
    }

    @Test
    fun `timed out QR releases controls and phone waits for a new native client`() = runTest(dispatcher) {
        val vm = viewModel()
        val pending = CompletableDeferred<AppResult<Unit>>()
        auth.pendingQr = pending
        vm.start(useQr = true, identity = identity)
        advanceTimeBy(20_001)
        assertFalse(vm.uiState.value.working)
        assertNotNull(vm.uiState.value.error)
        vm.cancelQrLogin()
        runCurrent()
        assertEquals(1, auth.restarts)
        auth.authState.value = TelegramAuthState.WaitingForQrScan("tg://old")
        runCurrent()
        assertNull(vm.uiState.value.qrLink)
        vm.submitPhone("+123")
        assertTrue(auth.phones.isEmpty())
        auth.authState.value = TelegramAuthState.WaitingForPhoneNumber
        runCurrent()
        vm.submitPhone("+123")
        advanceUntilIdle()
        assertEquals(OnboardingStep.CODE, vm.uiState.value.step)
        assertEquals(listOf("+123"), auth.phones)
        pending.cancel()
    }

    @Test
    fun `QR retry reinitializes once and obtains a fresh link`() = runTest(dispatcher) {
        val vm = viewModel()
        auth.pendingQr = CompletableDeferred(AppResult.Failure(AppError.NetworkUnavailable))
        vm.start(useQr = true, identity = identity)
        runCurrent()
        assertNotNull(vm.uiState.value.error)
        auth.pendingQr = null
        vm.startQrLogin()
        vm.startQrLogin()
        runCurrent()
        assertEquals(1, auth.restarts)
        auth.authState.value = TelegramAuthState.WaitingForPhoneNumber
        advanceUntilIdle()
        assertEquals("tg://test", vm.uiState.value.qrLink)
        assertEquals(2, auth.qrRequests)
        assertNull(vm.uiState.value.error)
    }

    private class FakeAuth : TelegramAuthRepository by unused() {
        override val authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initializing)
        var identity: TelegramCredentials? = null
        var configurations = 0
        var qrRequests = 0
        var restarts = 0
        var resends = 0
        val phones = mutableListOf<String>()
        var deferPhone = false
        var pendingQr: CompletableDeferred<AppResult<Unit>>? = null

        override suspend fun configure(credentials: TelegramCredentials): AppResult<Unit> {
            configurations++
            identity = credentials
            if (!deferPhone) authState.value = TelegramAuthState.WaitingForPhoneNumber
            return AppResult.Success(Unit)
        }

        override suspend fun requestQrCodeAuthentication(): AppResult<Unit> {
            qrRequests++
            pendingQr?.let { return it.await() }
            authState.value = TelegramAuthState.WaitingForQrScan("tg://test")
            return AppResult.Success(Unit)
        }

        override suspend fun restartAuthentication(): AppResult<Unit> {
            restarts++
            authState.value = TelegramAuthState.Initializing
            return AppResult.Success(Unit)
        }

        override suspend fun submitPhoneNumber(phoneNumber: String): AppResult<Unit> {
            phones += phoneNumber
            authState.value = TelegramAuthState.WaitingForCode(
                phoneNumber, CodeDeliveryChannel.TELEGRAM_APP, 5, 0
            )
            return AppResult.Success(Unit)
        }

        override suspend fun resendCode(): AppResult<Unit> {
            resends++
            return AppResult.Success(Unit)
        }
    }

    private class FakeChannels : ChannelRepository by unused() {
        var refreshResult: AppResult<List<DriveChannel>> = AppResult.Success(emptyList())
        var openResult: AppResult<Unit> = AppResult.Success(Unit)
        var refreshCalls = 0
        var createCalls = 0
        val opened = mutableListOf<Long>()
        val folders = mutableListOf<Pair<Long, Set<String>>>()

        override suspend fun refresh(): AppResult<List<DriveChannel>> {
            refreshCalls++
            return refreshResult
        }

        override suspend fun create(label: String): AppResult<DriveChannel> {
            createCalls++
            assertTrue(label.isEmpty())
            return AppResult.Success(drive(11))
        }

        override suspend fun switchTo(chatId: Long, index: Boolean): AppResult<Unit> {
            assertFalse(index)
            opened += chatId
            return openResult
        }

        override suspend fun setBackupFolders(chatId: Long, folders: Set<String>) {
            this.folders += chatId to folders
        }
    }

    private class FakeSettings : SettingsRepository by unused() {
        var failWrites = false
        override val preferences = MutableStateFlow(UserPreferences())
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            if (failWrites) error("Unavailable")
            preferences.value = transform(preferences.value)
        }
    }

    private class FakeScheduler : MaintenanceScheduler by unused() {
        val scheduled = mutableListOf<Boolean>()
        var wifi = false
        override fun scheduleAll(
            backupEnabled: Boolean,
            backupIntervalHours: Int,
            wifiOnly: Boolean,
            chargingOnly: Boolean,
            instantBackup: Boolean,
            updateChecks: Boolean
        ) {
            scheduled += backupEnabled
            wifi = wifiOnly
            assertEquals(backupEnabled, instantBackup)
            assertFalse(updateChecks)
        }
    }

    private companion object {
        fun drive(id: Long) = DriveChannel(
            chatId = id,
            title = "bambooedisk",
            fileCount = 0,
            remoteFileCount = 0,
            storedBytes = 0L,
            backupFolders = emptySet(),
            photoPath = null,
            isActive = false,
            isIndexed = false,
            lastOpenedAt = 0L
        )
    }
}
