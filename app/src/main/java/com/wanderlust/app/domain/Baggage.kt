package com.wanderlust.app.domain

import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.Transport
import com.wanderlust.app.data.TransportType
import java.net.URLEncoder

/**
 * Cabin bag vs checked bag. It has two parts:
 *  - item rules: the security and dangerous-goods rules (ICAO/IATA, TSA, EU) that every airline follows. Examples:
 *    lithium power banks and spare batteries only in the cabin; knives, scissors and tools in the hold;
 *    liquids over 100 ml checked.
 *  - airline rules: each carrier's economy cabin allowance and its own power-bank rules, found from the
 *    flight number (e.g. "BR 18" → EVA Air). Allowances vary by fare and route, so the official page is linked.
 */
object Baggage {

    enum class Bag(val label: String, val emoji: String) {
        CABIN("Cabin", "🎒"), CHECKED("Check-in", "🧳"), EITHER("Either", "↔️");
        companion object { fun of(v: String?) = entries.firstOrNull { it.name.equals(v, true) } }
    }

    /** [must]: a safety rule, not a preference. If the user overrides it, the app warns them. */
    data class Advice(val bag: Bag, val must: Boolean, val reason: String)

    data class Airline(
        val code: String, val name: String, val cabin: String,
        val powerBank: String? = null, val url: String? = null,
    ) {
        val rulesUrl: String get() = url ?: "https://www.google.com/search?q=" + URLEncoder.encode("$name baggage allowance official", "UTF-8")
    }

    // ---- Item rules (keyword → advice). They are checked in order, and the first match wins.
    private data class Rule(val pattern: Regex, val advice: Advice)
    private fun r(words: String, bag: Bag, must: Boolean, reason: String) =
        Rule(Regex("\\b(?:$words)", RegexOption.IGNORE_CASE), Advice(bag, must, reason))

    private const val LIQUIDS = "Liquids, gels and aerosols over 100 ml must go in checked luggage. Smaller ones can stay in the cabin in a 1 L clear bag."
    private val rules = listOf(
        r("power ?banks?|portable charger|battery pack|spare batter|batteries|lithium|li-ion|e-?cig|vapes?|vaping", Bag.CABIN, true,
            "Lithium batteries and power banks are not allowed in checked bags: carry them in the cabin (up to 100 Wh; 100–160 Wh needs airline approval)."),
        r("lighters?|matches|matchbox", Bag.CABIN, true, "One small lighter or box of safety matches is allowed on your person only. Never in checked bags."),
        r("knife|knives|scissors|razor blades?|safety razor|straight razor|box cutter|multi-?tool|swiss army|pocket ?knife|corkscrew|screwdriver|hammer|wrench|pliers|tools?\\b|tent pegs?|trekking poles?|hiking poles?|walking poles?|ski poles?|baseball bat|cricket bat|golf clubs?|hockey stick|ice axe|crampons?|dumbbells?|handcuffs",
            Bag.CHECKED, true, "Sharp objects, tools and sports gear like this are not allowed through cabin security. Pack them in your checked bag."),
        r("passports?|\\bids?\\b|id card|visas?|boarding pass|pass\\b|vouchers?|tickets?|itinerary|documents?|insurance|copies|wallet|cash|money|currency|credit cards?|debit cards?|forex|keys|jewel|watch|valuables",
            Bag.CABIN, false, "Keep documents, money and valuables with you. Checked bags can be delayed or lost."),
        r("medication|medicines?|medicine|pills|tablets for|prescriptions?|insulin|inhaler|epipen|first.?aid",
            Bag.CABIN, false, "Keep medicines in your cabin bag (liquid medicines over 100 ml are allowed with a prescription or note)."),
        r("laptops?|macbook|tablets?|ipad|kindle|e-?reader|cameras?|gopro|drones?|phones?|headphones?|earphones?|earbuds|airpods|hard drive|ssd|nintendo|switch console",
            Bag.CABIN, false, "Electronics with batteries are safest in the cabin. Many airlines ask that they not go in the hold, and they're fragile and valuable."),
        r("chargers?|cables?|adapters?|plugs?", Bag.CABIN, false, "Handy to have in the cabin to charge on board or on arrival."),
        r("neck pillow|travel pillow|eye ?mask|ear ?plugs|snacks?|water bottle|glasses|sunglasses|contact lens|book|pen\\b",
            Bag.CABIN, false, "Useful during the flight. Water bottles must be empty at security."),
        r("shampoo|conditioner|body ?wash|shower gel|sunscreen|sun ?cream|sunblock|lotion|moisturi[sz]er|perfume|cologne|fragrance|aftershave|toiletr|liquids?|gels?\\b|creams?\\b|toothpaste|mouthwash|hand sanitizer|sanitiser|aerosol|spray|insect repellent|mosquito repellent|bug spray|hair ?spray|wine|alcohol|liquor|whisk(?:e)?y|vodka|sauce|honey|jam\\b|pickle|oil\\b|nail polish",
            Bag.CHECKED, false, LIQUIDS),
    )

    /** The suggestion for an item, from the item rules only. */
    fun suggest(name: String): Advice =
        rules.firstOrNull { it.pattern.containsMatchIn(name) }?.advice
            ?: Advice(Bag.EITHER, false, "No special rule: pack it in whichever bag has room.")

    /** The bag the item goes in: the user's choice, otherwise the suggestion. */
    fun bagOf(item: ChecklistItem): Bag = Bag.of(item.bag) ?: suggest(item.name).bag

    /** A warning when the user's choice breaks a safety rule. */
    fun conflict(item: ChecklistItem): String? {
        val chosen = Bag.of(item.bag) ?: return null
        val s = suggest(item.name)
        return if (s.must && chosen != s.bag) s.reason else null
    }

    /** Lists that are about packing (To-do lists don't get bag tags). */
    fun isPackingList(listName: String) = !listName.contains("to-do", true) && !listName.contains("todo", true)

    fun flights(transports: List<Transport>) = transports.filter { TransportType.of(it.type) == TransportType.PLANE }

    // ---- Airline rules. These are economy allowances, checked against each airline's baggage page (Dec 2026).
    private const val TW_PB = "Power banks: cabin only, and you may not use or charge them during the flight (Taiwan CAA rule)."
    private const val KR_PB = "Power banks: keep them with you, not in the overhead bin, with terminals taped or each in its own plastic bag (Korean rule)."
    private const val NO_USE = "Power banks: cabin only, and you may not use or charge them on board."
    val airlines: List<Airline> = listOf(
        Airline("AI", "Air India", "1 bag up to 7 kg (55×40×20 cm) + 1 personal item up to 3 kg",
            url = "https://www.airindia.com/in/en/travel-information/baggage-guidelines/cabin-baggage.html"),
        Airline("IX", "Air India Express", "1 bag up to 7 kg (55×35×25 cm)"),
        Airline("6E", "IndiGo", "1 bag up to 7 kg (55×35×25 cm) + 1 small personal item"),
        Airline("SG", "SpiceJet", "1 bag up to 7 kg (55×35×25 cm)"),
        Airline("QP", "Akasa Air", "1 bag up to 7 kg (56×36×23 cm) + 1 small personal item"),
        Airline("BR", "EVA Air", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 personal item (40×30×10 cm). Business: 2 bags.", TW_PB,
            "https://www.evaair.com/en-us/fly-prepare/baggage/free-baggage/carry-on-baggage/"),
        Airline("CI", "China Airlines", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 small item. Business: 2 bags.", TW_PB),
        Airline("JX", "STARLUX", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 small item", TW_PB),
        Airline("AE", "Mandarin Airlines", "Economy: 1 bag up to 7 kg (56×36×23 cm)", TW_PB),
        Airline("B7", "UNI Air", "Economy: 1 bag up to 7 kg (56×36×23 cm)", TW_PB),
        Airline("IT", "Tigerair Taiwan", "Cabin bags up to 10 kg in total (54×38×23 cm)", TW_PB),
        Airline("CX", "Cathay Pacific", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 small item", NO_USE),
        Airline("UO", "HK Express", "Cabin bags up to 7 kg in total (56×36×23 cm)", NO_USE),
        Airline("SQ", "Singapore Airlines", "Economy: 1 bag up to 7 kg (115 cm total) + 1 small item", NO_USE),
        Airline("TR", "Scoot", "Cabin bags up to 10 kg in total (bag 54×38×23 cm + 1 small item)", NO_USE),
        Airline("TG", "Thai Airways", "Economy: 1 bag up to 7 kg (56×45×25 cm)", NO_USE),
        Airline("MH", "Malaysia Airlines", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 small item"),
        Airline("AK", "AirAsia", "Cabin bags up to 7 kg in total (bag 56×36×23 cm + 1 small item)", NO_USE),
        Airline("VJ", "Vietjet", "Cabin bags up to 7 kg (56×36×23 cm)"),
        Airline("EK", "Emirates", "Economy: 1 bag up to 7 kg (55×38×20 cm)",
            "Power banks: one only (under 100 Wh), cabin only, and you may not use or charge it on board."),
        Airline("QR", "Qatar Airways", "Economy: 1 bag up to 7 kg (50×37×25 cm) + 1 small item"),
        Airline("EY", "Etihad", "Economy: 1 bag up to 7 kg (56×36×23 cm) + 1 small item"),
        Airline("TK", "Turkish Airlines", "Economy: 1 bag up to 8 kg (55×40×23 cm) + 1 personal item"),
        Airline("LH", "Lufthansa", "Economy: 1 bag up to 8 kg (55×40×23 cm) + 1 personal item", NO_USE),
        Airline("LX", "SWISS", "Economy: 1 bag up to 8 kg (55×40×23 cm) + 1 personal item", NO_USE),
        Airline("OS", "Austrian", "Economy: 1 bag up to 8 kg (55×40×23 cm) + 1 personal item", NO_USE),
        Airline("BA", "British Airways", "1 bag up to 23 kg (56×45×25 cm) + 1 personal item (40×30×15 cm)"),
        Airline("AF", "Air France", "Economy: 12 kg in total for 1 bag (55×35×25 cm) + 1 personal item"),
        Airline("KL", "KLM", "Economy: 12 kg in total for 1 bag (55×35×25 cm) + 1 personal item"),
        Airline("JL", "Japan Airlines", "10 kg in total for 1 bag (55×40×25 cm) + 1 personal item"),
        Airline("NH", "ANA", "10 kg in total for 1 bag (55×40×25 cm) + 1 personal item"),
        Airline("KE", "Korean Air", "Economy: 10 kg in total for 1 bag (55×40×20 cm) + 1 personal item", KR_PB),
        Airline("OZ", "Asiana Airlines", "Economy: 10 kg in total for 1 bag (55×40×20 cm) + 1 personal item", KR_PB),
        Airline("7C", "Jeju Air", "Cabin bags up to 10 kg in total (55×40×20 cm)", KR_PB),
        Airline("UA", "United Airlines", "1 bag (56×35×23 cm, no weight limit on most routes) + 1 personal item. Basic Economy may allow a personal item only."),
        Airline("AA", "American Airlines", "1 bag (56×35×23 cm, no weight limit on most routes) + 1 personal item"),
        Airline("DL", "Delta", "1 bag (56×35×23 cm, no weight limit on most routes) + 1 personal item"),
        Airline("WN", "Southwest", "1 bag (61×41×25 cm) + 1 personal item",
            "Power banks: they must stay visible (not in the overhead bin) while in use."),
        Airline("FR", "Ryanair", "Free: 1 small bag under the seat (40×20×25 cm). A 10 kg cabin bag needs Priority."),
        Airline("U2", "easyJet", "Free: 1 under-seat bag (45×36×20 cm). A large cabin bag needs Up Front, Extra Legroom or Plus."),
    )

    /** The airline for a flight, from its flight number ("BR 18", "6E2041") or the carrier name. */
    fun airlineFor(t: Transport): Airline? {
        val code = Regex("^\\s*([A-Z0-9]{2})\\s*-?\\s*\\d{1,4}", RegexOption.IGNORE_CASE).find(t.flightNumber)?.groupValues?.get(1)?.uppercase()
        code?.let { c -> airlines.firstOrNull { it.code == c }?.let { return it } }
        val n = t.name.trim()
        if (n.isEmpty()) return null
        return airlines.firstOrNull { it.name.equals(n, true) || n.contains(it.name, true) }
    }

    /** The checked allowance written on the ticket ("Baggage 2PC", "30 kg", "1 x 23kg"), if the booking has one. */
    fun ticketAllowance(t: Transport): String? {
        val text = "${t.notes} ${t.seat}"
        Regex("\\b(\\d)\\s?(?:x\\s?)?(\\d{2})\\s?kg\\b", RegexOption.IGNORE_CASE).find(text)?.let { return "${it.groupValues[1]} × ${it.groupValues[2]} kg" }
        Regex("\\b(\\d)\\s?(?:PC|PCS|pieces?)\\b", RegexOption.IGNORE_CASE).find(text)?.let { return "${it.groupValues[1]} piece${if (it.groupValues[1] == "1") "" else "s"}" }
        Regex("\\b(\\d{1,2})\\s?kg\\b", RegexOption.IGNORE_CASE).find(text)?.let { return "${it.groupValues[1]} kg" }
        return null
    }

    /** One line per airline on the trip, with the flights it operates. */
    data class FlightRules(val airline: Airline?, val flights: List<Transport>, val label: String, val checked: String?)

    fun rulesFor(transports: List<Transport>): List<FlightRules> =
        flights(transports).sortedBy { it.departure }.groupBy { airlineFor(it)?.code ?: it.name.ifBlank { it.flightNumber }.trim() }
            .map { (_, fs) ->
                val a = airlineFor(fs.first())
                val numbers = fs.map { it.flightNumber.ifBlank { "${it.fromCode.ifBlank { it.fromLocation }}→${it.toCode.ifBlank { it.toLocation }}" } }.filter { it.isNotBlank() }
                FlightRules(a, fs, listOfNotNull(a?.name ?: fs.first().name.ifBlank { null }, numbers.joinToString(", ").ifBlank { null }).joinToString(" · ").ifBlank { "Flight" },
                    fs.firstNotNullOfOrNull { ticketAllowance(it) })
            }

    const val GENERAL = "Everywhere: liquids in the cabin max 100 ml each in one 1 L clear bag; power banks and spare batteries cabin only; knives, scissors over 6 cm and tools in checked bags."
}
