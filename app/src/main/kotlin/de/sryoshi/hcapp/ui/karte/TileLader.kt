package de.sryoshi.hcapp.ui.karte

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import de.sryoshi.hcapp.core.ApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipFile

/**
 * Lädt Kartenkacheln für die Kartenansicht. Reihenfolge: Arbeitsspeicher, Festplatte (Zwischenspeicher der App), Offline-Ausschnitte
 * (ZIP von der Instanz) und zuletzt die Instanz selbst (`xplorer/tiles/…`, die ihrerseits zwischenspeichert und die Nutzungsregeln der
 * Kartendienste einhält). Geladen wird im Hintergrund; [onNeu] meldet, wenn eine Kachel angekommen ist.
 *
 * Die Warteschlange enthält immer nur, was die Karte gerade zeigt: Jedes Zeichnen leert sie ([neuesBild]) und trägt die sichtbaren
 * fehlenden Kacheln neu ein. So blockieren beim schnellen Zoomen keine Kacheln übersprungener Stufen die aktuellen.
 */
class TileLader(
    context: Context,
    private val client: () -> ApiClient?,
    private val scope: CoroutineScope,
    private val onNeu: () -> Unit,
) {
    private val verzeichnis = File(context.cacheDir, "xplorer_kacheln")
    private val speicher = LruCache<String, ImageBitmap>(400)
    private val laufend = HashSet<String>()
    private val fehlgeschlagen = HashMap<String, Long>()
    private val warteschlange = LinkedHashMap<String, Wunsch>()
    private var arbeiter = 0
    private val zips = HashMap<String, ZipFile?>()

    /** Offline-Ausschnitte (ZIP); der Dateiname beginnt mit der Quelle (`opentopo_…`, `osm_…`). */
    @Volatile
    var offline: List<File> = emptyList()

    /** Beginnt ein neues Bild: Was noch nicht lädt, wird vergessen; [holen] trägt das Sichtbare wieder ein. */
    fun neuesBild() = synchronized(laufend) { warteschlange.clear() }

    /** Die Kachel nur aus dem Speicher (für Ersatz aus anderen Stufen); lädt nichts. */
    fun ausSpeicher(quelle: String, z: Int, x: Int, y: Int): ImageBitmap? = speicher.get("$quelle/$z/$x/$y")

    /** Die Kachel, wenn schon im Speicher; sonst `null`, und sie kommt in die Warteschlange. */
    fun holen(quelle: String, z: Int, x: Int, y: Int): ImageBitmap? {
        val schluessel = "$quelle/$z/$x/$y"
        speicher.get(schluessel)?.let { return it }
        synchronized(laufend) {
            if (schluessel in laufend) return null
            val fehler = fehlgeschlagen[schluessel]
            if (fehler != null && System.currentTimeMillis() - fehler < 30_000) return null
            warteschlange[schluessel] = Wunsch(quelle, z, x, y)
            if (arbeiter >= MAX_ARBEITER) return null
            arbeiter++
        }
        scope.launch(Dispatchers.IO) { abarbeiten() }
        return null
    }

    private class Wunsch(val quelle: String, val z: Int, val x: Int, val y: Int)

    private suspend fun abarbeiten() {
        var abgemeldet = false
        try {
            while (true) {
                val (schluessel, w) = synchronized(laufend) {
                    val erster = warteschlange.entries.firstOrNull()?.let { it.key to it.value }
                    if (erster == null) {
                        // Im selben Schritt abmelden, damit kein neuer Wunsch zwischen Prüfung und Ende liegen bleibt
                        arbeiter--
                        abgemeldet = true
                    } else {
                        warteschlange.remove(erster.first)
                        laufend += erster.first
                    }
                    erster
                } ?: return
                try {
                    val bild = laden(w.quelle, w.z, w.x, w.y)
                    if (bild != null) speicher.put(schluessel, bild)
                    else synchronized(laufend) { fehlgeschlagen[schluessel] = System.currentTimeMillis() }
                } finally {
                    synchronized(laufend) { laufend -= schluessel }
                }
                onNeu()
            }
        } finally {
            if (!abgemeldet) synchronized(laufend) { arbeiter-- }
        }
    }

    private suspend fun laden(quelle: String, z: Int, x: Int, y: Int): ImageBitmap? {
        val datei = File(verzeichnis, "$quelle/$z/$x/$y.png")
        // 1. Festplatte (30 Tage)
        if (datei.exists() && System.currentTimeMillis() - datei.lastModified() < 30L * 24 * 3600 * 1000) {
            decodieren(datei.readBytes())?.let { return it }
        }
        // 2. Offline-Ausschnitt
        for (f in offline.filter { it.name.startsWith("${quelle}_") }) {
            val zip = synchronized(zips) { zips.getOrPut(f.path) { runCatching { ZipFile(f) }.getOrNull() } } ?: continue
            val eintrag = zip.getEntry("tiles/$z/$x/$y.png") ?: continue
            val bytes = runCatching { zip.getInputStream(eintrag).use { it.readBytes() } }.getOrNull() ?: continue
            decodieren(bytes)?.let { return it }
        }
        // 3. Instanz
        val api = client() ?: return null
        val bytes = runCatching { api.tile(quelle, z, x, y) }.getOrNull() ?: return null
        runCatching { datei.parentFile?.mkdirs(); datei.writeBytes(bytes) }
        return decodieren(bytes)
    }

    private fun decodieren(bytes: ByteArray): ImageBitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

    /** Schließt geöffnete ZIP-Dateien (beim Verlassen der Karte). */
    fun schliessen() = synchronized(zips) {
        zips.values.forEach { runCatching { it?.close() } }
        zips.clear()
    }

    private companion object {
        /** Gleichzeitig ladende Kacheln; die Anfragen an die Kartendienste begrenzt die Instanz selbst. */
        const val MAX_ARBEITER = 6
    }
}
