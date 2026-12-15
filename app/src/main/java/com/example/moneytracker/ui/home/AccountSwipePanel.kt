package com.example.moneytracker.ui.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.moneytracker.ui.theme.AppColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Direct sheet translation, independent of Material3 sheet gestures. */
@Composable
internal fun AccountSwipePanel(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(onDismiss)
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var sheetHeight by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    var entered by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }
    val speedThreshold = with(density) { 900.dp.toPx() }
    val minTravel = with(density) { 12.dp.toPx() }
    val maxThreshold = with(density) { 120.dp.toPx() }
    val bottomExtra = with(density) { 24.dp.toPx() }

    fun stopMotion() {
        if (!closing) motion?.cancel()
    }
    fun moveBy(delta: Float): Float {
        if (closing || !entered || sheetHeight <= 0) return 0f
        val old = offset
        offset = (old + delta).coerceIn(0f, sheetHeight.toFloat())
        return offset - old
    }
    fun closePanel() {
        if (closing) return
        motion?.cancel()
        closing = true
        motion = scope.launch {
            animate(offset, sheetHeight.toFloat() + bottomExtra, animationSpec = tween(240)) { value, _ ->
                offset = value
            }
            latestDismiss()
        }
    }
    fun settle(velocity: Float) {
        if (closing || !entered) return
        val threshold = minOf(sheetHeight * 0.25f, maxThreshold)
        if (offset > 0f && (offset >= threshold || (offset >= minTravel && velocity > speedThreshold))) {
            closePanel()
        } else {
            motion?.cancel()
            motion = scope.launch {
                animate(offset, 0f, animationSpec = tween(180)) { value, _ -> offset = value }
            }
        }
    }
    val currentMove by rememberUpdatedState<(Float) -> Float> { delta -> moveBy(delta) }
    val currentStop by rememberUpdatedState<() -> Unit> { stopMotion() }
    val currentSettle by rememberUpdatedState<(Float) -> Unit> { velocity -> settle(velocity) }
    val nested = remember(scroll) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || closing) return Offset.Zero
                // Content scrolls normally until its top is reached. A downward
                // gesture at the top instead moves the entire sheet.
                if (offset > 0f || (available.y > 0f && !scroll.canScrollBackward)) {
                    currentStop()
                    return Offset(0f, currentMove(available.y))
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || closing || available.y <= 0f) return Offset.Zero
                currentStop()
                return Offset(0f, currentMove(available.y))
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset > 0f && !closing) {
                    currentSettle(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (offset > 0f && !closing) {
                    currentSettle(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }
    val dragState = rememberDraggableState { delta -> currentMove(delta) }
    LaunchedEffect(sheetHeight) {
        if (sheetHeight > 0 && !entered) {
            offset = sheetHeight.toFloat()
            entered = true
            motion = scope.launch {
                animate(offset, 0f, animationSpec = tween(240)) { value, _ -> offset = value }
            }
        }
    }
    Dialog(
        onDismissRequest = { closePanel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val availableHeight = maxHeight
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Tutup menu akun",
                    onClick = { closePanel() },
                ),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = availableHeight)
                    .onSizeChanged { sheetHeight = it.height }
                    .graphicsLayer { translationY = if (entered) offset else size.height }
                    .nestedScroll(nested)
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        enabled = !closing,
                        onDragStarted = { currentStop() },
                        onDragStopped = { velocity -> currentSettle(velocity) },
                    ),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = AppColors.OffWhite,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(72.dp)
                            .height(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = "Tutup menu akun",
                                onClick = { closePanel() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.width(32.dp).height(4.dp)
                                .background(AppColors.DarkNavy, RoundedCornerShape(50)),
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll),
                    ) { content() }
                }
            }
        }
    }
}