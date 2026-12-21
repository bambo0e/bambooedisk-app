// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import com.drdisagree.teledrive.presentation.theme.BambooBlue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_step
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import com.drdisagree.teledrive.presentation.onboarding.steps.ChannelSelectStep
import com.drdisagree.teledrive.presentation.onboarding.steps.WelcomeStep
import com.drdisagree.teledrive.presentation.onboarding.steps.QrStep
import com.drdisagree.teledrive.presentation.onboarding.steps.PhoneStep
import com.drdisagree.teledrive.presentation.onboarding.steps.EmailAddressStep
import com.drdisagree.teledrive.presentation.onboarding.steps.EmailCodeStep
import com.drdisagree.teledrive.presentation.onboarding.steps.CodeStep
import com.drdisagree.teledrive.presentation.onboarding.steps.PasswordStep
import com.drdisagree.teledrive.presentation.onboarding.steps.PermissionsStep
import com.drdisagree.teledrive.presentation.onboarding.steps.BackupSetupStep
import com.drdisagree.teledrive.presentation.onboarding.components.StepHeader

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    onOpenProxy: () -> Unit,
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.step == OnboardingStep.DONE) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val welcome = state.step == OnboardingStep.WELCOME
    if (state.showQuickGuide) {
        QuickGuideDialog(onDismiss = viewModel::dismissQuickGuide)
    }
    Scaffold(containerColor = if (welcome) BambooBlue else MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize()) {
            StepHeader(state.step, Modifier.background(BambooBlue).padding(top = padding.calculateTopPadding()))
            OnboardingViewport(
                step = state.step,
                qrMode = state.qrMode,
                modifier = Modifier.weight(1f).padding(bottom = padding.calculateBottomPadding()).imePadding()
            ) {
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                AnimatedContent(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                    targetState = state.step,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val spec = tween<IntOffset>(
                            durationMillis = STEP_SLIDE_MS,
                            easing = EmphasizedEasing
                        )
                        slideInHorizontally(spec) { width ->
                            if (forward != rtl) width else -width
                        }.togetherWith(
                            slideOutHorizontally(spec) { width ->
                                if (forward != rtl) -width else width
                            }
                        ).using(SizeTransform(clip = true) { _, _ -> snap() })
                    },
                    label = stringResource(Res.string.onboarding_step)
                ) { step ->
                    when (step) {
                        OnboardingStep.WELCOME -> WelcomeStep(
                            state = state,
                            onQr = { viewModel.start(useQr = true) },
                            onPhone = { viewModel.start(useQr = false) },
                            onOpenProxy = onOpenProxy
                        )

                        OnboardingStep.EMAIL_ADDRESS -> EmailAddressStep(
                            working = state.working,
                            error = state.error,
                            onSubmit = viewModel::submitEmailAddress
                        )

                        OnboardingStep.EMAIL_CODE -> EmailCodeStep(
                            working = state.working,
                            error = state.error,
                            emailPattern = state.codePhoneNumber,
                            codeLength = state.codeLength,
                            onSubmit = viewModel::submitEmailCode
                        )

                        OnboardingStep.PHONE -> if (state.qrMode) {
                            QrStep(
                                working = state.working,
                                error = state.error,
                                link = state.qrLink,
                                onRetry = viewModel::startQrLogin,
                                onOpenProxy = onOpenProxy,
                                onCancel = viewModel::cancelQrLogin
                            )
                        } else PhoneStep(
                            countries = state.countries,
                            selectedCountry = state.selectedCountry,
                            countryLoadState = state.countryLoadState,
                            onLoadCountries = viewModel::loadCountries,
                            onSelectCountry = viewModel::selectCountry,
                            onUseQrCode = viewModel::startQrLogin,
                            onOpenProxy = onOpenProxy,
                            working = state.working,
                            error = state.error,
                            registrationRequired = state.registrationRequired,
                            onSubmit = viewModel::submitPhone
                        )

                        OnboardingStep.CODE -> CodeStep(
                            working = state.working,
                            error = state.error,
                            phoneNumber = state.codePhoneNumber,
                            channel = state.codeChannel,
                            codeLength = state.codeLength,
                            onSubmit = viewModel::submitCode,
                            onResend = viewModel::resendCode
                        )

                        OnboardingStep.PASSWORD -> PasswordStep(
                            working = state.working,
                            error = state.error,
                            hint = state.passwordHint,
                            onSubmit = viewModel::submitPassword
                        )

                        OnboardingStep.PERMISSIONS -> PermissionsStep(
                            working = state.working,
                            onResolved = viewModel::onPermissionsResolved,
                            onSkip = viewModel::skipBackup
                        )

                        OnboardingStep.CHANNEL_SELECT -> ChannelSelectStep(
                            channels = state.channels,
                            selectedChatId = state.selectedChatId,
                            justCreated = state.channelCreated,
                            working = state.working,
                            error = state.error,
                            onSelect = viewModel::selectChannel,
                            onRetry = viewModel::retryDriveSetup,
                            onCreate = viewModel::createDrive,
                            onContinue = viewModel::confirmChannel
                        )

                        OnboardingStep.BACKUP_SETUP -> BackupSetupStep(
                            state = state,
                            onFolder = viewModel::setBackupFolder,
                            onAutoBackup = viewModel::setAutoBackup,
                            onWifiOnly = viewModel::setWifiOnly,
                            onFinish = viewModel::chooseBackup,
                            finishing = state.finishing
                        )

                        OnboardingStep.DONE -> Unit
                    }
                }
            }
        }
    }
}

/** Keep wheel and touch scrolling across the window, with the form centred when it fits. */
@Composable
internal fun OnboardingViewport(
    step: OnboardingStep,
    qrMode: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    LaunchedEffect(step, qrMode) { scroll.scrollTo(0) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = if (step == OnboardingStep.WELCOME) 1020.dp else 540.dp)
                .fillMaxWidth()
        ) { content() }
    }
}

private val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val STEP_SLIDE_MS = 420
