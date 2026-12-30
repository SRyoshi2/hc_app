package de.sryoshi.hcapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.Datum
import de.sryoshi.hcapp.core.Geo
import de.sryoshi.hcapp.core.GeoPunkt
import de.sryoshi.hcapp.core.Route
import de.sryoshi.hcapp.core.RouteWegpunkt
import de.sryoshi.hcapp.core.TatsaechlicheZeit
import de.sryoshi.hcapp.core.Tour
import de.sryoshi.hcapp.core.TourDifficulty
import de.sryoshi.hcapp.core.TourPatch
import de.sryoshi.hcapp.core.TourStatus
import de.sryoshi.hcapp.loadTourWeather
import de.sryoshi.hcapp.navi.NaviAuftrag
import de.sryoshi.hcapp.navi.NaviDienst
import de.sryoshi.hcapp.navi.NaviSpeicher
import de.sryoshi.hcapp.navi.NaviStatus
import de.sryoshi.hcapp.ui.karte.KartenAnsicht
import de.sryoshi.hcapp.ui.karte.KartenZustand
import de.sryoshi.hcapp.ui.karte.TileLader
import de.sryoshi.hcapp.ui.karte.rememberStandort
import de.sryoshi.hcapp.ui.theme.Hc
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private fun km(m: Double?) = if (m == null) "–" else String.format(Locale.GERMANY, "%.1f km", m / 1000)
private fun hm(m: Double?) = if (m == null) "–" else "${m.toInt()} m"

private fun statsZeile(t: Tour) = listOfNotNull(
    t.stats.distanceM?.let { km(it) },
    t.stats.ascentM?.let { "↑ ${it.toInt()} m" },
    t.stats.descentM?.let { "↓ ${it.toInt()} m" },
    // Gemessen vor geschätzt: Die Gehzeit des Servers ist immer gerechnet.
    t.tatsaechlich?.let { "${TatsaechlicheZeit.text(it.dauerMin)} Std gebraucht" } ?: t.stats.walkingTime.takeIf { it.isNotBlank() }?.let { "ca. $it" },
    t.difficulty.takeIf { it.isNotBlank() },
).joinToString(" · ")

// ── Liste ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerTourenScreen(vm: AppViewModel, s: Screen.XplorerTouren) {
    LaunchedEffect(s) { vm.loadTours(s) }
    val importieren = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importGpx(s, uri) }
    val laeuft by NaviStatus.zustand.collectAsState()
    var neu by remember { mutableStateOf(false) }
    if (neu) NameDialog("Neue Wanderung", "Name", "", onOk = { neu = false; vm.createTour(s, it) }, onCancel = { neu = false })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Hc.farben.hero).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Wanderungen", style = MaterialTheme.typography.headlineSmall, color = Hc.farben.ink)
                Text("Strecken ansehen, mit dem Wander-Navi gehen und eigene Wege aufzeichnen.", style = MaterialTheme.typography.bodyMedium, color = Hc.farben.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = { vm.show(Screen.XplorerNavi(s.instance, s.me, null, "Aufzeichnung")) }) {
                        Text(if (laeuft.laeuft) "Zur laufenden Navigation" else "Weg aufzeichnen")
                    }
                    OutlinedButton(onClick = { importieren.launch(arrayOf("*/*")) }, enabled = !vm.busy) { Text("GPX importieren") }
                    OutlinedButton(onClick = { neu = true }, enabled = !vm.busy) { Text("Neue Wanderung") }
                }
            }
        }
        item { XplorerTabs(vm, s.instance, s.me, 0) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(vm.tourStatus.isEmpty(), { vm.filterTours(s, "") }, label = { Text("Alle") })
                TourStatus.alle.forEach { (k, n) -> FilterChip(vm.tourStatus == k, { vm.filterTours(s, k) }, label = { Text(n) }) }
            }
        }
        item { ErrorText(vm) }
        if (vm.touren.isEmpty() && !vm.busy) {
            item { Text("Noch keine Wanderungen. Importiere eine GPX-Datei oder zeichne einen Weg auf. Oder lege eine neue Wanderung an und setze die Punkte auf der Karte.", color = Hc.farben.muted) }
        }
        items(vm.touren, key = { it.key }) { t ->
            HcKarte(Modifier.fillMaxWidth(), onClick = { vm.show(Screen.XplorerTour(s.instance, s.me, t.key, t.title)) }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Pille(TourStatus.label(t.status), Hc.farben.appSoft, Hc.farben.appInk)
                    }
                    Text(statsZeile(t), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                    val zusatz = listOfNotNull(t.date?.let { Datum.anzeige(it) }, if (!t.isOwner) t.owner?.displayName?.let { "von $it" } else null).joinToString(" · ")
                    if (zusatz.isNotBlank()) Text(zusatz, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                }
            }
        }
    }
}

// ── Detail ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerTourScreen(vm: AppViewModel, s: Screen.XplorerTour) {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    LaunchedEffect(s) { vm.loadTour(s) }
    val t = vm.tourDetail?.takeIf { it.key == s.key }

    var neueKachel by remember { mutableIntStateOf(0) }
    val lader = remember { TileLader(context, { vm.kartenClient(s.instance) }, scope) { neueKachel++ } }
    DisposableEffect(Unit) { onDispose { lader.schliessen() } }
    LaunchedEffect(vm.offlineDateien) { lader.offline = vm.offlineDateien }

    val kartenZustand = remember { KartenZustand() }
    var gezeigt by remember { mutableStateOf(false) }
    val linie = remember(t) { t?.linie.orEmpty().ifEmpty { t?.points.orEmpty().map { GeoPunkt(it.latitude, it.longitude, it.elevation) } } }
    LaunchedEffect(linie, kartenZustand.groesse) {
        if (!gezeigt && linie.isNotEmpty() && kartenZustand.groesse.width > 0) { kartenZustand.zeige(linie, dichte); gezeigt = true }
    }
    var quelle by remember { mutableStateOf("opentopo") }
    var wanderwege by remember { mutableStateOf(false) }
    var profilIndex by remember { mutableStateOf<Int?>(null) }
    // Neue Planung (noch keine Strecke): gleich zur eigenen Position
    val standort = rememberStandort(kartenZustand, sofort = t != null && t.points.isEmpty() && linie.isEmpty())

    var bearbeiten by remember { mutableStateOf(false) }
    // Wegpunkt-Editor
    var editor by remember { mutableStateOf(false) }
    val punkte = remember { androidx.compose.runtime.mutableStateListOf<de.sryoshi.hcapp.core.TourPoint>() }
    val verlauf = remember { mutableListOf<List<de.sryoshi.hcapp.core.TourPoint>>() }
    var sel by remember { mutableStateOf<Int?>(null) }
    var verschieben by remember { mutableStateOf(false) }
    var einfuegen by remember { mutableStateOf(false) }
    var punktName by remember { mutableStateOf(false) }
    // Eine neue Wanderung öffnet sich gleich mit dem Editor
    var editorAngeboten by remember { mutableStateOf(false) }
    LaunchedEffect(t) {
        if (t != null && !editorAngeboten) {
            editorAngeboten = true
            if (t.canEdit && t.points.isEmpty()) editor = true
        }
    }
    fun merken() { verlauf.add(punkte.toList()); if (verlauf.size > 50) verlauf.removeAt(0) }
    var loeschen by remember { mutableStateOf(false) }
    var training by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var wetterOffen by remember { mutableStateOf(false) }
    var kiOffen by remember { mutableStateOf(false) }
    val exportieren = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri -> if (uri != null) vm.exportTourGpx(s, uri) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        KartenAnsicht(
            kartenZustand, lader, quelle, Modifier.fillMaxWidth().height(300.dp), wanderwege = wanderwege, route = linie,
            wegpunkte = t?.points.orEmpty().filter { it.name.isNotBlank() }.map { RouteWegpunkt(it.latitude, it.longitude, it.name) },
            markierung = profilIndex?.let { i -> t?.profile?.getOrNull(i)?.let { p -> if (p.size >= 4 && p[2] != null && p[3] != null) GeoPunkt(p[2]!!, p[3]!!) else null } },
            nachNeuenKacheln = neueKachel,
            bearbeitung = if (editor) punkte.map { GeoPunkt(it.latitude, it.longitude, it.elevation) } else null,
            auswahl = sel,
            position = standort.fix, onStandort = { standort.zeigen() }, standortAktiv = standort.mitte, onBewegt = { standort.loslassen() },
            onTipp = if (!editor) null else { geo, treffer ->
                standort.loslassen()
                val i = sel
                if (verschieben && i != null) {
                    merken(); punkte[i] = punkte[i].copy(latitude = geo.lat, longitude = geo.lon, elevation = null); verschieben = false
                } else if (treffer != null) {
                    sel = if (sel == treffer) null else treffer
                } else if (punkte.size < (t?.maxPoints ?: 500)) {
                    merken()
                    val neu = de.sryoshi.hcapp.core.TourPoint(geo.lat, geo.lon)
                    if (einfuegen && i != null) { punkte.add(i + 1, neu); sel = i + 1 } else { punkte.add(neu); sel = punkte.size - 1 }
                }
            },
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ErrorText(vm)
            standort.hinweis?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (editor && t != null) {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Wegpunkte bearbeiten", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${punkte.size} von ${t.maxPoints} Punkten. Tippe auf die Karte, um einen Punkt am Ende anzufügen; tippe auf einen Punkt, um ihn auszuwählen. " +
                                "Die Höhen und die Strecke berechnet HomeCenter beim Speichern (${if (t.routingService == "luftlinie") "Luftlinie" else "Wegeführung"}).",
                            style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                        )
                        val i = sel
                        if (i != null && i in punkte.indices) {
                            val p = punkte[i]
                            Text("Punkt ${i + 1}" + (if (p.name.isNotBlank()) ": ${p.name}" else ""), fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(verschieben, { verschieben = !verschieben }, label = { Text(if (verschieben) "Tippe die neue Stelle" else "Verschieben") })
                                FilterChip(einfuegen, { einfuegen = !einfuegen }, label = { Text("Neue Punkte danach einfügen") })
                                FilterChip(p.routed, { merken(); punkte[i] = p.copy(routed = !p.routed) }, label = { Text(if (p.routed) "Folgt Wegen" else "Gerade Linie") })
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { punktName = true }) { Text("Name") }
                                OutlinedButton(onClick = { merken(); punkte.removeAt(i); sel = null; verschieben = false }) { Text("Löschen") }
                                OutlinedButton(onClick = { if (i > 0) { merken(); val x = punkte.removeAt(i); punkte.add(i - 1, x); sel = i - 1 } }, enabled = i > 0) { Text("Früher") }
                                OutlinedButton(onClick = { if (i < punkte.size - 1) { merken(); val x = punkte.removeAt(i); punkte.add(i + 1, x); sel = i + 1 } }, enabled = i < punkte.size - 1) { Text("Später") }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { verlauf.removeLastOrNull()?.let { punkte.clear(); punkte.addAll(it); sel = null } }, enabled = verlauf.isNotEmpty()) { Text("Rückgängig") }
                            OutlinedButton(onClick = { merken(); punkte.clear(); sel = null }, enabled = punkte.isNotEmpty()) { Text("Alle entfernen") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.saveTourPoints(s, punkte.toList()) { ok -> if (ok) { editor = false; sel = null; gezeigt = false } } },
                                enabled = !vm.busy, modifier = Modifier.weight(1f),
                            ) { Text("Speichern") }
                            OutlinedButton(onClick = { editor = false; sel = null; verschieben = false }, modifier = Modifier.weight(1f)) { Text("Verwerfen") }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(quelle == "opentopo", { quelle = "opentopo" }, label = { Text("Topografisch") })
                FilterChip(quelle == "osm", { quelle = "osm" }, label = { Text("Straßenkarte") })
                FilterChip(wanderwege, { wanderwege = !wanderwege }, label = { Text("Wanderwege") })
            }
            if (t == null) return@Column

            HcKarte(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Pille(TourStatus.label(t.status), Hc.farben.appSoft, Hc.farben.appInk)
                    }
                    Text(statsZeile(t), color = Hc.farben.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        t.stats.maxElevationM?.let { Pille("höchster Punkt ${hm(it)}", Hc.farben.card2, Hc.farben.muted) }
                        t.date?.let { Pille(Datum.anzeige(it), Hc.farben.card2, Hc.farben.muted) }
                        if (!t.isOwner) t.owner?.let { Pille("von ${it.displayName}", Hc.farben.card2, Hc.farben.muted) }
                    }
                    t.tatsaechlich?.let { z ->
                        Text(
                            "Gebraucht: ${TatsaechlicheZeit.text(z.dauerMin)} Std" + (z.bewegungMin?.let { ", davon ${TatsaechlicheZeit.text(it)} Std in Bewegung" } ?: "") +
                                (t.stats.walkingTime.takeIf { it.isNotBlank() }?.let { " (geschätzt waren $it)" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val notiz = TatsaechlicheZeit.ohne(t.note)
                    if (notiz.isNotBlank()) Text(notiz, modifier = Modifier.padding(top = 4.dp))
                }
            }

            if (t.profile.size >= 2) {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Höhenprofil", style = MaterialTheme.typography.titleMedium)
                        Hoehenprofil(t.profile, profilIndex) { profilIndex = it }
                        val p = profilIndex?.let { t.profile.getOrNull(it) }
                        Text(
                            if (p != null && p[0] != null && p[1] != null) "bei ${km(p[0])}: ${hm(p[1])} Höhe" else "Tippe oder wische über das Profil, um die Stelle auf der Karte zu sehen.",
                            style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                        )
                    }
                }
            }

            val benannt = t.points.filter { it.name.isNotBlank() }
            if (benannt.isNotEmpty()) {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Wegpunkte", style = MaterialTheme.typography.titleMedium)
                        benannt.forEach { Text("• ${it.name}" + (it.elevation?.let { h -> " (${h.toInt()} m)" } ?: ""), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }

            Button(
                onClick = { vm.show(Screen.XplorerNavi(s.instance, s.me, s.key, s.title)) }, enabled = linie.size >= 2, modifier = Modifier.fillMaxWidth(),
            ) { Text("Wander-Navi starten") }
            if (linie.size < 2) Text("Diese Wanderung hat noch keine Strecke. Setze die Punkte auf der Karte oder importiere eine GPX-Datei.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            OutlinedButton(onClick = { offline = true }, enabled = linie.size >= 2, modifier = Modifier.fillMaxWidth()) {
                Text(if (vm.offlineDateien.isEmpty()) "Karte für unterwegs laden (offline)" else "Offline-Karte aktualisieren (${vm.offlineDateien.size} gespeichert)")
            }
            OutlinedButton(onClick = { kiOffen = true }, enabled = linie.size >= 2, modifier = Modifier.fillMaxWidth()) { Text("KI-Einschätzung der Wanderung") }
            OutlinedButton(onClick = { wetterOffen = true; vm.loadTourWeather(s, t.date, null) }, modifier = Modifier.fillMaxWidth()) { Text("Wetter und Wanderampel") }
            OutlinedButton(onClick = { exportieren.launch("${t.title.ifBlank { "wanderung" }}.gpx") }, enabled = linie.size >= 2, modifier = Modifier.fillMaxWidth()) { Text("Als GPX speichern") }
            OutlinedButton(onClick = { training = true }, enabled = (t.stats.distanceM ?: 0.0) > 0, modifier = Modifier.fillMaxWidth()) { Text("Als Training an Health senden") }
            if (t.canEdit && !editor) {
                Button(
                    onClick = { punkte.clear(); punkte.addAll(t.points); verlauf.clear(); sel = null; editor = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (t.points.isEmpty()) "Strecke auf der Karte setzen" else "Wegpunkte auf der Karte bearbeiten") }
            }
            if (t.isOwner) {
                OutlinedButton(onClick = { bearbeiten = true }, modifier = Modifier.fillMaxWidth()) { Text("Angaben bearbeiten") }
                TextButton(onClick = { loeschen = true }, modifier = Modifier.fillMaxWidth()) { Text("Wanderung löschen", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    val tour = t
    if (bearbeiten && tour != null) TourDialog(tour, onSave = { bearbeiten = false; vm.updateTour(s, it) }, onCancel = { bearbeiten = false })
    if (loeschen && tour != null) Bestaetigen("„${tour.title}“ mit allen Wegpunkten löschen?", onJa = { loeschen = false; vm.deleteTour(s) }, onNein = { loeschen = false })
    if (training && tour != null) TrainingDialog(tour, onOk = { d, m, i -> training = false; vm.sendTourAsTraining(s, d, m, i) }, onCancel = { training = false })
    if (punktName && sel != null && sel!! in punkte.indices) {
        var n by remember { mutableStateOf(punkte[sel!!].name) }
        AlertDialog(
            onDismissRequest = { punktName = false }, title = { Text("Name des Punkts") },
            text = { OutlinedTextField(n, { n = it.take(80) }, singleLine = true, label = { Text("Name (leer = unbenannt)") }) },
            confirmButton = { TextButton(onClick = { merken(); punkte[sel!!] = punkte[sel!!].copy(name = n.trim()); punktName = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { punktName = false }) { Text("Abbrechen") } },
        )
    }
    if (kiOffen) KiTourDialog(vm, s, onClose = { kiOffen = false })
    if (wetterOffen) TourWetterDialog(vm, onClose = { wetterOffen = false })
    if (offline) OfflineDialog(vm, s, onClose = { offline = false; vm.clearOfflinePlan() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TourDialog(t: Tour, onSave: (TourPatch) -> Unit, onCancel: () -> Unit) {
    var titel by remember { mutableStateOf(t.title) }
    var status by remember { mutableStateOf(t.status) }
    var schwierigkeit by remember { mutableStateOf(t.difficulty.ifBlank { null }) }
    var datum by remember { mutableStateOf(t.date) }
    var notiz by remember { mutableStateOf(TatsaechlicheZeit.ohne(t.note)) }
    val alteZeit = remember { t.tatsaechlich }
    var zeit by remember { mutableStateOf(alteZeit?.let { TatsaechlicheZeit.text(it.dauerMin) }.orEmpty()) }
    val zeitMin = TatsaechlicheZeit.minuten(zeit)
    val zeitFalsch = zeit.isNotBlank() && zeitMin == null
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Wanderung bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(titel, { titel = it.take(150) }, label = { Text("Titel") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Wahl("Stand", TourStatus.alle, status) { it?.let { v -> status = v } }
                Wahl("Schwierigkeit (SAC)", TourDifficulty.alle.map { it.first to it.first }, schwierigkeit) { schwierigkeit = it }
                DatumFeld("Datum", datum, { datum = it }, Modifier.fillMaxWidth(), loeschbar = true)
                OutlinedTextField(
                    zeit, { zeit = it.take(6) }, label = { Text("Gebrauchte Zeit (Std:Min)") }, singleLine = true, isError = zeitFalsch,
                    supportingText = { Text(if (zeitFalsch) "Zum Beispiel 3:25" else "Leer = es gilt die geschätzte Gehzeit") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(notiz, { notiz = it }, label = { Text("Notiz") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = titel.isNotBlank() && !zeitFalsch, onClick = {
                // Unverändert bleibt auch die gemessene Bewegungszeit erhalten
                val neu = if (zeitMin == alteZeit?.dauerMin) alteZeit else zeitMin?.let { TatsaechlicheZeit(it) }
                onSave(TourPatch().title(titel.trim()).status(status).difficulty(schwierigkeit.orEmpty()).date(datum).note(TatsaechlicheZeit.setzen(notiz, neu)))
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}

@Composable
private fun TrainingDialog(t: Tour, onOk: (String, Int, String) -> Unit, onCancel: () -> Unit) {
    val gemessen = t.tatsaechlich
    // Eine gemessene Zeit gehört zum Tag der Wanderung (in der Zukunft nimmt der Server nichts an)
    val heute = LocalDate.now().toString()
    var datum by remember { mutableStateOf<String?>(t.date?.takeIf { gemessen != null && it <= heute } ?: heute) }
    var minuten by remember { mutableStateOf((gemessen?.dauerMin ?: (t.stats.walkingMinutes ?: 60.0).toInt()).coerceIn(1, 1440).toString()) }
    var intensitaet by remember { mutableStateOf("mittel") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Als Training senden") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Je Wanderung, Person und Tag entsteht höchstens eine Einheit in deinem Health.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                DatumFeld("Tag", datum, { if (it != null) datum = it }, Modifier.fillMaxWidth())
                OutlinedTextField(
                    minuten, { minuten = it.filter(Char::isDigit).take(4) }, label = { Text("Dauer (Minuten)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Wahl("Intensität", listOf("locker" to "Locker", "mittel" to "Mittel", "intensiv" to "Intensiv"), intensitaet) { it?.let { v -> intensitaet = v } }
            }
        },
        confirmButton = {
            TextButton(enabled = datum != null && (minuten.toIntOrNull() ?: 0) in 1..1440, onClick = { onOk(datum!!, minuten.toInt(), intensitaet) }) { Text("Senden") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}

/** Offline-Kartenausschnitt um die Wanderung: Quelle und Detailstufe wählen, Vorschau (Größe), laden. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineDialog(vm: AppViewModel, s: Screen.XplorerTour, onClose: () -> Unit) {
    var quelle by remember { mutableStateOf("opentopo") }
    var zmax by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(quelle, zmax) { vm.loadOfflinePlan(s, quelle, 10, zmax) }
    val plan = vm.offlinePlan
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Karte für unterwegs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Lädt einen Kartenausschnitt um die Wanderung auf dein Handy, damit die Karte auch ohne Empfang da ist. Die Instanz begrenzt ihn auf " +
                        "${plan?.limit ?: 250} Kacheln und erlaubt einen Ausschnitt alle ${(plan?.cooldownSeconds ?: 300) / 60} Minuten.",
                    style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                )
                Wahl("Karte", listOf("opentopo" to "Topografisch", "osm" to "Straßenkarte"), quelle) { it?.let { v -> quelle = v; zmax = null } }
                Wahl("Detailstufe (höchste Zoomstufe)", (12..17).map { it.toString() to "Stufe $it" }, (zmax ?: plan?.zoomMax)?.toString()) { zmax = it?.toIntOrNull() }
                if (plan != null) {
                    Text(
                        "${plan.tiles} Kacheln · ca. ${String.format(Locale.GERMANY, "%.1f", plan.sizeMb)} MB" + if (plan.fits) "" else " – zu groß, bitte eine niedrigere Stufe wählen",
                        color = if (plan.fits) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                }
                ErrorText(vm)
                if (vm.offlineDateien.isNotEmpty()) {
                    TextButton(onClick = { vm.deleteOffline(s) }) { Text("Gespeicherte Ausschnitte löschen", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = plan?.fits == true && !vm.busy,
                onClick = { plan?.let { vm.downloadOffline(s, quelle, it.zoomMin, it.zoomMax) } },
            ) { Text("Laden") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Schließen") } },
    )
}

/** Höhenprofil als Fläche; Tippen oder Wischen setzt den Zeiger (die Stelle erscheint auf der Karte). */
@Composable
private fun Hoehenprofil(profil: List<List<Double?>>, zeiger: Int?, onZeiger: (Int?) -> Unit) {
    val hoehen = profil.map { it.getOrNull(1) ?: 0.0 }
    val strecken = profil.map { it.getOrNull(0) ?: 0.0 }
    val unten = hoehen.min(); val oben = hoehen.max()
    val spanne = (oben - unten).takeIf { it > 0 } ?: 1.0
    val maxS = strecken.last().takeIf { it > 0 } ?: 1.0
    val farbe = Hc.farben.app
    val flaeche = Hc.farben.track
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(120.dp)
                .pointerInput(profil) {
                    fun index(x: Float): Int {
                        val ziel = (x / size.width).coerceIn(0f, 1f) * maxS
                        return strecken.indexOfFirst { it >= ziel }.let { if (it < 0) strecken.lastIndex else it }
                    }
                    detectTapGestures { onZeiger(index(it.x)) }
                }
                .pointerInput(profil) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val ziel = (change.position.x / size.width).coerceIn(0f, 1f) * maxS
                        onZeiger(strecken.indexOfFirst { it >= ziel }.let { if (it < 0) strecken.lastIndex else it })
                    }
                },
        ) {
            fun px(i: Int) = (strecken[i] / maxS * size.width).toFloat()
            fun py(i: Int) = (size.height * (1 - (hoehen[i] - unten) / spanne)).toFloat() * 0.9f + size.height * 0.05f
            val linie = Path().apply { profil.indices.forEach { i -> if (i == 0) moveTo(px(i), py(i)) else lineTo(px(i), py(i)) } }
            val gefuellt = Path().apply {
                addPath(linie); lineTo(px(profil.lastIndex), size.height); lineTo(px(0), size.height); close()
            }
            drawPath(gefuellt, flaeche)
            drawPath(linie, farbe, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            zeiger?.let { i ->
                if (i in profil.indices) {
                    drawLine(Color(0xFFFFB300), Offset(px(i), 0f), Offset(px(i), size.height), 2.dp.toPx())
                    drawCircle(Color(0xFFFFB300), 5.dp.toPx(), Offset(px(i), py(i)))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("${unten.toInt()} m", style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted, modifier = Modifier.weight(1f))
            Text(km(maxS), style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted)
            Text("  ·  ${oben.toInt()} m max.", style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted)
        }
    }
}

// ── Wander-Navi ─────────────────────────────────────────────────────────

private fun hatStandort(context: android.content.Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerNaviScreen(vm: AppViewModel, s: Screen.XplorerNavi) {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    LaunchedEffect(s) { vm.loadTourFuerNavi(s) }
    val tour = vm.tourDetail?.takeIf { s.key != null && it.key == s.key }
    val snap by NaviStatus.zustand.collectAsState()

    val route = remember(tour) {
        if (tour == null) null
        else tour.linie.takeIf { it.size >= 2 }?.let { l ->
            Route(l, tour.points.filter { it.name.isNotBlank() }.map { RouteWegpunkt(it.latitude, it.longitude, it.name) })
        }
    }
    var neueKachel by remember { mutableIntStateOf(0) }
    val lader = remember { TileLader(context, { vm.kartenClient(s.instance) }, scope) { neueKachel++ } }
    DisposableEffect(Unit) { onDispose { lader.schliessen() } }
    LaunchedEffect(vm.offlineDateien) { lader.offline = vm.offlineDateien }

    val kartenZustand = remember { KartenZustand() }
    var gezeigt by remember { mutableStateOf(false) }
    LaunchedEffect(route, kartenZustand.groesse) {
        if (!gezeigt && route != null && kartenZustand.groesse.width > 0) { kartenZustand.zeige(route.punkte, dichte); gezeigt = true }
    }
    var folgen by remember { mutableStateOf(true) }
    // Vor dem Start zeigt die Karte schon die eigene Position; danach liefert sie der Dienst
    val standort = rememberStandort(kartenZustand, sofort = s.key == null && !snap.laeuft)
    LaunchedEffect(snap.laeuft) { if (snap.laeuft) standort.beenden() }
    var quelle by remember { mutableStateOf("opentopo") }
    var wanderwege by remember { mutableStateOf(false) }
    var bildschirmAn by remember { mutableStateOf(true) }
    var aufzeichnen by remember { mutableStateOf(true) }
    var speichern by remember { mutableStateOf(false) }
    var wiederhergestellt by remember { mutableStateOf<List<de.sryoshi.hcapp.core.TrackPunkt>?>(null) }
    var hinweisRecht by remember { mutableStateOf<String?>(null) }

    // Bildschirm anlassen, solange die Navigation offen ist
    DisposableEffect(bildschirmAn) {
        view.keepScreenOn = bildschirmAn
        onDispose { view.keepScreenOn = false }
    }
    // Der Standort folgt, bis der Nutzer die Karte verschiebt
    LaunchedEffect(snap.fix) {
        val f = snap.fix
        if (folgen && snap.laeuft && f != null) kartenZustand.fahreZu(f.lat, f.lon, if (kartenZustand.zoom < 14.0) 15.0 else kartenZustand.zoom, dichte)
    }

    fun starten() {
        NaviDienst.starten(context, NaviAuftrag(route, tour?.stats?.walkingMinutes, if (tour != null) tour.title else "Aufzeichnung", aufzeichnen))
    }
    val rechte = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ergebnis ->
        if (ergebnis[Manifest.permission.ACCESS_FINE_LOCATION] == true || hatStandort(context)) { hinweisRecht = null; starten() }
        else hinweisRecht = "Ohne Standortfreigabe geht das Wander-Navi nicht. Du kannst sie in den Android-Einstellungen unter Apps > Family Manager > Berechtigungen erteilen."
    }
    fun anfordernUndStarten() {
        val noetig = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (hatStandort(context)) starten() else rechte.launch(noetig.toTypedArray())
    }

    val z = snap.zustand
    Box(Modifier.fillMaxSize()) {
        KartenAnsicht(
            kartenZustand, lader, quelle, Modifier.fillMaxSize(), wanderwege = wanderwege,
            route = route?.punkte.orEmpty(), wegpunkte = route?.wegpunkte.orEmpty(),
            track = snap.track.map { GeoPunkt(it.lat, it.lon) }, position = if (snap.laeuft) snap.fix else standort.fix ?: snap.fix, kurs = if (snap.laeuft) snap.kurs else null,
            onBewegt = { folgen = false; standort.loslassen() }, nachNeuenKacheln = neueKachel,
        )

        // Kopf: Restweg, Warnung, Aufzeichnung
        Column(Modifier.align(Alignment.TopCenter).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (z != null && z.abweichung) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hc.farben.coral).padding(12.dp)) {
                    Text("Abseits der Route", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${NaviDienst.meter(z.abstandZurRouteM)} entfernt · zurück Richtung ${Geo.richtung(z.peilungZurRoute)}",
                        color = Color.White, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (snap.laeuft || z != null || snap.track.isNotEmpty()) {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (z != null) {
                            Text(
                                "Rest ${NaviDienst.km(z.restM)}" + (z.restAufstiegM?.let { " · ↑ ${it.toInt()} m" } ?: ""),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            LinearProgressIndicator(progress = { z.fortschrittProzent / 100f }, modifier = Modifier.fillMaxWidth())
                            Text(
                                listOfNotNull(
                                    "${z.fortschrittProzent} % geschafft", z.restMinuten?.let { "noch ca. ${NaviDienst.dauer(it)}" },
                                    z.naechsterWegpunkt?.let { w -> "${w.name.ifBlank { "Wegpunkt" }} in ${NaviDienst.meter(z.abstandNaechsterWegpunktM ?: 0.0)}" },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                            )
                            if (z.amZiel) Text("Ziel erreicht", color = Hc.farben.ok, style = MaterialTheme.typography.titleSmall)
                        }
                        if (snap.track.isNotEmpty() || snap.aufzeichnen) {
                            Text(
                                "Aufzeichnung: ${NaviDienst.km(snap.distanzM)} · ↑ ${snap.aufstiegM.toInt()} m · ${NaviDienst.dauer(snap.dauerMs / 60000.0)}" +
                                    (if (snap.pausiert) " (Pause)" else if (snap.aufzeichnen) "" else " (beendet)"),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        snap.fix?.let { f ->
                            Text(
                                listOfNotNull(
                                    f.ele?.let { "Höhe ${it.toInt()} m" }, snap.tempoMs?.let { String.format(Locale.GERMANY, "%.1f km/h", it * 3.6) },
                                    f.genauigkeitM?.let { "GPS ±${it.toInt()} m" },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                            )
                        }
                        snap.hinweis?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted) }
                    }
                }
            }
        }

        // Fuß: Bedienung
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(Hc.farben.card).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ErrorText(vm)
            (hinweisRecht ?: standort.hinweis)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (!snap.laeuft && snap.track.isEmpty() && !speichern && !vm.busy && NaviSpeicher.vorhanden(context)) {
                Text("Es gibt eine nicht gespeicherte Aufzeichnung.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { wiederhergestellt = NaviSpeicher.lesen(context); speichern = true }) { Text("Speichern …") }
                    TextButton(onClick = { NaviSpeicher.loeschen(context) }) { Text("Verwerfen") }
                }
            }
            if (s.key != null && route == null && !vm.busy) {
                Text("Diese Wanderung hat keine Strecke. Du kannst trotzdem aufzeichnen.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FilterChip(quelle == "opentopo", { quelle = "opentopo" }, label = { Text("Topo") })
                FilterChip(quelle == "osm", { quelle = "osm" }, label = { Text("Straßen") })
                FilterChip(wanderwege, { wanderwege = !wanderwege }, label = { Text("Wanderwege") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bildschirm anlassen", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(bildschirmAn, { bildschirmAn = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Weg aufzeichnen", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    if (snap.laeuft) snap.aufzeichnen else aufzeichnen,
                    { aufzeichnen = it; if (snap.laeuft) NaviDienst.aufzeichnen(context, it) },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (snap.laeuft) {
                    if (snap.aufzeichnen) {
                        OutlinedButton(onClick = { NaviDienst.pausieren(context, !snap.pausiert) }, modifier = Modifier.weight(1f)) {
                            Text(if (snap.pausiert) "Weiter" else "Pause")
                        }
                    }
                    Button(onClick = { NaviDienst.stoppen(context) }, modifier = Modifier.weight(1f)) { Text("Beenden") }
                } else {
                    Button(onClick = { anfordernUndStarten() }, modifier = Modifier.weight(1f)) {
                        Text(if (route != null) "Navigation starten" else "Aufzeichnung starten")
                    }
                }
                IconButton(onClick = {
                    folgen = true
                    val f = snap.fix
                    if (!snap.laeuft) standort.zeigen()
                    else if (f != null) scope.launch { kartenZustand.fahreZu(f.lat, f.lon, kartenZustand.zoom, dichte) }
                }) {
                    Icon(Icons.Default.MyLocation, "Auf meine Position", tint = if (folgen) Hc.farben.app else Hc.farben.muted)
                }
            }
            if (!snap.laeuft && snap.track.size >= 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { wiederhergestellt = null; speichern = true }, enabled = !vm.busy, modifier = Modifier.weight(1f)) { Text("Track speichern …") }
                    TextButton(onClick = { NaviStatus.verwerfen(context) }, enabled = !vm.busy) { Text("Verwerfen") }
                }
            }
            Text(
                "Das Navi nutzt das GPS deines Handys. Verlasse dich in den Bergen nicht allein darauf: Akku, Empfang und Karten können ausfallen. " +
                    "Nimm eine Karte mit und plane Reserven ein.",
                style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted,
            )
        }
    }

    if (speichern) {
        val punkte = wiederhergestellt ?: snap.track
        val zeit = remember(punkte) { TatsaechlicheZeit.ausTrack(punkte) }
        // Der Tag der Aufzeichnung, nicht der des Speicherns
        val tag = remember(punkte) {
            (punkte.firstOrNull()?.let { java.time.Instant.ofEpochMilli(it.zeitMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() } ?: LocalDate.now()).toString()
        }
        var name by remember { mutableStateOf("Wanderung " + Datum.anzeige(tag)) }
        var status by remember { mutableStateOf("done") }
        AlertDialog(
            onDismissRequest = { speichern = false },
            title = { Text("Track speichern") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${punkte.size} Punkte werden als neue Wanderung in deiner Instanz gespeichert.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                    zeit?.let { z ->
                        Text("Gebrauchte Zeit: ${TatsaechlicheZeit.text(z.dauerMin)} Std" + (z.bewegungMin?.let { ", davon ${TatsaechlicheZeit.text(it)} Std in Bewegung" } ?: ""))
                    }
                    OutlinedTextField(name, { name = it.take(150) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Wahl("Stand", TourStatus.alle, status) { it?.let { v -> status = v } }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && punkte.size >= 2, onClick = {
                    speichern = false
                    vm.saveRecording(s, name.trim(), punkte.toList(), status, tag, zeit)
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { speichern = false }) { Text("Abbrechen") } },
        )
    }
}


/** Umschalter zwischen den Bereichen von Xplorer (0 Wanderungen, 1 Reisen, 2 Reiseziele). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerTabs(vm: AppViewModel, instance: de.sryoshi.hcapp.data.Instance, me: de.sryoshi.hcapp.core.Me, aktiv: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(aktiv == 0, { if (aktiv != 0) vm.show(Screen.XplorerTouren(instance, me)) }, label = { Text("Wanderungen") })
        FilterChip(aktiv == 1, { if (aktiv != 1) vm.show(Screen.XplorerReisen(instance, me)) }, label = { Text("Reisen") })
        FilterChip(aktiv == 2, { if (aktiv != 2) vm.show(Screen.XplorerZiele(instance, me)) }, label = { Text("Reiseziele") })
    }
}

/** Kleiner Dialog mit einem Textfeld. */
@Composable
fun NameDialog(titel: String, label: String, start: String, onOk: (String) -> Unit, onCancel: () -> Unit) {
    var t by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onCancel, title = { Text(titel) },
        text = { OutlinedTextField(t, { t = it }, singleLine = true, label = { Text(label) }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onOk(t.trim()) }, enabled = t.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}
