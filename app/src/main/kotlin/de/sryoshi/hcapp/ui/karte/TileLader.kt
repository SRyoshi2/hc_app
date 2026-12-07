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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.zip.ZipFile

/**
 * Lädt Kartenkacheln für die Kartenansicht. Reihenfolge: Arbeitsspeicher, Festplatte (Zwischenspeicher der App), Offline-Ausschnitte
 * (ZIP von der Instanz) und zuletzt die Instanz selbst (`xplorer/tiles/…`, die ihrerseits zwischenspeichert und die Nutzungsregeln der
 * Kartendienste einhält). Geladen wird im Hintergrund; [onNeu] meldet, wenn eine Kachel angekommen ist.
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
    private val sperre = Semaphore(4)
    private val zips = HashMap<String, ZipFile?>()

    /** Offline-Ausschnitte (ZIP); der Dateiname beginnt mit der Quelle (`opentopo_…`, `osm_…`). */
    @Volatile
    var offline: List<File> = emptyList()

    /** Die Kachel, wenn schon im Speicher; sonst `null` und der Ladevorgang startet. */
    fun holen(quelle: String, z: Int, x: Int, y: Int): ImageBitmap? {
        val schluessel = "$quelle/$z/$x/$y"
        speicher.get(schluessel)?.let { return it }
        synchronized(laufend) {
            if (schluessel in laufend) return null
            val fehler = fehlgeschlagen[schluessel]
            if (fehler != null && System.currentTimeMillis() - fehler < 60_000) return null
            laufend += schluessel
        }
        scope.launch(Dispatchers.IO) {
            try {
                sperre.withPermit {
                    val bild = laden(quelle, z, x, y)
                    if (bild != null) {
                        speicher.put(schluessel, bild)
                    } else {
                        synchronized(laufend) { fehlgeschlagen[schluessel] = System.currentTimeMillis() }
                    }
                }
            } finally {
                synchronized(laufend) { laufend -= schluessel }
            }
            onNeu()
        }
        return null
    }

    private suspend fun laden(quelle: String, z: Int, x: Int, y: Int): ImageBitmap? {
        val datei = File(verzeichnis, "$quelle/$z/$x/$y.png")
        // 1. Festplatte (30 Tage)
        if (datei.exists() && System.currentTimeMillis() - datei.lastModified() < 30L * 24 * 3600 * 1000) {
            decodieren(datei.readBytes())?.let { return it }
        }
        // 2. Offline-Ausschnitt
        for (f in offline.filter { it.name.startsWith("${quelle}_") }) {
            val zip = zips.getOrPut(f.path) { runCatching { ZipFile(f) }.getOrNull() } ?: continue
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
    fun schliessen() {
        zips.values.forEach { runCatching { it?.close() } }
        zips.clear()
    }
}
