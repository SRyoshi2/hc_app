package de.sryoshi.hcapp.ui.karte

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.sryoshi.hcapp.core.Fix
import de.sryoshi.hcapp.core.GeoPunkt
import de.sryoshi.hcapp.core.Kachel
import de.sryoshi.hcapp.core.RouteWegpunkt
import de.sryoshi.hcapp.ui.theme.Hc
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
) {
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
                        val z0 = zustand.zoom
                        val zk0 = z0.roundToInt().coerceIn(2, maxZoom)
                        val ts0 = 256f * dichte * 2.0.pow(z0 - zk0).toFloat()
                        val cx0 = Kachel.x(zustand.lon, zk0); val cy0 = Kachel.y(zustand.lat, zk0)
                        val bw = size.width / 2f; val bh = size.height / 2f
                        // Geografischer Punkt unter den Fingern, damit er beim Zoomen stehen bleibt
                        val pxT = cx0 + (zentrum.x - bw) / ts0; val pyT = cy0 + (zentrum.y - bh) / ts0
                        val pLon = Kachel.lon(pxT, zk0); val pLat = Kachel.lat(pyT, zk0)
                        val z1 = (z0 + ln(zoomFaktor.toDouble()) / ln(2.0)).coerceIn(2.0, (maxZoom + 2).toDouble())
                        val zk1 = z1.roundToInt().coerceIn(2, maxZoom)
                        val ts1 = 256f * dichte * 2.0.pow(z1 - zk1).toFloat()
                        // Fingerpunkt bleibt unter dem Finger (nach Zoom und Wischen)
                        val cx1 = Kachel.x(pLon, zk1) - (zentrum.x + pan.x - bw) / ts1
                        val cy1 = Kachel.y(pLat, zk1) - (zentrum.y + pan.y - bh) / ts1
                        zustand.zoom = z1
                        zustand.lon = Kachel.lon(cx1, zk1)
                        zustand.lat = Kachel.lat(cy1, zk1).coerceIn(-85.0, 85.0)
                        if (pan != Offset.Zero) onBewegt()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { zustand.zoom = min(zustand.zoom + 1.0, (maxZoom + 2).toDouble()) },
                        onTap = { pos ->
                            val f = tippFn.value ?: return@detectTapGestures
                            val zk = zustand.zoom.roundToInt().coerceIn(2, maxZoom)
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
            for (i in x0..x1) for (j in y0..y1) {
                val ix = ((i % n) + n) % n
                val links = (bw + (i - cx) * ts).toFloat(); val oben = (bh + (j - cy) * ts).toFloat()
                lader.holen(quelle, zk, ix, j)?.let { drawKachel(it, links, oben, ts) }
                if (wanderwege) lader.holen("wanderwege", min(zk, 18), ix, j)?.takeIf { zk <= 18 }?.let { drawKachel(it, links, oben, ts) }
            }

            // Route
            if (route.size >= 2) {
                val pfad = Path().apply { route.forEachIndexed { k, p -> if (k == 0) moveTo(sx(p.lon), sy(p.lat)) else lineTo(sx(p.lon), sy(p.lat)) } }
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
                val pfad = Path().apply { track.forEachIndexed { k, p -> if (k == 0) moveTo(sx(p.lon), sy(p.lat)) else lineTo(sx(p.lon), sy(p.lat)) } }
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
            ZoomKnopf(true) { zustand.zoom = min(zustand.zoom + 1.0, (maxZoom + 2).toDouble()) }
            ZoomKnopf(false) { zustand.zoom = max(zustand.zoom - 1.0, 2.0) }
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
        bild, srcOffset = androidx.compose.ui.unit.IntOffset.Zero, srcSize = IntSize(bild.width, bild.height),
        dstOffset = androidx.compose.ui.unit.IntOffset(links.roundToInt(), oben.roundToInt()),
        dstSize = IntSize(groesse.roundToInt() + 1, groesse.roundToInt() + 1),
    )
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
private fun ZoomKnopf(plus: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.padding(vertical = 3.dp).size(40.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape),
    ) { Icon(if (plus) Icons.Default.Add else Icons.Default.Remove, if (plus) "Hineinzoomen" else "Herauszoomen", tint = Color(0xFF333333)) }
}
