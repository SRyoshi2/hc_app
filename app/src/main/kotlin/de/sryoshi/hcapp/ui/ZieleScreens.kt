package de.sryoshi.hcapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.ReisezielDetail
import de.sryoshi.hcapp.closeZiel
import de.sryoshi.hcapp.createZiel
import de.sryoshi.hcapp.deleteZiel
import de.sryoshi.hcapp.loadZiele
import de.sryoshi.hcapp.openZiel
import de.sryoshi.hcapp.refreshZiel
import de.sryoshi.hcapp.saveZielNote
import de.sryoshi.hcapp.zielKlima
import de.sryoshi.hcapp.ui.theme.Hc

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XplorerZieleScreen(vm: AppViewModel, s: Screen.XplorerZiele) {
    LaunchedEffect(s) { vm.loadZiele(s) }
    var neu by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { XplorerTabs(vm, s.instance, s.me, 2) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reiseziele", style = MaterialTheme.typography.headlineSmall, color = Hc.farben.ink)
                Text("Länder, die du dir merkst – mit Steckbrief, Klima und eigener Notiz.", color = Hc.farben.muted)
                Button(onClick = { neu = true }, enabled = !vm.busy) { Text("Land hinzufügen") }
            }
        }
        item { ErrorText(vm) }
        if (vm.rz.ziele.isEmpty() && !vm.busy) item { Text("Noch keine Reiseziele.", color = Hc.farben.muted) }
        items(vm.rz.ziele, key = { it.key }) { z ->
            HcKarte(Modifier.fillMaxWidth(), onClick = { vm.openZiel(s, z.key) }) {
                Column(Modifier.padding(16.dp)) {
                    Text(z.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (z.note.isNotBlank()) Text(z.note.take(120), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                }
            }
        }
    }
    if (neu) {
        var q by remember { mutableStateOf("") }
        FormDialog("Land hinzufügen", okText = "Schließen", onOk = { neu = false }, onCancel = { neu = false }) {
            OutlinedTextField(q, { q = it }, label = { Text("Land suchen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val bekannt = vm.rz.ziele.map { it.countryCode }.toSet()
            vm.rz.laender.filter { q.isNotBlank() && it.name.contains(q.trim(), true) && it.code !in bekannt }.take(8).forEach { l ->
                TextButton(onClick = { neu = false; vm.createZiel(s, l.code) }) { Text(l.name) }
            }
        }
    }
    vm.rz.ziel?.let { z -> ZielDialog(vm, s, z) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZielDialog(vm: AppViewModel, s: Screen.XplorerZiele, z: ReisezielDetail) {
    var notiz by remember(z.key) { mutableStateOf(z.note) }
    var loeschen by remember { mutableStateOf(false) }
    var ki by remember { mutableStateOf(false) }
    if (ki) KiZielDialog(vm, s, z.key, onClose = { ki = false })
    FormDialog(z.name, okText = "Schließen", onOk = { vm.closeZiel() }, onCancel = { vm.closeZiel() }, onLoeschen = { loeschen = true }) {
        z.messages.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        if (z.wasThere) Text("Du warst schon dort.", style = MaterialTheme.typography.bodySmall)
        @Composable fun zeile(titel: String, liste: List<String>) { if (liste.isNotEmpty()) Text("$titel: ${liste.joinToString(", ")}") }
        zeile("Hauptstadt", z.facts.capitals); zeile("Währung", z.facts.currencies); zeile("Sprachen", z.facts.languages)
        zeile("Zeitzonen", z.facts.timezones); zeile("Vorwahl", z.facts.callingCodes); zeile("Verkehr", z.facts.drivingSide)
        z.facts.exchangeRate?.let { k -> Text("Kurs: 1 € = ${k.perEuro?.let { "%.2f".format(it) } ?: "?"} ${k.currency}") }
        z.facts.travelText?.let { Text(it.text.take(900), style = MaterialTheme.typography.bodySmall); Text("Quelle: Wikivoyage (${it.license})", style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted) }
        z.climate?.let { k ->
            Text("Klima" + (k.referencePlace?.let { " ($it)" } ?: ""), fontWeight = FontWeight.SemiBold)
            k.months.forEach { m -> Text("${m.name}: ${m.tempMin?.let { "%.0f".format(it) } ?: "?"}–${m.tempMax?.let { "%.0f".format(it) } ?: "?"} °C, ${m.rainDays?.let { "%.0f".format(it) } ?: "?"} Regentage", style = MaterialTheme.typography.bodySmall) }
        }
        if (z.trips.isNotEmpty()) Text("Deine Reisen hierher: " + z.trips.joinToString { it.title })
        OutlinedTextField(notiz, { notiz = it.take(4000) }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.saveZielNote(s, z.key, notiz) }) { Text("Notiz speichern") }
            OutlinedButton(onClick = { vm.refreshZiel(s, z.key) }) { Text("Steckbrief neu laden") }
        }
        OutlinedButton(onClick = { vm.zielKlima(s, z.key) }) { Text("Klima laden") }
        OutlinedButton(onClick = { ki = true }, enabled = z.facts.travelText != null) { Text("KI-Zusammenfassung des Reisetexts") }
    }
    if (loeschen) Bestaetigen("Reiseziel „${z.name}“ mit Notiz löschen?", onJa = { loeschen = false; vm.deleteZiel(s, z.key) }, onNein = { loeschen = false })
}

/** Wetter und Wanderampel einer Wanderung. */
@Composable
internal fun TourWetterDialog(vm: AppViewModel, onClose: () -> Unit) {
    val w = vm.rz.tourWetter
    FormDialog("Wanderwetter", okText = "Schließen", onOk = onClose, onCancel = onClose) {
        when {
            vm.rz.wetterFehlt -> Text("Die Wetter-App ist auf dieser Instanz nicht eingeschaltet.")
            w == null -> Text("Wird geladen …")
            w.status != "ok" -> Text(when (w.status) {
                "no_date" -> "Die Wanderung hat noch kein Datum."
                "no_points" -> "Die Wanderung hat noch keine Punkte."
                "no_route" -> "Die Wanderung hat noch keine Strecke."
                "out_of_range" -> "Für dieses Datum gibt es noch keine Vorhersage."
                else -> "Der Wetterdienst ist gerade nicht erreichbar."
            })
            else -> {
                Text("Ampel: " + when (w.trafficLight) { "green" -> "grün"; "yellow" -> "gelb"; else -> "rot" } + " · Start ${w.start} · Ende ${w.end} · ${w.walkingMinutes ?: "?"} min", fontWeight = FontWeight.SemiBold)
                w.factors.forEach { Text("• ${it.text}", style = MaterialTheme.typography.bodySmall) }
                w.daylight?.let { Text("Tageslicht: ${it.text}", style = MaterialTheme.typography.bodySmall) }
                w.hours.forEach { h -> Text("${h.time}: ${h.description} ${h.temperature?.let { "%.0f°".format(it) } ?: ""} Regen ${h.precipitationProbability?.let { "%.0f %%".format(it) } ?: "?"} Wind ${h.windKmh?.let { "%.0f".format(it) } ?: "?"} km/h", style = MaterialTheme.typography.bodySmall) }
                w.attribution?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted) }
            }
        }
    }
}
