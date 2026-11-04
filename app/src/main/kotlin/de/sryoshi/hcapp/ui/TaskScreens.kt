package de.sryoshi.hcapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.Datum
import de.sryoshi.hcapp.core.Task
import de.sryoshi.hcapp.core.TaskPatch
import de.sryoshi.hcapp.core.TaskPriority
import de.sryoshi.hcapp.core.TaskRecurrence
import de.sryoshi.hcapp.core.TaskRing
import de.sryoshi.hcapp.core.TaskSection
import de.sryoshi.hcapp.ui.theme.Hc
import java.time.LocalDate

/** „Heute“, „Morgen“, „Gestern“ oder `dd.MM.`, dazu die Uhrzeit. */
private fun faelligText(iso: String?, zeit: String?, today: String): String? {
    if (iso.isNullOrBlank()) return null
    val heute = runCatching { LocalDate.parse(today) }.getOrNull() ?: LocalDate.now()
    val tag = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val text = when (tag) {
        heute -> "Heute"
        heute.plusDays(1) -> "Morgen"
        heute.minusDays(1) -> "Gestern"
        else -> "%02d.%02d.".format(tag.dayOfMonth, tag.monthValue) + if (tag.year != heute.year) "${tag.year}" else ""
    }
    return text + (zeit?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(vm: AppViewModel, s: Screen.Tasks) {
    LaunchedEffect(s) { vm.loadTasks(s) }
    val seite = vm.taskSeite
    val heute = seite?.today?.takeIf { it.isNotBlank() } ?: LocalDate.now().toString()
    val ansicht = vm.taskAnsicht
    var suche by rememberSaveable { mutableStateOf(vm.taskQuery) }
    var dialog by remember { mutableStateOf<Task?>(null) }
    var neu by remember { mutableStateOf(false) }
    val gefiltert = vm.taskQuery.isNotBlank() || vm.taskFaellig.isNotBlank() || vm.taskPrio.isNotBlank()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Kopfband(vm, s, ansicht, seite?.counts?.overdue ?: 0, seite?.counts?.openMine ?: 0, seite?.ring) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val z = seite?.counts
                    FilterChip(ansicht == "mine", { vm.filterTasks(s, ansicht = "mine") }, label = { Text("Für mich${z?.let { " (${it.openMine})" } ?: ""}") })
                    FilterChip(ansicht == "assigned", { vm.filterTasks(s, ansicht = "assigned") }, label = { Text("Von mir vergeben${z?.let { " (${it.openAssigned})" } ?: ""}") })
                    FilterChip(ansicht == "archive", { vm.filterTasks(s, ansicht = "archive") }, label = { Text("Archiv${z?.let { " (${it.archive})" } ?: ""}") })
                }
            }
            item {
                OutlinedTextField(
                    value = suche, onValueChange = { suche = it },
                    placeholder = { Text("Titel oder Notiz suchen…") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Hc.farben.muted) },
                    singleLine = true, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.filterTasks(s, q = suche) }),
                )
            }
            if (ansicht != "archive") {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("overdue" to "Überfällig", "today" to "Heute", "week" to "Diese Woche", "none" to "Ohne Datum").forEach { (k, n) ->
                            FilterChip(vm.taskFaellig == k, { vm.filterTasks(s, faellig = if (vm.taskFaellig == k) "" else k) }, label = { Text(n) })
                        }
                        listOf(TaskPriority.HIGH to "Hoch", TaskPriority.NORMAL to "Normal", TaskPriority.LOW to "Niedrig").forEach { (k, n) ->
                            FilterChip(vm.taskPrio == k, { vm.filterTasks(s, prio = if (vm.taskPrio == k) "" else k) }, label = { Text("Wichtig: $n") })
                        }
                    }
                }
            }
            item { ErrorText(vm) }

            if (seite != null && seite.results.isEmpty() && !vm.busy) {
                item {
                    Text(
                        when {
                            gefiltert -> "Keine Aufgaben gefunden."
                            ansicht == "archive" -> "Das Archiv ist noch leer."
                            ansicht == "assigned" -> "Du hast gerade nichts an andere vergeben."
                            else -> "Alles erledigt. Nichts steht an."
                        },
                        color = Hc.farben.muted, modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            if (seite != null && ansicht == "archive") {
                items(seite.results.size, key = { seite.results[it].key }) { i ->
                    AufgabenZeile(seite.results[i], heute, { vm.toggleTask(s, seite.results[i]) }, { dialog = seite.results[i] })
                }
            } else if (seite != null) {
                TaskSection.gruppieren(seite.results, heute).forEach { (abschnitt, liste) ->
                    item(key = "kopf-${abschnitt.name}") { AbschnittsKopf(abschnitt.label, liste.size, abschnitt == TaskSection.OVERDUE) }
                    items(liste.size, key = { liste[it].key }) { i ->
                        AufgabenZeile(liste[i], heute, { vm.toggleTask(s, liste[i]) }, { dialog = liste[i] })
                    }
                }
                val zuletzt = seite.recentDone.orEmpty()
                if (ansicht == "mine" && !gefiltert && zuletzt.isNotEmpty()) {
                    item(key = "zuletzt") { AbschnittsKopf("Zuletzt erledigt", zuletzt.size, false) }
                    items(zuletzt.size, key = { "z-${zuletzt[it].key}" }) { i ->
                        AufgabenZeile(zuletzt[i], heute, { vm.toggleTask(s, zuletzt[i]) }, { dialog = zuletzt[i] })
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { neu = true }, shape = CircleShape, containerColor = Hc.farben.app, contentColor = Hc.farben.on,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Default.Add, "Neue Aufgabe") }
    }

    if (neu) AufgabeDialog(vm, s, null, heute, onClose = { neu = false })
    dialog?.let { AufgabeDialog(vm, s, it, heute, onClose = { dialog = null }) }
}

/** „Was steht an?“ mit Schnellerfassung und Tagesring, wie im Web. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Kopfband(vm: AppViewModel, s: Screen.Tasks, ansicht: String, ueberfaellig: Int, offen: Int, ring: TaskRing?) {
    var titel by rememberSaveable { mutableStateOf("") }
    // Datum der Schnellerfassung: leer, heute, morgen oder gewählt
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    val heute = LocalDate.now()
    fun senden() {
        if (titel.isBlank()) return
        vm.saveTask(s, null, TaskPatch().title(titel.trim()).apply { if (tag != null) dueDate(tag) })
        titel = ""; tag = null
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Hc.farben.hero).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Was steht an?", style = MaterialTheme.typography.headlineSmall, color = Hc.farben.ink)
                Text(
                    when {
                        ansicht == "archive" -> "Alles, was erledigt ist"
                        ueberfaellig > 0 -> "$offen offen · $ueberfaellig überfällig"
                        else -> "$offen offen"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = if (ueberfaellig > 0 && ansicht != "archive") Hc.farben.coral else Hc.farben.muted,
                )
            }
            if (ring != null && ansicht == "mine") Tagesring(ring)
        }
        if (ansicht != "archive") {
            OutlinedTextField(
                titel, { titel = it.take(200) }, placeholder = { Text("Neue Aufgabe…") }, singleLine = true,
                shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { senden() }),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(tag == heute.toString(), { tag = if (tag == heute.toString()) null else heute.toString() }, label = { Text("Heute") })
                FilterChip(tag == heute.plusDays(1).toString(), { tag = if (tag == heute.plusDays(1).toString()) null else heute.plusDays(1).toString() }, label = { Text("Morgen") })
                DatumChip(tag?.takeIf { it != heute.toString() && it != heute.plusDays(1).toString() }) { tag = it }
                Button(onClick = { senden() }, enabled = titel.isNotBlank() && !vm.busy) { Text("Hinzufügen") }
            }
        }
    }
}

/** Ein Chip, der einen Datumsdialog öffnet; zeigt das gewählte Datum. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DatumChip(iso: String?, onChange: (String?) -> Unit) {
    var offen by remember { mutableStateOf(false) }
    FilterChip(iso != null, { offen = true }, label = { Text(iso?.let { Datum.anzeige(it) } ?: "Datum…") })
    if (offen) {
        val start = iso?.let { runCatching { LocalDate.parse(it).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }
        val zustand = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = start)
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { offen = false },
            confirmButton = {
                TextButton(onClick = {
                    zustand.selectedDateMillis?.let { onChange(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()) }
                    offen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { onChange(null); offen = false }) { Text("Kein Datum") } },
        ) { androidx.compose.material3.DatePicker(state = zustand) }
    }
}

/** Der Tagesring: heute Erledigtes im Verhältnis zu allem, was heute oder früher fällig war. */
@Composable
private fun Tagesring(ring: TaskRing) {
    val farbe = Hc.farben.app
    val spur = Hc.farben.track
    Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strich = 9.dp.toPx()
            val kante = strich / 2
            val kreis = Size(size.width - strich, size.height - strich)
            drawArc(spur, 0f, 360f, false, Offset(kante, kante), kreis, style = Stroke(strich))
            drawArc(farbe, -90f, 360f * (ring.percent.coerceIn(0, 100) / 100f), false, Offset(kante, kante), kreis, style = Stroke(strich, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${ring.done}/${ring.total}", style = MaterialTheme.typography.titleSmall, color = Hc.farben.ink)
            Text("heute", style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted)
        }
    }
}

@Composable
private fun AbschnittsKopf(titel: String, anzahl: Int, warn: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            titel.uppercase(), style = MaterialTheme.typography.labelMedium,
            color = if (warn) Hc.farben.coral else Hc.farben.muted,
        )
        Pille(anzahl.toString(), if (warn) Hc.farben.coralSoft else Hc.farben.card2, if (warn) Hc.farben.coral else Hc.farben.muted, Modifier.padding(start = 8.dp))
    }
}

/** Kleine Pille wie `.hd-pill`: runde Fläche, kurzer Text. */
@Composable
internal fun Pille(text: String, flaeche: Color, schrift: Color, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = schrift, maxLines = 1,
        modifier = modifier.clip(CircleShape).background(flaeche).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AufgabenZeile(t: Task, heute: String, onToggle: () -> Unit, onClick: () -> Unit) {
    val ueberfaellig = !t.done && TaskSection.of(t.dueDate, heute) == TaskSection.OVERDUE
    val wichtig = t.priority == TaskPriority.HIGH
    HcKarte(
        Modifier.fillMaxWidth(), onClick = onClick,
        rand = if (ueberfaellig) BorderStroke(2.dp, Hc.farben.coral) else null,
    ) {
        Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            // Haken: Wichtiges trägt einen sonnengelben Kreis, Erledigtes ist gefüllt.
            val kreisFarbe = if (wichtig) Hc.farben.sun else Hc.farben.app
            Box(
                Modifier.padding(4.dp).size(44.dp).clip(CircleShape).clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .background(if (t.done) kreisFarbe else Color.Transparent)
                        .border(2.dp, kreisFarbe, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.done) Icon(Icons.Default.Check, "Wieder öffnen", tint = if (wichtig) Hc.farben.sunInk else Hc.farben.on, modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    t.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    color = if (t.done) Hc.farben.muted else Hc.farben.ink,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (t.done) {
                        t.doneAt?.take(10)?.let { Pille("erledigt ${Datum.anzeige(it)}" + (t.doneBy?.let { p -> " · ${p.displayName}" } ?: ""), Hc.farben.card2, Hc.farben.muted) }
                    } else {
                        faelligText(t.dueDate, t.dueTime, heute)?.let {
                            Pille(it, if (ueberfaellig) Hc.farben.coralSoft else Hc.farben.appSoft, if (ueberfaellig) Hc.farben.coral else Hc.farben.appInk)
                        }
                    }
                    if (t.forOthers) {
                        val wer = if (t.isOwner) t.assignee?.displayName.orEmpty() else t.owner?.displayName.orEmpty()
                        Pille((if (t.isOwner) "für " else "von ") + wer, Hc.farben.card2, Hc.farben.muted)
                    }
                    if (t.recurrence.isNotBlank()) {
                        Row(
                            Modifier.clip(CircleShape).background(Hc.farben.card2).padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Repeat, null, Modifier.size(12.dp), tint = Hc.farben.muted)
                            Text(" " + t.recurrenceLabel.ifBlank { TaskRecurrence.alle.firstOrNull { it.first == t.recurrence }?.second.orEmpty() }, style = MaterialTheme.typography.labelSmall, color = Hc.farben.muted)
                        }
                    }
                    if (t.linkLabel.isNotBlank()) Pille(t.linkLabel, Hc.farben.card2, Hc.farben.muted)
                }
            }
        }
    }
}

/** Anlegen, Ändern (nur der Ersteller) oder Ansehen (der Zuständige) einer Aufgabe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AufgabeDialog(vm: AppViewModel, s: Screen.Tasks, t: Task?, heute: String, onClose: () -> Unit) {
    val schreibbar = t == null || t.canEdit
    LaunchedEffect(Unit) { if (schreibbar && vm.teilBenutzer.isEmpty()) vm.loadAssignees(s.instance) }
    var titel by remember { mutableStateOf(t?.title.orEmpty()) }
    var notiz by remember { mutableStateOf(t?.note.orEmpty()) }
    var datum by remember { mutableStateOf(t?.dueDate) }
    var zeit by remember { mutableStateOf(t?.dueTime.orEmpty()) }
    var prio by remember { mutableStateOf(t?.priority?.takeIf { it.isNotBlank() } ?: TaskPriority.NORMAL) }
    var wiederholung by remember { mutableStateOf(t?.recurrence.orEmpty()) }
    // Zuständig: Nummer des Benutzers; Vorgabe ist man selbst
    var zustaendig by remember { mutableStateOf(t?.assignee?.id ?: s.me.id) }
    var fehler by remember { mutableStateOf<String?>(null) }
    var loeschen by remember { mutableStateOf(false) }

    if (!schreibbar && t != null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(t.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    faelligText(t.dueDate, t.dueTime, heute)?.let { Text("Fällig: $it") }
                    t.owner?.let { Text("Von ${it.displayName}", color = Hc.farben.muted) }
                    if (t.note.isNotBlank()) Text(t.note)
                    Text("Du kannst sie abhaken; ändern und löschen kann nur ${t.owner?.displayName ?: "der Ersteller"}.", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                }
            },
            confirmButton = { TextButton(onClick = { onClose(); vm.toggleTask(s, t) }) { Text(if (t.done) "Wieder öffnen" else "Erledigt") } },
            dismissButton = { TextButton(onClick = onClose) { Text("Schließen") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (t == null) "Neue Aufgabe" else "Aufgabe bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(titel, { titel = it.take(200) }, label = { Text("Was ist zu tun?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notiz, { notiz = it }, label = { Text("Notiz") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                DatumFeld("Fällig am", datum, { datum = it }, Modifier.fillMaxWidth(), loeschbar = true)
                Zeitfeld(zeit, { zeit = it }, "Uhrzeit (optional)", Modifier.fillMaxWidth())
                Wahl("Wichtigkeit", TaskPriority.alle, prio) { it?.let { v -> prio = v } }
                Wahl("Wiederholung", TaskRecurrence.alle.filter { it.first.isNotEmpty() }, wiederholung.ifEmpty { null }) { wiederholung = it.orEmpty() }
                if (vm.teilBenutzer.isNotEmpty()) {
                    Wahl(
                        "Zuständig",
                        listOf(s.me.id.toString() to "Ich") + vm.teilBenutzer.map { it.id.toString() to it.displayName },
                        zustaendig.toString(),
                    ) { zustaendig = it?.toLongOrNull() ?: s.me.id }
                }
                fehler?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (t != null) {
                    TextButton(onClick = { loeschen = true }) { Icon(Icons.Default.Delete, null); Text("  Aufgabe löschen", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                fehler = when {
                    titel.isBlank() -> "Bitte beschreibe die Aufgabe."
                    wiederholung.isNotEmpty() && datum == null -> "Eine wiederkehrende Aufgabe braucht ein erstes Fälligkeitsdatum."
                    zeit.isNotBlank() && datum == null -> "Eine Uhrzeit ohne Datum lässt sich nicht einordnen."
                    else -> null
                }
                if (fehler == null) {
                    val patch = TaskPatch().title(titel.trim()).note(notiz.trim().ifEmpty { null }).dueDate(datum)
                        .dueTime(zeit.trim().ifEmpty { null }).priority(prio).recurrence(wiederholung)
                    patch.assigneeId(zustaendig)
                    onClose()
                    vm.saveTask(s, t?.key, patch)
                }
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } },
    )
    if (loeschen && t != null) {
        Bestaetigen("„${t.title}“ löschen?", onJa = { loeschen = false; onClose(); vm.deleteTask(s, t.key) }, onNein = { loeschen = false })
    }
}
