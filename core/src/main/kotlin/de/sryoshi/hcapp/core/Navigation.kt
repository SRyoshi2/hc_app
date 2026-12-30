package de.sryoshi.hcapp.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ── Geometrie, Navigation entlang einer Route, Track-Aufzeichnung (ohne Android, testbar) ────────

data class GeoPunkt(val lat: Double, val lon: Double, val ele: Double? = null)

object Geo {
    private const val ERDRADIUS_M = 6_371_008.8

    /** Entfernung zweier Punkte in Metern (Haversine). */
    fun abstandM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * ERDRADIUS_M * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Anfangsrichtung von Punkt 1 nach Punkt 2 in Grad (0 = Nord, 90 = Ost). */
    fun peilungGrad(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Himmelsrichtung als Kürzel: N, NO, O, SO, S, SW, W, NW. */
    fun richtung(grad: Double): String = listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")[((grad + 22.5) / 45).toInt() % 8]

    /** Aufstieg und Abstieg mit Schwelle: erst wenn sich die Höhe seit dem letzten gezählten Stand um mehr als [schwelleM] ändert (dämpft Rauschen). */
    fun hoehenmeter(hoehen: List<Double?>, schwelleM: Double = 3.0): Pair<Double, Double> {
        var auf = 0.0
        var ab = 0.0
        var ref: Double? = null
        for (h in hoehen) {
            if (h == null) continue
            val r = ref
            if (r == null) { ref = h; continue }
            val d = h - r
            if (d > schwelleM) { auf += d; ref = h } else if (d < -schwelleM) { ab += -d; ref = h }
        }
        return auf to ab
    }
}

/** Ein Wegpunkt der Route (mit Name), für „nächster Wegpunkt“ und das Erreichen. */
data class RouteWegpunkt(val lat: Double, val lon: Double, val name: String)

/** Die Route als Linie mit aufsummierter Strecke und Höhe. */
class Route(val punkte: List<GeoPunkt>, val wegpunkte: List<RouteWegpunkt> = emptyList()) {
    /** Strecke vom Start bis zum Punkt i in Metern. */
    val kumuliert: DoubleArray = DoubleArray(punkte.size).also { k ->
        for (i in 1 until punkte.size) k[i] = k[i - 1] + Geo.abstandM(punkte[i - 1].lat, punkte[i - 1].lon, punkte[i].lat, punkte[i].lon)
    }
    val gesamtM: Double get() = kumuliert.lastOrNull() ?: 0.0

    /** Aufstieg vom Start bis zum Punkt i (mit Schwelle) – nur, wenn alle Punkte eine Höhe haben. */
    val aufstiegKum: DoubleArray? = if (punkte.size >= 2 && punkte.all { it.ele != null }) {
        val a = DoubleArray(punkte.size)
        var ref = punkte[0].ele!!
        var summe = 0.0
        for (i in 1 until punkte.size) {
            val h = punkte[i].ele!!
            if (h - ref > SCHWELLE) { summe += h - ref; ref = h } else if (ref - h > SCHWELLE) ref = h
            a[i] = summe
        }
        a
    } else null

    /** Ergebnis einer Projektion eines Punktes auf die Route. */
    data class Projektion(val abstandM: Double, val streckeM: Double, val segment: Int, val lat: Double, val lon: Double)

    /**
     * Der nächste Punkt der Route zu (lat, lon). Bei Hin- und Rückweg über dieselbe Strecke oder Schleifen hilft [hinweisM]
     * (zuletzt bekannter Fortschritt): Unter nahezu gleich nahen Stellen gewinnt die, die dem Fortschritt am nächsten liegt.
     */
    fun projizieren(lat: Double, lon: Double, hinweisM: Double? = null): Projektion? {
        if (punkte.size < 2) return null
        val kos = cos(Math.toRadians(lat))
        val m = Math.toRadians(1.0) * 6_371_008.8
        fun x(l: Double) = (l - lon) * kos * m
        fun y(b: Double) = (b - lat) * m
        val kandidaten = ArrayList<Projektion>(punkte.size)
        for (i in 0 until punkte.size - 1) {
            val ax = x(punkte[i].lon); val ay = y(punkte[i].lat)
            val bx = x(punkte[i + 1].lon); val by = y(punkte[i + 1].lat)
            val dx = bx - ax; val dy = by - ay
            val laenge2 = dx * dx + dy * dy
            val t = if (laenge2 == 0.0) 0.0 else max(0.0, min(1.0, -(ax * dx + ay * dy) / laenge2))
            val px = ax + t * dx; val py = ay + t * dy
            val abstand = sqrt(px * px + py * py)
            val segLaenge = kumuliert[i + 1] - kumuliert[i]
            kandidaten += Projektion(
                abstandM = abstand, streckeM = kumuliert[i] + t * segLaenge, segment = i,
                lat = punkte[i].lat + t * (punkte[i + 1].lat - punkte[i].lat), lon = punkte[i].lon + t * (punkte[i + 1].lon - punkte[i].lon),
            )
        }
        val naechster = kandidaten.minBy { it.abstandM }
        if (hinweisM == null) return naechster
        return kandidaten.filter { it.abstandM <= naechster.abstandM + GLEICH_NAH_M }.minBy { abs(it.streckeM - hinweisM) }
    }

    fun aufstiegBis(projektion: Projektion): Double? {
        val a = aufstiegKum ?: return null
        val i = projektion.segment
        val anteil = (projektion.streckeM - kumuliert[i]) / max(1e-9, kumuliert[i + 1] - kumuliert[i])
        return a[i] + anteil * (a[i + 1] - a[i])
    }

    companion object {
        private const val SCHWELLE = 3.0
        private const val GLEICH_NAH_M = 25.0
    }
}

/** Ein Standortwert des Telefons. */
data class Fix(val lat: Double, val lon: Double, val ele: Double? = null, val genauigkeitM: Double? = null, val zeitMs: Long = 0L)

/** Was die Navigation gerade weiß. */
data class NavZustand(
    val abstandZurRouteM: Double,
    val fortschrittM: Double,
    val restM: Double,
    val restAufstiegM: Double?,
    val fortschrittProzent: Int,
    /** Der nächste noch nicht erreichte Wegpunkt (in Richtung der Route) und der Weg dorthin entlang der Route. */
    val naechsterWegpunkt: RouteWegpunkt?,
    val abstandNaechsterWegpunktM: Double?,
    /** Peilung von deiner Position zum nächsten Punkt der Route in Grad (bei Abweichung: der Weg zurück). */
    val peilungZurRoute: Double,
    val abweichung: Boolean,
    val amZiel: Boolean,
    /** Voraussichtliche Restzeit in Minuten (aus gemessenem Tempo, sonst aus der geplanten Gehzeit), `null` ohne Grundlage. */
    val restMinuten: Double?,
    /** Wegpunkte, die mit diesem Standort neu erreicht wurden. */
    val neuErreicht: List<RouteWegpunkt> = emptyList(),
    /** Die Abweichung hat mit diesem Standort gerade begonnen oder geendet. */
    val abweichungGewechselt: Boolean = false,
)

/**
 * Folgt einer Route: aus Standortwerten werden Abstand zur Route, Restweg, Restanstieg, nächster Wegpunkt und eine Warnung bei
 * Abweichung. Eine Abweichung gilt erst nach [aufeinanderfolgend] Werten über der Schwelle (kein Alarm wegen eines Ausreißers) und
 * endet nach ebenso vielen Werten zurück auf der Route. Die Schwelle wächst mit der gemeldeten Genauigkeit.
 */
class Navigator(
    private val route: Route,
    private val planMinuten: Double? = null,
    private val schwelleM: Double = 40.0,
    private val aufeinanderfolgend: Int = 3,
    private val wegpunktRadiusM: Double = 25.0,
    private val zielRadiusM: Double = 30.0,
) {
    private var hinweisM: Double? = null
    private var abweichungen = 0
    private var zurueck = 0
    private var abweichend = false
    private val erreicht = HashSet<Int>()
    private val tempoFenster = ArrayDeque<Pair<Long, Double>>()

    /** Der aktuelle Zustand zu einem neuen Standort; `null`, wenn die Route keine Linie hat. */
    fun aktualisieren(fix: Fix): NavZustand? {
        val p = route.projizieren(fix.lat, fix.lon, hinweisM) ?: return null
        hinweisM = p.streckeM
        val schwelle = max(schwelleM, (fix.genauigkeitM ?: 0.0) * 1.5)
        val vorher = abweichend
        if (p.abstandM > schwelle) { abweichungen++; zurueck = 0 } else { zurueck++; abweichungen = 0 }
        if (!abweichend && abweichungen >= aufeinanderfolgend) abweichend = true
        if (abweichend && zurueck >= aufeinanderfolgend) abweichend = false

        val rest = max(0.0, route.gesamtM - p.streckeM)
        val aufRest = route.aufstiegKum?.let { it.last() - (route.aufstiegBis(p) ?: 0.0) }?.coerceAtLeast(0.0)

        // Wegpunkte erreicht? Nahe an der Position und nicht hinter dem Fortschritt.
        val neu = ArrayList<RouteWegpunkt>()
        route.wegpunkte.forEachIndexed { i, w ->
            if (i !in erreicht && Geo.abstandM(fix.lat, fix.lon, w.lat, w.lon) <= max(wegpunktRadiusM, (fix.genauigkeitM ?: 0.0))) {
                erreicht += i; neu += w
            }
        }
        // Der nächste: der erste nicht erreichte Wegpunkt, dessen Stelle auf der Route noch vor uns liegt.
        var naechster: RouteWegpunkt? = null
        var abstandNaechster: Double? = null
        for ((i, w) in route.wegpunkte.withIndex()) {
            if (i in erreicht) continue
            val pw = route.projizieren(w.lat, w.lon, p.streckeM) ?: continue
            if (pw.streckeM + wegpunktRadiusM >= p.streckeM) { naechster = w; abstandNaechster = max(0.0, pw.streckeM - p.streckeM); break }
        }

        // Tempo aus den letzten fünf Minuten
        if (fix.zeitMs > 0) {
            tempoFenster.addLast(fix.zeitMs to p.streckeM)
            while (tempoFenster.size > 1 && fix.zeitMs - tempoFenster.first().first > 5 * 60_000L) tempoFenster.removeFirst()
        }
        val tempo = tempoFenster.takeIf { it.size >= 2 }?.let { f ->
            val dt = (f.last().first - f.first().first) / 1000.0
            val ds = f.last().second - f.first().second
            if (dt >= 60 && ds > 20) ds / dt else null
        }
        val restMinuten = when {
            tempo != null -> rest / tempo / 60.0
            planMinuten != null && route.gesamtM > 0 -> planMinuten * (rest / route.gesamtM)
            else -> null
        }
        return NavZustand(
            abstandZurRouteM = p.abstandM, fortschrittM = p.streckeM, restM = rest, restAufstiegM = aufRest,
            fortschrittProzent = if (route.gesamtM > 0) (p.streckeM / route.gesamtM * 100).toInt().coerceIn(0, 100) else 0,
            naechsterWegpunkt = naechster, abstandNaechsterWegpunktM = abstandNaechster,
            peilungZurRoute = Geo.peilungGrad(fix.lat, fix.lon, p.lat, p.lon),
            abweichung = abweichend, amZiel = rest <= zielRadiusM && p.abstandM <= schwelle,
            restMinuten = restMinuten, neuErreicht = neu, abweichungGewechselt = vorher != abweichend,
        )
    }
}

/** Ein aufgezeichneter Punkt. */
/** Ein aufgezeichneter Punkt; [nachPause] = davor war die Aufzeichnung angehalten (Zeit und Weg bis hierher zählen nicht). */
data class TrackPunkt(val lat: Double, val lon: Double, val ele: Double?, val zeitMs: Long, val nachPause: Boolean = false)

/**
 * Zeichnet einen gegangenen Weg auf. Aufgenommen wird ein Fix nur, wenn er genau genug ist ([maxGenauigkeitM]) und sich der Weg
 * seit dem letzten Punkt um mindestens [minAbstandM] geändert hat oder [maxPauseMs] vergangen sind (Rast).
 */
class TrackAufzeichnung(
    private val maxGenauigkeitM: Double = 35.0,
    private val minAbstandM: Double = 5.0,
    private val maxPauseMs: Long = 60_000L,
) {
    private val _punkte = ArrayList<TrackPunkt>()
    val punkte: List<TrackPunkt> get() = _punkte
    var distanzM: Double = 0.0
        private set

    var pausiert: Boolean = false
        private set
    private var nachPause = false

    /** Hält die Aufzeichnung an. Der [letzte] Standort wird noch aufgenommen, damit die Zeit bis zur Pause stimmt. */
    fun pausieren(letzte: Fix?): Boolean {
        if (pausiert) return false
        val vorher = _punkte.lastOrNull()
        val dazu = letzte != null && vorher != null && letzte.zeitMs > vorher.zeitMs && aufnehmen(letzte, immer = true)
        pausiert = true
        return dazu
    }

    /** Setzt die Aufzeichnung fort; der nächste Punkt beginnt einen neuen Abschnitt. */
    fun fortsetzen() {
        if (!pausiert) return
        pausiert = false
        nachPause = _punkte.isNotEmpty()
    }

    /** `true`, wenn der Punkt aufgenommen wurde. */
    fun aufnehmen(fix: Fix): Boolean = aufnehmen(fix, immer = false)

    private fun aufnehmen(fix: Fix, immer: Boolean): Boolean {
        if (pausiert || (fix.genauigkeitM ?: 0.0) > maxGenauigkeitM) return false
        val letzter = _punkte.lastOrNull()
        if (letzter != null && !nachPause) {
            val d = Geo.abstandM(letzter.lat, letzter.lon, fix.lat, fix.lon)
            if (!immer && d < minAbstandM && fix.zeitMs - letzter.zeitMs < maxPauseMs) return false
            distanzM += d
        }
        _punkte += TrackPunkt(fix.lat, fix.lon, fix.ele, fix.zeitMs, nachPause)
        nachPause = false
        return true
    }

    val aufstiegM: Double get() = abschnitte(_punkte).sumOf { a -> Geo.hoehenmeter(a.map { it.ele }).first }
    val abstiegM: Double get() = abschnitte(_punkte).sumOf { a -> Geo.hoehenmeter(a.map { it.ele }).second }

    /** Dauer ohne die Zeit, in der die Aufzeichnung angehalten war. */
    val dauerMs: Long get() = dauerMs(_punkte)

    /** Bewegungszeit: Abschnitte mit mindestens 0,3 m/s zählen, Rasten nicht. */
    val bewegungMs: Long get() = bewegungMs(_punkte)

    fun alsGpx(name: String): String = GpxSchreiber.schreiben(name, _punkte)

    companion object {
        /** Die Punkte, getrennt an den Pausen. */
        fun abschnitte(punkte: List<TrackPunkt>): List<List<TrackPunkt>> {
            val alle = ArrayList<ArrayList<TrackPunkt>>()
            for (p in punkte) {
                if (alle.isEmpty() || p.nachPause) alle += ArrayList<TrackPunkt>()
                alle.last() += p
            }
            return alle
        }

        fun dauerMs(punkte: List<TrackPunkt>): Long = abschnitte(punkte).sumOf { it.last().zeitMs - it.first().zeitMs }

        /** Bewegungszeit einer Punktfolge (siehe oben). */
        fun bewegungMs(punkte: List<TrackPunkt>): Long {
            var summe = 0L
            for (i in 1 until punkte.size) {
                val a = punkte[i - 1]; val b = punkte[i]
                val dt = b.zeitMs - a.zeitMs
                if (dt > 0 && !b.nachPause && Geo.abstandM(a.lat, a.lon, b.lat, b.lon) / (dt / 1000.0) >= 0.3) summe += dt
            }
            return summe
        }
    }
}

/**
 * Die tatsächlich gebrauchte Zeit einer Wanderung in Minuten, [bewegungMin] ohne Rasten (falls bekannt).
 *
 * HomeCenter rechnet die Gehzeit einer Wanderung immer selbst aus Strecke und Höhenmetern und hat kein Feld für die gemessene Zeit.
 * Sie steht deshalb als eigene, lesbare Zeile in der Notiz: im Web sichtbar, und die App erkennt sie wieder.
 */
data class TatsaechlicheZeit(val dauerMin: Int, val bewegungMin: Int? = null) {
    fun zeile(): String = "$ANFANG ${text(dauerMin)} Std" + (bewegungMin?.let { " (in Bewegung ${text(it)} Std)" } ?: "")

    companion object {
        private const val ANFANG = "Tatsächliche Gehzeit:"
        private val MUSTER = Regex("^$ANFANG (\\d{1,4}):([0-5]\\d) Std(?: \\(in Bewegung (\\d{1,4}):([0-5]\\d) Std\\))?[ \\t]*$", RegexOption.MULTILINE)
        private val EINGABE = Regex("(\\d{1,4}):([0-5]\\d)")

        /** `205` als „3:25“. */
        fun text(minuten: Int): String = "${minuten / 60}:${(minuten % 60).toString().padStart(2, '0')}"

        /** „3:25“ als Minuten; sonst `null`. */
        fun minuten(text: String): Int? = EINGABE.matchEntire(text.trim())?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }?.takeIf { it > 0 }

        /** Aus einer Aufzeichnung; `null`, wenn sie keine Minute lang ist. */
        fun ausTrack(punkte: List<TrackPunkt>): TatsaechlicheZeit? {
            if (punkte.size < 2) return null
            val dauer = ((TrackAufzeichnung.dauerMs(punkte) + 30_000) / 60_000).toInt()
            if (dauer < 1) return null
            val bewegung = ((TrackAufzeichnung.bewegungMs(punkte) + 30_000) / 60_000).toInt()
            return TatsaechlicheZeit(dauer, bewegung.takeIf { it in 1 until dauer })
        }

        fun lesen(notiz: String): TatsaechlicheZeit? {
            val g = MUSTER.find(notiz)?.groupValues ?: return null
            val dauer = g[1].toInt() * 60 + g[2].toInt()
            if (dauer < 1) return null
            return TatsaechlicheZeit(dauer, if (g[3].isEmpty()) null else g[3].toInt() * 60 + g[4].toInt())
        }

        /** Die Notiz ohne die Zeile mit der Zeit. */
        fun ohne(notiz: String): String = MUSTER.replace(notiz, "").trim()

        /** Die Notiz mit der [zeit] in der ersten Zeile (`null` entfernt sie). */
        fun setzen(notiz: String, zeit: TatsaechlicheZeit?): String = listOfNotNull(zeit?.zeile(), ohne(notiz).ifBlank { null }).joinToString("\n")
    }
}

object GpxSchreiber {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** GPX 1.1 mit einem Track (je Pause ein neuer Abschnitt); Zeit in UTC (ISO 8601), Höhe nur, wo vorhanden. */
    fun schreiben(name: String, punkte: List<TrackPunkt>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Family Manager\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("  <trk>\n    <name>").append(esc(name)).append("</name>\n    <trkseg>\n")
        punkte.forEachIndexed { i, p ->
            if (i > 0 && p.nachPause) append("    </trkseg>\n    <trkseg>\n")
            append("      <trkpt lat=\"").append(String.format(java.util.Locale.US, "%.6f", p.lat)).append("\" lon=\"")
                .append(String.format(java.util.Locale.US, "%.6f", p.lon)).append("\">")
            p.ele?.let { append("<ele>").append(String.format(java.util.Locale.US, "%.1f", it)).append("</ele>") }
            if (p.zeitMs > 0) append("<time>").append(java.time.Instant.ofEpochMilli(p.zeitMs)).append("</time>")
            append("</trkpt>\n")
        }
        append("    </trkseg>\n  </trk>\n</gpx>\n")
    }
}

/** Kachelrechnung für Karten im Web-Mercator-Raster (wie Leaflet/OpenStreetMap). */
object Kachel {
    /** Kachelkoordinate (Bruchzahl) der Länge/Breite bei Zoomstufe [z]. */
    fun x(lon: Double, z: Int): Double = (lon + 180.0) / 360.0 * (1 shl z)

    fun y(lat: Double, z: Int): Double {
        val b = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        return (1.0 - asinh(tan(b)) / PI) / 2.0 * (1 shl z)
    }

    fun lon(x: Double, z: Int): Double = x / (1 shl z) * 360.0 - 180.0

    fun lat(y: Double, z: Int): Double {
        val n = PI - 2.0 * PI * y / (1 shl z)
        return Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(n)))
    }

    /** Meter je Bildpunkt (bei 256-Pixel-Kacheln) auf Breite [lat]. */
    fun meterJePixel(lat: Double, zoom: Double): Double = 156_543.03392 * cos(Math.toRadians(lat)) / Math.pow(2.0, zoom)

    fun ganz(v: Double): Int = floor(v).toInt()
}
