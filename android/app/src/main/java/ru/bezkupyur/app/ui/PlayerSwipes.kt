package ru.bezkupyur.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal enum class SwipeDirection { LEFT, RIGHT, UP, DOWN }

/** Locks the axis once touch slop has been crossed; a diagonal cannot fire twice. */
internal class PlayerSwipeGesture(private val threshold: Float) {
    var x = 0f
        private set
    var y = 0f
        private set
    var horizontal: Boolean? = null
        private set

    fun drag(dx: Float, dy: Float) {
        if (horizontal == null) horizontal = abs(dx) >= abs(dy)
        if (horizontal == true) x += dx else y += dy
    }

    fun finish(): SwipeDirection? = when {
        x <= -threshold -> SwipeDirection.LEFT
        x >= threshold -> SwipeDirection.RIGHT
        y <= -threshold -> SwipeDirection.UP
        y >= threshold -> SwipeDirection.DOWN
        else -> null
    }
}

/** Attach only to gesture surfaces, never to a parent of the scrubber or chips. */
internal fun Modifier.playerSwipes(
    key: Any,
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
    onHorizontalOffset: ((Float) -> Unit)? = null,
    onVerticalDrag: ((Float) -> Unit)? = null,
    onVerticalDragEnd: (() -> Unit)? = null,
    hapticFeedback: Boolean = true
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val actions by rememberUpdatedState(mapOf(
        SwipeDirection.LEFT to onLeft, SwipeDirection.RIGHT to onRight,
        SwipeDirection.UP to onUp, SwipeDirection.DOWN to onDown
    ))
    val offsetChanged by rememberUpdatedState(onHorizontalOffset)
    val verticalDrag by rememberUpdatedState(onVerticalDrag)
    val verticalDragEnd by rememberUpdatedState(onVerticalDragEnd)
    val verticalEnabled = onUp != null || onDown != null || onVerticalDrag != null
    val enabled = actions.values.any { it != null } || onVerticalDrag != null
    var x by remember(key) { mutableFloatStateOf(0f) }
    var y by remember(key) { mutableFloatStateOf(0f) }
    val animatedX by animateFloatAsState(x, tween(90), label = "swipe-x")
    val animatedY by animateFloatAsState(y, tween(90), label = "swipe-y")
    graphicsLayer { translationX = animatedX; translationY = animatedY }
        .pointerInput(key, verticalEnabled, enabled) {
            if (!enabled) return@pointerInput
            val threshold = 56.dp.toPx()
            var gesture = PlayerSwipeGesture(threshold)
            val start: (androidx.compose.ui.geometry.Offset) -> Unit = {
                gesture = PlayerSwipeGesture(threshold); x = 0f; y = 0f; offsetChanged?.invoke(0f)
            }
            val cancel: () -> Unit = {
                val wasVertical = gesture.horizontal == false
                x = 0f; y = 0f; offsetChanged?.invoke(0f)
                if (wasVertical && verticalDrag != null) verticalDragEnd?.invoke()
            }
            val finish: () -> Unit = {
                val wasVertical = gesture.horizontal == false
                val action = actions[gesture.finish()]
                x = 0f; y = 0f; offsetChanged?.invoke(0f)
                if (wasVertical && verticalDrag != null) {
                    verticalDragEnd?.invoke()
                } else if (action != null) {
                    if (hapticFeedback) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    action()
                }
            }
            val drag: (Float, Float) -> Unit = { dx, dy ->
                gesture.drag(dx, dy)
                // Unsupported directions stay still and never produce haptics.
                val nextX = if (actions[if (gesture.x < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT] != null)
                    gesture.x.coerceIn(-threshold * 2, threshold * 2) else 0f
                x = nextX
                offsetChanged?.invoke(nextX)
                if (gesture.horizontal == false && verticalDrag != null) {
                    verticalDrag?.invoke(dy)
                    y = 0f
                } else {
                    y = if (actions[if (gesture.y < 0) SwipeDirection.UP else SwipeDirection.DOWN] != null)
                        gesture.y.coerceIn(-threshold * 2, threshold * 2) else 0f
                }
            }
            if (verticalEnabled) {
                detectDragGestures(onDragStart = start, onDragCancel = cancel, onDragEnd = finish) { change, amount ->
                    change.consume()
                    drag(amount.x, amount.y)
                }
            } else {
                // Rows must yield vertical gestures to LazyColumn.
                detectHorizontalDragGestures(onDragStart = start, onDragCancel = cancel, onDragEnd = finish) { change, amount ->
                    change.consume()
                    drag(amount, 0f)
                }
            }
        }
}
