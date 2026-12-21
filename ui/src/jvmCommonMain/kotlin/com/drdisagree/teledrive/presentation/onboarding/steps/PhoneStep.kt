// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_include_country_code_like
import com.drdisagree.teledrive.resources.onboarding_number
import com.drdisagree.teledrive.resources.onboarding_phone_number
import com.drdisagree.teledrive.resources.onboarding_phone_number_telegram_account
import com.drdisagree.teledrive.resources.onboarding_qr_sign_in
import com.drdisagree.teledrive.resources.onboarding_send_code
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.onboarding.CountryLoadState
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.BlockedNetworkCard
import com.drdisagree.teledrive.presentation.onboarding.components.CountryField
import com.drdisagree.teledrive.presentation.onboarding.components.CountryPickerSheet
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingField
import com.drdisagree.teledrive.presentation.onboarding.components.ErrorAndAction
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2

@Composable
internal fun PhoneStep(
    working: Boolean,
    error: UiText?,
    registrationRequired: Boolean,
    countries: List<Country>,
    selectedCountry: Country?,
    countryLoadState: CountryLoadState,
    onLoadCountries: () -> Unit,
    onSelectCountry: (Country) -> Unit,
    onUseQrCode: () -> Unit,
    onOpenProxy: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var national by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }
    var typedBeforeCountries by rememberSaveable { mutableStateOf(false) }
    val manual = countryLoadState == CountryLoadState.FAILED || typedBeforeCountries
    val callingCode = if (manual) "" else selectedCountry?.callingCode.orEmpty()
    val canSubmit = national.isNotBlank() && !registrationRequired
    val submit = { onSubmit("+$callingCode$national") }

    // The old QR client may still be closing when this form becomes visible.
    LaunchedEffect(working) {
        if (!working && countries.isEmpty()) onLoadCountries()
    }

    OnboardingPage(
        icon = Icons.Filled.PhoneAndroid,
        title = stringResource(Res.string.onboarding_number),
        description = stringResource(Res.string.onboarding_phone_number_telegram_account)
    ) {
        if (!manual) {
            CountryField(
                country = selectedCountry,
                loading = countryLoadState == CountryLoadState.LOADING,
                enabled = !working && countries.isNotEmpty(),
                onClick = { picking = true }
            )
            Spacer(Modifier.height(12.dp))
        }
        OnboardingField(
            value = national,
            onChange = { entry ->
                national = entry.filter(Char::isDigit)
                if (national.isEmpty()) {
                    typedBeforeCountries = false
                } else if (countryLoadState == CountryLoadState.LOADING || entry.trimStart().startsWith("+")) {
                    typedBeforeCountries = true
                }
            },
            label = stringResource(Res.string.onboarding_phone_number),
            supportingText = if (manual) {
                stringResource(Res.string.onboarding_include_country_code_like)
            } else {
                null
            },
            keyboardType = KeyboardType.Phone,
            enabled = !working,
            prefix = "+$callingCode",
            onSubmit = { if (!working && canSubmit) submit() }
        )
        ErrorAndAction(
            working = working,
            error = error,
            actionLabel = stringResource(Res.string.onboarding_send_code),
            enabled = canSubmit,
            onAction = submit
        )
        TextButton(
            onClick = onUseQrCode,
            enabled = !working,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = Icons.Filled.QrCode2,
                contentDescription = null,
                modifier = Modifier.size(QR_BUTTON_ICON)
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.onboarding_qr_sign_in))
        }
        Spacer(Modifier.height(12.dp))
        BlockedNetworkCard(onOpenProxy = onOpenProxy)
    }

    if (picking) {
        CountryPickerSheet(
            countries = countries,
            onDismiss = { picking = false },
            onSelect = { country ->
                onSelectCountry(country)
                picking = false
            }
        )
    }
}

private val QR_BUTTON_ICON = 18.dp
