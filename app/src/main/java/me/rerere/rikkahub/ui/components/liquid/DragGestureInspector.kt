package me.rerere.rikkahub.ui.components.liquid

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.util.fastFirstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(false, PointerEventPass.Initial)

        val down = awaitFirstDown(false)
        val drag = initialDown

        onDragStart(down)
        onDrag(drag, Offset.Zero)
        val upEvent =
            drag(
                pointerId = drag.id,
                onDrag = { onDrag(it, it.positionChange()) }
            )
        if (upEvent == null) {
            onDragCancel()
        } else {
            onDragEnd(upEvent)
        }
    }
}

suspend fun PointerInputScope.claimDragGestures(
    onStart: (down: PointerInputChange) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onDrag: (dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onStart(down)

        val pointer = down.id
        var total = Offset.Zero
        var claimed = false
        var finished = false
        var cancelled = false
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        var budget = longPressTimeout
        var lastUptime = down.uptimeMillis
        var longPressed = false
        while (true) {
            val event = if (onLongPress == null || claimed || longPressed) {
                awaitPointerEvent()
            } else {
                withTimeoutOrNull(budget) { awaitPointerEvent() }
            }
            if (event == null) {
                longPressed = true
                total = Offset.Zero
                onLongPress?.invoke()
                continue
            }
            val change = event.changes.fastFirstOrNull { it.id == pointer }
            if (change == null) {
                cancelled = true
                break
            }
            if (change.changedToUpIgnoreConsumed()) {
                finished = true
                break
            }
            if (change.isConsumed) {
                cancelled = true
                break
            }
            val delta = change.positionChange()
            total += delta
            if (!claimed) {
                if (onLongPress != null && !longPressed) {
                    val elapsed = change.uptimeMillis - lastUptime
                    if (elapsed > 0L) {
                        budget -= elapsed
                        lastUptime = change.uptimeMillis
                    }
                    if (budget <= 0L) {
                        longPressed = true
                        total = Offset.Zero
                        onLongPress.invoke()
                        change.consume()
                        continue
                    }
                }
                if (total.getDistance() <= viewConfiguration.touchSlop) {
                    if (longPressed) change.consume()
                    continue
                }
                claimed = true
            }
            change.consume()
            onDrag(delta)
        }
        if (finished) onEnd() else onCancel()
    }
}

suspend fun PointerInputScope.claimHorizontalDragGestures(
    onStart: (down: PointerInputChange) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onDrag: (dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onStart(down)

        var pointer = down.id
        var total = Offset.Zero
        var claimed = false
        var finished = false
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.fastFirstOrNull { it.id == pointer }
            if (change == null) {
                cancelled = true
                break
            }
            if (change.changedToUpIgnoreConsumed()) {
                finished = true
                break
            }
            if (change.isConsumed) {
                cancelled = true
                break
            }
            val delta = change.positionChange()
            total += delta
            if (!claimed) {
                if (total.getDistance() <= viewConfiguration.touchSlop) continue
                if (abs(total.x) <= abs(total.y)) {
                    cancelled = true
                    break
                }
                claimed = true
            }
            change.consume()
            onDrag(delta)
        }
        if (finished) onEnd() else onCancel()
    }
}

suspend fun PointerInputScope.claimVerticalDragGestures(
    canDrag: (deltaY: Float) -> Boolean = { true },
    onStart: (down: PointerInputChange) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onDrag: (dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onStart(down)

        val pointer = down.id
        var total = Offset.Zero
        var claimed = false
        var finished = false
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.fastFirstOrNull { it.id == pointer }
            if (change == null) {
                cancelled = true
                break
            }
            if (change.changedToUpIgnoreConsumed()) {
                finished = true
                break
            }
            if (change.isConsumed) {
                cancelled = true
                break
            }
            val delta = change.positionChange()
            total += delta
            if (!claimed) {
                if (total.getDistance() <= viewConfiguration.touchSlop) continue
                if (abs(total.y) <= abs(total.x) || !canDrag(total.y)) {
                    cancelled = true
                    break
                }
                claimed = true
            }
            change.consume()
            onDrag(delta)
        }
        if (finished) onEnd() else onCancel()
    }
}

private suspend inline fun AwaitPointerEventScope.drag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) {
        return null
    }
    var pointer = pointerId
    while (true) {
        val change = awaitDragOrUp(pointer) ?: return null
        if (change.isConsumed) {
            return null
        }
        if (change.changedToUpIgnoreConsumed()) {
            return change
        }
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitDragOrUp(
    pointerId: PointerId
): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed }
            if (otherDown == null) {
                return dragEvent
            } else {
                pointer = otherDown.id
            }
        } else {
            val hasDragged = dragEvent.previousPosition != dragEvent.position
            if (hasDragged) {
                return dragEvent
            }
        }
    }
}
