package de.sryoshi.hcapp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.Datum
import de.sryoshi.hcapp.core.EtappePatch
import de.sryoshi.hcapp.core.EtappenArt
import de.sryoshi.hcapp.core.Reise
import de.sryoshi.hcapp.core.ReiseEtappe
import de.sryoshi.hcapp.core.ReisePatch
import de.sryoshi.hcapp.core.ReiseStatus
import de.sryoshi.hcapp.core.ReiseStopp
import de.sryoshi.hcapp.core.ReiseTag
import de.sryoshi.hcapp.core.ReiseUnterkunft
import de.sryoshi.hcapp.core.StoppArt
import de.sryoshi.hcapp.core.StoppPatch
import de.sryoshi.hcapp.core.TagPatch
import de.sryoshi.hcapp.core.UnterkunftArt
import de.sryoshi.hcapp.core.UnterkunftPatch
import de.sryoshi.hcapp.addDay
import de.sryoshi.hcapp.addLeg
import de.sryoshi.hcapp.addLodging
import de.sryoshi.hcapp.addStop
import de.sryoshi.hcapp.createTrip
import de.sryoshi.hcapp.deleteDay
import de.sryoshi.hcapp.deleteLeg
import de.sryoshi.hcapp.deleteLodging
import de.sryoshi.hcapp.deleteStop
import de.sryoshi.hcapp.deleteTrip
import de.sryoshi.hcapp.filterTrips
import de.sryoshi.hcapp.generateDays
import de.sryoshi.hcapp.loadTrip
import de.sryoshi.hcapp.loadTrips
import de.sryoshi.hcapp.moveDay
import de.sryoshi.hcapp.moveStop
import de.sryoshi.hcapp.updateDay
import de.sryoshi.hcapp.updateLeg
import de.sryoshi.hcapp.updateLodging
import de.sryoshi.hcapp.updateStop
import de.sryoshi.hcapp.updateTrip
import de.sryoshi.hcapp.ui.theme.Hc
import kotlinx.coroutines.launch

// ── Gemeinsame Bausteine ────────────────────────────────────────────────

/** Dialog mit scrollbarem Formular; [onLoeschen] zeigt zusätzlich „Löschen“. */
@Composable
internal fun FormDialog(
    titel: String, onOk: () -> Unit, onCancel: () -> Unit, okText: String = "Speichern", okAktiv: Boolean = true,
    onLoeschen: (() -> Unit)? = null, inhalt: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel, title = { Text(titel) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { inhalt() } },
        confirmButton = { TextButton(onClick = onOk, enabled = okAktiv) { Text(okText) } },
        dismissButton = {
            Row {
                if (onLoeschen != null) TextButton(onClick = onLoeschen) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onCancel) { Text("Abbrechen") }
            }
        },
    )
}

@Composable
internal fun Feld(label: String, wert: String, onChange: (String) -> Unit, zahl: Boolean = false, einzeilig: Boolean = true, kommentar: String? = null) {
    OutlinedTextField(
        wert, onChange, label = { Text(label) }, singleLine = einzeilig, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = if (zahl) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        supportingText = kommentar?.let { { Text(it) } },
    )
}

internal fun geld(s: String?, waehrung: String = ""): String = if (s == null) "–" else listOf(s.replace('.', ','), waehrung).filter { it.isNotBlank() }.joinToString(" ")

internal fun zeitraum(von: String?, bis: String?): String = when {
    von != null && bis != null -> "${Datum.anzeige(von)} – ${Datum.anzeige(bis)}"
    von != null -> "ab ${Datum.anzeige(von)}"
    bis != null -> "bis ${Datum.anzeige(bis)}"
    else -> "ohne Datum"
}

// ── Reisen: Liste ───────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerReisenScreen(vm: AppViewModel, s: Screen.XplorerReisen) {
    LaunchedEffect(s) { vm.loadTrips(s) }
    var neu by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { XplorerTabs(vm, s.instance, s.me, 1) }
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reisen", style = MaterialTheme.typography.headlineSmall, color = Hc.farben.ink)
                Text("Tagesplan, Unterkünfte, Packliste, Budget und mehr – wie im Web, auch unterwegs.", color = Hc.farben.muted)
                Button(onClick = { neu = true }) { Text("Neue Reise") }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(vm.rz.status.isEmpty(), { vm.filterTrips(s, "") }, label = { Text("Alle") })
                ReiseStatus.alle.forEach { (k, n) -> FilterChip(vm.rz.status == k, { vm.filterTrips(s, k) }, label = { Text(n) }) }
            }
        }
        item { ErrorText(vm) }
        if (vm.rz.reisen.isEmpty() && !vm.busy) item { Text("Noch keine Reisen.", color = Hc.farben.muted) }
        items(vm.rz.reisen, key = { it.key }) { r ->
            HcKarte(Modifier.fillMaxWidth(), onClick = { vm.show(Screen.XplorerReise(s.instance, s.me, r.key, r.title)) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Pille(ReiseStatus.label(r.status), Hc.farben.appSoft, Hc.farben.appInk)
                    }
                    Text(zeitraum(r.startDate, r.endDate), color = Hc.farben.muted)
                    Text(
                        listOfNotNull(r.daysCount?.let { "$it Tage" }, r.stopsCount?.let { "$it Stopps" }, if (!r.isOwner) r.owner?.let { "von ${it.displayName}" } else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                    )
                }
            }
        }
    }
    if (neu) ReiseDialog(null, onSave = { neu = false; vm.createTrip(s, it) }, onCancel = { neu = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReiseDialog(r: Reise?, onSave: (ReisePatch) -> Unit, onCancel: () -> Unit) {
    var titel by remember { mutableStateOf(r?.title.orEmpty()) }
    var status by remember { mutableStateOf(r?.status ?: "idea") }
    var von by remember { mutableStateOf(r?.startDate) }
    var bis by remember { mutableStateOf(r?.endDate) }
    var waehrung by remember { mutableStateOf(r?.currency ?: "EUR") }
    var notiz by remember { mutableStateOf(r?.note.orEmpty()) }
    FormDialog(if (r == null) "Neue Reise" else "Reise bearbeiten", onOk = {
        onSave(ReisePatch().title(titel.trim()).status(status).startDate(von).endDate(bis).currency(waehrung.trim().uppercase()).note(notiz))
    }, onCancel = onCancel, okAktiv = titel.isNotBlank()) {
        Feld("Titel", titel, { titel = it })
        Wahl("Status", ReiseStatus.alle, status) { if (it != null) status = it }
        DatumFeld("Von", von, { von = it }, Modifier.fillMaxWidth(), loeschbar = true)
        DatumFeld("Bis", bis, { bis = it }, Modifier.fillMaxWidth(), loeschbar = true)
        Feld("Währung (z. B. EUR)", waehrung, { waehrung = it.take(3) })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
    }
}

// ── Plan: Dialoge ───────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StoppDialog(
    vm: AppViewModel, s: Screen.XplorerReise, stopp: ReiseStopp?, onSave: (StoppPatch) -> Unit, onCancel: () -> Unit,
    onLoeschen: (() -> Unit)? = null, onVerschieben: ((Boolean) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(stopp?.name.orEmpty()) }
    var art by remember { mutableStateOf(stopp?.kind ?: "sight") }
    var ort by remember { mutableStateOf(stopp?.place.orEmpty()) }
    var lat by remember { mutableStateOf(stopp?.latitude) }
    var lon by remember { mutableStateOf(stopp?.longitude) }
    var zeit by remember { mutableStateOf(stopp?.startTime.orEmpty()) }
    var dauer by remember { mutableStateOf(stopp?.durationMinutes?.toString().orEmpty()) }
    var url by remember { mutableStateOf(stopp?.url.orEmpty()) }
    var notiz by remember { mutableStateOf(stopp?.note.orEmpty()) }
    var tour by remember { mutableStateOf(stopp?.tour?.key) }
    var suche by remember { mutableStateOf("") }
    var treffer by remember { mutableStateOf<List<de.sryoshi.hcapp.core.OrtTreffer>>(emptyList()) }
    var cc by remember { mutableStateOf(stopp?.countryCode.orEmpty()) }
    LaunchedEffect(art) { if (art == "hike" && vm.touren.isEmpty()) vm.loadTours(Screen.XplorerTouren(s.instance, s.me)) }

    FormDialog(if (stopp == null) "Neuer Stopp" else "Stopp bearbeiten", onOk = {
        val p = StoppPatch().name(name.trim()).kind(art).place(ort.trim()).startTime(zeit.ifBlank { null }).durationMinutes(dauer.toIntOrNull()).url(url.trim()).note(notiz)
        lat?.let { p.latitude(it) }; lon?.let { p.longitude(it) }
        if (cc.isNotBlank()) p.countryCode(cc)
        if (art == "hike") p.tourKey(tour) else if (stopp?.tour != null) p.tourKey(null)
        onSave(p)
    }, onCancel = onCancel, okAktiv = name.isNotBlank() || (art == "hike" && tour != null), onLoeschen = onLoeschen) {
        Feld("Name", name, { name = it })
        Wahl("Art", StoppArt.alle, art) { if (it != null) art = it }
        if (art == "hike") {
            Text("Wanderung", style = MaterialTheme.typography.labelLarge, color = Hc.farben.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.touren.take(40).forEach { t -> FilterChip(tour == t.key, { tour = if (tour == t.key) null else t.key }, label = { Text(t.title) }) }
            }
        }
        Feld("Ort", ort, { ort = it })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(suche, { suche = it }, label = { Text("Ort suchen") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = {
                scope.launch { treffer = runCatching { vm.kartenClient(s.instance).searchPlaces(suche.trim()) }.getOrDefault(emptyList()).take(6) }
            }, enabled = suche.trim().length >= 2) { Text("Suchen") }
        }
        treffer.forEach { t ->
            TextButton(onClick = {
                ort = t.name; lat = t.latitude; lon = t.longitude; cc = t.countryCode; if (name.isBlank()) name = t.name; treffer = emptyList()
            }) { Text(t.name + if (t.sub.isNotBlank()) " – ${t.sub}" else "") }
        }
        if (lat != null && lon != null) Text("Position: ${"%.4f".format(lat)}, ${"%.4f".format(lon)}", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        Zeitfeld(zeit, { zeit = it }, "Beginn", Modifier.fillMaxWidth())
        Feld("Dauer in Minuten", dauer, { dauer = it.filter(Char::isDigit).take(4) }, zahl = true)
        Feld("Link", url, { url = it })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
        if (onVerschieben != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onVerschieben(true) }) { Text("Früher") }
            OutlinedButton(onClick = { onVerschieben(false) }) { Text("Später") }
        }
    }
}

@Composable
internal fun TagDialog(t: ReiseTag, onSave: (TagPatch) -> Unit, onCancel: () -> Unit, onLoeschen: () -> Unit, onVerschieben: (Boolean) -> Unit) {
    var datum by remember { mutableStateOf(t.date) }
    var titel by remember { mutableStateOf(t.title) }
    var notiz by remember { mutableStateOf(t.note) }
    FormDialog("Tag ${t.number}", onOk = { onSave(TagPatch().date(datum).title(titel.trim()).note(notiz)) }, onCancel = onCancel, onLoeschen = onLoeschen) {
        DatumFeld("Datum", datum, { datum = it }, Modifier.fillMaxWidth(), loeschbar = true)
        Feld("Titel", titel, { titel = it })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onVerschieben(true) }) { Text("Früher") }
            OutlinedButton(onClick = { onVerschieben(false) }) { Text("Später") }
        }
    }
}

@Composable
internal fun EtappeDialog(r: Reise, e: ReiseEtappe?, onSave: (EtappePatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)?) {
    var von by remember { mutableStateOf(e?.fromStopId) }
    var nach by remember { mutableStateOf(e?.toStopId) }
    var art by remember { mutableStateOf(e?.mode ?: "car") }
    var ab by remember { mutableStateOf(e?.departureTime.orEmpty()) }
    var an by remember { mutableStateOf(e?.arrivalTime.orEmpty()) }
    var km by remember { mutableStateOf(e?.distanceKm.orEmpty()) }
    var ref by remember { mutableStateOf(e?.bookingRef.orEmpty()) }
    var notiz by remember { mutableStateOf(e?.note.orEmpty()) }
    val stopps = r.days.flatMap { t -> t.stops.map { "Tag ${t.number}: ${it.name}" to it.id } }
    FormDialog(if (e == null) "Neue Etappe" else "Etappe bearbeiten", onOk = {
        val p = EtappePatch().mode(art).departureTime(ab.ifBlank { null }).arrivalTime(an.ifBlank { null }).distanceKm(km.ifBlank { null }.takeIf { it?.replace(',', '.')?.toDoubleOrNull() != null }?.replace(',', '.')).bookingRef(ref).note(notiz)
        if (e == null) { von?.let { p.fromStop(it) }; nach?.let { p.toStop(it) } }
        onSave(p)
    }, onCancel = onCancel, okAktiv = e != null || (von != null && nach != null && von != nach), onLoeschen = onLoeschen) {
        if (e == null) {
            Wahl("Von", stopps.map { it.second.toString() to it.first }, von?.toString()) { von = it?.toLong() }
            Wahl("Nach", stopps.map { it.second.toString() to it.first }, nach?.toString()) { nach = it?.toLong() }
        } else Text("${r.stopp(e.fromStopId)?.name ?: "?"} → ${r.stopp(e.toStopId)?.name ?: "?"}", fontWeight = FontWeight.SemiBold)
        Wahl("Verkehrsmittel", EtappenArt.alle, art) { if (it != null) art = it }
        Zeitfeld(ab, { ab = it }, "Abfahrt", Modifier.fillMaxWidth())
        Zeitfeld(an, { an = it }, "Ankunft", Modifier.fillMaxWidth())
        Feld("Strecke in km", km, { km = it }, zahl = true)
        Feld("Buchungsnummer", ref, { ref = it })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
    }
}

@Composable
internal fun UnterkunftDialog(r: Reise, u: ReiseUnterkunft?, onSave: (UnterkunftPatch) -> Unit, onCancel: () -> Unit, onLoeschen: (() -> Unit)?) {
    var name by remember { mutableStateOf(u?.name.orEmpty()) }
    var art by remember { mutableStateOf(u?.kind ?: "hotel") }
    var ort by remember { mutableStateOf(u?.place.orEmpty()) }
    var an by remember { mutableStateOf(u?.checkIn ?: r.startDate) }
    var ab by remember { mutableStateOf(u?.checkOut ?: r.endDate) }
    var preis by remember { mutableStateOf(u?.price.orEmpty()) }
    var waehrung by remember { mutableStateOf(u?.currency?.ifBlank { null } ?: r.currency) }
    var plattform by remember { mutableStateOf(u?.platform.orEmpty()) }
    var ref by remember { mutableStateOf(u?.bookingRef.orEmpty()) }
    var storno by remember { mutableStateOf(u?.cancelUntil) }
    var url by remember { mutableStateOf(u?.url.orEmpty()) }
    var notiz by remember { mutableStateOf(u?.note.orEmpty()) }
    FormDialog(if (u == null) "Neue Unterkunft" else "Unterkunft bearbeiten", onOk = {
        onSave(UnterkunftPatch().name(name.trim()).kind(art).place(ort).checkIn(an).checkOut(ab)
            .price(preis.replace(',', '.').ifBlank { null }).currency(waehrung.trim().uppercase()).platform(plattform).bookingRef(ref)
            .cancelUntil(storno).url(url.trim()).note(notiz))
    }, onCancel = onCancel, okAktiv = name.isNotBlank(), onLoeschen = onLoeschen) {
        Feld("Name", name, { name = it })
        Wahl("Art", UnterkunftArt.alle, art) { if (it != null) art = it }
        Feld("Ort", ort, { ort = it })
        DatumFeld("Anreise", an, { an = it }, Modifier.fillMaxWidth(), loeschbar = true)
        DatumFeld("Abreise", ab, { ab = it }, Modifier.fillMaxWidth(), loeschbar = true)
        Feld("Preis gesamt", preis, { preis = it }, zahl = true)
        Feld("Währung", waehrung, { waehrung = it.take(3) })
        Feld("Buchungsplattform", plattform, { plattform = it })
        Feld("Buchungsnummer", ref, { ref = it })
        DatumFeld("Kostenlos stornierbar bis", storno, { storno = it }, Modifier.fillMaxWidth(), loeschbar = true)
        Feld("Link", url, { url = it })
        Feld("Notiz", notiz, { notiz = it }, einzeilig = false)
    }
}
