package com.wanderlust.app.facts

import android.content.Context
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.Locale

/** Offline basics for a country, from assets/country_facts.txt. */
data class CountryFacts(
    val code: String,
    val plugs: List<String>,
    val voltage: String,
    val emergency: String,
    val leftHandTraffic: Boolean,
    val tipping: String,
) {
    val name: String get() = Locale("", code).getDisplayCountry(Locale.getDefault()).ifBlank { code }
    /** The first number to dial, e.g. "112" from "112 (police 110)". */
    val mainNumber: String get() = Regex("\\d{2,5}").find(emergency)?.value ?: ""
}

object CountryFactsBook {
    @Volatile private var cache: Map<String, CountryFacts>? = null

    fun all(context: Context): Map<String, CountryFacts> = cache ?: synchronized(this) {
        cache ?: parse(context.assets.open("country_facts.txt").bufferedReader().readText()).also { cache = it }
    }

    fun parse(text: String): Map<String, CountryFacts> = text.lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { line ->
            val p = line.split(';')
            if (p.size < 6) return@mapNotNull null
            CountryFacts(p[0].trim().uppercase(), p[1].split(',').map { it.trim() }, p[2].trim(), p[3].trim(), p[4].trim() == "L",
                p.drop(5).joinToString(";").trim())
        }.associateBy { it.code }

    fun of(context: Context, code: String) = all(context)[code.uppercase()]

    /** Plug verdict for travelling from [home] to [away]. */
    fun adapterAdvice(home: CountryFacts?, away: CountryFacts): String {
        if (home == null) return "Plug types ${away.plugs.joinToString(", ")}"
        val shared = home.plugs.intersect(away.plugs.toSet())
        val homeV = home.voltage.split('/').mapNotNull { it.toIntOrNull() }
        val awayV = away.voltage.split('/').mapNotNull { it.toIntOrNull() }
        val voltageDiffers = homeV.isNotEmpty() && awayV.isNotEmpty() && homeV.none { h -> awayV.any { a -> kotlin.math.abs(a - h) <= 20 } }
        val plug = if (shared.isEmpty()) "You’ll need a plug adapter (type ${away.plugs.joinToString("/")})."
        else "Your plugs (type ${shared.joinToString("/")}) fit — no adapter needed."
        val volt = if (voltageDiffers) " Voltage is ${away.voltage} V vs ${home.voltage} V at home — check your chargers say 100–240 V." else ""
        return plug + volt
    }

    fun currencyOf(code: String): String? = runCatching { Currency.getInstance(Locale("", code)).currencyCode }.getOrNull()
}

/** Time zones of a country (via ICU), and the difference from the phone's own time. */
object TimeZones {
    fun zonesFor(code: String): List<String> = runCatching { android.icu.util.TimeZone.getAvailableIDs(code.uppercase()).toList() }.getOrDefault(emptyList())
        .filter { runCatching { ZoneId.of(it) }.isSuccess }

    /** The zone of [cities] if one matches a zone name (e.g. "Los Angeles"), else the country's only offset. */
    fun pick(code: String, cities: List<String>, now: Instant = Instant.now()): ZoneId? {
        val zones = zonesFor(code)
        if (zones.isEmpty()) return null
        cities.map { it.lowercase().replace(' ', '_') }.filter { it.isNotBlank() }.forEach { c ->
            zones.firstOrNull { it.substringAfterLast('/').lowercase() == c }?.let { return ZoneId.of(it) }
        }
        val offsets = zones.map { ZoneId.of(it).rules.getOffset(now) }.distinct()
        return if (offsets.size == 1) ZoneId.of(zones.first()) else null
    }

    /** "UTC−10 to UTC−5" for countries with several zones. */
    fun range(code: String, now: Instant = Instant.now()): String? {
        val offsets = zonesFor(code).map { ZoneId.of(it).rules.getOffset(now).totalSeconds }.distinct().sorted()
        if (offsets.size < 2) return null
        return "${utc(offsets.first())} to ${utc(offsets.last())}"
    }

    fun utc(seconds: Int): String {
        if (seconds == 0) return "UTC"
        val sign = if (seconds < 0) "−" else "+"
        val a = kotlin.math.abs(seconds)
        return "UTC$sign${a / 3600}" + if (a % 3600 != 0) ":%02d".format(a % 3600 / 60) else ""
    }

    /** "2 h 30 min ahead of you", "same time as you". */
    fun difference(zone: ZoneId, home: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now()): String {
        val diff = zone.rules.getOffset(now).totalSeconds - home.rules.getOffset(now).totalSeconds
        if (diff == 0) return "Same time as you"
        val d = Duration.ofSeconds(kotlin.math.abs(diff).toLong())
        val text = "${d.toHours()} h" + if (d.toMinutesPart() > 0) " ${d.toMinutesPart()} min" else ""
        return if (diff > 0) "$text ahead of you" else "$text behind you"
    }
}
