package com.wanderlust.app.memories

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.wanderlust.app.data.Place
import com.wanderlust.app.domain.Directions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A photo in the phone's gallery. */
data class GalleryPhoto(val id: Long, val uri: Uri, val takenAt: LocalDateTime, val lat: Double? = null, val lon: Double? = null)

/** Matching photos to trip days and planned places. Pure, unit-tested. */
object PhotoMatcher {
    /** The planned place within [maxKm] of where the photo was taken — the closest one. */
    fun nearestPlace(lat: Double?, lon: Double?, places: List<Place>, maxKm: Double = 0.8): Place? {
        if (lat == null || lon == null || (lat == 0.0 && lon == 0.0)) return null
        return places.filter { it.latitude != null && it.longitude != null }
            .map { it to Directions.distanceKm(lat, lon, it.latitude!!, it.longitude!!) }
            .filter { it.second <= maxKm }.minByOrNull { it.second }?.first
    }

    /** Groups photos by the day they were taken, keeping only days of the trip. */
    fun byTripDay(photos: List<GalleryPhoto>, start: LocalDate, end: LocalDate): Map<LocalDate, List<GalleryPhoto>> =
        photos.filter { !it.takenAt.toLocalDate().isBefore(start) && !it.takenAt.toLocalDate().isAfter(end) }
            .sortedBy { it.takenAt }.groupBy { it.takenAt.toLocalDate() }.toSortedMap()

    private val exifFmt = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    /** "When / where" from a photo's EXIF data (location only if the system lets us see it). */
    fun readExif(context: Context, uri: Uri): Triple<LocalDateTime?, Double?, Double?> = runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            val exif = ExifInterface(input)
            val taken = (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME))
                ?.let { runCatching { LocalDateTime.parse(it.trim(), exifFmt) }.getOrNull() }
            val ll = FloatArray(2)
            @Suppress("DEPRECATION")
            val has = exif.getLatLong(ll)
            Triple(taken, if (has) ll[0].toDouble() else null, if (has) ll[1].toDouble() else null)
        }
    }.getOrDefault(Triple(null, null, null))
}

/** Finds photos in the phone's gallery taken during a trip (needs photo access). */
object GalleryScanner {
    suspend fun scan(context: Context, start: LocalDate, end: LocalDate, withLocation: Boolean): List<GalleryPhoto> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        // a day of slack either side for time zones; trimmed to the trip's days afterwards
        val from = start.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = end.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = mutableListOf<GalleryPhoto>()
        val cols = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED)
        val cursor: Cursor? = context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols,
            "(${MediaStore.Images.Media.DATE_TAKEN} BETWEEN ? AND ?) OR (${MediaStore.Images.Media.DATE_TAKEN} IS NULL AND ${MediaStore.Images.Media.DATE_ADDED} BETWEEN ? AND ?)",
            arrayOf(from.toString(), to.toString(), (from / 1000).toString(), (to / 1000).toString()),
            "${MediaStore.Images.Media.DATE_TAKEN} ASC",
        )
        cursor?.use { c ->
            while (c.moveToNext() && out.size < 1500) {
                val id = c.getLong(0)
                val millis = if (!c.isNull(1)) c.getLong(1) else c.getLong(2) * 1000
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                var taken = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
                var lat: Double? = null; var lon: Double? = null
                if (withLocation) {
                    // the photo's own clock and position; location needs ACCESS_MEDIA_LOCATION and the original file
                    val original = if (Build.VERSION.SDK_INT >= 29) runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri) else uri
                    val (exifTime, la, lo) = PhotoMatcher.readExif(context, original)
                    exifTime?.let { taken = it }
                    lat = la; lon = lo
                }
                out += GalleryPhoto(id, uri, taken, lat, lon)
            }
        }
        out
    }
}
