package dev.jdtech.jellyfin.presentation.account.security

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Full-screen two-step dialog for creating or changing a 4-digit account PIN. */
@Composable
fun PinSetupDialog(
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
            ),
    ) {
        ConfigureFullscreenDialogWindow(
            isLightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f,
        )
        PinSetupContent(
            onDismiss = onDismiss,
            onPinConfirmed = onPinConfirmed,
        )
    }
}

@Composable
private fun PinSetupContent(
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit,
    initialMismatch: Boolean = false,
) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var currentInput by remember { mutableStateOf("") }
    var hasMismatch by remember { mutableStateOf(initialMismatch) }
    var mismatchTrigger by remember { mutableIntStateOf(0) }

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(mismatchTrigger) {
        if (mismatchTrigger > 0) {
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    LaunchedEffect(currentInput) {
        if (currentInput.length == 4) {
            delay(160L)
            val expected = firstPin
            if (expected == null) {
                firstPin = currentInput
                currentInput = ""
            } else if (expected == currentInput) {
                onPinConfirmed(currentInput)
            } else {
                firstPin = null
                currentInput = ""
                hasMismatch = true
                mismatchTrigger++
            }
        }
    }

    val isConfirmStep = firstPin != null

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text =
                        stringResource(
                            if (isConfirmStep) CoreR.string.confirm_new_pin
                            else CoreR.string.enter_new_pin,
                        ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(24.dp))

                PinDotsRow(
                    length = 4,
                    filledCount = currentInput.length,
                    isError = hasMismatch,
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (hasMismatch) stringResource(CoreR.string.pin_mismatch_error) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.height(20.dp),
                )

                Spacer(modifier = Modifier.height(20.dp))

                NumericPinKeypad(
                    enabled = currentInput.length < 4,
                    showBiometricButton = false,
                    canBackspace = currentInput.isNotEmpty() && currentInput.length < 4,
                    onDigitPressed = { digit ->
                        if (currentInput.length >= 4) return@NumericPinKeypad
                        hasMismatch = false
                        currentInput += digit.toString()
                    },
                    onBackspace = {
                        if (currentInput.isNotEmpty() && currentInput.length < 4) {
                            currentInput = currentInput.dropLast(1)
                        }
                    },
                    onBiometricClick = {},
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).zIndex(1f),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_x),
                    contentDescription = stringResource(CoreR.string.cancel),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PinSetupContentPreview() {
    FindroidTheme(darkTheme = true) {
        PinSetupContent(onDismiss = {}, onPinConfirmed = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun PinSetupContentMismatchPreview() {
    FindroidTheme(darkTheme = true) {
        PinSetupContent(onDismiss = {}, onPinConfirmed = {}, initialMismatch = true)
    }
}
