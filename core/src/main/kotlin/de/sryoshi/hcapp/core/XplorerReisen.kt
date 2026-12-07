package de.sryoshi.hcapp.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Xplorer: Reisen (API 0.94.1036 ff.) ─────────────────────────────────

object ReiseStatus {
    val alle = listOf("idea" to "Idee", "planned" to "Geplant", "booked" to "Gebucht", "underway" to "Unterwegs", "done" to "Abgeschlossen")
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

object StoppArt {
    val alle = listOf(
        "sight" to "Sehenswürdigkeit", "activity" to "Aktivität", "hike" to "Wanderung", "food" to "Essen und Trinken",
        "stay" to "Unterkunft", "transport" to "Anreise und Fahrt", "other" to "Sonstiges",
    )
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

object EtappenArt {
    val alle = listOf(
        "walk" to "Zu Fuß", "bike" to "Fahrrad", "car" to "Auto", "train" to "Zug", "bus" to "Bus", "plane" to "Flug", "ship" to "Schiff", "other" to "Sonstiges",
    )
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

object UnterkunftArt {
    val alle = listOf("hotel" to "Hotel", "apartment" to "Ferienwohnung", "hostel" to "Hostel", "hut" to "Hütte", "camping" to "Camping", "other" to "Sonstiges")
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

@Serializable
data class StoppTour(
    val key: String,
    val title: String = "",
    @SerialName("distance_m") val distanceM: Double? = null,
    @SerialName("walking_minutes") val walkingMinutes: Double? = null,
)

@Serializable
data class ReiseStopp(
    val id: Long,
    @SerialName("day_id") val dayId: Long = 0,
    val position: Int = 0,
    val kind: String = "sight",
    val name: String = "",
    val place: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("country_code") val countryCode: String = "",
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("duration_minutes") val durationMinutes: Int? = null,
    val url: String = "",
    val note: String = "",
    val tour: StoppTour? = null,
    @SerialName("lodging_id") val lodgingId: Long? = null,
    /** Nur in „Heute“: done, now, next, later. */
    val status: String = "",
)

@Serializable
data class ReiseTag(
    val id: Long,
    val position: Int = 0,
    val number: Int = 0,
    val date: String? = null,
    val title: String = "",
    val note: String = "",
    val stops: List<ReiseStopp> = emptyList(),
)

@Serializable
data class ReiseEtappe(
    val id: Long,
    @SerialName("from_stop_id") val fromStopId: Long = 0,
    @SerialName("to_stop_id") val toStopId: Long = 0,
    val mode: String = "car",
    @SerialName("departure_time") val departureTime: String? = null,
    @SerialName("arrival_time") val arrivalTime: String? = null,
    @SerialName("duration_minutes") val durationMinutes: Int? = null,
    @SerialName("distance_km") val distanceKm: String? = null,
    @SerialName("booking_ref") val bookingRef: String = "",
    val note: String = "",
)

@Serializable
data class ReiseUnterkunft(
    val id: Long,
    val kind: String = "hotel",
    val name: String = "",
    val place: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("country_code") val countryCode: String = "",
    @SerialName("check_in") val checkIn: String? = null,
    @SerialName("check_out") val checkOut: String? = null,
    val nights: Int? = null,
    val price: String? = null,
    val currency: String = "",
    val platform: String = "",
    @SerialName("booking_ref") val bookingRef: String = "",
    @SerialName("cancel_until") val cancelUntil: String? = null,
    val url: String = "",
    val note: String = "",
)

@Serializable
data class GastLink(
    val active: Boolean = false,
    val expired: Boolean = false,
    val url: String? = null,
    val until: String? = null,
    @SerialName("suggested_until") val suggestedUntil: String? = null,
)

@Serializable
data class ReiseGrenzen(
    val days: Int = 120,
    @SerialName("stops_per_day") val stopsPerDay: Int = 50,
    val legs: Int = 200,
    val lodgings: Int = 60,
)

/** Reise: die Liste liefert nur die Angaben bis [stopsCount], das Detail zusätzlich Tage, Etappen und Unterkünfte. */
@Serializable
data class Reise(
    val key: String,
    val title: String,
    val status: String = "idea",
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    val currency: String = "EUR",
    val note: String = "",
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("can_edit") val canEdit: Boolean = false,
    val owner: ShareUser? = null,
    @SerialName("days_count") val daysCount: Int? = null,
    @SerialName("stops_count") val stopsCount: Int? = null,
    val days: List<ReiseTag> = emptyList(),
    val legs: List<ReiseEtappe> = emptyList(),
    val lodgings: List<ReiseUnterkunft> = emptyList(),
    val limits: ReiseGrenzen = ReiseGrenzen(),
    @SerialName("guest_link") val guestLink: GastLink? = null,
) {
    fun stopp(id: Long): ReiseStopp? = days.firstNotNullOfOrNull { t -> t.stops.firstOrNull { it.id == id } }
}

@Serializable
data class ReiseHeute(
    val state: String = "no_dates",
    val date: String = "",
    @SerialName("days_until_start") val daysUntilStart: Int? = null,
    val day: ReiseTag? = null,
    @SerialName("next_stop") val nextStop: ReiseStopp? = null,
    val leg: ReiseEtappe? = null,
    val night: ReiseUnterkunft? = null,
    val arrivals: List<ReiseUnterkunft> = emptyList(),
    val departures: List<ReiseUnterkunft> = emptyList(),
)

@Serializable
data class ReiseTageErzeugt(val created: Int = 0, val trip: Reise)

class ReisePatch : FeldPatch() {
    fun title(v: String) = apply { text("title", v) }
    fun status(v: String) = apply { text("status", v) }
    fun startDate(v: String?) = apply { text("start_date", v) }
    fun endDate(v: String?) = apply { text("end_date", v) }
    fun currency(v: String) = apply { text("currency", v) }
    fun note(v: String) = apply { text("note", v) }
}

class TagPatch : FeldPatch() {
    fun date(v: String?) = apply { text("date", v) }
    fun title(v: String) = apply { text("title", v) }
    fun note(v: String) = apply { text("note", v) }
}

class StoppPatch : FeldPatch() {
    fun name(v: String) = apply { text("name", v) }
    fun kind(v: String) = apply { text("kind", v) }
    fun place(v: String) = apply { text("place", v) }
    fun latitude(v: Double?) = apply { zahl("latitude", v) }
    fun longitude(v: Double?) = apply { zahl("longitude", v) }
    fun countryCode(v: String) = apply { text("country_code", v) }
    fun startTime(v: String?) = apply { text("start_time", v) }
    fun durationMinutes(v: Int?) = apply { zahl("duration_minutes", v) }
    fun url(v: String) = apply { text("url", v) }
    fun note(v: String) = apply { text("note", v) }
    fun tourKey(v: String?) = apply { text("tour_key", v) }
    fun lodgingId(v: Long?) = apply { zahl("lodging_id", v) }
}

class EtappePatch : FeldPatch() {
    fun fromStop(v: Long) = apply { zahl("from_stop", v) }
    fun toStop(v: Long) = apply { zahl("to_stop", v) }
    fun mode(v: String) = apply { text("mode", v) }
    fun departureTime(v: String?) = apply { text("departure_time", v) }
    fun arrivalTime(v: String?) = apply { text("arrival_time", v) }
    fun distanceKm(v: String?) = apply { text("distance_km", v) }
    fun bookingRef(v: String) = apply { text("booking_ref", v) }
    fun note(v: String) = apply { text("note", v) }
}

class UnterkunftPatch : FeldPatch() {
    fun name(v: String) = apply { text("name", v) }
    fun kind(v: String) = apply { text("kind", v) }
    fun place(v: String) = apply { text("place", v) }
    fun checkIn(v: String?) = apply { text("check_in", v) }
    fun checkOut(v: String?) = apply { text("check_out", v) }
    fun price(v: String?) = apply { text("price", v) }
    fun currency(v: String) = apply { text("currency", v) }
    fun platform(v: String) = apply { text("platform", v) }
    fun bookingRef(v: String) = apply { text("booking_ref", v) }
    fun cancelUntil(v: String?) = apply { text("cancel_until", v) }
    fun url(v: String) = apply { text("url", v) }
    fun note(v: String) = apply { text("note", v) }
}

// ── Planungshilfen ──────────────────────────────────────────────────────

object PackArt {
    val alle = listOf(
        "clothing" to "Kleidung", "hygiene" to "Hygiene und Gesundheit", "electronics" to "Elektronik",
        "documents" to "Dokumente und Geld", "gear" to "Ausrüstung", "food" to "Verpflegung", "other" to "Sonstiges",
    )
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

@Serializable
data class PackStueck(
    val id: Long,
    val name: String,
    val quantity: Int = 1,
    val category: String = "other",
    val packed: Boolean = false,
    @SerialName("to_buy") val toBuy: Boolean = false,
    @SerialName("assigned_to") val assignedTo: Long? = null,
)

@Serializable
data class PackFortschritt(val packed: Int = 0, val total: Int = 0, val percent: Int = 0)

@Serializable
data class Packliste(val items: List<PackStueck> = emptyList(), val progress: PackFortschritt = PackFortschritt(), val limit: Int = 400)

@Serializable
data class PackEintrag(val name: String, val quantity: Int = 1, val category: String = "other")

@Serializable
data class PackVorlage(
    val id: String,
    @SerialName("template_id") val templateId: Long? = null,
    val name: String,
    val items: Int = 0,
    val entries: List<PackEintrag> = emptyList(),
)

@Serializable
data class PackVorlagen(
    @SerialName("built_in") val builtIn: List<PackVorlage> = emptyList(),
    val own: List<PackVorlage> = emptyList(),
)

@Serializable
data class PackAnwendung(
    val added: Int = 0,
    @SerialName("already_present") val alreadyPresent: Int = 0,
    val truncated: Boolean = false,
)

@Serializable
data class PackWetterNeu(val name: String, val reason: String = "")

@Serializable
data class PackWetter(
    val status: String = "ok",
    val added: List<PackWetterNeu> = emptyList(),
    @SerialName("already_present") val alreadyPresent: List<String> = emptyList(),
    val truncated: Boolean = false,
    val unavailable: Boolean = false,
)

class PackPatch : FeldPatch() {
    fun name(v: String) = apply { text("name", v) }
    fun quantity(v: Int) = apply { zahl("quantity", v) }
    fun category(v: String) = apply { text("category", v) }
    fun toBuy(v: Boolean) = apply { setze("to_buy", kotlinx.serialization.json.JsonPrimitive(v)) }
    fun assignedTo(v: Long?) = apply { zahl("assigned_to", v) }
}

@Serializable
data class IdeeStimmen(val up: Int = 0, val down: Int = 0, val score: Int = 0)

@Serializable
data class Idee(
    val id: Long,
    val title: String,
    val kind: String = "sight",
    val place: String = "",
    val url: String = "",
    val note: String = "",
    val status: String = "open",
    @SerialName("created_by") val createdBy: Long? = null,
    @SerialName("stop_id") val stopId: Long? = null,
    val votes: IdeeStimmen = IdeeStimmen(),
    @SerialName("my_vote") val myVote: Int = 0,
)

@Serializable
data class Ideen(val count: Int = 0, val results: List<Idee> = emptyList(), val limit: Int = 200)

@Serializable
data class IdeeUebernommen(val idea: Idee, val stop: ReiseStopp)

class IdeePatch : FeldPatch() {
    fun title(v: String) = apply { text("title", v) }
    fun kind(v: String) = apply { text("kind", v) }
    fun place(v: String) = apply { text("place", v) }
    fun url(v: String) = apply { text("url", v) }
    fun note(v: String) = apply { text("note", v) }
}

object KostenArt {
    val alle = listOf(
        "transport" to "Anreise und Verkehr", "lodging" to "Unterkunft", "food" to "Essen und Trinken", "activity" to "Aktivitäten und Eintritte",
        "shopping" to "Einkäufe und Souvenirs", "insurance" to "Versicherung und Gebühren", "other" to "Sonstiges",
    )
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

@Serializable
data class BudgetSumme(
    val planned: String? = null,
    val actual: String? = null,
    val difference: String? = null,
    @SerialName("percent_spent") val percentSpent: Double? = null,
    @SerialName("over_plan") val overPlan: Boolean = false,
)

@Serializable
data class BudgetPosten(
    val id: Long? = null,
    @SerialName("lodging_id") val lodgingId: Long? = null,
    val title: String = "",
    val planned: String? = null,
    val actual: String? = null,
    val currency: String = "",
    val converted: Boolean = false,
    @SerialName("from_lodging") val fromLodging: Boolean = false,
)

@Serializable
data class BudgetKategorie(
    val key: String,
    val name: String = "",
    val planned: String? = null,
    val actual: String? = null,
    @SerialName("percent_spent") val percentSpent: Double? = null,
    @SerialName("over_plan") val overPlan: Boolean = false,
    val items: List<BudgetPosten> = emptyList(),
)

@Serializable
data class Budget(
    val currency: String = "EUR",
    val summary: BudgetSumme = BudgetSumme(),
    val categories: List<BudgetKategorie> = emptyList(),
    @SerialName("without_rate") val withoutRate: List<BudgetPosten> = emptyList(),
    val limit: Int = 300,
)

@Serializable
data class Kosten(
    val id: Long,
    val category: String = "other",
    val title: String = "",
    val planned: String? = null,
    val actual: String? = null,
    val currency: String = "",
    val rate: String? = null,
    val date: String? = null,
    val note: String = "",
    @SerialName("paid_by") val paidBy: Long? = null,
    @SerialName("split_among") val splitAmong: List<Long> = emptyList(),
)

class KostenPatch : FeldPatch() {
    fun category(v: String) = apply { text("category", v) }
    fun title(v: String) = apply { text("title", v) }
    fun planned(v: String?) = apply { text("planned", v) }
    fun actual(v: String?) = apply { text("actual", v) }
    fun currency(v: String) = apply { text("currency", v) }
    fun rate(v: String?) = apply { text("rate", v) }
    fun date(v: String?) = apply { text("date", v) }
    fun note(v: String) = apply { text("note", v) }
    fun paidBy(v: Long?) = apply { zahl("paid_by", v) }
    fun splitAmong(v: List<Long>) = apply {
        setze("split_among", kotlinx.serialization.json.JsonArray(v.map { kotlinx.serialization.json.JsonPrimitive(it) }))
    }
}

@Serializable
data class AbrechnungPerson(val user: ShareUser, val paid: String? = null, val share: String? = null, val balance: String? = null)

@Serializable
data class AbrechnungUeberweisung(val from: ShareUser, val to: ShareUser, val amount: String? = null)

@Serializable
data class AbrechnungOffen(val title: String = "", val amount: String? = null, val currency: String = "")

@Serializable
data class Abrechnung(
    val currency: String = "EUR",
    @SerialName("has_data") val hasData: Boolean = false,
    val people: List<AbrechnungPerson> = emptyList(),
    val transfers: List<AbrechnungUeberweisung> = emptyList(),
    @SerialName("without_payer") val withoutPayer: List<AbrechnungOffen> = emptyList(),
    @SerialName("without_rate") val withoutRate: List<AbrechnungOffen> = emptyList(),
)

object DokumentArt {
    val alle = listOf(
        "passport" to "Reisepass oder Ausweis", "visa" to "Visum oder Einreise", "ticket" to "Ticket oder Fahrkarte", "booking" to "Buchungsbestätigung",
        "insurance" to "Versicherung", "vaccination" to "Impf- oder Gesundheitsnachweis", "other" to "Sonstiges",
    )
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

@Serializable
data class AblaufHinweis(val level: String = "yellow", val text: String = "")

@Serializable
data class ReiseDokument(
    val id: Long,
    val title: String,
    val kind: String = "other",
    @SerialName("original_name") val originalName: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    @SerialName("valid_until") val validUntil: String? = null,
    val note: String = "",
    val shared: Boolean = false,
    @SerialName("is_mine") val isMine: Boolean = false,
    @SerialName("expiry_warning") val expiryWarning: AblaufHinweis? = null,
)

@Serializable
data class ReiseDokumente(val count: Int = 0, val results: List<ReiseDokument> = emptyList(), val limit: Int = 100, @SerialName("max_bytes") val maxBytes: Long = 0)

@Serializable
data class TagebuchEintrag(
    val id: Long,
    val date: String = "",
    val text: String = "",
    val private: Boolean = false,
    val author: Long? = null,
    @SerialName("author_name") val authorName: String? = null,
    val mine: Boolean = false,
)

class TagebuchPatch : FeldPatch() {
    fun date(v: String) = apply { text("date", v) }
    fun text(v: String) = apply { text("text", v) }
    fun private(v: Boolean) = apply { setze("private", kotlinx.serialization.json.JsonPrimitive(v)) }
}

@Serializable
data class LiveAndere(
    @SerialName("user_id") val userId: Long,
    val name: String = "",
    val latitude: Double,
    val longitude: Double,
    @SerialName("accuracy_m") val accuracyM: Double? = null,
    @SerialName("age_minutes") val ageMinutes: Int = 0,
    val stale: Boolean = false,
)

@Serializable
data class LiveZustand(
    val sharing: Boolean = false,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("durations_hours") val durationsHours: List<Int> = listOf(1, 2, 4, 8),
    val others: List<LiveAndere> = emptyList(),
)

@Serializable
data class ReiseFreigabe(val editors: List<ShareUser> = emptyList(), val viewers: List<ShareUser> = emptyList())

// ── Wetter ──────────────────────────────────────────────────────────────

@Serializable
data class WetterTag(
    @SerialName("day_id") val dayId: Long? = null,
    @SerialName("day_number") val dayNumber: Int? = null,
    val place: String? = null,
    val date: String? = null,
    val kind: String? = null,
    val reason: String? = null,
    val description: String? = null,
    @SerialName("temp_max") val tempMax: Double? = null,
    @SerialName("temp_min") val tempMin: Double? = null,
    @SerialName("precipitation_probability") val precipitationProbability: Double? = null,
    @SerialName("precipitation_mm") val precipitationMm: Double? = null,
    @SerialName("wind_max_kmh") val windMaxKmh: Double? = null,
)

@Serializable
data class WetterWarnung(@SerialName("day_id") val dayId: Long? = null, @SerialName("day_number") val dayNumber: Int? = null, val text: String = "")

@Serializable
data class ReiseWetter(
    val days: List<WetterTag> = emptyList(),
    val warnings: List<WetterWarnung> = emptyList(),
    val attribution: String? = null,
    val unavailable: Boolean = false,
)

// ── Reiseziele, Orte, Wanderwetter ──────────────────────────────────────

@Serializable
data class Land(val code: String, val name: String)

@Serializable
data class Reiseziel(
    val key: String,
    @SerialName("country_code") val countryCode: String = "",
    val name: String = "",
    val note: String = "",
    @SerialName("map_status") val mapStatus: String? = null,
)

@Serializable
data class ZielTrip(val key: String, val title: String = "")

@Serializable
data class ZielReisetext(val text: String = "", val url: String? = null, val license: String = "")

@Serializable
data class ZielKurs(val currency: String = "", @SerialName("per_euro") val perEuro: Double? = null, val date: String? = null)

@Serializable
data class ZielFakten(
    val capitals: List<String> = emptyList(),
    val currencies: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val timezones: List<String> = emptyList(),
    @SerialName("calling_codes") val callingCodes: List<String> = emptyList(),
    @SerialName("driving_side") val drivingSide: List<String> = emptyList(),
    @SerialName("travel_text") val travelText: ZielReisetext? = null,
    @SerialName("exchange_rate") val exchangeRate: ZielKurs? = null,
)

@Serializable
data class ZielKlimaMonat(
    val month: Int = 0,
    val name: String = "",
    @SerialName("temp_max") val tempMax: Double? = null,
    @SerialName("temp_min") val tempMin: Double? = null,
    @SerialName("rain_days") val rainDays: Double? = null,
    @SerialName("precipitation_mm") val precipitationMm: Double? = null,
    @SerialName("sunshine_hours_per_day") val sunshine: Double? = null,
    val suitability: String? = null,
)

@Serializable
data class ZielKlima(
    @SerialName("reference_place") val referencePlace: String? = null,
    val months: List<ZielKlimaMonat> = emptyList(),
    val attribution: String? = null,
)

@Serializable
data class ReisezielDetail(
    val key: String,
    @SerialName("country_code") val countryCode: String = "",
    val name: String = "",
    val note: String = "",
    @SerialName("map_status") val mapStatus: String? = null,
    @SerialName("was_there") val wasThere: Boolean = false,
    val facts: ZielFakten = ZielFakten(),
    val climate: ZielKlima? = null,
    @SerialName("climate_available") val climateAvailable: Boolean = false,
    val trips: List<ZielTrip> = emptyList(),
    val messages: List<String> = emptyList(),
)

@Serializable
data class OrtTreffer(
    val name: String,
    val sub: String = "",
    val latitude: Double,
    val longitude: Double,
    @SerialName("country_code") val countryCode: String = "",
)

@Serializable
data class OrtSuche(val results: List<OrtTreffer> = emptyList())

@Serializable
data class TourWetterFaktor(val factor: String = "", val level: String = "", val text: String = "")

@Serializable
data class TourWetterStunde(
    val time: String = "",
    @SerialName("traffic_light") val trafficLight: String = "",
    val description: String = "",
    val temperature: Double? = null,
    @SerialName("feels_like") val feelsLike: Double? = null,
    @SerialName("precipitation_probability") val precipitationProbability: Double? = null,
    @SerialName("wind_kmh") val windKmh: Double? = null,
    @SerialName("gusts_kmh") val gustsKmh: Double? = null,
)

@Serializable
data class TourLicht(
    val sunrise: String? = null,
    val sunset: String? = null,
    @SerialName("return_time") val returnTime: String? = null,
    @SerialName("traffic_light") val trafficLight: String = "",
    val text: String = "",
)

@Serializable
data class TourWetter(
    val status: String = "ok",
    val date: String? = null,
    val start: String? = null,
    val end: String? = null,
    @SerialName("walking_minutes") val walkingMinutes: Int? = null,
    @SerialName("traffic_light") val trafficLight: String? = null,
    val factors: List<TourWetterFaktor> = emptyList(),
    val hours: List<TourWetterStunde> = emptyList(),
    val daylight: TourLicht? = null,
    val attribution: String? = null,
)

// ── KI (jede Anfrage braucht die Bestätigung des Nutzers, `confirmed: true`) ─

@Serializable
data class KiVorschauText(val text: String = "")

@Serializable
data class KiVorschau(@SerialName("request_preview") val requestPreview: KiVorschauText = KiVorschauText())

@Serializable
data class PackVorschlag(val name: String, val quantity: Int = 1, val category: String = "other")

@Serializable
data class PackVorschlaege(val suggestions: List<PackVorschlag> = emptyList())

@Serializable
data class IdeeVorschlag(val title: String, val kind: String = "sight", val place: String = "", val note: String = "")

@Serializable
data class IdeeVorschlaege(val suggestions: List<IdeeVorschlag> = emptyList())

@Serializable
data class KiUebernommen(val created: kotlinx.serialization.json.JsonElement? = null, val skipped: Int = 0, @SerialName("already_there") val alreadyThere: Int = 0, val truncated: Boolean = false)
