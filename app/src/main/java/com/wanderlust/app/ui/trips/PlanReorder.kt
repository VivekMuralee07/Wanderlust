package com.wanderlust.app.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.wanderlust.app.domain.EventKind
import com.wanderlust.app.domain.ItineraryDay
import com.wanderlust.app.domain.TimelineEvent
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.domain.timeFmt
import java.time.LocalDate

/** Pure helper: moves the element at [from] to [to]. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to.coerceIn(0, size - 1), removeAt(from)) }

/**
 * A day's activities in edit mode: drag the handle to reorder, or use the calendar button to move one to
 * another day. Places keep their visit times and aren't listed here.
 */
@Composable
fun ReorderableDay(
    day: ItineraryDay,
    allDays: List<ItineraryDay>,
    onReorder: (List<Long>) -> Unit,
    onMove: (Long, LocalDate) -> Unit,
) {
    val acts = day.events.filter { it.kind == EventKind.ACTIVITY }
    val haptics = LocalHapticFeedback.current
    var order by remember(acts.map { it.refId }) { mutableStateOf(acts) }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Long, Int>() }

    if (acts.isEmpty()) {
        Text("No activities to arrange on this day", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column {
        order.forEach { e ->
            key(e.refId) {
                val isDragged = dragging == e.refId
                Row(
                    Modifier.fillMaxWidth()
                        .onSizeChanged { heights[e.refId] = it.height }
                        .graphicsLayer { translationY = if (isDragged) offset else 0f; scaleX = if (isDragged) 1.02f else 1f; scaleY = scaleX }
                        .zIndexIf(isDragged)
                        .then(if (isDragged) Modifier.shadow(8.dp, RoundedCornerShape(12.dp)) else Modifier)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDragged) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f))
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.DragIndicator, "Drag to reorder ${e.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp).size(24.dp).pointerInput(e.refId) {
                            detectDragGestures(
                                onDragStart = { dragging = e.refId; offset = 0f; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                                onDragEnd = { dragging = null; offset = 0f; onReorder(order.map { it.refId }) },
                                onDragCancel = { dragging = null; offset = 0f; order = acts },
                                onDrag = { change, amount ->
                                    change.consume()
                                    offset += amount.y
                                    val i = order.indexOfFirst { it.refId == e.refId }
                                    val next = order.getOrNull(i + 1)
                                    val prev = order.getOrNull(i - 1)
                                    if (next != null && offset > (heights[next.refId] ?: 120) / 2f) {
                                        offset -= heights[next.refId] ?: 120; order = order.moved(i, i + 1)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (prev != null && offset < -(heights[prev.refId] ?: 120) / 2f) {
                                        offset += heights[prev.refId] ?: 120; order = order.moved(i, i - 1)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                        })
                    Text(e.time?.format(timeFmt) ?: "", color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(46.dp), fontSize = 13.sp)
                    Text("${e.emoji}  ${e.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    MoveToDay(e, day.date, allDays, onMove)
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (order.any { it.time != null } && order.zipWithNext().any { (a, b) -> a.time != null && b.time != null && b.time < a.time })
            Text("Times stay as they are — edit an activity to change its time.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Modifier.zIndexIf(on: Boolean) = if (on) this.zIndex(1f) else this

@Composable
private fun MoveToDay(e: TimelineEvent, current: LocalDate, days: List<ItineraryDay>, onMove: (Long, LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.EventRepeat, "Move ${e.title} to another day", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(open, { open = false }) {
            Text("Move to…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            days.filter { it.date != current }.forEach { d ->
                DropdownMenuItem(text = { Text((if (d.index >= 1) "Day ${d.index} · " else "") + d.date.format(dayFmt)) }, onClick = { open = false; onMove(e.refId, d.date) })
            }
        }
    }
}
