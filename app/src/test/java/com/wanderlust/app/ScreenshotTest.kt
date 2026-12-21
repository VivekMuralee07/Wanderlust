package com.wanderlust.app

import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.ItineraryItem
import com.wanderlust.app.data.JournalEntry
import com.wanderlust.app.data.Lodging
import com.wanderlust.app.data.Place
import com.wanderlust.app.data.Transport
import com.wanderlust.app.data.Trip
import com.wanderlust.app.domain.ItineraryBuilder
import com.wanderlust.app.domain.JournalSummarizer
import com.wanderlust.app.ui.home.HomeScreen
import com.wanderlust.app.ui.itinerary.VisualItineraryScreen
import com.wanderlust.app.ui.journal.JournalSummaryScreen
import com.wanderlust.app.ui.theme.WanderlustTheme
import com.wanderlust.app.ui.trips.TripDetailScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.time.LocalTime

/**
 * Renders the real screens on the JVM with sample data and saves PNGs to app/build/screenshots.
 * Also checks the itinerary builder and journal summary logic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h880dp-xxhdpi")
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer
    private var kyoto = 0L
    private var iceland = 0L

    /**
     * Robolectric's native graphics must first be used on the test thread. If a cover photo decoded on a
     * background thread is the first use, the JVM aborts ("Class not found: java/nio/FloatBuffer").
     */
    private fun warmUpNativeGraphics() {
        val bmp = android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.copyPixelsToBuffer(java.nio.ByteBuffer.allocate(bmp.byteCount))
        android.graphics.Bitmap.createScaledBitmap(bmp, 2, 2, true)
        val png = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size)
        android.graphics.Canvas(bmp).drawColor(0)
    }

    @Before
    fun seed(): Unit = runBlocking {
        warmUpNativeGraphics()
        app = ApplicationProvider.getApplicationContext<WanderlustApp>().container
        app.settings.update { it.copy(travelerName = "Vivek") }
        // trips get a stand-in "photo" cover (a real destination photo is downloaded on the phone)
        com.wanderlust.app.places.PlacePhotos.testOverride = { p -> coverFor(p) }
        val repo = app.repo
        val start = LocalDate.now().plusDays(23)
        kyoto = repo.saveTrip(Trip(name = "Cherry Blossom Escape", destination = "Kyoto, Japan", startDate = start, endDate = start.plusDays(6),
            description = "Temples, tea houses and sakura season.", themeIndex = 5))
        repo.saveTrip(Trip(name = "Island hopping", destination = "Santorini", startDate = LocalDate.now().plusDays(80), endDate = LocalDate.now().plusDays(88), themeIndex = 1))
        repo.saveTrip(Trip(name = "Weekend in Lisbon", destination = "Lisbon", startDate = LocalDate.now().plusDays(140), endDate = LocalDate.now().plusDays(143), themeIndex = 3))
        repo.saveTransport(Transport(tripId = kyoto, type = "PLANE", name = "Japan Airlines", flightNumber = "JL 30", fromLocation = "Delhi", toLocation = "Tokyo Haneda",
            fromCode = "DEL", toCode = "HND", departure = start.minusDays(1).atTime(21, 15), arrival = start.atTime(8, 40), bookingRef = "QX7P2L", seat = "34K", gate = "B12"))
        repo.saveTransport(Transport(tripId = kyoto, type = "TRAIN", name = "Shinkansen Nozomi", flightNumber = "N 221", fromLocation = "Tokyo", toLocation = "Kyoto",
            fromCode = "TYO", toCode = "KYO", departure = start.atTime(11, 0), arrival = start.atTime(13, 15), seat = "Car 7 · 12A"))
        repo.saveLodging(Lodging(tripId = kyoto, name = "Hotel Kanra Kyoto", type = "HOTEL", address = "Shimogyo Ward, Kyoto", checkIn = start.atTime(15, 0),
            checkOut = start.plusDays(6).atTime(11, 0), reservationNumber = "KX-99812", rating = 5f))
        repo.savePlace(Place(tripId = kyoto, name = "Fushimi Inari Taisha", category = "SPIRITUAL", city = "Kyoto", countryCode = "JP", countryName = "Japan",
            latitude = 34.9671, longitude = 135.7727, visitAt = start.plusDays(1).atTime(7, 30)))
        repo.savePlace(Place(tripId = kyoto, name = "Arashiyama Bamboo Grove", category = "OUTDOOR", city = "Kyoto", countryCode = "JP", countryName = "Japan",
            latitude = 35.0170, longitude = 135.6713, visitAt = start.plusDays(2).atTime(8, 0)))
        repo.saveItinerary(ItineraryItem(tripId = kyoto, date = start.plusDays(1), time = LocalTime.of(12, 30), title = "Matcha tasting in Uji", emoji = "🍵"))
        repo.saveItinerary(ItineraryItem(tripId = kyoto, date = start.plusDays(1), time = LocalTime.of(19, 0), title = "Kaiseki dinner in Gion", emoji = "🍽️"))
        repo.saveItinerary(ItineraryItem(tripId = kyoto, date = start.plusDays(2), time = LocalTime.of(14, 0), title = "Kimono walk, Higashiyama", emoji = "📸"))
        repo.seedPackingList(kyoto)
        app.settings.update { it.copy(homeCurrency = "INR") }
        repo.saveTrip(repo.trip(kyoto)!!.copy(budget = 150000.0))
        listOf(Triple("Kaiseki dinner", 18000.0, "FOOD"), Triple("JR Pass", 50000.0, "TRANSPORT"), Triple("Temple entry", 1000.0, "ACTIVITIES"), Triple("Matcha & sweets", 2400.0, "FOOD"))
            .forEachIndexed { i, (t, jpy, c) ->
                repo.saveExpense(com.wanderlust.app.data.Expense(tripId = kyoto, title = t, amount = jpy, currency = "JPY", amountHome = jpy * 0.56,
                    homeCurrency = "INR", category = c, date = start.plusDays((i % 2).toLong())))
            }
        repo.saveChecklist(ChecklistItem(tripId = kyoto, name = "JR Pass voucher", isChecked = true))

        val past = LocalDate.now().minusDays(120)
        iceland = repo.saveTrip(Trip(name = "Ring Road", destination = "Iceland", startDate = past, endDate = past.plusDays(4), themeIndex = 6))
        repo.savePlace(Place(tripId = iceland, name = "Skógafoss", category = "OUTDOOR", countryCode = "IS", countryName = "Iceland", visited = true, latitude = 63.53, longitude = -19.51))
        repo.savePlace(Place(tripId = iceland, name = "Jökulsárlón", category = "OUTDOOR", countryCode = "IS", countryName = "Iceland", visited = true, latitude = 64.05, longitude = -16.18))
        repo.savePlace(Place(tripId = iceland, name = "Blue Lagoon", category = "BEACH", countryCode = "IS", countryName = "Iceland", visited = true, latitude = 63.88, longitude = -22.45))
        repo.saveJournal(JournalEntry(tripId = iceland, date = past, title = "Landing in Reykjavík", mood = "🤩",
            content = "The light here is unreal. We picked up the camper and drove straight to the coast, chasing waterfalls before sunset."))
        repo.saveJournal(JournalEntry(tripId = iceland, date = past.plusDays(1), title = "Waterfalls all day", mood = "😊",
            content = "Seljalandsfoss in the morning, Skógafoss after lunch. Soaked, cold and completely happy. Waterfalls everywhere."))
        repo.saveJournal(JournalEntry(tripId = iceland, date = past.plusDays(3), title = "Glacier lagoon", mood = "🥰",
            content = "Icebergs drifting in the lagoon, seals popping up. Diamond beach at golden hour was the highlight of the whole trip."))
    }

    private fun settle(ms: Long = 1500) {
        repeat(6) {
            Thread.sleep(150)
            ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(ms / 6)
        }
    }

    private fun render(name: String, mode: com.wanderlust.app.ui.theme.ThemeMode = com.wanderlust.app.ui.theme.ThemeMode.DARK,
                       content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WanderlustTheme(mode) {
                CompositionLocalProvider(LocalApp provides app) { content() }
            }
        }
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun home() = render("01_home") { HomeScreen(rememberNavController()) }

    @Test fun tripOverview() = render("02_trip_overview") { TripDetailScreen(rememberNavController(), kyoto) }

    @Test fun tripBookings() {
        render("03_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
        compose.onAllNodesWithText("Bookings")[0].performClick()
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/03_trip_bookings.png")
    }

    @Test fun tripMap() {
        render("06_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
        compose.onAllNodesWithText("Plan")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        compose.onAllNodesWithText("Map")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/06_trip_map.png")
    }

    @Test fun tripExpenses() {
        render("07_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
        compose.onAllNodesWithText("Money")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/07_trip_expenses.png")
    }

    @Test fun lightOverview() = render("12_light_overview", com.wanderlust.app.ui.theme.ThemeMode.LIGHT) { TripDetailScreen(rememberNavController(), kyoto) }

    @Test fun lightBookings() {
        render("13_tmp", com.wanderlust.app.ui.theme.ThemeMode.LIGHT) { TripDetailScreen(rememberNavController(), kyoto, "BOOKINGS") }
        compose.onRoot().captureRoboImage("build/screenshots/13_light_bookings.png")
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun bookingMenu() {
        render("17_tmp") { TripDetailScreen(rememberNavController(), kyoto, "BOOKINGS") }
        compose.onAllNodesWithText("Add a booking")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/17_booking_menu.png")
    }

    @Test fun onboarding() = render("14_onboarding") { com.wanderlust.app.ui.onboarding.OnboardingScreen() }

    @Test fun todayMode() {
        // a trip that is happening right now, with plans for today
        runBlocking {
            val today = LocalDate.now()
            val id = app.repo.saveTrip(Trip(name = "Taiwan Trip", destination = "Taipei, Taiwan", startDate = today.minusDays(2), endDate = today.plusDays(4), themeIndex = 2))
            val soon = LocalTime.now().plusMinutes(45).withSecond(0).withNano(0)
            app.repo.saveItinerary(ItineraryItem(tripId = id, date = today, time = LocalTime.of(8, 0), title = "Breakfast at Fu Hang Soy Milk", emoji = "🥟"))
            app.repo.saveItinerary(ItineraryItem(tripId = id, date = today, time = soon, title = "Taipei 101 observatory", emoji = "🏙️"))
            app.repo.saveItinerary(ItineraryItem(tripId = id, date = today, time = LocalTime.of(23, 30), title = "Raohe night market", emoji = "🍢"))
            app.repo.saveLodging(Lodging(tripId = id, name = "Grand Hyatt Taipei", checkIn = today.minusDays(2).atTime(15, 0), checkOut = today.plusDays(1).atTime(11, 0)))
        }
        render("15_today_mode") { HomeScreen(rememberNavController()) }
    }

    @Test @Config(qualifiers = "w900dp-h700dp-xhdpi") fun tabletTrips() = render("16_tablet_trips") { com.wanderlust.app.ui.trips.TripsScreen(rememberNavController()) }

    @Test fun settings() = render("08_settings") { com.wanderlust.app.ui.settings.SettingsScreen(rememberNavController()) }

    @Test fun world() {
        runBlocking {
            listOf("TW" to 2019, "IS" to 2025, "FR" to 2018, "IN" to null, "SG" to 2023).forEach { (cc, y) ->
                app.repo.saveCountry(com.wanderlust.app.data.VisitedCountry(countryCode = cc, name = com.wanderlust.app.data.Countries.name(cc), year = y))
            }
        }
        render("09_world") { com.wanderlust.app.ui.world.WorldScreen(rememberNavController()) }
        assertEquals(175, com.wanderlust.app.data.Countries.shapes(ApplicationProvider.getApplicationContext()).size)
    }

    /** Fake weather so per-day / per-place weather can be seen without network. */
    private fun fakeWeather() {
        com.wanderlust.app.weather.Weather.testOverride = { full ->
            val start = full.trip.startDate!!
            val days = (-1..6).associate { i ->
                val d = start.plusDays(i.toLong())
                d to com.wanderlust.app.weather.DayWeather(d, listOf(1, 1, 2, 61, 0, 3, 80, 1)[i + 1], 13.0 + (i + 1) % 3, 6.0 + (i + 1) % 2, 20,
                    typical = false, place = if (i < 0) "Tokyo" else "Kyoto")
            }
            val spots = days.mapValues { (d, w) ->
                listOf(com.wanderlust.app.weather.Spot("Kyoto", w, listOf("Fushimi Inari")),
                    com.wanderlust.app.weather.Spot("Arashiyama", w.copy(code = 61, maxC = 11.0, minC = 5.0, rainChance = 70), listOf("Bamboo Grove")))
                    .take(if (d.dayOfMonth % 2 == 0) 2 else 1)
            }
            val tripDays = days.filterKeys { !it.isBefore(start) }.values.sortedBy { it.date }
            val cities = listOf(
                com.wanderlust.app.weather.CityForecast("Kyoto", tripDays, spots.filter { (d, l) -> !d.isBefore(start) && l.any { it.label == "Kyoto" } }.keys, listOf("Fushimi Inari", "Kinkaku-ji")),
                com.wanderlust.app.weather.CityForecast("Arashiyama", tripDays.mapIndexed { i, w -> w.copy(code = listOf(61, 3, 2, 80, 1, 61, 3)[i], maxC = w.maxC - 2, minC = w.minC - 1, rainChance = listOf(70, 30, 10, 60, 5, 80, 20)[i]) },
                    spots.filter { (d, l) -> !d.isBefore(start) && l.any { it.label == "Arashiyama" } }.keys, listOf("Bamboo Grove")),
            )
            com.wanderlust.app.weather.TripWeather(days, full.places.associate { p -> p.id to days.getValue(p.visitAt!!.toLocalDate()).copy(code = 0, maxC = 14.0) }, spots, cities)
        }
    }

    @Test fun visualItinerary() {
        fakeWeather()
        try {
            render("04_visual_itinerary") {
                val nav = rememberNavController()
                NavHost(nav, "it") { composable("it") { VisualItineraryScreen(nav, kyoto) } }
            }
        } finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun visualItineraryTimeline() {
        fakeWeather()
        try {
            render("18_tmp") {
                val nav = rememberNavController()
                NavHost(nav, "it") { composable("it") { VisualItineraryScreen(nav, kyoto) } }
            }
            compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performScrollToIndex(4)
            settle()
            compose.onRoot().captureRoboImage("build/screenshots/18_visual_itinerary_timeline.png")
        } finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun itineraryTabWeather() {
        fakeWeather()
        try {
            render("10_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
            compose.onAllNodesWithText("Plan")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            settle()
            compose.onRoot().captureRoboImage("build/screenshots/10_itinerary_tab_weather.png")
        } finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun overviewWeather() {
        fakeWeather()
        try {
            render("11_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
            compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.3f, durationMillis = 600) }
            settle()
            compose.onRoot().captureRoboImage("build/screenshots/11_overview_weather.png")
        }
        finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun journalSummary() = render("05_journal_summary") {
        val nav = rememberNavController()
        NavHost(nav, "s") { composable("s") { JournalSummaryScreen(nav, iceland) } }
    }

    /** A few more mapped stops on day 2 so directions between stops show up. */
    private fun addMappedStops() = runBlocking {
        val start = app.repo.trip(kyoto)!!.startDate!!
        app.repo.savePlace(Place(tripId = kyoto, name = "Kiyomizu-dera", category = "HISTORICAL", city = "Kyoto", countryCode = "JP", countryName = "Japan",
            latitude = 34.9949, longitude = 135.7850, visitAt = start.plusDays(1).atTime(10, 0)))
        app.repo.savePlace(Place(tripId = kyoto, name = "Sannenzaka steps", category = "CULTURE", city = "Kyoto", countryCode = "JP", countryName = "Japan",
            latitude = 34.9963, longitude = 135.7808, visitAt = start.plusDays(1).atTime(11, 0)))
        app.repo.savePlace(Place(tripId = kyoto, name = "Gion Shirakawa", category = "CULTURE", city = "Kyoto", countryCode = "JP", countryName = "Japan",
            latitude = 35.0057, longitude = 135.7757, visitAt = start.plusDays(1).atTime(17, 30)))
    }

    private fun seedOfflineCaches() {
        val ctx = ApplicationProvider.getApplicationContext<WanderlustApp>()
        ctx.getSharedPreferences("wanderlust_fx", android.content.Context.MODE_PRIVATE).edit()
            .putString("rates_INR", """{"result":"success","rates":{"INR":1,"JPY":1.79,"USD":0.0118,"EUR":0.0109}}""")
            .putLong("at_INR", System.currentTimeMillis()).apply()
        ctx.getSharedPreferences("wanderlust_geocache", android.content.Context.MODE_PRIVATE).edit()
            .putString("delhi", "28.5562|77.1000|Delhi|IN").putString("tokyo haneda", "35.5494|139.7798|Tokyo|JP")
            .putString("tokyo", "35.6812|139.7671|Tokyo|JP").putString("kyoto", "34.9858|135.7588|Kyoto|JP").putInt("_v", 2).apply()
    }

    @Test fun planDirections() {
        addMappedStops(); fakeWeather()
        try {
            render("19_tmp") { TripDetailScreen(rememberNavController(), kyoto, "PLAN") }
            compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performScrollToIndex(2)
            settle()
            compose.onRoot().captureRoboImage("build/screenshots/19_plan_directions.png")
        } finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun planRearrange() {
        addMappedStops()
        runBlocking {
            val start = app.repo.trip(kyoto)!!.startDate!!
            app.repo.saveItinerary(ItineraryItem(tripId = kyoto, date = start.plusDays(1), time = null, title = "Find a quiet tea house", emoji = "🍵"))
        }
        render("20_tmp") { TripDetailScreen(rememberNavController(), kyoto, "PLAN") }
        compose.onAllNodesWithText("Rearrange")[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performScrollToIndex(2)
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/20_plan_rearrange.png")
    }

    @Test fun visualItineraryDirections() {
        addMappedStops(); fakeWeather()
        try {
            render("21_tmp") {
                val nav = rememberNavController()
                NavHost(nav, "it") { composable("it") { VisualItineraryScreen(nav, kyoto) } }
            }
            compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performScrollToIndex(4)
            settle()
            compose.onRoot().captureRoboImage("build/screenshots/21_visual_itinerary_directions.png")
        } finally { com.wanderlust.app.weather.Weather.testOverride = null }
    }

    @Test fun moneyChartsAndSplit() {
        runBlocking {
            app.repo.saveTrip(app.repo.trip(kyoto)!!.copy(companions = "Asha,Ravi"))
            val start = app.repo.trip(kyoto)!!.startDate!!
            app.repo.saveExpense(com.wanderlust.app.data.Expense(tripId = kyoto, title = "Ryokan night", amount = 42000.0, currency = "JPY", amountHome = 23520.0,
                homeCurrency = "INR", category = "LODGING", date = start.plusDays(2), paidBy = "Asha", splitWith = "*"))
            app.repo.saveExpense(com.wanderlust.app.data.Expense(tripId = kyoto, title = "Taxi to Kinkaku-ji", amount = 3600.0, currency = "JPY", amountHome = 2016.0,
                homeCurrency = "INR", category = "TRANSPORT", date = start.plusDays(3), paidBy = "Ravi", splitWith = "You,Ravi"))
            app.repo.saveExpense(com.wanderlust.app.data.Expense(tripId = kyoto, title = "Nishiki market lunch", amount = 6000.0, currency = "JPY", amountHome = 3360.0,
                homeCurrency = "INR", category = "FOOD", date = start.plusDays(3), splitWith = "*"))
        }
        render("22_tmp") { TripDetailScreen(rememberNavController(), kyoto, "MONEY") }
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performScrollToIndex(2)
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/22_money_charts.png")
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0].performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.35f, durationMillis = 600) }
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/23_money_split.png")
    }

    /** A stand-in "photo": sky gradient, sun and hills, so the screenshot shows how real photos sit in the card. */
    private fun fakePhoto(name: String, hue: Float): java.io.File {
        val bmp = android.graphics.Bitmap.createBitmap(800, 450, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val sky = android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 450f,
            android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.95f)), android.graphics.Color.HSVToColor(floatArrayOf((hue + 40) % 360, 0.35f, 1f)),
            android.graphics.Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, 800f, 450f, sky)
        c.drawCircle(600f, 140f, 60f, android.graphics.Paint().apply { color = android.graphics.Color.argb(220, 255, 236, 180) })
        val hill = android.graphics.Paint().apply { color = android.graphics.Color.HSVToColor(floatArrayOf((hue + 120) % 360, 0.5f, 0.45f)) }
        c.drawCircle(200f, 620f, 330f, hill)
        c.drawCircle(650f, 680f, 360f, android.graphics.Paint().apply { color = android.graphics.Color.HSVToColor(floatArrayOf((hue + 140) % 360, 0.55f, 0.32f)) })
        val f = java.io.File(ApplicationProvider.getApplicationContext<WanderlustApp>().cacheDir, "$name.png"); f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    private val coverHues = mapOf("Kyoto" to 330f, "Santorini" to 205f, "Lisbon" to 28f)
    private fun coverFor(p: com.wanderlust.app.data.Place): java.io.File? =
        if (p.id < 0) coverHues[p.name]?.let { fakePhoto("cover_${p.name}", it) } else null

    @org.junit.After fun clearPhotoOverride() { com.wanderlust.app.places.PlacePhotos.testOverride = null }

    @Test fun placesWithPhotos() {
        addMappedStops()
        val photos = mapOf("Kiyomizu-dera" to 20f, "Gion Shirakawa" to 330f, "Fushimi Inari" to 10f)
        com.wanderlust.app.places.PlacePhotos.testOverride = { p -> coverFor(p) ?: photos.entries.firstOrNull { p.name.startsWith(it.key) }?.let { fakePhoto(it.key.replace(' ', '_'), it.value) } }
        try {
            render("29_tmp") { TripDetailScreen(rememberNavController(), kyoto, "PLAN") }
            compose.onAllNodesWithText("Places")[0].performClick()
            compose.mainClock.autoAdvance = true
            repeat(6) { compose.waitForIdle(); Thread.sleep(500); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            compose.onRoot().captureRoboImage("build/screenshots/29_places_photos.png")
        } finally { com.wanderlust.app.places.PlacePhotos.testOverride = { p -> coverFor(p) } }
    }

    @Test fun vault() {
        runBlocking {
            val today = LocalDate.now()
            app.repo.saveDocument(com.wanderlust.app.data.TravelDocument(type = "PASSPORT", holder = "Alex", number = "Z4821937", country = "India",
                expires = today.plusDays(23 + 6 + 120)))
            app.repo.saveDocument(com.wanderlust.app.data.TravelDocument(type = "VISA", title = "Japan e-visa", holder = "Alex", number = "JV20931", country = "Japan",
                expires = today.plusDays(26)))
            app.repo.saveDocument(com.wanderlust.app.data.TravelDocument(type = "INSURANCE", title = "Travel insurance", holder = "Alex", number = "POL-77120",
                expires = today.plusDays(400)))
        }
        render("24_vault") {
            val nav = rememberNavController()
            NavHost(nav, "v") { composable("v") { com.wanderlust.app.vault.VaultScreen(nav) } }
        }
    }

    @Test fun cabinOrCheckIn() {
        runBlocking {
            val jl = app.repo.transportsOnce().first { it.tripId == kyoto && it.type == "PLANE" }
            app.repo.saveTransport(jl.copy(notes = "Economy · Baggage 2PC"))
            app.repo.saveChecklist(ChecklistItem(tripId = kyoto, name = "Power bank"))
            app.repo.saveChecklist(ChecklistItem(tripId = kyoto, name = "Sunscreen"))
            app.repo.saveChecklist(ChecklistItem(tripId = kyoto, name = "Trekking poles"))
            app.repo.saveChecklist(ChecklistItem(tripId = kyoto, name = "Spare camera batteries", bag = "CHECKED"))
        }
        render("30_tmp") { TripDetailScreen(rememberNavController(), kyoto) }
        val list = { compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction())[0] }
        list().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f, durationMillis = 600) }
        settle(800)
        compose.onNodeWithText("Prep & packing").performClick()
        settle()
        repeat(4) {
            if (compose.onAllNodesWithText("Cabin or check-in").fetchSemanticsNodes().isEmpty()) {
                list().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.4f, durationMillis = 600) }
                settle(800)
            }
        }
        compose.onNodeWithText("Cabin or check-in").performClick()
        settle()
        list().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.45f, durationMillis = 600) }
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/30_cabin_rules.png")
        list().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.2f, durationMillis = 600) }
        settle()
        compose.onRoot().captureRoboImage("build/screenshots/31_cabin_tags.png")
    }

    @Test fun quickFacts() {
        seedOfflineCaches()
        render("25_quick_facts") {
            val nav = rememberNavController()
            NavHost(nav, "f") { composable("f") { com.wanderlust.app.facts.QuickFactsScreen(nav, kyoto) } }
        }
    }

    @Test fun tripStats() {
        seedOfflineCaches()
        render("26_trip_stats") {
            val nav = rememberNavController()
            NavHost(nav, "s") { composable("s") { com.wanderlust.app.stats.StatsScreen(nav, kyoto) } }
        }
    }

    @Test fun yearStats() {
        seedOfflineCaches()
        runBlocking {
            listOf("TW" to LocalDate.now().year, "SG" to LocalDate.now().year).forEach { (cc, y) ->
                app.repo.saveCountry(com.wanderlust.app.data.VisitedCountry(countryCode = cc, name = com.wanderlust.app.data.Countries.name(cc), year = y))
            }
        }
        render("27_year_stats") {
            val nav = rememberNavController()
            NavHost(nav, "s") { composable("s") { com.wanderlust.app.stats.StatsScreen(nav, 0L) } }
        }
    }

    @Test fun galleryMatch() = render("28_gallery_match") {
        val nav = rememberNavController()
        NavHost(nav, "g") { composable("g") { com.wanderlust.app.memories.GalleryMatchScreen(nav, iceland) } }
    }

    @Test fun itineraryLogic(): Unit = runBlocking {
        val full = app.repo.tripFullOnce(kyoto)!!
        val it = ItineraryBuilder.build(full)
        // the itinerary holds only activities + places; bookings (flight, train, hotel) stay in their own section
        assertEquals(7, it.days.size)
        val all = it.days.flatMap { d -> d.events }
        assertTrue(all.none { e -> e.kind == com.wanderlust.app.domain.EventKind.TRANSPORT || e.kind == com.wanderlust.app.domain.EventKind.CHECK_IN })
        assertEquals(setOf("Matcha tasting in Uji", "Kaiseki dinner in Gion", "Kimono walk, Higashiyama", "Fushimi Inari Taisha", "Arashiyama Bamboo Grove"),
            all.map { e -> e.title }.toSet())
        // the AI assistant still sees the bookings, as a separate section
        assertTrue(ItineraryBuilder.asText(full).contains("Bookings:") && ItineraryBuilder.asText(full).contains("JL 30"))
        assertTrue(!ItineraryBuilder.asText(full, includeBookings = false).contains("JL 30"))
        val s = JournalSummarizer.summarize(app.repo.tripFullOnce(iceland)!!)
        assertTrue(s.stats.any { (k, v) -> k == "Journal entries" && v == "3" })
        assertTrue("waterfalls" in s.topWords)
    }
}

class VersionCompareTest {
    @org.junit.Test fun compares() {
        val c = com.wanderlust.app.update.AppUpdater.Companion::compareVersions
        org.junit.Assert.assertTrue(c("1.10.0", "1.9.2") > 0)
        org.junit.Assert.assertTrue(c("1.0.0", "1.0") == 0)
        org.junit.Assert.assertTrue(c("1.0.1", "1.0.1-debug") == 0)
        org.junit.Assert.assertTrue(c("2.0.0", "10.0.0") < 0)
    }
}
