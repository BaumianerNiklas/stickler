package me.baumian.stickler.design

import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

// Keep the caller's value authoritative for undo, playback and trimmed ranges.
@Composable
internal fun ControlledSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    state.value = value
    Slider(state, onValueChange, modifier, onValueChangeFinished = onValueChangeFinished)
}

@Composable
internal fun ControlledRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val state = remember(valueRange) {
        RangeSliderState(value.start, value.endInclusive, trackRange = valueRange)
    }
    state.startValue = value.start
    state.endValue = value.endInclusive
    RangeSlider(state, onValueChange, modifier, onValueChangeFinished = onValueChangeFinished)
}
