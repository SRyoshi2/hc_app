package de.sryoshi.hcapp.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.IdeeVorschlag
import de.sryoshi.hcapp.core.PackArt
import de.sryoshi.hcapp.core.PackVorschlag
import de.sryoshi.hcapp.core.StoppArt
import de.sryoshi.hcapp.loadIdeas
import de.sryoshi.hcapp.loadPacking
import de.sryoshi.hcapp.ui.theme.Hc

/**
 * KI-Vorschläge für die Packliste: Wunsch eingeben, den zu sendenden Text prüfen und bestätigen, Vorschläge ankreuzen, übernehmen.
 * Nichts wird gesendet oder gespeichert, bevor der Nutzer jeweils zugestimmt hat.
 */
@Composable
internal fun KiPackDialog(vm: AppViewModel, s: Screen.XplorerReise, onClose: () -> Unit) {
    var stufe by remember { mutableStateOf(0) }
    var wunsch by remember { mutableStateOf("") }
    var vorschau by remember { mutableStateOf("") }
    var vorschlaege by remember { mutableStateOf<List<PackVorschlag>>(emptyList()) }
    var gewaehlt by remember { mutableStateOf<Set<Int>>(emptySet()) }
    when (stufe) {
        0 -> FormDialog("KI-Vorschläge zum Packen", okText = "Weiter", onOk = { vm.run(s.instance) { vorschau = vm.client(s.instance).packAiPreview(s.key, wunsch); stufe = 1 } }, onCancel = onClose, okAktiv = !vm.busy) {
            Text("Die KI schlägt Dinge vor, die auf deiner Liste noch fehlen. Du siehst vorher, was gesendet wird.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            Feld("Wunsch (optional, z. B. „Winterwanderung“)", wunsch, { wunsch = it.take(400) })
        }
        1 -> KiDialog("An die KI senden?", vorschau, "Vorschläge sind unverbindlich; du wählst aus, was übernommen wird.", onJa = {
            vm.run(s.instance) { vorschlaege = vm.client(s.instance).packAi(s.key, wunsch); gewaehlt = vorschlaege.indices.toSet(); stufe = 2 }
        }, onNein = onClose)
        else -> FormDialog("Vorschläge", okText = "Übernehmen", okAktiv = gewaehlt.isNotEmpty() && !vm.busy, onOk = {
            vm.run(s.instance) {
                val r = vm.client(s.instance).packAiAdopt(s.key, vorschlaege.filterIndexed { i, _ -> i in gewaehlt })
                vm.info = if (r.alreadyThere > 0) "Übernommen, ${r.alreadyThere} standen schon auf der Liste." else "Übernommen."
                vm.loadPacking(s); onClose()
            }
        }, onCancel = onClose) {
            if (vorschlaege.isEmpty()) Text("Die KI hat nichts Neues vorgeschlagen.")
            vorschlaege.forEachIndexed { i, v ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(i in gewaehlt, { gewaehlt = if (i in gewaehlt) gewaehlt - i else gewaehlt + i })
                    Text("${if (v.quantity > 1) "${v.quantity}× " else ""}${v.name} (${PackArt.label(v.category)})", Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

@Composable
internal fun KiIdeenDialog(vm: AppViewModel, s: Screen.XplorerReise, onClose: () -> Unit) {
    var stufe by remember { mutableStateOf(0) }
    var wunsch by remember { mutableStateOf("") }
    var vorschau by remember { mutableStateOf("") }
    var vorschlaege by remember { mutableStateOf<List<IdeeVorschlag>>(emptyList()) }
    var gewaehlt by remember { mutableStateOf<Set<Int>>(emptySet()) }
    when (stufe) {
        0 -> FormDialog("KI-Ideen für die Reise", okText = "Weiter", onOk = { vm.run(s.instance) { vorschau = vm.client(s.instance).ideaAiPreview(s.key, wunsch); stufe = 1 } }, onCancel = onClose, okAktiv = !vm.busy) {
            Text("Die KI schlägt Ziele und Aktivitäten vor. Du siehst vorher, was gesendet wird.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
            Feld("Wunsch (optional, z. B. „mit Kindern“)", wunsch, { wunsch = it.take(400) })
        }
        1 -> KiDialog("An die KI senden?", vorschau, "Vorschläge sind unverbindlich; du wählst aus, was als Idee übernommen wird.", onJa = {
            vm.run(s.instance) { vorschlaege = vm.client(s.instance).ideaAi(s.key, wunsch); gewaehlt = vorschlaege.indices.toSet(); stufe = 2 }
        }, onNein = onClose)
        else -> FormDialog("Vorschläge", okText = "Als Ideen übernehmen", okAktiv = gewaehlt.isNotEmpty() && !vm.busy, onOk = {
            vm.run(s.instance) {
                val r = vm.client(s.instance).ideaAiAdopt(s.key, vorschlaege.filterIndexed { i, _ -> i in gewaehlt })
                vm.info = if (r.skipped > 0) "Übernommen, ${r.skipped} übersprungen." else "Als Ideen übernommen."
                vm.loadIdeas(s); onClose()
            }
        }, onCancel = onClose) {
            if (vorschlaege.isEmpty()) Text("Die KI hat nichts vorgeschlagen.")
            vorschlaege.forEachIndexed { i, v ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(i in gewaehlt, { gewaehlt = if (i in gewaehlt) gewaehlt - i else gewaehlt + i })
                    Text("${v.title} (${StoppArt.label(v.kind)}${if (v.place.isNotBlank()) ", ${v.place}" else ""})", Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

/** KI-Einschätzung einer Wanderung (nur lesen, wird nicht gespeichert). */
@Composable
internal fun KiTourDialog(vm: AppViewModel, s: Screen.XplorerTour, onClose: () -> Unit) {
    var vorschau by remember { mutableStateOf<String?>(null) }
    var ergebnis by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.run(s.instance) { vorschau = vm.client(s.instance).tourAiPreview(s.key) } }
    when {
        ergebnis != null -> FormDialog("Einschätzung der KI", okText = "Schließen", onOk = onClose, onCancel = onClose) {
            Text(ergebnis!!)
            Text("Eine Schätzung aus den Kennzahlen, kein Ersatz für eigene Einschätzung vor Ort.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        }
        vorschau != null -> KiDialog("An die KI senden?", vorschau, "Die Antwort wird nicht gespeichert.", onJa = {
            vm.run(s.instance) { ergebnis = vm.client(s.instance).tourAi(s.key) }
        }, onNein = onClose)
        else -> FormDialog("KI-Einschätzung", okText = "Abbrechen", onOk = onClose, onCancel = onClose) { Text("Wird vorbereitet …") }
    }
}

/** KI-Zusammenfassung des Reisetexts eines Reiseziels, auf Wunsch an die Notiz angehängt. */
@Composable
internal fun KiZielDialog(vm: AppViewModel, s: Screen.XplorerZiele, key: String, onClose: () -> Unit) {
    var vorschau by remember { mutableStateOf<String?>(null) }
    var ergebnis by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.run(s.instance) { vorschau = vm.client(s.instance).destinationAiPreview(key) } }
    when {
        ergebnis != null -> FormDialog("Zusammenfassung", okText = "An Notiz anhängen", onOk = {
            vm.run(s.instance) {
                vm.client(s.instance).destinationAiToNote(key, ergebnis!!)
                vm.rz.ziel = vm.client(s.instance).destination(key); vm.info = "An die Notiz angehängt."; onClose()
            }
        }, onCancel = onClose) { Text(ergebnis!!) }
        vorschau != null -> KiDialog("An die KI senden?", vorschau, "Der Text kommt aus Wikivoyage; die Zusammenfassung kann Fehler enthalten.", onJa = {
            vm.run(s.instance) { ergebnis = vm.client(s.instance).destinationAi(key) }
        }, onNein = onClose)
        else -> FormDialog("KI-Zusammenfassung", okText = "Abbrechen", onOk = onClose, onCancel = onClose) { Text(if (vm.error != null) vm.error!! else "Wird vorbereitet …") }
    }
}
