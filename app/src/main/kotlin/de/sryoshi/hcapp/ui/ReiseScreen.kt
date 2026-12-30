package de.sryoshi.hcapp.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.*
import de.sryoshi.hcapp.core.*
import de.sryoshi.hcapp.ui.karte.KartenAnsicht
import de.sryoshi.hcapp.ui.karte.KartenZustand
import de.sryoshi.hcapp.ui.karte.TileLader
import de.sryoshi.hcapp.ui.karte.rememberStandort
import de.sryoshi.hcapp.ui.theme.Hc

private val TABS = listOf("Plan", "Heute", "Packen", "Ideen", "Budget", "Dokumente", "Tagebuch", "Karte", "Mehr")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerReiseScreen(vm: AppViewModel, s: Screen.XplorerReise) {
    LaunchedEffect(s) { vm.loadTrip(s) }
    val r = vm.rz.reise?.takeIf { it.key == s.key }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TABS.forEachIndexed { i, n -> FilterChip(tab == i, { tab = i }, label = { Text(n) }) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ErrorText(vm)
            if (r == null) { if (!vm.busy) Text("Wird geladen …", color = Hc.farben.muted); return@Column }
            when (tab) {
                0 -> PlanTab(vm, s, r)
                1 -> HeuteTab(vm, s, r)
                2 -> PackenTab(vm, s, r)
                3 -> IdeenTab(vm, s, r)
                4 -> BudgetTab(vm, s, r)
                5 -> DokumenteTab(vm, s, r)
                6 -> TagebuchTab(vm, s, r)
                7 -> ReiseKarteTab(vm, s, r)
                else -> MehrTab(vm, s, r)
            }
        }
    }
}

// ── Plan ────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    var bearbeiten by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    var tag by remember { mutableStateOf<ReiseTag?>(null) }
    var stoppDialog by remember { mutableStateOf<Pair<ReiseTag, ReiseStopp?>?>(null) }
    var etappe by remember { mutableStateOf<Pair<Boolean, ReiseEtappe?>?>(null) }
    var unterkunft by remember { mutableStateOf<Pair<Boolean, ReiseUnterkunft?>?>(null) }

    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Pille(ReiseStatus.label(r.status), Hc.farben.appSoft, Hc.farben.appInk)
            }
            Text(zeitraum(r.startDate, r.endDate) + " · ${r.currency}", color = Hc.farben.muted)
            if (!r.isOwner) r.owner?.let { Text("von ${it.displayName}" + if (!r.canEdit) " (nur ansehen)" else "", color = Hc.farben.muted) }
            if (r.note.isNotBlank()) Text(r.note)
            if (r.isOwner) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { bearbeiten = true }) { Text("Bearbeiten") }
                TextButton(onClick = { loeschen = true }) { Text("Reise löschen", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (r.canEdit) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.addDay(s) }, enabled = !vm.busy) { Text("Tag anhängen") }
        OutlinedButton(onClick = { vm.generateDays(s) }, enabled = !vm.busy && r.startDate != null && r.endDate != null) { Text("Tage aus Zeitraum anlegen") }
    }
    if (r.days.isEmpty()) Text("Noch keine Tage.", color = Hc.farben.muted)
    r.days.forEach { t ->
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tag ${t.number}" + (t.date?.let { " · ${Datum.anzeige(it)}" } ?: ""), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (t.title.isNotBlank()) Text(t.title)
                    }
                    if (r.canEdit) TextButton(onClick = { tag = t }) { Text("Tag …") }
                }
                if (t.note.isNotBlank()) Text(t.note, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                t.stops.forEach { st ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text((st.startTime?.let { "$it  " } ?: "") + st.name.ifBlank { st.tour?.title.orEmpty() }, fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(
                                    StoppArt.label(st.kind), st.place.takeIf { it.isNotBlank() }, st.durationMinutes?.let { "$it min" },
                                    st.tour?.distanceM?.let { "%.1f km".format(it / 1000) },
                                ).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                            )
                            if (st.note.isNotBlank()) Text(st.note, style = MaterialTheme.typography.bodySmall)
                        }
                        st.tour?.let { tr ->
                            TextButton(onClick = { vm.show(Screen.XplorerTour(s.instance, s.me, tr.key, tr.title)) }) { Text("Tour") }
                        }
                        if (r.canEdit) TextButton(onClick = { stoppDialog = t to st }) { Text("Ändern") }
                    }
                }
                if (r.canEdit) OutlinedButton(onClick = { stoppDialog = t to null }, enabled = t.stops.size < r.limits.stopsPerDay) { Text("Stopp hinzufügen") }
            }
        }
    }

    // Etappen
    Text("Etappen", style = MaterialTheme.typography.titleMedium)
    if (r.legs.isEmpty()) Text("Keine Etappen (Fahrten zwischen zwei Stopps).", color = Hc.farben.muted)
    r.legs.forEach { e ->
        HcKarte(Modifier.fillMaxWidth(), onClick = if (r.canEdit) ({ etappe = false to e }) else null) {
            Column(Modifier.padding(14.dp)) {
                Text("${r.stopp(e.fromStopId)?.name ?: "?"} → ${r.stopp(e.toStopId)?.name ?: "?"}", fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull(EtappenArt.label(e.mode), e.departureTime?.let { "ab $it" }, e.arrivalTime?.let { "an $it" }, e.distanceKm?.let { "$it km" }, e.bookingRef.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                )
            }
        }
    }
    if (r.canEdit) OutlinedButton(onClick = { etappe = true to null }, enabled = r.days.sumOf { it.stops.size } >= 2) { Text("Etappe hinzufügen") }

    // Unterkünfte
    Text("Unterkünfte", style = MaterialTheme.typography.titleMedium)
    if (r.lodgings.isEmpty()) Text("Keine Unterkünfte.", color = Hc.farben.muted)
    r.lodgings.forEach { u ->
        HcKarte(Modifier.fillMaxWidth(), onClick = if (r.canEdit) ({ unterkunft = false to u }) else null) {
            Column(Modifier.padding(14.dp)) {
                Text(u.name, fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull(UnterkunftArt.label(u.kind), u.place.takeIf { it.isNotBlank() }, zeitraum(u.checkIn, u.checkOut), u.nights?.let { "$it Nächte" }, u.price?.let { geld(it, u.currency) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                )
                u.cancelUntil?.let { Text("Kostenlos stornierbar bis ${Datum.anzeige(it)}", style = MaterialTheme.typography.bodySmall) }
                if (u.bookingRef.isNotBlank()) Text("Buchung: ${u.bookingRef}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (r.canEdit) OutlinedButton(onClick = { unterkunft = true to null }, enabled = r.lodgings.size < r.limits.lodgings) { Text("Unterkunft hinzufügen") }

    if (bearbeiten) ReiseDialog(r, onSave = { bearbeiten = false; vm.updateTrip(s, it) }, onCancel = { bearbeiten = false })
    if (loeschen) Bestaetigen("„${r.title}“ mit Plan, Packliste, Budget und Dokumenten löschen?", onJa = { loeschen = false; vm.deleteTrip(s) }, onNein = { loeschen = false })
    tag?.let { t ->
        TagDialog(t, onSave = { tag = null; vm.updateDay(s, t.id, it) }, onCancel = { tag = null },
            onLoeschen = { tag = null; vm.deleteDay(s, t.id) }, onVerschieben = { hoch -> tag = null; vm.moveDay(s, t.id, hoch) })
    }
    stoppDialog?.let { (t, st) ->
        StoppDialog(vm, s, st, onSave = { p -> stoppDialog = null; if (st == null) vm.addStop(s, t.id, p) else vm.updateStop(s, st.id, p) }, onCancel = { stoppDialog = null },
            onLoeschen = st?.let { x -> { stoppDialog = null; vm.deleteStop(s, x.id) } }, onVerschieben = st?.let { x -> { hoch -> stoppDialog = null; vm.moveStop(s, x.id, hoch) } })
    }
    etappe?.let { (neu, e) ->
        EtappeDialog(r, e, onSave = { p -> etappe = null; if (neu) vm.addLeg(s, p) else vm.updateLeg(s, e!!.id, p) }, onCancel = { etappe = null },
            onLoeschen = e?.let { x -> { etappe = null; vm.deleteLeg(s, x.id) } })
    }
    unterkunft?.let { (neu, u) ->
        UnterkunftDialog(r, u, onSave = { p -> unterkunft = null; if (neu) vm.addLodging(s, p) else vm.updateLodging(s, u!!.id, p) }, onCancel = { unterkunft = null },
            onLoeschen = u?.let { x -> { unterkunft = null; vm.deleteLodging(s, x.id) } })
    }
}

// ── Heute ───────────────────────────────────────────────────────────────

@Composable
private fun HeuteTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s, r.updatedKey()) { vm.loadToday(s) }
    val h = vm.rz.heute
    if (h == null) { Text("Wird geladen …", color = Hc.farben.muted); return }
    when (h.state) {
        "before" -> Text("Die Reise beginnt in ${h.daysUntilStart ?: "?"} Tagen.", style = MaterialTheme.typography.titleMedium)
        "after" -> Text("Die Reise ist vorbei.", style = MaterialTheme.typography.titleMedium)
        "no_dates" -> Text("Die Reise hat noch kein Datum.", color = Hc.farben.muted)
        "no_day" -> Text("Die Reise läuft, aber für heute ist kein Tag angelegt.", color = Hc.farben.muted)
    }
    h.day?.let { d ->
        Text("Heute · Tag ${d.number}" + if (d.title.isNotBlank()) " · ${d.title}" else "", style = MaterialTheme.typography.titleLarge)
        if (d.note.isNotBlank()) Text(d.note)
        d.stops.forEach { st ->
            val (farbe, schrift, text) = when (st.status) {
                "done" -> Triple(Hc.farben.card2, Hc.farben.muted, "erledigt")
                "now" -> Triple(Hc.farben.appSoft, Hc.farben.appInk, "jetzt")
                "next" -> Triple(Hc.farben.sun, Hc.farben.ink, "als Nächstes")
                else -> Triple(Hc.farben.card2, Hc.farben.muted, "später")
            }
            HcKarte(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((st.startTime?.let { "$it  " } ?: "") + st.name.ifBlank { st.tour?.title.orEmpty() }, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Pille(text, farbe, schrift)
                    }
                    if (st.place.isNotBlank()) Text(st.place, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                }
            }
        }
    }
    h.leg?.let { e -> Text("Fahrt: ${EtappenArt.label(e.mode)} ${e.departureTime?.let { "ab $it" } ?: ""}", color = Hc.farben.muted) }
    h.night?.let { Text("Heute Nacht: ${it.name}", fontWeight = FontWeight.Medium) }
    h.arrivals.forEach { Text("Anreise in ${it.name}" + (if (it.bookingRef.isNotBlank()) " (Buchung ${it.bookingRef})" else "")) }
    h.departures.forEach { Text("Abreise aus ${it.name}") }
    OutlinedButton(onClick = { vm.loadToday(s) }, enabled = !vm.busy) { Text("Aktualisieren") }
}

private fun Reise.updatedKey() = days.sumOf { it.stops.size } * 31 + days.size

// ── Packen ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackenTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s) { vm.loadPacking(s) }
    val p = vm.rz.pack
    var dialog by remember { mutableStateOf<PackStueck?>(null) }
    var neu by remember { mutableStateOf(false) }
    var vorlagenOffen by remember { mutableStateOf(false) }
    var speichern by remember { mutableStateOf(false) }
    var nurFehlend by remember { mutableStateOf(false) }
    var ki by remember { mutableStateOf(false) }
    if (p == null) { Text("Wird geladen …", color = Hc.farben.muted); return }
    Text("${p.progress.packed} von ${p.progress.total} gepackt", style = MaterialTheme.typography.titleMedium)
    LinearProgressIndicator(progress = { p.progress.percent / 100f }, Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (r.canEdit) Button(onClick = { neu = true }, enabled = p.items.size < p.limit) { Text("Stück hinzufügen") }
        if (r.canEdit) OutlinedButton(onClick = { vorlagenOffen = true }) { Text("Vorlage anwenden") }
        if (r.canEdit) OutlinedButton(onClick = { ki = true }) { Text("KI-Vorschläge") }
        if (r.canEdit) OutlinedButton(onClick = { vm.packWeather(s) }, enabled = !vm.busy) { Text("Nach Wetter ergänzen") }
        if (r.canEdit) OutlinedButton(onClick = { speichern = true }, enabled = p.items.isNotEmpty()) { Text("Als Vorlage speichern") }
        FilterChip(nurFehlend, { nurFehlend = !nurFehlend }, label = { Text("Nur „fehlt noch“") })
    }
    PackArt.alle.forEach { (k, name) ->
        val liste = p.items.filter { it.category == k && (!nurFehlend || it.toBuy) }
        if (liste.isNotEmpty()) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = Hc.farben.muted)
            liste.forEach { st ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(st.packed, { vm.togglePacked(s, st.id) }, enabled = r.canEdit)
                    Column(Modifier.weight(1f)) {
                        Text((if (st.quantity > 1) "${st.quantity}× " else "") + st.name)
                        st.assignedTo?.let { id -> vm.rz.nutzer.firstOrNull { it.id == id }?.let { Text(it.displayName, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted) } }
                    }
                    if (st.toBuy) Pille("fehlt", Hc.farben.sun, Hc.farben.ink)
                    if (r.canEdit) TextButton(onClick = { dialog = st }) { Text("…") }
                }
            }
        }
    }
    if (ki) KiPackDialog(vm, s, onClose = { ki = false })
    if (neu) PackDialog(vm, null, onSave = { neu = false; vm.addPackItem(s, it) }, onCancel = { neu = false })
    dialog?.let { st ->
        PackDialog(vm, st, onSave = { dialog = null; vm.updatePackItem(s, st.id, it) }, onCancel = { dialog = null }, onLoeschen = { dialog = null; vm.deletePackItem(s, st.id) },
            onFehlt = { dialog = null; vm.toggleToBuy(s, st.id) })
    }
    if (speichern) NameDialog("Als Vorlage speichern", "Name der Vorlage", "", onOk = { speichern = false; vm.savePackTemplate(s, it) }, onCancel = { speichern = false })
    if (vorlagenOffen) {
        val v = vm.rz.vorlagen
        FormDialog("Vorlage anwenden", onOk = { vorlagenOffen = false }, onCancel = { vorlagenOffen = false }, okText = "Schließen") {
            Text("Es wird nur ergänzt, was noch fehlt.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            v?.builtIn?.forEach { t ->
                OutlinedButton(onClick = { vorlagenOffen = false; vm.applyPackTemplate(s, t.id) }, modifier = Modifier.fillMaxWidth()) { Text("${t.name} (${t.items})") }
            }
            if (v != null && v.own.isNotEmpty()) Text("Eigene", style = MaterialTheme.typography.titleSmall)
            v?.own?.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { vorlagenOffen = false; vm.applyPackTemplate(s, t.id) }, modifier = Modifier.weight(1f)) { Text("${t.name} (${t.items})") }
                    TextButton(onClick = { t.templateId?.let { id -> vm.deletePackTemplate(s, id) } }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackDialog(vm: AppViewModel, st: PackStueck?, onSave: (PackPatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)? = null, onFehlt: (() -> Unit)? = null) {
    var name by remember { mutableStateOf(st?.name.orEmpty()) }
    var menge by remember { mutableStateOf((st?.quantity ?: 1).toString()) }
    var art by remember { mutableStateOf(st?.category ?: "other") }
    var wer by remember { mutableStateOf(st?.assignedTo) }
    FormDialog(if (st == null) "Neues Stück" else "Stück bearbeiten", onOk = {
        onSave(PackPatch().name(name.trim()).quantity((menge.toIntOrNull() ?: 1).coerceIn(1, 99)).category(art).assignedTo(wer))
    }, onCancel = onCancel, okAktiv = name.isNotBlank(), onLoeschen = onLoeschen) {
        Feld("Name", name, { name = it })
        Feld("Anzahl (1–99)", menge, { menge = it.filter(Char::isDigit).take(2) }, zahl = true)
        Wahl("Kategorie", PackArt.alle, art) { if (it != null) art = it }
        if (vm.rz.nutzer.isNotEmpty()) Wahl("Zuständig", vm.rz.nutzer.map { it.id.toString() to it.displayName }, wer?.toString()) { wer = it?.toLong() }
        if (onFehlt != null) OutlinedButton(onClick = onFehlt) { Text(if (st?.toBuy == true) "„Fehlt noch“ entfernen" else "Als „fehlt noch“ markieren") }
    }
}

// ── Ideen ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeenTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s) { vm.loadIdeas(s) }
    val ideen = vm.rz.ideen
    var neu by remember { mutableStateOf(false) }
    var bearbeiten by remember { mutableStateOf<Idee?>(null) }
    var uebernehmen by remember { mutableStateOf<Idee?>(null) }
    var ki by remember { mutableStateOf(false) }
    if (ideen == null) { Text("Wird geladen …", color = Hc.farben.muted); return }
    if (r.canEdit) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { neu = true }, enabled = ideen.count < ideen.limit) { Text("Idee hinzufügen") }
        OutlinedButton(onClick = { ki = true }) { Text("KI-Ideen") }
    }
    if (ki) KiIdeenDialog(vm, s, onClose = { ki = false })
    if (ideen.results.isEmpty()) Text("Noch keine Ideen. Sammle Vorschläge und stimmt gemeinsam ab.", color = Hc.farben.muted)
    ideen.results.forEach { i ->
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(i.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Pille(when (i.status) { "planned" -> "Im Plan"; "dropped" -> "Verworfen"; else -> "Offen" }, Hc.farben.card2, Hc.farben.muted)
                }
                Text(listOfNotNull(StoppArt.label(i.kind), i.place.takeIf { it.isNotBlank() }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                if (i.note.isNotBlank()) Text(i.note, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (i.status == "open" && r.canEdit) {
                        FilterChip(i.myVote == 1, { vm.voteIdea(s, i, if (i.myVote == 1) "none" else "up") }, label = { Text("Dafür ${i.votes.up}") })
                        FilterChip(i.myVote == -1, { vm.voteIdea(s, i, if (i.myVote == -1) "none" else "down") }, label = { Text("Dagegen ${i.votes.down}") })
                    } else Text("Dafür ${i.votes.up} · Dagegen ${i.votes.down}", style = MaterialTheme.typography.bodySmall)
                }
                if (r.canEdit) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (i.status == "open") TextButton(onClick = { uebernehmen = i }, enabled = r.days.isNotEmpty()) { Text("In den Plan") }
                    if (i.status == "open") TextButton(onClick = { vm.ideaStatus(s, i.id, "drop") }) { Text("Verwerfen") }
                    if (i.status != "open") TextButton(onClick = { vm.ideaStatus(s, i.id, "reopen") }) { Text("Wieder öffnen") }
                    TextButton(onClick = { bearbeiten = i }) { Text("Ändern") }
                }
            }
        }
    }
    if (neu) IdeeDialog(null, onSave = { neu = false; vm.addIdea(s, it) }, onCancel = { neu = false })
    bearbeiten?.let { i -> IdeeDialog(i, onSave = { bearbeiten = null; vm.updateIdea(s, i.id, it) }, onCancel = { bearbeiten = null }, onLoeschen = { bearbeiten = null; vm.deleteIdea(s, i.id) }) }
    uebernehmen?.let { i ->
        FormDialog("„${i.title}“ in den Plan", onOk = { uebernehmen = null }, onCancel = { uebernehmen = null }, okText = "Schließen") {
            Text("An welchem Tag?")
            r.days.forEach { t ->
                OutlinedButton(onClick = { uebernehmen = null; vm.adoptIdea(s, i.id, t.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Tag ${t.number}" + (t.date?.let { " · ${Datum.anzeige(it)}" } ?: ""))
                }
            }
        }
    }
}

@Composable
private fun IdeeDialog(i: Idee?, onSave: (IdeePatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)? = null) {
    var titel by remember { mutableStateOf(i?.title.orEmpty()) }
    var art by remember { mutableStateOf(i?.kind ?: "sight") }
    var ort by remember { mutableStateOf(i?.place.orEmpty()) }
    var url by remember { mutableStateOf(i?.url.orEmpty()) }
    var notiz by remember { mutableStateOf(i?.note.orEmpty()) }
    FormDialog(if (i == null) "Neue Idee" else "Idee bearbeiten", onOk = { onSave(IdeePatch().title(titel.trim()).kind(art).place(ort).url(url.trim()).note(notiz)) },
        onCancel = onCancel, okAktiv = titel.isNotBlank(), onLoeschen = onLoeschen) {
        Feld("Titel", titel, { titel = it })
        Wahl("Art", StoppArt.alle, art) { if (it != null) art = it }
        Feld("Ort", ort, { ort = it })
        Feld("Link", url, { url = it })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
    }
}

// ── Budget und Abrechnung ───────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s) { vm.loadBudget(s) }
    val b = vm.rz.budget
    var neu by remember { mutableStateOf(false) }
    var bearbeiten by remember { mutableStateOf<BudgetPosten?>(null) }
    if (b == null) { Text("Wird geladen …", color = Hc.farben.muted); return }
    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Budget (${b.currency})", style = MaterialTheme.typography.titleMedium)
            Text("Geplant ${geld(b.summary.planned)} · Ausgegeben ${geld(b.summary.actual)}")
            Text("Rest ${geld(b.summary.difference)}", color = if (b.summary.overPlan) MaterialTheme.colorScheme.error else Hc.farben.ink, fontWeight = FontWeight.SemiBold)
            b.summary.percentSpent?.let { LinearProgressIndicator(progress = { (it / 100.0).coerceIn(0.0, 1.0).toFloat() }, Modifier.fillMaxWidth()) }
        }
    }
    if (r.canEdit) Button(onClick = { neu = true }, enabled = !vm.busy) { Text("Posten hinzufügen") }
    b.categories.forEach { k ->
        Text("${k.name}: ${geld(k.actual)} von ${geld(k.planned)}", style = MaterialTheme.typography.titleSmall)
        k.items.forEach { p ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.title + if (p.fromLodging) " (Unterkunft)" else "")
                    Text("geplant ${geld(p.planned, p.currency)} · ist ${geld(p.actual, p.currency)}", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                }
                if (r.canEdit && !p.fromLodging && p.id != null) TextButton(onClick = { bearbeiten = p }) { Text("…") }
            }
        }
    }
    if (b.withoutRate.isNotEmpty()) {
        Text("Ohne Wechselkurs (nicht in der Summe)", style = MaterialTheme.typography.titleSmall)
        b.withoutRate.forEach { Text("• ${it.title}: ${geld(it.actual ?: it.planned, it.currency)}", style = MaterialTheme.typography.bodySmall) }
    }
    vm.rz.abrechnung?.takeIf { it.hasData }?.let { a ->
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Abrechnung", style = MaterialTheme.typography.titleMedium)
                a.people.forEach { p -> Text("${p.user.displayName}: gezahlt ${geld(p.paid)}, Anteil ${geld(p.share)}, Saldo ${geld(p.balance)}") }
                if (a.transfers.isNotEmpty()) Text("Ausgleich", style = MaterialTheme.typography.titleSmall)
                a.transfers.forEach { Text("${it.from.displayName} → ${it.to.displayName}: ${geld(it.amount, a.currency)}", fontWeight = FontWeight.Medium) }
                if (a.withoutPayer.isNotEmpty()) Text("Ohne Zahler: " + a.withoutPayer.joinToString { it.title }, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            }
        }
    }
    if (neu) KostenDialog(vm, r, null, onSave = { neu = false; vm.addCost(s, it) }, onCancel = { neu = false })
    bearbeiten?.let { p ->
        KostenDialog(vm, r, p, onSave = { bearbeiten = null; vm.updateCost(s, p.id!!, it) }, onCancel = { bearbeiten = null }, onLoeschen = { bearbeiten = null; vm.deleteCost(s, p.id!!) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KostenDialog(vm: AppViewModel, r: Reise, p: BudgetPosten?, onSave: (KostenPatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)? = null) {
    var art by remember { mutableStateOf<String?>(null) }
    var titel by remember { mutableStateOf(p?.title.orEmpty()) }
    var plan by remember { mutableStateOf(p?.planned.orEmpty()) }
    var ist by remember { mutableStateOf(p?.actual.orEmpty()) }
    var waehrung by remember { mutableStateOf(p?.currency?.ifBlank { null } ?: r.currency) }
    var kurs by remember { mutableStateOf("") }
    var datum by remember { mutableStateOf<String?>(null) }
    var zahler by remember { mutableStateOf<Long?>(null) }
    var teilen by remember { mutableStateOf<Set<Long>>(emptySet()) }
    fun z(t: String) = t.trim().replace(',', '.').ifBlank { null }
    FormDialog(if (p == null) "Neuer Posten" else "Posten bearbeiten", onOk = {
        val k = KostenPatch().title(titel.trim()).planned(z(plan)).actual(z(ist)).currency(waehrung.trim().uppercase())
        if (art != null) k.category(art!!) else if (p == null) k.category("other")
        datum?.let { k.date(it) }
        if (waehrung.trim().uppercase() != r.currency) k.rate(z(kurs))
        zahler?.let { k.paidBy(it) }
        if (teilen.isNotEmpty()) k.splitAmong(teilen.toList())
        onSave(k)
    }, onCancel = onCancel, okAktiv = titel.isNotBlank() && (z(plan) != null || z(ist) != null), onLoeschen = onLoeschen) {
        Feld("Bezeichnung", titel, { titel = it })
        Wahl(if (p == null) "Kategorie" else "Kategorie (leer = unverändert)", KostenArt.alle, art) { art = it }
        Feld("Geplant", plan, { plan = it }, zahl = true)
        Feld("Tatsächlich ausgegeben", ist, { ist = it }, zahl = true)
        Feld("Währung", waehrung, { waehrung = it.take(3) })
        if (waehrung.trim().uppercase() != r.currency) Feld("Kurs: 1 $waehrung = ? ${r.currency}", kurs, { kurs = it }, zahl = true)
        DatumFeld("Datum", datum, { datum = it }, Modifier.fillMaxWidth(), loeschbar = true)
        if (vm.rz.nutzer.isNotEmpty()) {
            Wahl("Bezahlt von (Standard: du)", vm.rz.nutzer.map { it.id.toString() to it.displayName }, zahler?.toString()) { zahler = it?.toLong() }
            Text("Aufgeteilt auf (leer = alle Mitreisenden)", style = MaterialTheme.typography.labelLarge, color = Hc.farben.muted)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.rz.nutzer.forEach { u -> FilterChip(u.id in teilen, { teilen = if (u.id in teilen) teilen - u.id else teilen + u.id }, label = { Text(u.displayName) }) }
            }
        }
        if (p != null) Text("Leere Felder lassen den Posten unverändert; Aufteilung und Zahler werden nur bei Auswahl geändert.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
    }
}

// ── Dokumente ───────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DokumenteTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s) { vm.loadDocuments(s) }
    val d = vm.rz.dokumente
    var gewaehlt by remember { mutableStateOf<android.net.Uri?>(null) }
    var bearbeiten by remember { mutableStateOf<ReiseDokument?>(null) }
    var zielDok by remember { mutableStateOf<ReiseDokument?>(null) }
    val waehlen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) gewaehlt = uri }
    val speichern = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val x = zielDok
        if (uri != null && x != null) vm.downloadDocument(s, x.id, uri)
        zielDok = null
    }
    if (d == null) { Text("Wird geladen …", color = Hc.farben.muted); return }
    Text("Du siehst deine eigenen und die mit der Reise geteilten Dokumente.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
    if (r.canEdit) Button(onClick = { waehlen.launch(arrayOf("*/*")) }, enabled = !vm.busy && d.count < d.limit) { Text("Dokument hochladen") }
    if (d.results.isEmpty()) Text("Keine Dokumente.", color = Hc.farben.muted)
    d.results.forEach { x ->
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(x.title, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(DokumentArt.label(x.kind), x.originalName, "%.1f MB".format(x.sizeBytes / 1048576.0), x.validUntil?.let { "gültig bis ${Datum.anzeige(it)}" },
                        if (x.shared) "geteilt" else "nur du").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                )
                x.expiryWarning?.let { Text(it.text, color = if (it.level == "red") MaterialTheme.colorScheme.error else Hc.farben.ink, style = MaterialTheme.typography.bodySmall) }
                Row {
                    TextButton(onClick = { zielDok = x; speichern.launch(x.originalName.ifBlank { x.title }) }) { Text("Herunterladen") }
                    if (x.isMine) TextButton(onClick = { bearbeiten = x }) { Text("Ändern") }
                }
            }
        }
    }
    gewaehlt?.let { uri ->
        DokumentDialog(null, onSave = { t, k, v, _, sh -> gewaehlt = null; vm.uploadDocument(s, uri, t, k, v, sh) }, onCancel = { gewaehlt = null })
    }
    bearbeiten?.let { x ->
        DokumentDialog(x, onSave = { t, k, v, n, sh -> bearbeiten = null; vm.updateDocument(s, x.id, t, k, v, n, sh) }, onCancel = { bearbeiten = null }, onLoeschen = { bearbeiten = null; vm.deleteDocument(s, x.id) })
    }
}

@Composable
private fun DokumentDialog(x: ReiseDokument?, onSave: (String, String, String?, String, Boolean) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)? = null) {
    var titel by remember { mutableStateOf(x?.title.orEmpty()) }
    var art by remember { mutableStateOf(x?.kind ?: "other") }
    var bis by remember { mutableStateOf(x?.validUntil) }
    var notiz by remember { mutableStateOf(x?.note.orEmpty()) }
    var geteilt by remember { mutableStateOf(x?.shared ?: false) }
    FormDialog(if (x == null) "Dokument hochladen" else "Dokument ändern", okText = if (x == null) "Hochladen" else "Speichern",
        onOk = { onSave(titel.trim(), art, bis, notiz, geteilt) }, onCancel = onCancel, onLoeschen = onLoeschen) {
        Feld("Titel (leer = Dateiname)", titel, { titel = it })
        Wahl("Art", DokumentArt.alle, art) { if (it != null) art = it }
        DatumFeld("Gültig bis", bis, { bis = it }, Modifier.fillMaxWidth(), loeschbar = true)
        if (x != null) Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Für alle der Reise sichtbar", Modifier.weight(1f))
            Switch(geteilt, { geteilt = it })
        }
    }
}

// ── Tagebuch ────────────────────────────────────────────────────────────

@Composable
private fun TagebuchTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    LaunchedEffect(s) { vm.loadJournal(s) }
    var neu by remember { mutableStateOf(false) }
    var bearbeiten by remember { mutableStateOf<TagebuchEintrag?>(null) }
    if (r.canEdit) Button(onClick = { neu = true }) { Text("Eintrag schreiben") }
    if (vm.rz.tagebuch.isEmpty() && !vm.busy) Text("Noch keine Einträge.", color = Hc.farben.muted)
    vm.rz.tagebuch.forEach { e ->
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Datum.anzeige(e.date) + (e.authorName?.let { " · $it" } ?: "") + if (e.private) " · privat" else "", style = MaterialTheme.typography.labelLarge, color = Hc.farben.muted)
                Text(e.text)
                if (e.mine) TextButton(onClick = { bearbeiten = e }) { Text("Ändern") }
            }
        }
    }
    if (neu) TagebuchDialog(null, r, onSave = { neu = false; vm.addJournal(s, it) }, onCancel = { neu = false })
    bearbeiten?.let { e -> TagebuchDialog(e, r, onSave = { bearbeiten = null; vm.updateJournal(s, e.id, it) }, onCancel = { bearbeiten = null }, onLoeschen = { bearbeiten = null; vm.deleteJournal(s, e.id) }) }
}

@Composable
private fun TagebuchDialog(e: TagebuchEintrag?, r: Reise, onSave: (TagebuchPatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)? = null) {
    var datum by remember { mutableStateOf<String?>(e?.date ?: java.time.LocalDate.now().toString()) }
    var text by remember { mutableStateOf(e?.text.orEmpty()) }
    var privat by remember { mutableStateOf(e?.private ?: false) }
    FormDialog(if (e == null) "Neuer Eintrag" else "Eintrag ändern", onOk = { onSave(TagebuchPatch().date(datum!!).text(text.trim()).private(privat)) },
        onCancel = onCancel, okAktiv = datum != null && text.isNotBlank(), onLoeschen = onLoeschen) {
        DatumFeld("Tag", datum, { datum = it }, Modifier.fillMaxWidth())
        Feld("Text (höchstens 5000 Zeichen)", text, { text = it.take(5000) }, einzeilig = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Privat (nur für dich)", Modifier.weight(1f))
            Switch(privat, { privat = it })
        }
    }
}

// ── Karte ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReiseKarteTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    var neueKachel by remember { mutableIntStateOf(0) }
    val lader = remember { TileLader(context, { vm.kartenClient(s.instance) }, scope) { neueKachel++ } }
    DisposableEffect(Unit) { onDispose { lader.schliessen() } }
    LaunchedEffect(s) { vm.offlineLesen(s.key) }
    LaunchedEffect(vm.offlineDateien) { lader.offline = vm.offlineDateien }
    val zustand = remember { KartenZustand() }
    val punkte = remember(r) {
        r.days.flatMap { t -> t.stops.mapNotNull { st -> if (st.latitude != null && st.longitude != null) RouteWegpunkt(st.latitude!!, st.longitude!!, st.name) else null } } +
            r.lodgings.mapNotNull { u -> if (u.latitude != null && u.longitude != null) RouteWegpunkt(u.latitude!!, u.longitude!!, u.name) else null }
    }
    var gezeigt by remember { mutableStateOf(false) }
    LaunchedEffect(punkte, zustand.groesse) {
        if (!gezeigt && punkte.isNotEmpty() && zustand.groesse.width > 0) { zustand.zeige(punkte.map { GeoPunkt(it.lat, it.lon) }, dichte, 14.0); gezeigt = true }
    }
    var offline by remember { mutableStateOf(false) }
    if (punkte.isEmpty()) Text("Noch keine Stopps oder Unterkünfte mit Position. Beim Stopp „Ort suchen“ nutzen.", color = Hc.farben.muted)
    val standort = rememberStandort(zustand)
    KartenAnsicht(
        zustand, lader, "osm", Modifier.fillMaxWidth().height(380.dp), wegpunkte = punkte, nachNeuenKacheln = neueKachel,
        position = standort.fix, onStandort = { standort.zeigen() }, standortAktiv = standort.mitte, onBewegt = { standort.loslassen() },
    )
    standort.hinweis?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Text("${punkte.size} Orte auf der Karte.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
    OutlinedButton(onClick = { offline = true }, enabled = punkte.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text(if (vm.offlineDateien.isEmpty()) "Karte für unterwegs laden (offline)" else "Offline-Karte aktualisieren (${vm.offlineDateien.size} gespeichert)")
    }
    if (offline) TripOfflineDialog(vm, s, onClose = { offline = false; vm.clearOfflinePlan() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TripOfflineDialog(vm: AppViewModel, s: Screen.XplorerReise, onClose: () -> Unit) {
    var quelle by remember { mutableStateOf("osm") }
    var zmin by remember { mutableIntStateOf(10) }
    val plan = vm.offlinePlan
    LaunchedEffect(quelle, zmin) { vm.loadTripOfflinePlan(s, quelle, zmin, null) }
    FormDialog("Karte für unterwegs", okText = "Laden", okAktiv = plan != null && plan.fits && !vm.busy, onOk = { vm.downloadTripOffline(s, quelle, plan!!.zoomMin, plan.zoomMax); onClose() }, onCancel = onClose) {
        Wahl("Karte", listOf("osm" to "Straßenkarte", "opentopo" to "Topografisch"), quelle) { if (it != null) quelle = it }
        Wahl("Kleinste Zoomstufe", (8..14).map { it.toString() to "$it" }, zmin.toString()) { if (it != null) zmin = it.toInt() }
        if (plan != null) {
            Text("${plan.tiles} Kacheln, etwa ${"%.1f".format(plan.sizeMb)} MB (höchstens ${plan.limit}).")
            if (!plan.fits) Text("Zu viele Kacheln: kleinere Zoomstufe wählen" + (plan.suggestedZmax?.let { " (bis Stufe $it möglich)" } ?: "") + ".", color = MaterialTheme.colorScheme.error)
        }
    }
}

// ── Mehr: Live, Wetter, Teilen, Gästelink, Erinnerungen, Mappe ──────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MehrTab(vm: AppViewModel, s: Screen.XplorerReise, r: Reise) {
    val context = LocalContext.current
    LaunchedEffect(s) { vm.loadReminders(s); if (r.canEdit) vm.loadLive(s) }
    var teilen by remember { mutableStateOf(false) }
    var gast by remember { mutableStateOf(false) }
    var mappe by remember { mutableStateOf(false) }
    var wetter by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(false) }
    val speichern = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.saveDossier(s, vm.rz.dossierAbschnitte, uri)
    }
    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Wetter", style = MaterialTheme.typography.titleMedium)
            Text("Vorhersage je Reisetag, sonst Klimawerte.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            OutlinedButton(onClick = { wetter = true; vm.loadTripWeather(s) }) { Text("Wetter der Reise") }
        }
    }
    if (r.canEdit) HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Live-Standort teilen", style = MaterialTheme.typography.titleMedium)
            Text("Mitreisende sehen deine letzte Position. Das Teilen endet nach 1, 2, 4 oder 8 Stunden von selbst.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            OutlinedButton(onClick = { live = true }) { Text(if (vm.rz.live?.sharing == true) "Standort wird geteilt …" else "Standort teilen …") }
        }
    }
    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Erinnerungen", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Stornofrist, Abreise und Wetterwarnung melden", Modifier.weight(1f))
                Switch(vm.rz.erinnerungen ?: true, { vm.setReminders(s, it) }, enabled = r.canEdit && vm.rz.erinnerungen != null)
            }
        }
    }
    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Reisemappe (PDF)", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { mappe = true }) { Text("Reisemappe speichern") }
        }
    }
    if (r.isOwner) {
        HcKarte(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Teilen", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { teilen = true; vm.loadTripSharing(s) }) { Text("Mitplaner und Zuschauer …") }
                OutlinedButton(onClick = { gast = true }) { Text(if (r.guestLink?.active == true) "Gästelink verwalten" else "Gästelink erstellen") }
            }
        }
    }
    Text("Reiseabschluss (Weltkarte markieren) und Weltkarten verwaltest du weiterhin im Web.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)

    if (wetter) FormDialog("Wetter", okText = "Schließen", onOk = { wetter = false }, onCancel = { wetter = false }) {
        val w = vm.rz.wetter
        when {
            vm.rz.wetterFehlt -> Text("Die Wetter-App ist auf dieser Instanz nicht eingeschaltet.")
            w == null -> Text("Wird geladen …")
            else -> {
                if (w.unavailable) Text("Der Wetterdienst ist gerade nicht erreichbar.", color = MaterialTheme.colorScheme.error)
                w.warnings.forEach { Text("⚠ Tag ${it.dayNumber}: ${it.text}", color = MaterialTheme.colorScheme.error) }
                w.days.forEach { d ->
                    Text("Tag ${d.dayNumber ?: "?"} ${d.date?.let { Datum.anzeige(it) } ?: ""} ${d.place ?: ""}".trim(), fontWeight = FontWeight.SemiBold)
                    Text(
                        if (d.kind == null) (d.reason ?: "kein Wetter")
                        else listOfNotNull(d.description, d.tempMin?.let { "%.0f°".format(it) }, d.tempMax?.let { "bis %.0f°".format(it) },
                            d.precipitationProbability?.let { "Regen %.0f %%".format(it) }, if (d.kind == "klima") "(Klimawert)" else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                    )
                }
                w.attribution?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted) }
            }
        }
    }
    if (mappe) {
        var plan by remember { mutableStateOf(true) }
        var unterkunft by remember { mutableStateOf(true) }
        var packen by remember { mutableStateOf(true) }
        var budget by remember { mutableStateOf(false) }
        FormDialog("Reisemappe", okText = "Speichern", onOk = {
            mappe = false
            vm.rz.dossierAbschnitte = listOfNotNull("plan".takeIf { plan }, "lodging".takeIf { unterkunft }, "packing".takeIf { packen }, "budget".takeIf { budget }).ifEmpty { listOf("plan") }
            speichern.launch("${r.title.ifBlank { "Reise" }}.pdf")
        }, onCancel = { mappe = false }) {
            listOf(Triple("Tagesplan", plan) { v: Boolean -> plan = v }, Triple("Unterkünfte", unterkunft) { v: Boolean -> unterkunft = v },
                Triple("Packliste", packen) { v: Boolean -> packen = v }, Triple("Budget", budget) { v: Boolean -> budget = v }).forEach { (n, an, set) ->
                Row(verticalAlignment = Alignment.CenterVertically) { Text(n, Modifier.weight(1f)); Switch(an, set) }
            }
        }
    }
    if (teilen) FreigabeDialog(vm, s, onClose = { teilen = false })
    if (gast) GastDialog(vm, s, r, onClose = { gast = false })
    if (live) LiveDialog(vm, s, onClose = { live = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FreigabeDialog(vm: AppViewModel, s: Screen.XplorerReise, onClose: () -> Unit) {
    val f = vm.rz.freigabe
    var planer by remember(f) { mutableStateOf(f?.editors?.map { it.id }?.toSet().orEmpty()) }
    var gaeste by remember(f) { mutableStateOf(f?.viewers?.map { it.id }?.toSet().orEmpty()) }
    FormDialog("Teilen", okText = "Speichern", okAktiv = f != null && !vm.busy, onOk = { vm.saveTripSharing(s, planer.toList(), gaeste.toList()); onClose() }, onCancel = onClose) {
        if (f == null) Text("Wird geladen …") else {
            Text("Mitplaner dürfen den Plan ändern, Zuschauer nur ansehen.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            vm.rz.nutzer.forEach { u ->
                Text(u.displayName, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(u.id in planer, { planer = if (u.id in planer) planer - u.id else planer + u.id; gaeste = gaeste - u.id }, label = { Text("Mitplaner") })
                    FilterChip(u.id in gaeste, { gaeste = if (u.id in gaeste) gaeste - u.id else gaeste + u.id; planer = planer - u.id }, label = { Text("Zuschauer") })
                }
            }
        }
    }
}

@Composable
private fun GastDialog(vm: AppViewModel, s: Screen.XplorerReise, r: Reise, onClose: () -> Unit) {
    val context = LocalContext.current
    val g = r.guestLink
    var bis by remember { mutableStateOf(g?.until ?: g?.suggestedUntil) }
    FormDialog("Gästelink", okText = "Schließen", onOk = onClose, onCancel = onClose) {
        Text("Wer den Link kennt, sieht den Tagesplan ohne Notizen, Buchungsdaten und Preise. Ein neuer Link macht den alten ungültig.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        if (g?.active == true && g.url != null) {
            Text(g.url!!, fontWeight = FontWeight.Medium)
            Text(if (g.until != null) "gültig bis ${Datum.anzeige(g.until)}" else "ohne Ablaufdatum", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, g.url), "Gästelink teilen"))
            }) { Text("Teilen …") }
            TextButton(onClick = { vm.revokeGuestLink(s); onClose() }) { Text("Widerrufen", color = MaterialTheme.colorScheme.error) }
        } else if (g?.expired == true) Text("Der letzte Link ist abgelaufen.")
        DatumFeld("Gültig bis", bis, { bis = it }, Modifier.fillMaxWidth(), loeschbar = true)
        Button(onClick = { vm.createGuestLink(s, bis, ohneAblauf = bis == null); onClose() }) { Text("Neuen Link erzeugen") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveDialog(vm: AppViewModel, s: Screen.XplorerReise, onClose: () -> Unit) {
    val l = vm.rz.live
    var stunden by remember { mutableIntStateOf(2) }
    FormDialog("Live-Standort", okText = "Schließen", onOk = onClose, onCancel = onClose) {
        if (l == null) { Text("Wird geladen …"); return@FormDialog }
        Text("Die Position wird im Hintergrund gemeldet (mit Benachrichtigung), auch bei gesperrtem Bildschirm. Stoppen kannst du jederzeit.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        if (l.sharing) {
            Text("Du teilst deinen Standort" + (l.expiresAt?.let { " bis ${it.take(16).replace('T', ' ')}" } ?: "") + ".", fontWeight = FontWeight.Medium)
            Button(onClick = { vm.stopLive(s) }) { Text("Teilen beenden") }
        } else {
            Wahl("Dauer", l.durationsHours.map { it.toString() to "$it Std." }, stunden.toString()) { if (it != null) stunden = it.toInt() }
            Button(onClick = { vm.startLive(s, stunden) }) { Text("Standort teilen") }
        }
        if (l.others.isEmpty()) Text("Gerade teilt niemand sonst.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        l.others.forEach { o ->
            Text("${o.name}: ${"%.4f".format(o.latitude)}, ${"%.4f".format(o.longitude)} (vor ${o.ageMinutes} min${if (o.stale) ", veraltet" else ""})", style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { vm.loadLive(s) }) { Text("Aktualisieren") }
    }
    // Position melden, solange der Dialog offen ist und das Teilen läuft
    LivePositionsMelder(vm, s, aktiv = l?.sharing == true)
}
