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
 * A photo for each planned place, from Wikimedia (free licences, no key), trying in order:
 *  1. a Wikipedia article next to the pin whose title matches the place,
 *  2. the place's Wikidata item (its "image" property), when it's near the pin,
 *  3. a Wikipedia text search by name and city (local-language Wikipedia too, e.g. zh for Taiwan),
 *  4. Wikimedia Commons photos taken around the pin, preferring ones whose file name mentions the place,
 *  5. a Commons file search by name.
 * Names are compared loosely (accents, punctuation, "Longshan"/"Lungshan" spellings), and anything with
 * coordinates must be near the place, so a café never gets the photo of a same-named town far away.
 * Downloaded once into the cache; places with no match are retried after a week.
 */
object PlacePhotos {
    data class Candidate(val title: String, val imageUrl: String?, val imageName: String?, val lat: Double?, val lon: Double?)
    data class Found(val imageUrl: String, val credit: String)

    private val lock = Mutex()
    private const val UA = "Wanderlust/2.4 (Android travel planner; https://github.com/VivekMuralee07/Wanderlust)"
    private const val CACHE = "v2_" // bump to retry every place (e.g. after the matching improves)
    private const val RETRY_NONE_MS = 7L * 24 * 3600_000

    /** Test hook: replaces the network lookup. */
    @Volatile var testOverride: ((Place) -> File?)? = null
    /** Test hook: replaces HTTP GETs (url → body). */
    @Volatile internal var httpOverride: ((String) -> String)? = null

    private val stop = setOf("the", "of", "and", "a", "an", "de", "la", "le", "el", "di", "da", "du", "des", "at", "in", "on", "&", "file", "jpg", "jpeg", "png")

    internal fun tokens(s: String): Set<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() && it !in stop }.toSet()

    /** Same word, allowing one typo/spelling variant in longer words ("longshan" ~ "lungshan"). */
    private fun same(a: String, b: String): Boolean {
        if (a == b) return true
        if (minOf(a.length, b.length) < 5 || kotlin.math.abs(a.length - b.length) > 1) return false
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length] <= 1
    }

    /** How well a title matches the place name (0..1): mostly "how much of the name is in the title". */
    internal fun similarity(name: String, title: String): Double {
        val a = tokens(name); val b = tokens(title.substringBefore(" (")) // "Gion (Kyoto)" → "Gion"
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val hit = a.count { x -> b.any { same(x, it) } }
        return 0.7 * hit / a.size + 0.3 * hit.coerceAtMost(b.size) / b.size
    }

    private fun usable(c: Candidate) = c.imageUrl != null && c.imageName?.lowercase()?.let { n ->
        n.endsWith(".svg") || n.endsWith(".gif") || n.endsWith(".pdf") || n.endsWith(".tif") || n.endsWith(".tiff") ||
            listOf("logo", "map", "flag", "locator", "location", "icon", "seal", "coat").any { it in n.split('_', ' ', '.', '-', ',', '(', ')') }
    } != true

    private fun distance(place: Place, c: Candidate): Double? =
        if (place.latitude != null && place.longitude != null && c.lat != null && c.lon != null)
            Directions.distanceKm(place.latitude, place.longitude, c.lat, c.lon) else null

    /** Picks the best photo for [place] among articles / items, or null. */
    internal fun pick(place: Place, candidates: List<Candidate>, maxKm: Double = 25.0, threshold: Double = 0.6): Candidate? = candidates
        .filter(::usable)
        .filter { c -> (distance(place, c) ?: 0.0) <= maxKm }
        .map { it to similarity(place.name, it.title) }
        .filter { (_, s) -> s >= threshold }
        .maxByOrNull { (_, s) -> s }?.first

    /** Among Commons photos taken around the pin: one that names the place, else simply the closest one. */
    internal fun pickNearby(place: Place, photos: List<Candidate>): Candidate? {
        val ok = photos.filter(::usable)
        pick(place, ok, maxKm = 1.0, threshold = 0.45)?.let { return it }
        return ok.mapNotNull { c -> distance(place, c)?.let { c to it } }.filter { it.second <= 0.15 }.minByOrNull { it.second }?.first
    }

    /** Local-language Wikipedia for the place's country, when it isn't English. */
    internal fun localWiki(countryCode: String): String? = mapOf(
        "TW" to "zh", "CN" to "zh", "HK" to "zh", "MO" to "zh", "JP" to "ja", "KR" to "ko", "TH" to "th", "VN" to "vi",
        "ID" to "id", "FR" to "fr", "DE" to "de", "AT" to "de", "CH" to "de", "ES" to "es", "MX" to "es", "AR" to "es",
        "IT" to "it", "PT" to "pt", "BR" to "pt", "NL" to "nl", "PL" to "pl", "CZ" to "cs", "TR" to "tr", "GR" to "el",
        "SE" to "sv", "NO" to "no", "DK" to "da", "FI" to "fi", "HU" to "hu", "RU" to "ru", "UA" to "uk",
    )[countryCode.uppercase()]

    private fun dir(context: Context) = File(context.cacheDir, "place_photos").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("wanderlust_placephotos", Context.MODE_PRIVATE)
    private fun signature(p: Place) = "${p.name.trim().lowercase()}|${p.city.lowercase()}|${p.latitude != null}"

    /** Who to credit for a cached photo ("Wikipedia" / "Wikimedia Commons"). */
    fun credit(context: Context, placeId: Long): String =
        prefs(context).getString("${CACHE}c$placeId", null) ?: "Wikimedia"

    /** The cached photo for [place], downloading it first if needed; null when there isn't a good one. */
    suspend fun photo(context: Context, place: Place, area: String): File? = withContext(Dispatchers.IO) {
        testOverride?.let { return@withContext it(place) }
        if (place.name.isBlank()) return@withContext null
        val file = File(dir(context), "${place.id}.jpg")
        val prefs = prefs(context)
        val key = "$CACHE${place.id}"
        val saved = prefs.getString(key, null)
        if (saved == signature(place) + "|ok" && file.exists()) return@withContext file
        if (saved?.startsWith(signature(place) + "|none@") == true &&
            System.currentTimeMillis() - (saved.substringAfterLast('@').toLongOrNull() ?: 0) < RETRY_NONE_MS) return@withContext null
        lock.withLock {
            val found = runCatching { find(place, area) }.getOrElse { return@withLock null } // offline: try again later
            if (found == null) {
                prefs.edit().putString(key, signature(place) + "|none@" + System.currentTimeMillis()).apply(); return@withLock null
            }
            runCatching { download(found.imageUrl, file) }.getOrElse { return@withLock null }
            prefs.edit().putString(key, signature(place) + "|ok").putString("${CACHE}c${place.id}", found.credit).apply()
            file
        }
    }

    fun forget(context: Context, placeId: Long) {
        File(dir(context), "$placeId.jpg").delete()
        prefs(context).edit().remove("$CACHE$placeId").remove("${CACHE}c$placeId").apply()
    }

    private val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
    private fun wikiBase(lang: String) = "https://$lang.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&prop=pageimages%7Ccoordinates" +
        "&piprop=thumbnail%7Cname&pithumbsize=1000&colimit=max"
    private const val COMMONS = "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
        "&prop=imageinfo%7Ccoordinates&iiprop=url%7Cmime&iiurlwidth=1000&colimit=max"

    /** Runs the source ladder; each step is skipped if it fails (one service down shouldn't hide the rest). */
    internal fun find(place: Place, area: String): Found? {
        val hasPin = place.latitude != null && place.longitude != null
        val city = place.city.ifBlank { area.substringBefore(',') }.trim()
        val query = listOf(place.name, city).filter { it.isNotBlank() }.distinct().joinToString(" ")
        var reached = false
        fun <T> attempt(block: () -> T?): T? = runCatching { block().also { reached = true } }.getOrNull()

        // 1. Wikipedia articles right next to the pin
        if (hasPin) attempt { pick(place, parseWiki(get(wikiBase("en") + "&generator=geosearch&ggscoord=${place.latitude}%7C${place.longitude}&ggsradius=2000&ggslimit=30"))) }
            ?.let { return Found(it.imageUrl!!, "Wikipedia") }
        // 2. Wikidata item with an image
        attempt { wikidata(place, place.name) }?.let { return it }
        // 3. Wikipedia text search, English then the local language
        attempt { pick(place, parseWiki(get(wikiBase("en") + "&generator=search&gsrlimit=8&gsrsearch=${enc(query)}"))) }
            ?.let { return Found(it.imageUrl!!, "Wikipedia") }
        localWiki(place.countryCode)?.let { lang ->
            attempt { pick(place, parseWiki(get(wikiBase(lang) + "&generator=search&gsrlimit=5&gsrsearch=${enc(place.name)}")), threshold = 0.5) }
                ?.let { return Found(it.imageUrl!!, "Wikipedia") }
        }
        // 4. Commons photos taken around the pin
        if (hasPin) attempt {
            pickNearby(place, parseCommons(get("$COMMONS&generator=geosearch&ggsnamespace=6&ggscoord=${place.latitude}%7C${place.longitude}&ggsradius=400&ggslimit=50")))
        }?.let { return Found(it.imageUrl!!, "Wikimedia Commons") }
        // 5. Commons file search by name
        attempt { pick(place, parseCommons(get("$COMMONS&generator=search&gsrnamespace=6&gsrlimit=15&gsrsearch=${enc("$query filetype:bitmap")}")), maxKm = 25.0, threshold = 0.5) }
            ?.let { return Found(it.imageUrl!!, "Wikimedia Commons") }
        if (!reached) throw java.io.IOException("photo services unreachable") // don't remember "no photo" while offline
        return null
    }

    /** Wikidata: find items named like the place, take the first nearby one with an image (P18). */
    private fun wikidata(place: Place, name: String): Found? {
        val hits = JSONObject(get("https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&language=en&uselang=en&type=item&limit=7&search=${enc(name)}"))
            .optJSONArray("search") ?: return null
        val ids = (0 until hits.length()).map { hits.getJSONObject(it).optString("id") }.filter { it.isNotBlank() }
        if (ids.isEmpty()) return null
        val items = parseWikidata(get("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=claims%7Clabels%7Caliases&languages=en&ids=${ids.joinToString("%7C")}"))
        val best = ids.mapNotNull { items[it] }.firstOrNull { c ->
            c.imageName != null && usable(c) && similarity(name, c.title) >= 0.6 &&
                (distance(place, c)?.let { it <= 25.0 } ?: (place.latitude == null)) // with a pin, the item must have nearby coordinates
        } ?: return null
        return Found(best.imageUrl!!, "Wikimedia Commons")
    }

    internal fun parseWiki(body: String): List<Candidate> {
        val pages = JSONObject(body).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).map { i ->
            val p = pages.getJSONObject(i)
            val c = p.optJSONArray("coordinates")?.optJSONObject(0)
            Candidate(p.optString("title"), p.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() },
                p.optString("pageimage").takeIf { it.isNotBlank() }, c?.optDouble("lat"), c?.optDouble("lon"))
        }
    }

    internal fun parseCommons(body: String): List<Candidate> {
        val pages = JSONObject(body).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).mapNotNull { i ->
            val p = pages.getJSONObject(i)
            val info = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
            if (!info.optString("mime").startsWith("image/jpeg") && !info.optString("mime").startsWith("image/png") && !info.optString("mime").startsWith("image/webp")) return@mapNotNull null
            val c = p.optJSONArray("coordinates")?.optJSONObject(0)
            val title = p.optString("title").removePrefix("File:")
            Candidate(title.substringBeforeLast('.'), info.optString("thumburl").ifBlank { info.optString("url") }.takeIf { it.isNotBlank() },
                title, c?.optDouble("lat"), c?.optDouble("lon"))
        }
    }

    /** Wikidata entities → candidates (title = label, plus aliases folded in for matching). */
    internal fun parseWikidata(body: String): Map<String, Candidate> {
        val entities = JSONObject(body).optJSONObject("entities") ?: return emptyMap()
        return entities.keys().asSequence().mapNotNull { id ->
            val e = entities.getJSONObject(id)
            val claims = e.optJSONObject("claims")
            val image = claims?.optJSONArray("P18")?.optJSONObject(0)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value")?.takeIf { it.isNotBlank() }
            val coord = claims?.optJSONArray("P625")?.optJSONObject(0)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value")
            val label = e.optJSONObject("labels")?.optJSONObject("en")?.optString("value").orEmpty()
            val aliases = e.optJSONObject("aliases")?.optJSONArray("en")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("value") } }.orEmpty()
            val url = image?.let { "https://commons.wikimedia.org/wiki/Special:FilePath/" + URLEncoder.encode(it.replace(' ', '_'), "UTF-8").replace("+", "%20") + "?width=1000" }
            id to Candidate((listOf(label) + aliases).joinToString(" "), url, image, coord?.optDouble("latitude"), coord?.optDouble("longitude"))
        }.toMap()
    }

    private fun get(url: String): String {
        httpOverride?.let { return it(url) }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000; setRequestProperty("User-Agent", UA) }
        try { return conn.inputStream.bufferedReader().readText() } finally { conn.disconnect() }
    }

    private fun download(url: String, to: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true; setRequestProperty("User-Agent", UA)
        }
        try {
            val tmp = File(to.parentFile, to.name + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            // make sure it really is a picture before keeping it
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(tmp.path, o)
            if (o.outWidth <= 0) { tmp.delete(); throw java.io.IOException("not an image") }
            if (!tmp.renameTo(to)) { tmp.copyTo(to, overwrite = true); tmp.delete() }
        } finally { conn.disconnect() }
    }
}

/** A decoded place photo and who to credit for it. */
data class PlacePhoto(val image: androidx.compose.ui.graphics.ImageBitmap, val credit: String)

/** The place's photo once it's available (null while loading, offline, or when none fits), decoded at card size. */
@Composable
fun rememberPlacePhoto(place: Place, area: String): PlacePhoto? {
    val context = LocalContext.current.applicationContext
    val key = "${place.id}|${place.name}|${place.city}|${place.latitude}"
    return produceState(PhotoMemory.get(key), key) {
        if (value != null) return@produceState
        value = runCatching {
            PlacePhotos.photo(context, place, area)?.let { f -> PhotoMemory.decode(f) }
                ?.let { PlacePhoto(it, PlacePhotos.credit(context, place.id)) }?.also { PhotoMemory.put(key, it) }
        }.getOrNull()
    }.value
}

/** A small in-memory cache of decoded photos so scrolling back doesn't re-decode them. */
internal object PhotoMemory {
    private val cache = android.util.LruCache<String, PlacePhoto>(24)
    fun get(key: String): PlacePhoto? = cache.get(key)
    fun put(key: String, b: PlacePhoto) { cache.put(key, b) }

    suspend fun decode(f: File, maxWidth: Int = 900): androidx.compose.ui.graphics.ImageBitmap? = withContext(Dispatchers.IO) {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()
    }
}
