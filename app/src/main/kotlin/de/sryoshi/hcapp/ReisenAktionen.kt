package de.sryoshi.hcapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import de.sryoshi.hcapp.core.Abrechnung
import de.sryoshi.hcapp.core.ApiClient
import de.sryoshi.hcapp.core.Budget
import de.sryoshi.hcapp.core.EtappePatch
import de.sryoshi.hcapp.core.Idee
import de.sryoshi.hcapp.core.IdeePatch
import de.sryoshi.hcapp.core.Ideen
import de.sryoshi.hcapp.core.Kosten
import de.sryoshi.hcapp.core.KostenPatch
import de.sryoshi.hcapp.core.Land
import de.sryoshi.hcapp.core.LiveZustand
import de.sryoshi.hcapp.core.PackPatch
import de.sryoshi.hcapp.core.PackVorlagen
import de.sryoshi.hcapp.core.Packliste
import de.sryoshi.hcapp.core.Reise
import de.sryoshi.hcapp.core.ReiseDokumente
import de.sryoshi.hcapp.core.ReiseFreigabe
import de.sryoshi.hcapp.core.ReiseHeute
import de.sryoshi.hcapp.core.ReisePatch
import de.sryoshi.hcapp.core.ReiseWetter
import de.sryoshi.hcapp.core.Reiseziel
import de.sryoshi.hcapp.core.ReisezielDetail
import de.sryoshi.hcapp.core.ShareUser
import de.sryoshi.hcapp.core.StoppPatch
import de.sryoshi.hcapp.core.TagPatch
import de.sryoshi.hcapp.core.TagebuchEintrag
import de.sryoshi.hcapp.core.TagebuchPatch
import de.sryoshi.hcapp.core.TourWetter
import de.sryoshi.hcapp.core.UnterkunftPatch
import de.sryoshi.hcapp.data.DateiHelfer

/** Zustand der Xplorer-Reisen (Liste, Detail und Planungshilfen); die Aktionen stehen als Erweiterungen des ViewModels darunter. */
class ReisenZustand {
    var reisen by mutableStateOf<List<Reise>>(emptyList())
    var status by mutableStateOf("")
    var reise by mutableStateOf<Reise?>(null)
    var heute by mutableStateOf<ReiseHeute?>(null)
    var pack by mutableStateOf<Packliste?>(null)
    var vorlagen by mutableStateOf<PackVorlagen?>(null)
    var ideen by mutableStateOf<Ideen?>(null)
    var budget by mutableStateOf<Budget?>(null)
    var abrechnung by mutableStateOf<Abrechnung?>(null)
    var dokumente by mutableStateOf<ReiseDokumente?>(null)
    var tagebuch by mutableStateOf<List<TagebuchEintrag>>(emptyList())
    var live by mutableStateOf<LiveZustand?>(null)
    var wetter by mutableStateOf<ReiseWetter?>(null)
    var freigabe by mutableStateOf<ReiseFreigabe?>(null)
    var nutzer by mutableStateOf<List<ShareUser>>(emptyList())
    var erinnerungen by mutableStateOf<Boolean?>(null)
    var ziele by mutableStateOf<List<Reiseziel>>(emptyList())
    var laender by mutableStateOf<List<Land>>(emptyList())
    var ziel by mutableStateOf<ReisezielDetail?>(null)
    var tourWetter by mutableStateOf<TourWetter?>(null)
    var wetterFehlt by mutableStateOf(false)
    var dossierAbschnitte by mutableStateOf(listOf("plan", "lodging", "packing"))
}

// ── Liste und Reise ─────────────────────────────────────────────────────

fun AppViewModel.loadTrips(s: Screen.XplorerReisen) = run(s.instance) { rz.reisen = client(s.instance).trips(rz.status).results }

fun AppViewModel.filterTrips(s: Screen.XplorerReisen, status: String) { rz.status = status; loadTrips(s) }

fun AppViewModel.createTrip(s: Screen.XplorerReisen, patch: ReisePatch) = run(s.instance) {
    val r = client(s.instance).createTrip(patch)
    rz.reise = r
    show(Screen.XplorerReise(s.instance, s.me, r.key, r.title))
}

fun AppViewModel.loadTrip(s: Screen.XplorerReise) {
    if (rz.reise?.key != s.key) { rz.reise = null; rz.heute = null; rz.pack = null; rz.ideen = null; rz.budget = null; rz.abrechnung = null; rz.dokumente = null; rz.tagebuch = emptyList(); rz.live = null; rz.wetter = null; rz.freigabe = null }
    run(s.instance) { rz.reise = client(s.instance).trip(s.key) }
}

/** Führt [block] aus, lädt danach die Reise neu und zeigt [meldung]. */
fun AppViewModel.reiseAktion(s: Screen.XplorerReise, meldung: String? = null, block: suspend ApiClient.() -> Unit) = run(s.instance) {
    val c = client(s.instance)
    c.block()
    rz.reise = c.trip(s.key)
    if (meldung != null) info = meldung
}

fun AppViewModel.updateTrip(s: Screen.XplorerReise, patch: ReisePatch) = reiseAktion(s) { updateTrip(s.key, patch) }

fun AppViewModel.deleteTrip(s: Screen.XplorerReise) = run(s.instance) {
    client(s.instance).deleteTrip(s.key)
    rz.reise = null
    show(Screen.XplorerReisen(s.instance, s.me))
}

fun AppViewModel.loadToday(s: Screen.XplorerReise) = run(s.instance) { rz.heute = client(s.instance).tripToday(s.key) }

// Plan
fun AppViewModel.addDay(s: Screen.XplorerReise) = reiseAktion(s) { addDay(s.key) }
fun AppViewModel.generateDays(s: Screen.XplorerReise) = run(s.instance) {
    val r = client(s.instance).generateDays(s.key)
    rz.reise = r.trip
    info = if (r.created == 0) "Alle Tage des Zeitraums gibt es schon." else "${r.created} Tage angelegt."
}
fun AppViewModel.updateDay(s: Screen.XplorerReise, id: Long, p: TagPatch) = reiseAktion(s) { updateDay(s.key, id, p) }
fun AppViewModel.deleteDay(s: Screen.XplorerReise, id: Long) = reiseAktion(s) { deleteDay(s.key, id) }
fun AppViewModel.moveDay(s: Screen.XplorerReise, id: Long, up: Boolean) = reiseAktion(s) { moveDay(s.key, id, up) }
fun AppViewModel.addStop(s: Screen.XplorerReise, dayId: Long, p: StoppPatch) = reiseAktion(s) { addStop(s.key, dayId, p) }
fun AppViewModel.updateStop(s: Screen.XplorerReise, id: Long, p: StoppPatch) = reiseAktion(s) { updateStop(s.key, id, p) }
fun AppViewModel.deleteStop(s: Screen.XplorerReise, id: Long) = reiseAktion(s) { deleteStop(s.key, id) }
fun AppViewModel.moveStop(s: Screen.XplorerReise, id: Long, up: Boolean) = reiseAktion(s) { moveStop(s.key, id, up) }
fun AppViewModel.addLeg(s: Screen.XplorerReise, p: EtappePatch) = reiseAktion(s) { addLeg(s.key, p) }
fun AppViewModel.updateLeg(s: Screen.XplorerReise, id: Long, p: EtappePatch) = reiseAktion(s) { updateLeg(s.key, id, p) }
fun AppViewModel.deleteLeg(s: Screen.XplorerReise, id: Long) = reiseAktion(s) { deleteLeg(s.key, id) }
fun AppViewModel.addLodging(s: Screen.XplorerReise, p: UnterkunftPatch) = reiseAktion(s) { addLodging(s.key, p) }
fun AppViewModel.updateLodging(s: Screen.XplorerReise, id: Long, p: UnterkunftPatch) = reiseAktion(s) { updateLodging(s.key, id, p) }
fun AppViewModel.deleteLodging(s: Screen.XplorerReise, id: Long) = reiseAktion(s) { deleteLodging(s.key, id) }

// ── Packliste ───────────────────────────────────────────────────────────

fun AppViewModel.loadPacking(s: Screen.XplorerReise) = run(s.instance) {
    val c = client(s.instance)
    rz.pack = c.packing(s.key)
    rz.vorlagen = c.packTemplates(s.key)
    if (rz.nutzer.isEmpty()) rz.nutzer = runCatching { c.shareUsers().results }.getOrDefault(emptyList())
}

private fun AppViewModel.packAktion(s: Screen.XplorerReise, meldung: String? = null, block: suspend ApiClient.() -> Unit) = run(s.instance) {
    val c = client(s.instance)
    c.block()
    rz.pack = c.packing(s.key)
    rz.vorlagen = c.packTemplates(s.key)
    if (meldung != null) info = meldung
}

fun AppViewModel.addPackItem(s: Screen.XplorerReise, p: PackPatch) = packAktion(s) { addPackItem(s.key, p) }
fun AppViewModel.updatePackItem(s: Screen.XplorerReise, id: Long, p: PackPatch) = packAktion(s) { updatePackItem(s.key, id, p) }
fun AppViewModel.deletePackItem(s: Screen.XplorerReise, id: Long) = packAktion(s) { deletePackItem(s.key, id) }
fun AppViewModel.togglePacked(s: Screen.XplorerReise, id: Long) = packAktion(s) { togglePacked(s.key, id) }
fun AppViewModel.toggleToBuy(s: Screen.XplorerReise, id: Long) = packAktion(s) { toggleToBuy(s.key, id) }
fun AppViewModel.savePackTemplate(s: Screen.XplorerReise, name: String) = packAktion(s, "Vorlage gespeichert.") { savePackTemplate(s.key, name) }
fun AppViewModel.deletePackTemplate(s: Screen.XplorerReise, id: Long) = packAktion(s) { deletePackTemplate(s.key, id) }

fun AppViewModel.applyPackTemplate(s: Screen.XplorerReise, id: String) = run(s.instance) {
    val c = client(s.instance)
    val r = c.applyPackTemplate(s.key, id)
    rz.pack = c.packing(s.key)
    info = "${r.added} Stücke ergänzt, ${r.alreadyPresent} waren schon da." + if (r.truncated) " Die Liste ist voll." else ""
}

fun AppViewModel.packWeather(s: Screen.XplorerReise) = run(s.instance) {
    val c = client(s.instance)
    val r = c.packWeatherSuggestions(s.key)
    rz.pack = c.packing(s.key)
    info = when {
        r.status == "no_weather" -> if (r.unavailable) "Der Wetterdienst ist gerade nicht erreichbar." else "Für diese Reise gibt es noch kein Wetter (Datum und Orte fehlen?)."
        r.added.isEmpty() -> "Nach dem Wetter fehlt nichts."
        else -> "Ergänzt: " + r.added.joinToString { it.name }
    }
}

// ── Ideen ───────────────────────────────────────────────────────────────

fun AppViewModel.loadIdeas(s: Screen.XplorerReise) = run(s.instance) { rz.ideen = client(s.instance).ideas(s.key) }

private fun AppViewModel.ideenAktion(s: Screen.XplorerReise, meldung: String? = null, block: suspend ApiClient.() -> Unit) = run(s.instance) {
    val c = client(s.instance)
    c.block()
    rz.ideen = c.ideas(s.key)
    if (meldung != null) info = meldung
}

fun AppViewModel.addIdea(s: Screen.XplorerReise, p: IdeePatch) = ideenAktion(s) { addIdea(s.key, p) }
fun AppViewModel.updateIdea(s: Screen.XplorerReise, id: Long, p: IdeePatch) = ideenAktion(s) { updateIdea(s.key, id, p) }
fun AppViewModel.deleteIdea(s: Screen.XplorerReise, id: Long) = ideenAktion(s) { deleteIdea(s.key, id) }
fun AppViewModel.voteIdea(s: Screen.XplorerReise, i: Idee, wert: String) = ideenAktion(s) { voteIdea(s.key, i.id, wert) }
fun AppViewModel.ideaStatus(s: Screen.XplorerReise, id: Long, aktion: String) = ideenAktion(s) { ideaStatus(s.key, id, aktion) }
fun AppViewModel.adoptIdea(s: Screen.XplorerReise, id: Long, dayId: Long) = run(s.instance) {
    val c = client(s.instance)
    c.adoptIdea(s.key, id, dayId)
    rz.ideen = c.ideas(s.key)
    rz.reise = c.trip(s.key)
    info = "Als Stopp in den Plan übernommen."
}

// ── Budget und Abrechnung ───────────────────────────────────────────────

fun AppViewModel.loadBudget(s: Screen.XplorerReise) = run(s.instance) {
    val c = client(s.instance)
    rz.budget = c.budget(s.key)
    rz.abrechnung = if (rz.reise?.canEdit == true) runCatching { c.settlement(s.key) }.getOrNull() else null
    if (rz.nutzer.isEmpty()) rz.nutzer = runCatching { c.shareUsers().results }.getOrDefault(emptyList())
}

private fun AppViewModel.kostenAktion(s: Screen.XplorerReise, block: suspend ApiClient.() -> Unit) = run(s.instance) {
    val c = client(s.instance)
    c.block()
    rz.budget = c.budget(s.key)
    rz.abrechnung = if (rz.reise?.canEdit == true) runCatching { c.settlement(s.key) }.getOrNull() else null
}

fun AppViewModel.addCost(s: Screen.XplorerReise, p: KostenPatch) = kostenAktion(s) { addCost(s.key, p) }
fun AppViewModel.updateCost(s: Screen.XplorerReise, id: Long, p: KostenPatch) = kostenAktion(s) { updateCost(s.key, id, p) }
fun AppViewModel.deleteCost(s: Screen.XplorerReise, id: Long) = kostenAktion(s) { deleteCost(s.key, id) }

// ── Dokumente ───────────────────────────────────────────────────────────

fun AppViewModel.loadDocuments(s: Screen.XplorerReise) = run(s.instance) { rz.dokumente = client(s.instance).tripDocuments(s.key) }

fun AppViewModel.uploadDocument(s: Screen.XplorerReise, uri: android.net.Uri, titel: String, kind: String, validUntil: String?, shared: Boolean) = run(s.instance) {
    val datei = DateiHelfer.lesen(getApplication<Application>(), uri)
    val c = client(s.instance)
    c.uploadTripDocument(s.key, datei.bytes, datei.name, datei.mime, titel.ifBlank { datei.name }, kind, validUntil, shared)
    rz.dokumente = c.tripDocuments(s.key)
    info = "Dokument hochgeladen."
}

fun AppViewModel.updateDocument(s: Screen.XplorerReise, id: Long, titel: String, kind: String, validUntil: String?, note: String, shared: Boolean) = run(s.instance) {
    val c = client(s.instance)
    c.updateTripDocument(s.key, id, titel, kind, validUntil, note, shared)
    rz.dokumente = c.tripDocuments(s.key)
}

fun AppViewModel.deleteDocument(s: Screen.XplorerReise, id: Long) = run(s.instance) {
    val c = client(s.instance)
    c.deleteTripDocument(s.key, id)
    rz.dokumente = c.tripDocuments(s.key)
}

fun AppViewModel.downloadDocument(s: Screen.XplorerReise, id: Long, ziel: android.net.Uri) = run(s.instance) {
    DateiHelfer.schreiben(getApplication<Application>(), ziel, client(s.instance).downloadTripDocument(s.key, id))
    info = "Dokument gespeichert."
}

// ── Tagebuch ────────────────────────────────────────────────────────────

fun AppViewModel.loadJournal(s: Screen.XplorerReise) = run(s.instance) { rz.tagebuch = client(s.instance).journal(s.key).results }

private fun AppViewModel.tagebuchAktion(s: Screen.XplorerReise, block: suspend ApiClient.() -> Unit) = run(s.instance) {
    val c = client(s.instance)
    c.block()
    rz.tagebuch = c.journal(s.key).results
}

fun AppViewModel.addJournal(s: Screen.XplorerReise, p: TagebuchPatch) = tagebuchAktion(s) { addJournal(s.key, p) }
fun AppViewModel.updateJournal(s: Screen.XplorerReise, id: Long, p: TagebuchPatch) = tagebuchAktion(s) { updateJournal(s.key, id, p) }
fun AppViewModel.deleteJournal(s: Screen.XplorerReise, id: Long) = tagebuchAktion(s) { deleteJournal(s.key, id) }

// ── Live-Standort, Wetter, Teilen, Gästelink, Erinnerungen, Mappe ───────

fun AppViewModel.loadLive(s: Screen.XplorerReise) = run(s.instance) { rz.live = client(s.instance).live(s.key) }
fun AppViewModel.startLive(s: Screen.XplorerReise, stunden: Int) = run(s.instance) { rz.live = client(s.instance).startLive(s.key, stunden) }
fun AppViewModel.stopLive(s: Screen.XplorerReise) = run(s.instance) { client(s.instance).stopLive(s.key); rz.live = client(s.instance).live(s.key) }

/** Meldet eine Position; false, wenn das Teilen beendet ist. */
suspend fun AppViewModel.meldeLive(s: Screen.XplorerReise, lat: Double, lon: Double, genauigkeit: Double?): Boolean = try {
    rz.live = client(s.instance).reportLive(s.key, lat, lon, genauigkeit)
    true
} catch (e: de.sryoshi.hcapp.core.ApiException) {
    if (e.code == "sharing_off") { rz.live = rz.live?.copy(sharing = false); false } else true
} catch (e: Exception) { true }

fun AppViewModel.loadTripWeather(s: Screen.XplorerReise) = run(s.instance) {
    rz.wetterFehlt = false
    try { rz.wetter = client(s.instance).tripWeather(s.key) } catch (e: de.sryoshi.hcapp.core.ApiException) {
        if (e.code == "app_disabled" || e.httpStatus == 403) { rz.wetterFehlt = true; rz.wetter = null } else throw e
    }
}

fun AppViewModel.loadTripSharing(s: Screen.XplorerReise) = run(s.instance) {
    val c = client(s.instance)
    rz.freigabe = c.tripSharing(s.key)
    if (rz.nutzer.isEmpty()) rz.nutzer = runCatching { c.shareUsers().results }.getOrDefault(emptyList())
}

fun AppViewModel.saveTripSharing(s: Screen.XplorerReise, editors: List<Long>, viewers: List<Long>) = run(s.instance) {
    rz.freigabe = client(s.instance).setTripSharing(s.key, editors, viewers)
    info = "Freigabe gespeichert."
}

fun AppViewModel.createGuestLink(s: Screen.XplorerReise, until: String?, ohneAblauf: Boolean) = run(s.instance) {
    val c = client(s.instance)
    c.createGuestLink(s.key, until, ohneAblauf)
    rz.reise = c.trip(s.key)
}

fun AppViewModel.revokeGuestLink(s: Screen.XplorerReise) = reiseAktion(s, "Gästelink widerrufen.") { revokeGuestLink(s.key) }

fun AppViewModel.loadReminders(s: Screen.XplorerReise) = run(s.instance) { rz.erinnerungen = client(s.instance).tripReminders(s.key) }

fun AppViewModel.setReminders(s: Screen.XplorerReise, an: Boolean) = run(s.instance) {
    client(s.instance).setTripReminders(s.key, an)
    rz.erinnerungen = an
}

fun AppViewModel.saveDossier(s: Screen.XplorerReise, abschnitte: List<String>, ziel: android.net.Uri) = run(s.instance) {
    DateiHelfer.schreiben(getApplication<Application>(), ziel, client(s.instance).tripDossier(s.key, abschnitte))
    info = "Reisemappe gespeichert."
}

// Offline-Karte der Reise (Datei „<quelle>_<reisekey>.zip“, wie bei Wanderungen)
fun AppViewModel.loadTripOfflinePlan(s: Screen.XplorerReise, quelle: String, zoomMin: Int, zoomMax: Int?) = run(s.instance) {
    offlinePlan = client(s.instance).tourOfflinePlan(s.key, quelle, zoomMin, zoomMax, art = "trips")
}

fun AppViewModel.downloadTripOffline(s: Screen.XplorerReise, quelle: String, zoomMin: Int, zoomMax: Int) = run(s.instance) {
    val ziel = java.io.File(offlineVerzeichnis(), "${quelle}_${s.key}.zip")
    val temp = java.io.File(offlineVerzeichnis(), "${quelle}_${s.key}.zip.tmp")
    try {
        java.io.FileOutputStream(temp).use { client(s.instance).downloadTourOfflineMap(s.key, quelle, zoomMin, zoomMax, it, art = "trips") }
        if (ziel.exists()) ziel.delete()
        temp.renameTo(ziel)
        offlineLesen(s.key)
        info = "Karte für unterwegs gespeichert."
    } finally {
        temp.delete()
    }
}

// ── Reiseziele ──────────────────────────────────────────────────────────

fun AppViewModel.loadZiele(s: Screen.XplorerZiele) = run(s.instance) {
    val c = client(s.instance)
    rz.ziele = c.destinations().results
    if (rz.laender.isEmpty()) rz.laender = runCatching { c.countries() }.getOrDefault(emptyList())
}

fun AppViewModel.openZiel(s: Screen.XplorerZiele, key: String) = run(s.instance) { rz.ziel = client(s.instance).destination(key) }

fun AppViewModel.closeZiel() { rz.ziel = null }

fun AppViewModel.createZiel(s: Screen.XplorerZiele, code: String) = run(s.instance) {
    val c = client(s.instance)
    rz.ziel = c.createDestination(code)
    rz.ziele = c.destinations().results
}

fun AppViewModel.saveZielNote(s: Screen.XplorerZiele, key: String, note: String) = run(s.instance) { rz.ziel = client(s.instance).setDestinationNote(key, note); info = "Notiz gespeichert." }

fun AppViewModel.refreshZiel(s: Screen.XplorerZiele, key: String) = run(s.instance) { rz.ziel = client(s.instance).refreshDestination(key) }

fun AppViewModel.zielKlima(s: Screen.XplorerZiele, key: String) = run(s.instance) { rz.ziel = client(s.instance).destinationClimate(key) }

fun AppViewModel.deleteZiel(s: Screen.XplorerZiele, key: String) = run(s.instance) {
    val c = client(s.instance)
    c.deleteDestination(key)
    rz.ziel = null
    rz.ziele = c.destinations().results
}

fun AppViewModel.loadTourWeather(s: Screen.XplorerTour, date: String?, start: String?) = run(s.instance) {
    rz.wetterFehlt = false
    try { rz.tourWetter = client(s.instance).tourWeather(s.key, date, start) } catch (e: de.sryoshi.hcapp.core.ApiException) {
        if (e.code == "app_disabled" || e.httpStatus == 403) { rz.wetterFehlt = true; rz.tourWetter = null } else throw e
    }
}
