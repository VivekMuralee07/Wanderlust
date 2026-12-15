package com.wanderlust.app.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.wanderlust.app.R
import com.wanderlust.app.data.flagEmoji
import com.wanderlust.app.expenses.ExchangeRates
import java.io.File
import java.text.NumberFormat

/** Renders the stats as a 1080×1350 image to share on social media or in chats. */
object StatsCard {
    fun render(context: Context, s: TravelStats, colors: List<Color>): File {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFF0B1026.toInt(), colors.first().copy(alpha = 1f).toArgb(), colors.last().toArgb()), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        // soft glow
        c.drawCircle(w * 0.85f, h * 0.12f, 420f, Paint().apply { color = colors.last().copy(alpha = 0.22f).toArgb(); isAntiAlias = true })

        val display = runCatching { ResourcesCompat.getFont(context, R.font.fraunces) }.getOrNull() ?: Typeface.SERIF
        val body = runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull() ?: Typeface.SANS_SERIF
        fun paint(size: Float, tf: Typeface, bold: Boolean = false, alpha: Int = 255) = Paint().apply {
            isAntiAlias = true; color = android.graphics.Color.WHITE; this.alpha = alpha; textSize = size
            typeface = Typeface.create(tf, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val pad = 80f
        c.drawText(s.subtitle.uppercase(), pad, 150f, paint(34f, body, bold = true, alpha = 210).apply { letterSpacing = 0.18f })
        val titlePaint = paint(104f, display, bold = true)
        var title = s.title
        while (titlePaint.measureText(title) > w - 2 * pad && title.length > 4) title = title.dropLast(2) + "…"
        c.drawText(title, pad, 270f, titlePaint)

        val nf = NumberFormat.getIntegerInstance()
        val tiles = buildList {
            add(nf.format(s.nights) to if (s.nights == 1) "night away" else "nights away")
            add("${s.countries.size}" to if (s.countries.size == 1) "country" else "countries")
            s.kmFlown?.takeIf { it > 0 }?.let { add(nf.format(it.toLong()) to "km flown") } ?: add("${s.flights}" to if (s.flights == 1) "flight" else "flights")
            if (s.trips > 1) add("${s.trips}" to "trips") else add("${s.cities}" to if (s.cities == 1) "city" else "cities")
            add("${s.placesVisited}" to "places visited")
            add("${s.photos}" to if (s.photos == 1) "photo" else "photos")
        }
        val cardPaint = Paint().apply { isAntiAlias = true; color = android.graphics.Color.WHITE; alpha = 28 }
        val tileW = (w - 2 * pad - 40f) / 2; val tileH = 230f
        tiles.forEachIndexed { i, (value, label) ->
            val x = pad + (i % 2) * (tileW + 40f); val y = 340f + (i / 2) * (tileH + 30f)
            c.drawRoundRect(RectF(x, y, x + tileW, y + tileH), 44f, 44f, cardPaint)
            c.drawText(value, x + 44f, y + 132f, paint(96f, display, bold = true))
            c.drawText(label, x + 46f, y + 190f, paint(36f, body, alpha = 220))
        }
        var y = 340f + 3 * (tileH + 30f) + 40f
        if (s.countries.isNotEmpty()) {
            c.drawText(s.countries.take(10).joinToString("  ") { flagEmoji(it) }, pad, y, paint(64f, body)); y += 80f
        }
        if (s.spent > 0) {
            c.drawText("Spent ${ExchangeRates.format(s.spent, s.currency)}" + (s.priciestDay?.let { " · biggest day ${ExchangeRates.format(it.second, s.currency)}" } ?: ""),
                pad, y, paint(36f, body, alpha = 220))
        }
        c.drawText("✈ Made with Wanderlust", pad, h - 70f, paint(32f, body, bold = true, alpha = 200))

        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(dir, "wanderlust-stats.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }
}
