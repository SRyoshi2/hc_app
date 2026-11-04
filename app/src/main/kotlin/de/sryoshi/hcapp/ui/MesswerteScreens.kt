package de.sryoshi.hcapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.Datum
import de.sryoshi.hcapp.core.WeightEntry
import de.sryoshi.hcapp.ui.theme.Hc
import java.time.LocalDate
import java.util.Locale

/** Ein Messwert zum Gewicht: Bezeichnung, Einheit und woher er im Eintrag kommt. */
private class Messwert(val name: String, val einheit: String, val stellen: Int, val wert: (WeightEntry) -> String?)

private val MESSWERTE = listOf(
    Messwert("Körperfett", "%", 1) { it.bodyFatPct },
    Messwert("Subkutanes Fett", "%", 1) { it.subcutaneousFatPct },
    Messwert("Viszeralfett", "Stufe", 1) { it.visceralFat },
    Messwert("Muskelmasse", "kg", 1) { it.muscleKg },
)

private val ZEITRAEUME = listOf("30 Tage" to 30L, "3 Monate" to 90L, "1 Jahr" to 365L, "Alles" to 0L)

private fun zahlText(x: Double, stellen: Int) = String.format(Locale.GERMANY, "%.${stellen}f", x).let { if (stellen > 0 && it.endsWith(",0")) it.dropLast(2) else it }

private fun vorzeichen(x: Double, stellen: Int) = (if (x > 0) "+" else "") + zahlText(x, stellen)

/**
 * Die Messwerte-Seite: je Messwert Kennzahlen (aktuell, Veränderung, Spanne, Durchschnitt, Anzahl), Verlauf als Diagramm und
 * Zeitraumfilter. Eine Einordnung (Körperfett nach Alter und Geschlecht, Viszeralfett nach Stufen) und die KI-Bewertung gibt es
 * im Web; die Schnittstelle liefert sie nicht.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthMetricsScreen(vm: AppViewModel, s: Screen.HealthMetrics) {
    LaunchedEffect(s) { vm.loadMetrics(s) }
    var zeitraum by remember { mutableStateOf(90L) }
    val grenze = if (zeitraum == 0L) null else LocalDate.now().minusDays(zeitraum).toString()
    val eintraege = vm.gewichte.sortedBy { it.date }.filter { grenze == null || it.date >= grenze }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ErrorText(vm) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZEITRAEUME.forEach { (name, tage) -> FilterChip(zeitraum == tage, { zeitraum = tage }, label = { Text(name) }) }
            }
        }
        var gezeigt = 0
        MESSWERTE.forEach { m ->
            val punkte = eintraege.mapNotNull { e -> m.wert(e)?.toDoubleOrNull()?.let { e.date to it } }
            if (punkte.isEmpty()) return@forEach
            gezeigt++
            item(key = m.name) { MesswertKarte(m, punkte) }
        }
        if (gezeigt == 0 && !vm.busy) {
            item { Text("Im gewählten Zeitraum gibt es keine Messwerte.", color = Hc.farben.muted) }
        }
        item { Text("ALLE EINTRÄGE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Hc.farben.muted) }
        items(eintraege.filter { it.hatMesswerte }.sortedByDescending { it.date }, key = { it.id }) { e ->
            HcKarte(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${Datum.anzeige(e.date)} · ${zahlDe(e.weightKg)} kg", fontWeight = FontWeight.SemiBold)
                    MESSWERTE.forEach { m ->
                        m.wert(e)?.let { Text("${m.name}: ${zahlDe(it)} ${m.einheit}", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MesswertKarte(m: Messwert, punkte: List<Pair<String, Double>>) {
    val werte = punkte.map { it.second }
    val aktuell = werte.last()
    val veraenderung = aktuell - werte.first()
    HcKarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("${zahlText(aktuell, m.stellen)} ${m.einheit}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (werte.size >= 2) Liniendiagramm(werte)
            Text(
                listOfNotNull(
                    if (werte.size >= 2) "Veränderung ${vorzeichen(veraenderung, m.stellen)} ${m.einheit}" else null,
                    "Spanne ${zahlText(werte.min(), m.stellen)}–${zahlText(werte.max(), m.stellen)}",
                    "Ø ${zahlText(werte.average(), m.stellen)}",
                    "${werte.size} Messung${if (werte.size == 1) "" else "en"}",
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
            )
            Text("Seit ${Datum.anzeige(punkte.first().first)}", style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
        }
    }
}

/** Einfache Verlaufslinie der Werte (älteste links); die Fläche darunter ist leicht getönt. */
@Composable
internal fun Liniendiagramm(werte: List<Double>, farbe: Color = MaterialTheme.colorScheme.primary) {
    if (werte.size < 2) return
    val unten = werte.min()
    val oben = werte.max()
    val spanne = (oben - unten).takeIf { it > 0 } ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(vertical = 6.dp)) {
        fun x(i: Int) = size.width * i / (werte.size - 1)
        fun y(w: Double) = (size.height * (1 - (w - unten) / spanne)).toFloat()
        val punkte = werte.mapIndexed { i, w -> Offset(x(i), y(w)) }
        punkte.zipWithNext { a, b -> drawLine(farbe, a, b, strokeWidth = 4f, cap = StrokeCap.Round) }
        punkte.forEach { drawCircle(farbe, 6f, it) }
    }
}
