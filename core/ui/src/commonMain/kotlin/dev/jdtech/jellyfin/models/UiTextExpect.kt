package dev.jdtech.jellyfin.models

import androidx.compose.runtime.Composable

/** Resolves this [UiText] into a [String] within a Composable scope. */
@Composable expect fun UiText.asString(): String
