package com.wanderlust.app.places

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.wanderlust.app.data.Place
import com.wanderlust.app.domain.Directions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/**
 * A photo for each planned place, from Wikipedia / Wikimedia Commons (free-licensed lead images, no key).
 * The article must match the place by name — and, when both have coordinates, be near it — so a
 * restaurant doesn't get the photo of a town with a similar name. Downloaded once into the cache.
 */
object PlacePhotos {
    data class Candidate(val title: String, val imageUrl: String?, val imageName: String?, val lat: Double?, val lon: Double?)

    private val lock = Mutex()
    private const val UA = "Wanderlust-Android/2.3 (travel planner app)"

    /** Test hook: replaces the network lookup. */
    @Volatile var testOverride: ((Place) -> File?)? = null

    private val stop = setOf("the", "of", "and", "a", "an", "de", "la", "le", "el", "di", "da", "du", "des", "at", "in", "on", "&")

    internal fun tokens(s: String): Set<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() && it !in stop }.toSet()

    /** How well an article title matches the place name (0..1). */
    internal fun similarity(name: String, title: String): Double {
        val a = tokens(name); val b = tokens(title.substringBefore(" (")) // "Gion (Kyoto)" → "Gion"
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / maxOf(a.size, b.size)
    }

    /** Picks the best article photo for [place] among search / nearby results, or null. */
    internal fun pick(place: Place, candidates: List<Candidate>): Candidate? = candidates
        .filter { c -> c.imageUrl != null && c.imageName?.lowercase()?.let { n -> n.endsWith(".svg") || "logo" in n || "map" in n.split('_', ' ', '.', '-') } != true }
        .filter { c ->
            val near = if (place.latitude != null && place.longitude != null && c.lat != null && c.lon != null)
                Directions.distanceKm(place.latitude, place.longitude, c.lat, c.lon) else null
            near == null || near <= 25.0
        }
        .map { it to similarity(place.name, it.title) }
        .filter { (_, s) -> s >= 0.5 }
        .maxByOrNull { (_, s) -> s }?.first

    private fun dir(context: Context) = File(context.cacheDir, "place_photos").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("wanderlust_placephotos", Context.MODE_PRIVATE)
    private fun signature(p: Place) = "${p.name.trim().lowercase()}|${p.city.lowercase()}"

    /** The cached photo for [place], downloading it first if needed; null when there isn't a good one. */
    suspend fun photo(context: Context, place: Place, area: String): File? = withContext(Dispatchers.IO) {
        testOverride?.let { return@withContext it(place) }
        if (place.name.isBlank()) return@withContext null
        val file = File(dir(context), "${place.id}.jpg")
        val prefs = prefs(context)
        val saved = prefs.getString("p${place.id}", null)
        if (saved == signature(place) + "|ok" && file.exists()) return@withContext file
        if (saved == signature(place) + "|none") return@withContext null
        lock.withLock {
            val best = runCatching { pick(place, lookup(place, area)) }.getOrElse { return@withLock null } // offline: try again later
            if (best == null) { prefs.edit().putString("p${place.id}", signature(place) + "|none").apply(); return@withLock null }
            runCatching { download(best.imageUrl!!, file) }.getOrElse { return@withLock null }
            prefs.edit().putString("p${place.id}", signature(place) + "|ok").apply()
            file
        }
    }

    fun forget(context: Context, placeId: Long) {
        File(dir(context), "$placeId.jpg").delete()
        prefs(context).edit().remove("p$placeId").apply()
    }

    private fun lookup(place: Place, area: String): List<Candidate> {
        val base = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&prop=pageimages%7Ccoordinates" +
            "&piprop=thumbnail%7Cname&pithumbsize=1000&pilicense=free&colimit=max"
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val out = mutableListOf<Candidate>()
        // 1. articles about things right next to the pin (best for landmarks)
        if (place.latitude != null && place.longitude != null) {
            out += parse(get("$base&generator=geosearch&ggscoord=${place.latitude}%7C${place.longitude}&ggsradius=1500&ggslimit=15"))
            pick(place, out)?.let { return listOf(it) }
        }
        // 2. a text search by name and city
        val q = listOf(place.name, place.city.ifBlank { area.substringBefore(',') }).filter { it.isNotBlank() }.distinct().joinToString(" ")
        out += parse(get("$base&generator=search&gsrlimit=5&gsrsearch=${enc(q)}"))
        return out
    }

    private fun parse(body: String): List<Candidate> {
        val pages = JSONObject(body).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).map { i ->
            val p = pages.getJSONObject(i)
            val c = p.optJSONArray("coordinates")?.optJSONObject(0)
            Candidate(p.optString("title"), p.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() },
                p.optString("pageimage").takeIf { it.isNotBlank() }, c?.optDouble("lat"), c?.optDouble("lon"))
        }
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000; setRequestProperty("User-Agent", UA) }
        try { return conn.inputStream.bufferedReader().readText() } finally { conn.disconnect() }
    }

    private fun download(url: String, to: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 20_000; setRequestProperty("User-Agent", UA) }
        try {
            val tmp = File(to.parentFile, to.name + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(to)) { tmp.copyTo(to, overwrite = true); tmp.delete() }
        } finally { conn.disconnect() }
    }
}

/** The place's photo once it's available (null while loading, offline, or when none fits), decoded at card size. */
@Composable
fun rememberPlacePhoto(place: Place, area: String): androidx.compose.ui.graphics.ImageBitmap? {
    val context = LocalContext.current.applicationContext
    val key = "${place.id}|${place.name}|${place.city}|${place.latitude}"
    return produceState(PhotoMemory.get(key), key) {
        if (value != null) return@produceState
        value = runCatching {
            PlacePhotos.photo(context, place, area)?.let { f -> PhotoMemory.decode(f) }?.also { PhotoMemory.put(key, it) }
        }.getOrNull()
    }.value
}

/** A small in-memory cache of decoded photos so scrolling back doesn't re-decode them. */
internal object PhotoMemory {
    private val cache = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(24)
    fun get(key: String) = cache.get(key)
    fun put(key: String, b: androidx.compose.ui.graphics.ImageBitmap) { cache.put(key, b) }

    suspend fun decode(f: File, maxWidth: Int = 900): androidx.compose.ui.graphics.ImageBitmap? = withContext(Dispatchers.IO) {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()
    }
}
