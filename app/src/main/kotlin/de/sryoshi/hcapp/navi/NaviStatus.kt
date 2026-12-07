package de.sryoshi.hcapp.navi

import android.content.Context
import de.sryoshi.hcapp.core.Fix
import de.sryoshi.hcapp.core.NavZustand
import de.sryoshi.hcapp.core.Route
import de.sryoshi.hcapp.core.TrackAufzeichnung
import de.sryoshi.hcapp.core.TrackPunkt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Was der Dienst starten soll: eine Route zum Folgen ([route] `null` = nur aufzeichnen) und ob aufgezeichnet wird. */
class NaviAuftrag(val route: Route?, val planMinuten: Double?, val titel: String, val aufzeichnen: Boolean)

/** Der Zustand für die Oberfläche: Standort, Navigation und Aufzeichnung. */
data class NaviSnapshot(
    val laeuft: Boolean = false,
    val aufzeichnen: Boolean = false,
    val titel: String = "",
    val fix: Fix? = null,
    /** Bewegungsrichtung in Grad (vom GPS, nur in Bewegung). */
    val kurs: Float? = null,
    val tempoMs: Float? = null,
    val zustand: NavZustand? = null,
    val track: List<TrackPunkt> = emptyList(),
    val distanzM: Double = 0.0,
    val aufstiegM: Double = 0.0,
    val abstiegM: Double = 0.0,
    val dauerMs: Long = 0L,
    val bewegungMs: Long = 0L,
    val hinweis: String? = null,
)

/**
 * Gemeinsamer Zustand von Dienst und Oberfläche (beide laufen im selben Prozess). Der Dienst schreibt, die Oberfläche liest den
 * [zustand]. Der Auftrag wird vor dem Start gesetzt.
 */
object NaviStatus {
    private val _zustand = MutableStateFlow(NaviSnapshot())
    val zustand: StateFlow<NaviSnapshot> = _zustand

    @Volatile
    var auftrag: NaviAuftrag? = null

    internal fun setze(neu: NaviSnapshot) { _zustand.value = neu }

    internal fun aendere(f: (NaviSnapshot) -> NaviSnapshot) { _zustand.value = f(_zustand.value) }

    /** Verwirft den letzten Track (nach dem Speichern oder auf Wunsch). */
    fun verwerfen(context: Context) {
        NaviSpeicher.loeschen(context)
        _zustand.value = NaviSnapshot()
    }
}

/**
 * Sicherung des laufenden Tracks: Jeder aufgenommene Punkt wird an eine Datei gehängt. Wird die App beendet oder das Telefon
 * neu gestartet, lässt sich der Track beim nächsten Mal wiederherstellen und speichern.
 */
object NaviSpeicher {
    private fun datei(context: Context) = File(context.filesDir, "xplorer_track.csv")

    fun anhaengen(context: Context, p: TrackPunkt) {
        runCatching { datei(context).appendText("${p.lat},${p.lon},${p.ele ?: ""},${p.zeitMs}\n") }
    }

    fun vorhanden(context: Context): Boolean = datei(context).let { it.exists() && it.length() > 0 }

    fun loeschen(context: Context) {
        runCatching { datei(context).delete() }
    }

    /** Liest die gesicherten Punkte; unlesbare Zeilen werden übersprungen. */
    fun lesen(context: Context): List<TrackPunkt> = runCatching {
        datei(context).readLines().mapNotNull { z ->
            val t = z.split(',')
            if (t.size < 4) return@mapNotNull null
            val lat = t[0].toDoubleOrNull() ?: return@mapNotNull null
            val lon = t[1].toDoubleOrNull() ?: return@mapNotNull null
            TrackPunkt(lat, lon, t[2].toDoubleOrNull(), t[3].toLongOrNull() ?: return@mapNotNull null)
        }
    }.getOrDefault(emptyList())

    /** Füllt eine Aufzeichnung aus den gesicherten Punkten (nur Zeitpunkte, die in der Reihenfolge liegen). */
    fun wiederherstellen(context: Context): TrackAufzeichnung {
        val a = TrackAufzeichnung(maxGenauigkeitM = Double.MAX_VALUE, minAbstandM = 0.0, maxPauseMs = 0L)
        lesen(context).forEach { a.aufnehmen(Fix(it.lat, it.lon, it.ele, null, it.zeitMs)) }
        return a
    }
}
