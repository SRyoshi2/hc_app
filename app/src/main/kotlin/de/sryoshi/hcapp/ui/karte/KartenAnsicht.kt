package de.sryoshi.hcapp.ui.karte

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.core.Fix
import de.sryoshi.hcapp.core.GeoPunkt
import de.sryoshi.hcapp.core.Kachel
import de.sryoshi.hcapp.core.RouteWegpunkt
import de.sryoshi.hcapp.ui.theme.Hc
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Mitte und Zoom der Karte; Zoom ist eine Bruchzahl (Pinch), die Kacheln kommen von der nächsten ganzen Stufe. */
@Stable
class KartenZustand(lat: Double = 51.0, lon: Double = 10.0, zoom: Double = 6.0) {
    var lat by mutableDoubleStateOf(lat)
    var lon by mutableDoubleStateOf(lon)
    var zoom by mutableDoubleStateOf(zoom)
    internal var groesse by androidx.compose.runtime.mutableStateOf(IntSize.Zero)

    private val bewegung = MutatorMutex()
    private var animation: Job? = null
    private var zielZoom: Double? = null

    /** Hält eine laufende Bewegung an (sobald der Nutzer selbst eingreift). */
    fun anhalten() { animation?.cancel() }

    /** Ändert den Zoom auf [neu]; der Punkt unter ([fx], [fy]) in Pixeln bleibt stehen, dazu kommt die Verschiebung [pan]. */
    internal fun zoomeUm(neu: Double, fx: Float, fy: Float, pan: Offset, dichte: Float, maxZoom: Int) {
        val z1 = neu.coerceIn(2.0, (maxZoom + 2).toDouble())
        val dx = fx - groesse.width / 2.0; val dy = fy - groesse.height / 2.0
        val welt0 = 256.0 * dichte * 2.0.pow(zoom); val welt1 = 256.0 * dichte * 2.0.pow(z1)
        val px = Kachel.x(lon, 0) + dx / welt0; val py = Kachel.y(lat, 0) + dy / welt0
        zoom = z1
        lon = Kachel.lon(px - (dx + pan.x) / welt1, 0)
        lat = Kachel.lat(py - (dy + pan.y) / welt1, 0).coerceIn(-85.0, 85.0)
    }

    /** Zoomt weich um [stufen]; schnelles mehrfaches Tippen zählt zusammen. */
    internal suspend fun zoomeWeich(stufen: Int, fx: Float, fy: Float, dichte: Float, maxZoom: Int) {
        val ziel = ((zielZoom ?: zoom) + stufen).coerceIn(2.0, (maxZoom + 2).toDouble())
        bewegen(ziel) { start, t -> zoomeUm(start.zoom + (ziel - start.zoom) * t, fx, fy, Offset.Zero, dichte, maxZoom) }
    }

    /** Fährt weich zu einer Stelle; ist sie weit weg, springt die Karte dorthin. */
    suspend fun fahreZu(zielLat: Double, zielLon: Double, ziel: Double, dichte: Float) {
        val welt = 256.0 * dichte * 2.0.pow(zoom)
        val weg = hypot((Kachel.x(zielLon, 0) - Kachel.x(lon, 0)) * welt, (Kachel.y(zielLat, 0) - Kachel.y(lat, 0)) * welt)
        if (weg > 2.0 * max(groesse.width, groesse.height)) {
            anhalten()
            lat = zielLat; lon = zielLon; zoom = ziel
            return
        }
        bewegen(ziel) { s, t ->
            zoom = s.zoom + (ziel - s.zoom) * t
            lat = s.lat + (zielLat - s.lat) * t
            lon = s.lon + (zielLon - s.lon) * t
        }
    }

    private class Stand(val lat: Double, val lon: Double, val zoom: Double)

    private suspend fun bewegen(ziel: Double, schritt: (Stand, Double) -> Unit) = bewegung.mutate {
        val ich = currentCoroutineContext()[Job]
        animation = ich
        zielZoom = ziel
        try {
            val start = Stand(lat, lon, zoom)
            animate(0f, 1f, animationSpec = tween(260, easing = FastOutSlowInEasing)) { t, _ -> schritt(start, t.toDouble()) }
        } finally {
            if (animation === ich) { animation = null; zielZoom = null }
        }
    }

    /** Zeigt den Ausschnitt, in den alle [punkte] passen (mit Rand). */
    fun zeige(punkte: List<GeoPunkt>, dichte: Float, maxZoom: Double = 17.0) {
        if (punkte.isEmpty() || groesse.width == 0) return
        val minLat = punkte.minOf { it.lat }; val maxLat = punkte.maxOf { it.lat }
        val minLon = punkte.minOf { it.lon }; val maxLon = punkte.maxOf { it.lon }
        lat = (minLat + maxLat) / 2
        lon = (minLon + maxLon) / 2
        val breiteDp = groesse.width / dichte * 0.85
        val hoeheDp = groesse.height / dichte * 0.85
        var z = maxZoom
        while (z > 2.0) {
            val b = (Kachel.x(maxLon, 0) - Kachel.x(minLon, 0)) * 256 * 2.0.pow(z)
            val h = (Kachel.y(minLat, 0) - Kachel.y(maxLat, 0)) * 256 * 2.0.pow(z)
            if (b <= breiteDp && h <= hoeheDp) break
            z -= 0.25
        }
        zoom = z
    }
}

/**
 * Eine Karte im Web-Mercator-Raster mit Wischen, Zwei-Finger-Zoom und Doppeltippen. Zeichnet Kacheln der [quelle] (optional mit
 * dem Wanderwege-Overlay), die Route, Wegpunkte, den aufgezeichneten Track, deine Position (mit Genauigkeit und Richtung) und eine
 * Markierung (z. B. vom Höhenprofil). [onBewegt] meldet, wenn der Nutzer die Karte verschiebt (Folgen ausschalten).
 */
@Composable
fun KartenAnsicht(
    zustand: KartenZustand,
    lader: TileLader,
    quelle: String,
    modifier: Modifier = Modifier,
    wanderwege: Boolean = false,
    route: List<GeoPunkt> = emptyList(),
    wegpunkte: List<RouteWegpunkt> = emptyList(),
    track: List<GeoPunkt> = emptyList(),
    position: Fix? = null,
    kurs: Float? = null,
    markierung: GeoPunkt? = null,
    maxZoom: Int = if (quelle == "osm") 19 else 17,
    onBewegt: () -> Unit = {},
    nachNeuenKacheln: Int = 0,
    bearbeitung: List<GeoPunkt>? = null,
    auswahl: Int? = null,
    onTipp: ((GeoPunkt, Int?) -> Unit)? = null,
    onStandort: (() -> Unit)? = null,
    standortAktiv: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val maxZoomJetzt = androidx.compose.runtime.rememberUpdatedState(maxZoom)
    val bewegtJetzt = androidx.compose.runtime.rememberUpdatedState(onBewegt)
    val dichte = LocalDensity.current.density
    val tippFn = androidx.compose.runtime.rememberUpdatedState(onTipp)
    val bearbeitungJetzt = androidx.compose.runtime.rememberUpdatedState(bearbeitung)
    val linie = Hc.farben.app
    val rand = Color.White
    val tick = nachNeuenKacheln

    Box(modifier.clipToBounds().background(Color(0xFFE5E3DF)).onSizeChanged { zustand.groesse = it }) {
        Canvas(
            Modifier.matchParentSize()
                .pointerInput(Unit) {
                    detectTransformGestures { zentrum, pan, zoomFaktor, _ ->
                        zustand.anhalten()
                        zustand.zoomeUm(zustand.zoom + ln(zoomFaktor.toDouble()) / ln(2.0), zentrum.x, zentrum.y, pan, dichte, maxZoomJetzt.value)
                        if (pan != Offset.Zero) bewegtJetzt.value()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { p -> scope.launch { zustand.zoomeWeich(1, p.x, p.y, dichte, maxZoomJetzt.value) } },
                        onTap = { pos ->
                            val f = tippFn.value ?: return@detectTapGestures
                            val zk = zustand.zoom.roundToInt().coerceIn(2, maxZoomJetzt.value)
                            val ts = 256f * dichte * 2.0.pow(zustand.zoom - zk).toFloat()
                            val cx = Kachel.x(zustand.lon, zk); val cy = Kachel.y(zustand.lat, zk)
                            val px = cx + (pos.x - size.width / 2f) / ts; val py = cy + (pos.y - size.height / 2f) / ts
                            var treffer: Int? = null; var best = 28f * dichte
                            bearbeitungJetzt.value?.forEachIndexed { i, p ->
                                val sx = (size.width / 2f + (Kachel.x(p.lon, zk) - cx) * ts).toFloat()
                                val sy = (size.height / 2f + (Kachel.y(p.lat, zk) - cy) * ts).toFloat()
                                val d = Offset(sx - pos.x, sy - pos.y).getDistance()
                                if (d < best) { best = d; treffer = i }
                            }
                            f(GeoPunkt(Kachel.lat(py, zk), Kachel.lon(px, zk)), treffer)
                        },
                    )
                },
        ) {
            @Suppress("UNUSED_VARIABLE") val neu = tick
            val z = zustand.zoom
            val zk = z.roundToInt().coerceIn(2, maxZoom)
            val ts = 256f * dichte * 2.0.pow(z - zk).toFloat()
            val cx = Kachel.x(zustand.lon, zk); val cy = Kachel.y(zustand.lat, zk)
            val bw = size.width / 2f; val bh = size.height / 2f
            fun sx(lon: Double) = (bw + (Kachel.x(lon, zk) - cx) * ts).toFloat()
            fun sy(lat: Double) = (bh + (Kachel.y(lat, zk) - cy) * ts).toFloat()

            // Kacheln
            val n = 1 shl zk
            val x0 = Kachel.ganz(cx - bw / ts); val x1 = Kachel.ganz(cx + bw / ts)
            val y0 = max(0, Kachel.ganz(cy - bh / ts)); val y1 = min(n - 1, Kachel.ganz(cy + bh / ts))
            // Von der Mitte nach außen, damit das Wichtigste zuerst lädt
            val felder = buildList { for (i in x0..x1) for (j in y0..y1) add(i to j) }
                .sortedBy { (i, j) -> (i + 0.5 - cx) * (i + 0.5 - cx) + (j + 0.5 - cy) * (j + 0.5 - cy) }
            fun ix(i: Int) = ((i % n) + n) % n
            fun links(i: Int) = (bw + (i - cx) * ts).toFloat()
            fun oben(j: Int) = (bh + (j - cy) * ts).toFloat()
            lader.neuesBild()
            // Fehlt etwas, kommt zuerst eine grobe Kachel von zwei Stufen darüber: Eine deckt 16 feine ab, das Bild ist schnell gefüllt.
            if (zk >= 4) {
                felder.filter { (i, j) -> lader.ausSpeicher(quelle, zk, ix(i), j) == null }
                    .map { (i, j) -> (ix(i) shr 2) to (j shr 2) }.distinct().forEach { (x, y) -> lader.holen(quelle, zk - 2, x, y) }
            }
            felder.forEach { (i, j) ->
                val bild = lader.holen(quelle, zk, ix(i), j)
                if (bild != null) drawKachel(bild, links(i), oben(j), ts)
                else drawErsatz(lader, quelle, zk, ix(i), j, links(i), oben(j), ts, feinere = true)
            }
            if (wanderwege && zk <= 18) felder.forEach { (i, j) ->
                val bild = lader.holen("wanderwege", zk, ix(i), j)
                if (bild != null) drawKachel(bild, links(i), oben(j), ts)
                else drawErsatz(lader, "wanderwege", zk, ix(i), j, links(i), oben(j), ts, feinere = false)
            }

            // Route
            if (route.size >= 2) {
                val pfad = linienPfad(route, dichte, ::sx, ::sy)
                drawPath(pfad, rand, style = Stroke(9f * dichte / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(pfad, linie, style = Stroke(5f * dichte / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val a = route.first(); val e = route.last()
                drawCircle(rand, 8f * dichte, Offset(sx(a.lon), sy(a.lat))); drawCircle(Color(0xFF2E7D32), 6f * dichte, Offset(sx(a.lon), sy(a.lat)))
                drawCircle(rand, 8f * dichte, Offset(sx(e.lon), sy(e.lat))); drawCircle(Color(0xFFC62828), 6f * dichte, Offset(sx(e.lon), sy(e.lat)))
            }
            // Wegpunkte
            wegpunkte.forEach { w ->
                drawCircle(rand, 6f * dichte, Offset(sx(w.lon), sy(w.lat)))
                drawCircle(linie, 4f * dichte, Offset(sx(w.lon), sy(w.lat)))
            }
            // Bearbeitete Wegpunkte (Nummer = Reihenfolge)
            bearbeitung?.forEachIndexed { i, p ->
                val sel = i == auswahl
                val c = Offset(sx(p.lon), sy(p.lat))
                drawCircle(rand, (if (sel) 13f else 10f) * dichte, c)
                drawCircle(if (sel) Color(0xFFFFB300) else if (i == 0) Color(0xFF2E7D32) else if (i == bearbeitung.size - 1) Color(0xFFC62828) else linie, (if (sel) 10f else 7f) * dichte, c)
            }
            // Aufgezeichneter Track
            if (track.size >= 2) {
                val pfad = linienPfad(track, dichte, ::sx, ::sy)
                drawPath(pfad, Color(0xFFE65100), style = Stroke(4f * dichte / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // Markierung (z. B. Stelle im Höhenprofil)
            markierung?.let {
                drawCircle(rand, 9f * dichte, Offset(sx(it.lon), sy(it.lat)))
                drawCircle(Color(0xFFFFB300), 6f * dichte, Offset(sx(it.lon), sy(it.lat)))
            }
            // Eigene Position
            position?.let { f ->
                val mx = sx(f.lon); val my = sy(f.lat)
                f.genauigkeitM?.let { g ->
                    val r = (g / Kachel.meterJePixel(f.lat, z) * dichte).toFloat()
                    if (r > 4f) drawCircle(Color(0x221976D2), r, Offset(mx, my))
                }
                drawCircle(rand, 11f * dichte, Offset(mx, my))
                drawCircle(Color(0xFF1976D2), 8f * dichte, Offset(mx, my))
                kurs?.let { k -> zeigeRichtung(mx, my, k, dichte) }
            }
        }

        // Zoom-Knöpfe und Quellenangabe
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
            fun zoome(stufen: Int) {
                scope.launch { zustand.zoomeWeich(stufen, zustand.groesse.width / 2f, zustand.groesse.height / 2f, dichte, maxZoom) }
            }
            KartenKnopf(Icons.Default.Add, "Hineinzoomen") { zoome(1) }
            KartenKnopf(Icons.Default.Remove, "Herauszoomen") { zoome(-1) }
            if (onStandort != null) {
                KartenKnopf(Icons.Default.MyLocation, "Mein Standort", if (standortAktiv) Color(0xFF1976D2) else Color(0xFF333333), onStandort)
            }
        }
        Text(
            if (quelle == "osm") "© OpenStreetMap-Mitwirkende" else "© OpenStreetMap-Mitwirkende, SRTM | Kartendarstellung: © OpenTopoMap (CC-BY-SA)",
            style = MaterialTheme.typography.labelSmall, color = Color(0xFF333333),
            modifier = Modifier.align(Alignment.BottomStart).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private fun DrawScope.drawKachel(bild: androidx.compose.ui.graphics.ImageBitmap, links: Float, oben: Float, groesse: Float) {
    drawImage(
        bild, srcOffset = IntOffset.Zero, srcSize = IntSize(bild.width, bild.height),
        dstOffset = IntOffset(links.roundToInt(), oben.roundToInt()),
        dstSize = IntSize(groesse.roundToInt() + 1, groesse.roundToInt() + 1),
    )
}

/**
 * Zeichnet statt einer fehlenden Kachel, was schon da ist: den vergrößerten Ausschnitt einer gröberen Stufe und darüber (mit [feinere])
 * verkleinerte Kacheln der nächsten Stufe. So bleibt die Karte beim Zoomen gefüllt und wird nur schärfer.
 */
private fun DrawScope.drawErsatz(lader: TileLader, quelle: String, z: Int, x: Int, y: Int, links: Float, oben: Float, groesse: Float, feinere: Boolean) {
    for (d in 1..min(6, z)) {
        val bild = lader.ausSpeicher(quelle, z - d, x shr d, y shr d) ?: continue
        val teile = 1 shl d
        val b = bild.width / teile; val h = bild.height / teile
        if (b < 1 || h < 1) break
        drawImage(
            bild, srcOffset = IntOffset((x and (teile - 1)) * b, (y and (teile - 1)) * h), srcSize = IntSize(b, h),
            dstOffset = IntOffset(links.roundToInt(), oben.roundToInt()), dstSize = IntSize(groesse.roundToInt() + 1, groesse.roundToInt() + 1),
        )
        break
    }
    if (feinere) for (dx in 0..1) for (dy in 0..1) {
        lader.ausSpeicher(quelle, z + 1, x * 2 + dx, y * 2 + dy)?.let { drawKachel(it, links + dx * groesse / 2, oben + dy * groesse / 2, groesse / 2) }
    }
}

/** Die Linie als Pfad; Punkte, die auf dem Bildschirm praktisch zusammenfallen, entfallen (lange Wege bleiben flüssig). */
private fun linienPfad(punkte: List<GeoPunkt>, dichte: Float, sx: (Double) -> Float, sy: (Double) -> Float) = Path().apply {
    var lx = 0f; var ly = 0f
    punkte.forEachIndexed { k, p ->
        val x = sx(p.lon); val y = sy(p.lat)
        if (k == 0) moveTo(x, y)
        else if (k == punkte.size - 1 || abs(x - lx) + abs(y - ly) >= 1.5f * dichte) lineTo(x, y)
        else return@forEachIndexed
        lx = x; ly = y
    }
}

private fun DrawScope.zeigeRichtung(x: Float, y: Float, grad: Float, dichte: Float) {
    rotate(grad, Offset(x, y)) {
        val pfeil = Path().apply {
            moveTo(x, y - 22f * dichte); lineTo(x - 7f * dichte, y - 12f * dichte); lineTo(x + 7f * dichte, y - 12f * dichte); close()
        }
        drawPath(pfeil, Color(0xFF1976D2))
    }
}

@Composable
private fun KartenKnopf(bild: ImageVector, text: String, farbe: Color = Color(0xFF333333), onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.padding(vertical = 3.dp).size(40.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape),
    ) { Icon(bild, text, tint = farbe) }
}
