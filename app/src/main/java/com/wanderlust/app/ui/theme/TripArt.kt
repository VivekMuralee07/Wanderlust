package com.wanderlust.app.ui.theme

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import com.wanderlust.app.data.Place
import com.wanderlust.app.data.Trip
import com.wanderlust.app.places.PlacePhotos
import com.wanderlust.app.places.PhotoMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A trip's cover picture (the user's own photo, or an automatic one of the destination) and the colour taken from it. */
data class TripArt(val image: ImageBitmap, val accent: Color, val credit: String?)

object TripArtwork {
    private val cache = android.util.LruCache<String, TripArt>(16)

    /** The place the automatic cover shows: the destination's first part ("Kyoto, Japan" → "Kyoto"). */
    fun subject(trip: Trip): String = trip.destination.substringBefore(',').trim().ifBlank { trip.name.trim() }

    /**
     * The trip's cover. The user's photo wins; otherwise a free-licensed photo of the destination is looked up
     * once (Wikipedia / Wikidata / Commons, the same matching as place photos) and cached. Null = keep the gradient.
     */
    suspend fun load(context: android.content.Context, trip: Trip): TripArt? = withContext(Dispatchers.IO) {
        val key = "${trip.id}|${trip.coverPath}|${subject(trip)}"
        cache.get(key)?.let { return@withContext it }
        val (file, credit) = trip.coverPath?.let { File(it) to null }
            ?: subject(trip).takeIf { it.isNotBlank() }?.let { name ->
                // negative ids keep trip covers apart from place photos in the cache
                val stand = Place(id = -trip.id - 1, tripId = trip.id, name = name)
                PlacePhotos.photo(context, stand, trip.destination)?.let { it to PlacePhotos.credit(context, stand.id) }
            } ?: return@withContext null
        if (!file.exists()) return@withContext null
        val img = PhotoMemory.decode(file, maxWidth = 1200) ?: return@withContext null
        TripArt(img, accentOf(img.asAndroidBitmap()), credit).also { cache.put(key, it) }
    }

    /**
     * The photo's most characteristic vivid colour (sea blue, sunset orange, neon pink…), tuned to work as an
     * accent on the dark theme. Hue buckets are weighted by saturation × brightness so grey sky and black
     * shadows don't win; falls back to coral for colourless photos.
     */
    fun accentOf(src: Bitmap): Color {
        val weight = DoubleArray(24); val sumS = DoubleArray(24); val sumV = DoubleArray(24); val hsv = FloatArray(3)
        // a 48×48 grid of samples is plenty (no scaled copy of the bitmap needed)
        val w = src.width; val h = src.height
        if (w <= 0 || h <= 0) return Coral
        val px = IntArray(48 * 48) { i -> src.getPixel(((i % 48) * w / 48).coerceIn(0, w - 1), ((i / 48) * h / 48).coerceIn(0, h - 1)) }
        for (c in px) {
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] < 0.25f || hsv[2] < 0.25f) continue
            val b = ((hsv[0] / 15f).toInt()).coerceIn(0, 23)
            val wt = (hsv[1] * hsv[2]).toDouble().let { it * it }
            weight[b] += wt; sumS[b] += hsv[1] * wt; sumV[b] += hsv[2] * wt
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return Coral
        if (weight[best] < 4.0) return Coral // hardly any colour in the picture
        val hue = best * 15f + 7.5f
        val s = (sumS[best] / weight[best]).toFloat().coerceIn(0.45f, 0.8f)
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, s, 0.95f)))
    }
}

/** Loads the trip's cover art (null while loading or when there's no photo). */
@Composable
fun rememberTripArt(trip: Trip): TripArt? {
    val context = LocalContext.current.applicationContext
    return produceState<TripArt?>(null, trip.id, trip.coverPath, TripArtwork.subject(trip)) {
        value = runCatching { TripArtwork.load(context, trip) }.getOrNull()
    }.value
}

/** The trip's accent: from its cover photo when there is one, else its palette — darkened on light backgrounds. */
@Composable
fun tripAccent(trip: Trip, art: TripArt?): Color {
    val c = art?.accent ?: palette(trip.themeIndex).accent
    return if (LocalIsDark.current) c else c.darken(0.62f)
}

fun Color.darken(value: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()), hsv)
    hsv[2] = minOf(hsv[2], value)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Re-themes [content] with the trip's colour, so buttons, tabs and highlights follow the destination. */
@Composable
fun TripColors(accent: Color, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme.copy(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.6f) Color(0xFF111522) else Color.White,
        primaryContainer = accent.copy(alpha = 0.18f),
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

