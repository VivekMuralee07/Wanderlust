package com.wanderlust.app.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.ui.theme.glass

// ---------------------------------------------------------------------------- shared element (card → trip)

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** The trip's cover morphs between the Home/Trips card and the trip screen header. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedTripCover(tripId: Long): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val nav = LocalNavScope.current ?: return this
    return with(shared) { this@sharedTripCover.sharedBounds(rememberSharedContentState("trip-cover-$tripId"), nav) }
}

// ------------------------------------------------------------------------------------ swipe to delete

/**
 * Request a delete that can be undone: (key, label, action). The screen hides the item at once, shows a
 * snackbar with Undo, and only runs [action] if the user doesn't undo.
 */
typealias DeleteRequest = (key: String, label: String, action: suspend () -> Unit) -> Unit

val LocalDeleteRequest = staticCompositionLocalOf<DeleteRequest?> { null }

/** Swipe a row to the left to delete it (with undo, via [LocalDeleteRequest]). */
@Composable
fun SwipeToDelete(key: String, label: String, onDelete: suspend () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val request = LocalDeleteRequest.current
    if (request == null) { Box(modifier) { content() }; return }
    @Suppress("DEPRECATION")
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v == SwipeToDismissBoxValue.EndToStart) { request(key, label, onDelete); true } else false
    })
    SwipeToDismissBox(
        state = state, modifier = modifier, enableDismissFromStartToEnd = false,
        backgroundContent = {
            // Draw nothing until the row is actually being swiped: the glass cards are translucent, so a
            // resting trash icon would show through them and sit on top of the amounts.
            if (state.dismissDirection != SwipeToDismissBoxValue.EndToStart) return@SwipeToDismissBox
            val active = state.targetValue == SwipeToDismissBoxValue.EndToStart
            val scale by animateFloatAsState(if (active) 1.2f else 0.9f, label = "trash")
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = if (active) 0.9f else 0.35f)),
                contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Default.Delete, "Delete", tint = Color.White, modifier = Modifier.padding(end = 22.dp).graphicsLayer { scaleX = scale; scaleY = scale })
            }
        },
    ) { content() }
}

// --------------------------------------------------------------------------------------- segmented pill

/** Compact pill switch, e.g. Itinerary · Places · Map. */
@Composable
fun <T> SegmentedPills(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(glass(0.08f)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(value) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
