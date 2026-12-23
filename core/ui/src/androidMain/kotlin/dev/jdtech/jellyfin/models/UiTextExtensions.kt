package dev.jdtech.jellyfin.models

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

/** Resolves this [UiText] into a [String] within a Composable scope on Android. */
@Composable
actual fun UiText.asString(): String {
    return when (this) {
        is UiText.DynamicString -> value
        is UiText.StringResource -> stringResource(resId, *args)
        is UiText.StringKey -> asString(LocalContext.current.resources)
    }
}
