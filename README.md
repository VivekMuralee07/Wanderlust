# Wanderlust

This app keeps all your travel history, flight and hotel tickets, and memories in one place.

Wanderlust is a native **Android app written in Kotlin with Jetpack Compose**. It keeps track of everything for a trip: flights and other transport, hotels, places, itinerary, checklists, journal and photos. From those it builds an illustrated day-by-day itinerary and counts down to take-off. An AI travel agent built on Claude answers your travel questions.

The data model and feature set follow the open-source [AdventureLog](https://github.com/seanmorley15/AdventureLog) project, rebuilt as an offline-first mobile app. No AdventureLog code is copied; it is a Django/SvelteKit web app under GPL-3.0.

## Screenshots

| Home | Today mode | Trip | Light theme | Bookings | Visual itinerary | Journal summary |
|---|---|---|---|---|---|---|
| ![](docs/screenshots/01_home.png) | ![](docs/screenshots/15_today_mode.png) | ![](docs/screenshots/02_trip_overview.png) | ![](docs/screenshots/12_light_overview.png) | ![](docs/screenshots/03_trip_bookings.png) | ![](docs/screenshots/04_visual_itinerary.png) | ![](docs/screenshots/05_journal_summary.png) |

| Directions | Spending | Split bills | Document vault | Quick facts | Year in travel | Cabin or check-in |
|---|---|---|---|---|---|---|
| ![](docs/screenshots/19_plan_directions.png) | ![](docs/screenshots/22_money_charts.png) | ![](docs/screenshots/23_money_split.png) | ![](docs/screenshots/24_vault.png) | ![](docs/screenshots/25_quick_facts.png) | ![](docs/screenshots/27_year_stats.png) | ![](docs/screenshots/31_cabin_tags.png) |

*(Rendered with Robolectric from the real screens, using sample data.)*

## Features

| Feature | Details |
|---|---|
| **Design** | **Photo-led**: each trip gets a cover photo of its destination automatically (from Wikimedia, with credit; your own cover always wins). **Trip colours**: buttons, tabs and highlights inside a trip take their colour from its cover photo. Calm solid cards, category icons for expenses and places, and an add button that hides while you scroll. Five-tab trip screen (Overview · Plan · Bookings · Money · Memories) with a pinned tab bar and a cover that collapses into a compact title bar. **Today mode** on Home during a trip: what's next and when, today's plan, weather, departures, tonight's hotel and one-tap actions. **Light / dark / follow system** themes, plus **Material You** colours. Fraunces and Inter typefaces. Trip cards expand into the trip screen. **Swipe left to delete** with Undo. Animated tabs and checklist. First-launch setup. Tablet and landscape layouts. |
| **Striking home screen** | Animated aurora background with twinkling stars, a plane flying along a dashed route, a hero card for your next trip with a **live countdown (days · hrs · min · sec)**, a carousel of upcoming trips, quick actions, travel stats, a polaroid-style memories strip and "Relive" for past trips. |
| **Trips** (AdventureLog *Collections*) | Name, destination, dates, description, cover photo or a generated gradient "postcard" in 7 colour themes. Filters: upcoming, planning, past, archived. |
| **Flight & transport tickets** (AdventureLog *Transportation*) | Plane, train, bus, car, ferry and more. Fields: flight number, from/to with airport codes, departure/arrival, booking ref (PNR), seat, gate. Shown as **boarding-pass cards**. |
| **Hotel tickets** (AdventureLog *Lodging*) | Hotel, hostel, Airbnb-style stays and more. Fields: check-in/out, reservation number, rating. Shown as key-card style cards with a night count. |
| **Bookings section** | Flights, transport and hotels are kept apart from the itinerary. Add them by **uploading files** (e-tickets, boarding passes, hotel confirmations as PDFs or photos, several at once; AI creates one booking per flight or stay) or **by hand**, from the top of the Bookings tab or each section's *Upload* / *＋ Add*. Files are copied into private app storage and open with one tap. You can also share a ticket PDF into the app. |
| **AI import (tickets, hotels, itineraries)** | Upload **several images and/or PDFs at once**. Claude splits them into individual flights and stays, each with its own original file attached. An **itinerary** (travel-agent PDF, screenshots, photos of a printed plan) also fills in the places to visit and each day's activities. You tick what to keep in a preview before saving. Also available inside the flight/hotel editors (*Auto-fill with AI*): extra bookings found in the files are offered as separate bookings. Files with no booking (for example the itinerary itself) are kept as **trip documents**. |
| **Visual itinerary** | A day-by-day timeline built **only from the itinerary**: activities and planned places, uploaded from an itinerary file or added by hand. Bookings are not mixed in. When an itinerary file mentions flights or hotels, they become itinerary activities (for example "✈️ BR 18 · DEL → TPE", "🏨 Check in · …"), not bookings. 7 switchable styles. **Export as a designed multi-page PDF**, or share as text. |
| **Places** (AdventureLog *Locations/Visits*) | 15 categories, rating, visited flag, visit time. **Search on OpenStreetMap (Nominatim)**, the same geocoder AdventureLog uses, to get coordinates, city and country. Each place gets a **photo** from Wikimedia (free licences): a nearby Wikipedia article, the place's Wikidata image, a Wikipedia search (also in the local language), or Commons photos taken at the spot. Names are matched loosely (spelling variants) and must be near the pin; photos are cached on the phone and places without one are retried weekly. |
| **Maps** | Interactive OpenStreetMap on each trip and on "Your world", with a **search bar on the map**: search any place, preview it, and add it to a trip with a category in one tap. Pins are coloured by visited or planned. The trip map opens centred on its destination, draws a **route line through your planned places in visit order**, and a tapped pin shows the place's photo and a **directions button from the previous stop** (or that night's hotel). |
| **World stats** (AdventureLog *World travel*) | **Add countries from past trips** (searchable list, optional year): they are shaded on the world map. Tap any pin or shaded country to see details, mark it visited, or **remove** it. Countries with flags, places visited, travel days, flights, other rides, hotel nights, favourite kinds of places. |
| **Itinerary activities** (AdventureLog *Itinerary items*) | Custom activities per day with start/end time, emoji and an "optional" flag. **Rearrange** (Plan tab): drag ⠿ to reorder a day's activities, or move one to another day; new activities still slot in by time. **Clear itinerary** (Itinerary tab) deletes the planned activities and places, and optionally flights, stays and trip documents, so you can import a fresh one. The AI import also has a **Replace the current itinerary** switch. Expenses, journal, checklist and photos are never touched. |
| **Checklists** | A packing list is created automatically for each new trip. You can add more lists (To-do…) and track progress. **AI packing list**: Claude suggests what to pack for this trip from the destination, dates, length, weather, planned activities and bookings (rain gear, plug adapter type, hiking boots, passport…), grouped into Documents, Clothing, Toiletries, Health, Electronics, Gear and To-do; you tick what to add. |
| **Cabin or check-in** (packing list) | When the trip has flights, each packing item gets a **🎒 Cabin / 🧳 Check-in / ↔️ Either** tag. Tap a tag to change it or to see why. Suggestions follow the security and dangerous-goods rules every airline uses: power banks, spare lithium batteries, vapes and lighters go in the cabin only; knives, scissors, tools and trekking poles go in checked bags; liquids over 100 ml are checked; documents, medicines and electronics are best in the cabin. If you choose a bag that breaks a rule, the tag turns into a ⚠️ warning. A **Cabin or check-in** card lists each airline on the trip, found from the flight number (40 airlines: Air India, IndiGo, EVA Air, Emirates, Singapore, Lufthansa, BA, United…). It shows that airline's economy cabin allowance, its own power-bank rules (e.g. no charging on board on Taiwanese, Singapore, Cathay and Emirates flights), the checked allowance read from your ticket ("2PC", "30 kg"), and a link to the airline's baggage page. |
| **Directions between stops** | In the Plan tab and the visual itinerary, each pair of mapped stops shows an estimated walk or ride ("🚶 ≈ 9 min walk · 700 m", "🚕 ≈ 24 min by car / transit · 6 km"; estimated from distance, no routing service). Every stop has a **Navigate** button that opens Google Maps with directions **from the previous stop** (the first stop of a day starts from that night's hotel; otherwise from where you are); activities named after a planned place use its location. Home's Today card has a **Go** button for what's next. |
| **Quick facts** (trip overview) | For each country on the trip: **local time** and the difference from yours, a **currency converter** (home ↔ local, with a quick table), **plug types and voltage** with whether you need an adapter, **emergency numbers** (tap to dial), which side traffic drives on, and **tipping** customs. Offline guide for 120 countries. |
| **Document vault** (Settings → Travel documents) | Passports, visas, travel insurance, ID cards, driving licences and more, with number (masked until tapped), dates and an attached scan. **Expiry reminders** (passports 6, 3 and 1 month before; others 2 months and 2 weeks), and a check against upcoming trips: a document that expires before or during a trip, or a passport with less than 6 months' validity after it. The trip overview shows a warning when one applies. Stored only on the phone. |
| **Trip & year stats** | Per trip (overview → *Trip stats*) and **Your year in travel** (World tab): nights away, countries, cities, flights, **km flown** and km by train/bus/road (straight-line, airports and stations located by name), places visited, photos, spending, most expensive day, top category, longest trip. **Share card**: a 1080×1350 image for chats and social media. |
| **Travel journal** (AdventureLog *Notes*) | Daily entries with mood, text and a photo. |
| **Journal summary** | Works offline: headline, stats, mood timeline, snapshots, highlights, category breakdown and "words of the trip". **AI story**: Claude turns your entries into a short written recap with highlights and day by day. |
| **AI travel agent** | A chat that **streams answers as they are written**, keeps your conversation between sessions, sees your trips and can **act on them**. It can add itinerary items, checklist items and places, and it uses **web search** for visas, opening hours, weather and events. |
| **Backup & restore** | *Settings → Backup & restore* exports everything into one `.zip`: trips, bookings, tickets, journals, expenses and photos (never the API key). Save it to Google Drive or anywhere you like, and restore it on the same phone or a new one (file paths are remapped). Optional **automatic daily or weekly backup** to a file you pick. Android's Google backup also covers the database and tickets. |
| **Reminders** | Notifications 7, 3 and 1 days before a trip; **flight check-in 24 h** before (with **Check in** and **Show ticket** buttons) and **leave for the airport** 2, 3 or 4 h before departure (your choice in Settings); train/bus 1 h before; hotel check-in and check-out days; travel document expiry. Rescheduled automatically when trips change and after a reboot. Tapping one opens the trip. |
| **Widgets** | **Countdown**: days to your next trip, or "Day X of Y" while you travel. **Today on your trip**: the next activity and its time, what follows, and today's weather; refreshes as your plan changes. |
| **Expenses** | Per-trip expense tracker in any currency, converted to your home currency (rates from open.er-api.com, cached for offline use). Budget bar, per-day average, a **category donut** and **spending by day** bars against your daily budget. **Split with travel companions**: add who you're travelling with, choose who paid and who shares each expense, and see your share and **who owes whom** in the fewest transfers. **Import receipts & bills**: upload PDFs and/or photos (receipts, invoices, hotel folios, card statements), several at once. AI creates one expense per purchase with merchant, total, currency, date, category and notes, converts it to your home currency and attaches the original file; you review the list before saving. In the expense editor, *Scan receipt / PDF* fills in the form and offers to add any other expenses found in the same file. |
| **Weather** | **Forecast per city for the whole trip**: the overview has one card per city on the trip (e.g. Kaohsiung, Alishan, Taipei), each showing **every date of the trip**, not only the days you're there. Each date shows weather, high/low and chance of rain, and the days the itinerary puts you in that city are highlighted. The plan also shows weather for **every place you're visiting, each day**. Places in the same city share one entry, for example "Dec 23: ☀️ Taipei 24°/18° · 🌧️ Jiufen 19°/14°". Each planned place gets its own badge, and while you travel there's a **Today's weather** card (overview) and line (home). Places without coordinates, such as those from AI import, are located automatically, which also puts them on the map. Days without places use that night's hotel or that day's arrival city. Hotel and station matches far from the trip are ignored (e.g. a same-named hotel on another continent), and a whole-country destination such as "Taiwan" uses its main city rather than the country's mountainous centre. The icon is the **main weather of the day** (from 8 am–8 pm hourly data; rain, snow, storms or fog count when they last 3+ hours), not the worst hour, and 💧 is the **average chance of rain from 8 am to 8 pm**. Forecasts are for each place's **real height** (elevations from Open-Meteo; a mountain stop and the town below get separate forecasts) and refresh **every hour**. Open-Meteo forecast within 16 days, "typical" (same dates last year) beyond that. Shown on the overview, the itinerary tab, the visual itinerary and the PDF. |
| **Add to calendar** | Writes the trip, flights, hotel stays, timed activities and place visits into a calendar on your phone (for example Google Calendar). Running it again replaces the earlier events, and you can remove them. You can also share a standard `.ics` file. |
| **App lock** | Optional fingerprint, face or screen-PIN lock, re-locking after a minute in the background. The Anthropic API key is encrypted with an Android Keystore key. |
| **In-app updates** | Settings → *App updates* (plus a banner on Home). Sideloaded installs check this repo's latest **GitHub Release**, download the APK, verify it is the same app, signed with the same key and newer, then open Android's installer. Installs from Google Play use **Google Play In-App Updates**. Automatic check at most every 12 h (can be turned off). |
| **Memories / Google Photos** | **Find trip photos**: Wanderlust looks through the photos on your phone for ones taken on the trip's dates, files them under each trip day and, when a photo has a location, the planned place it was taken at; you pick which to add. Memories are grouped by trip day. Add photos with the Android photo picker too (their date is kept). On devices where Google Photos is the cloud media app, your Google Photos library shows up in the picker. You can also **share photos from Google Photos straight into a trip** with Share → Wanderlust. |

### About Google Photos

Since March 2025 the Google Photos Library API no longer lets third-party apps read a user's whole library. The only official option left is the Photos *Picker* API, which needs your own Google Cloud OAuth client. Wanderlust uses two routes that need no setup instead:
1. The Android system photo picker, which includes Google Photos cloud media on supported devices.
2. The share sheet from Google Photos.

The Memories tab also has an "Open Google Photos" button.

## AI setup (Claude)

The AI features use the official **Anthropic Java SDK** (`com.anthropic:anthropic-java`), called from Kotlin.

1. Get an API key at <https://console.anthropic.com/settings/keys>.
2. In the app, go to **Home → ⚙️ Settings**, paste the key and choose a model. The default is Claude Opus 5.5; Sonnet 5.5 and Haiku 5.5 are faster and cheaper.

The key is stored only on the device; app backup is turned off. It is sent only to `api.anthropic.com`. Without a key, every other feature still works.

How the agent works (`app/src/main/java/com/wanderlust/app/ai/`):
- It runs a manual tool-use loop on the Messages API. Client tools (`list_trips`, `get_trip_details`, `add_itinerary_item`, `add_checklist_item`, `add_place`) read and write the on-device Room database. Anthropic's server-side `web_search` tool is enabled.
- The full conversation, including thinking and tool blocks, is passed back unchanged on each turn. `pause_turn` and `refusal` stop reasons are handled. The server-side refusal fallback (beta) is on for Opus 5.5 and Sonnet 5.5.
- Tickets are sent as base64 `document` blocks (PDF) or `image` blocks.

## Building

Requirements: JDK 17+, Android SDK with platform 36. Android Studio Ladybug or newer works.

```bash
./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # logic tests + Robolectric screenshots in app/build/screenshots/
```

minSdk 26 (Android 8.0), targetSdk 36.

## Publishing updates (in-app updater)

Releases are built and published by GitHub Actions (`.github/workflows/release.yml`). The app finds them on its own.

**One-time setup**
1. Create your release signing key and **keep it safe**. Every future update must be signed with this same key.
   ```bash
   keytool -genkeypair -v -keystore wanderlust-release.jks -alias wanderlust \
           -keyalg RSA -keysize 4096 -validity 10000
   ```
2. In GitHub, go to **Settings → Secrets and variables → Actions** and add these secrets:
   - `KEYSTORE_BASE64`: output of `base64 -w0 wanderlust-release.jks` (macOS: `base64 -i wanderlust-release.jks`)
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS` (e.g. `wanderlust`), `KEY_PASSWORD`
3. Publish the first release, then install that APK from the Releases page. If you have an older copy that was signed with a different key (any copy you didn't install from Releases), uninstall it first. Android won't update an app across different signing keys.

**Each update**
```bash
git tag v1.1.0
git push origin v1.1.0
```
The workflow sets `versionName` to 1.1.0 and `versionCode` to 10100, builds a signed APK and attaches it to a new GitHub Release with generated notes. You can edit the notes on GitHub; the app shows them. Installed apps offer the update within 12 hours, or right away with **Settings → Check now**.

To build a signed release locally, create a git-ignored `keystore.properties` in the project root:
```properties
storeFile=wanderlust-release.jks
storePassword=...
keyAlias=wanderlust
keyPassword=...
```
Then run `./gradlew :app:assembleRelease -PversionName=1.1.0 -PversionCode=10100`.

Debug builds install as `com.wanderlust.app.debug`, next to the release app, and don't self-update.

## Architecture

```
app/src/main/java/com/wanderlust/app/
├── data/        Room entities + DAO, repository, file store (attachments/photos), settings, Nominatim geocoder
├── domain/      ItineraryBuilder (day-by-day timeline), countdowns, JournalSummarizer
├── ai/          ClaudeService (chat agent, ticket extraction, journal story), AgentTools
├── backup/      BackupManager (zip export/restore, scheduled backups)
├── expenses/    expense tracker, exchange rates
├── reminders/   notification scheduling
├── widget/      countdown home-screen widget (Glance)
├── weather/     Open-Meteo forecasts
├── calendar/    calendar provider + .ics export
├── update/      AppUpdater (GitHub Releases / Google Play in-app updates) + update UI
└── ui/
    ├── home/        animated landing page
    ├── trips/       trip list, trip detail tabs, boarding-pass / stay cards
    ├── editors/     trip, transport, lodging, place, activity, journal editors
    ├── itinerary/   visual itinerary + PDF exporter
    ├── journal/     journal summary
    ├── assistant/   AI chat
    ├── world/       stats + OpenStreetMap
    ├── importing/   scan ticket, share-to-app import
    └── settings/
```

Libraries: Jetpack Compose (Material 3), Navigation Compose, Room, WorkManager, Glance, AndroidX Biometric, Coil 3, osmdroid, Anthropic Java SDK, Google Play In-App Updates.

Database changes go through Room migrations (`autoMigrations` in `Database.kt`, schemas in `app/schemas/`), and `MigrationTest` upgrades a real v1 database. Never use destructive migrations: updates must keep users' data.

Weather by [Open-Meteo](https://open-meteo.com) · Place photos from [Wikipedia](https://www.wikipedia.org) / Wikimedia Commons (free licences; credit shown on each photo) · Exchange rates by [ExchangeRate-API](https://www.exchangerate-api.com)

Maps © OpenStreetMap contributors. Country outlines: Natural Earth (public domain). Fonts: Fraunces and Inter (SIL Open Font License, see `app/src/main/assets/licenses`).
