package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Stepped Material 3 slider track that hides the stray tick dot drawn at the start edge when the
 * slider thumb rests at step `0` (`coercedValueAsFraction == 0f`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SteppedSliderTrack(
    sliderState: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SliderColors = SliderDefaults.colors(),
) {
    val layoutDirection = LocalLayoutDirection.current
    SliderDefaults.Track(
        sliderState = sliderState,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        drawTick = { offset, color ->
            val isAtStartEdge =
                if (layoutDirection == LayoutDirection.Rtl) {
                    offset.x >= size.width - size.height
                } else {
                    offset.x <= size.height
                }
            val isSelectedStartTick = sliderState.coercedValueAsFraction == 0f && isAtStartEdge
            if (!isSelectedStartTick) {
                drawCircle(
                    color = color,
                    radius = SliderDefaults.TickSize.toPx() / 2f,
                    center = offset,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(showBackground = true)
@Composable
private fun SteppedSliderTrackStartStepPreview() {
    MaterialTheme {
        val state = remember { SliderState(value = 0f, steps = 3, trackRange = 0f..4f) }
        Slider(
            state = state,
            onValueChange = {},
            track = { SteppedSliderTrack(sliderState = it) },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(showBackground = true)
@Composable
private fun SteppedSliderTrackMiddleStepPreview() {
    MaterialTheme {
        val state = remember { SliderState(value = 2f, steps = 3, trackRange = 0f..4f) }
        Slider(
            state = state,
            onValueChange = {},
            track = { SteppedSliderTrack(sliderState = it) },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
