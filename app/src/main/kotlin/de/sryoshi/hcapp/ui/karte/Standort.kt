package de.sryoshi.hcapp.ui.karte

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.sryoshi.hcapp.core.Fix

/**
 * Der eigene Standort auf einer Karte, solange sie zu sehen ist (ohne Dienst, ohne Aufzeichnung). [mitte] = die Karte folgt noch;
 * das endet, sobald der Standort genau genug ist oder der Nutzer die Karte selbst bewegt ([loslassen]).
 */
@Stable
class Standort internal constructor() {
    var fix by mutableStateOf<Fix?>(null)
        internal set
    var hinweis by mutableStateOf<String?>(null)
        internal set
    var mitte by mutableStateOf(false)
        internal set
    internal var an by mutableStateOf(false)
    internal var anfordern: () -> Unit = {}

    /** Bestimmt den Standort (fragt nach der Freigabe, wenn nötig) und holt ihn in die Kartenmitte. */
    fun zeigen() = anfordern()

    fun loslassen() { mitte = false }

    fun beenden() { mitte = false; an = false }
}

private fun darf(context: Context, recht: String) = ContextCompat.checkSelfPermission(context, recht) == PackageManager.PERMISSION_GRANTED

/** Standort für die Karte [zustand]. Bei [sofort] beginnt die Suche von selbst (neue Planung), sonst erst mit [Standort.zeigen]. */
@Composable
fun rememberStandort(zustand: KartenZustand, sofort: Boolean = false): Standort {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val s = remember { Standort() }

    val rechte = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) {
            s.hinweis = null; s.mitte = true; s.an = true
        } else {
            s.hinweis = "Ohne Standortfreigabe kann die Karte deine Position nicht zeigen. Du kannst sie in den Android-Einstellungen unter Apps > Family Manager > Berechtigungen erteilen."
        }
    }
    s.anfordern = {
        if (darf(context, Manifest.permission.ACCESS_FINE_LOCATION) || darf(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            s.hinweis = null; s.mitte = true; s.an = true
        } else {
            rechte.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    LaunchedEffect(sofort) { if (sofort && !s.an) s.zeigen() }

    LifecycleResumeEffect(s.an) {
        val ende = if (s.an) starten(context, s) else null
        onPauseOrDispose { ende?.invoke() }
    }

    LaunchedEffect(s.fix, s.mitte, zustand.groesse.width > 0) {
        val f = s.fix ?: return@LaunchedEffect
        if (!s.mitte || zustand.groesse.width == 0) return@LaunchedEffect
        zustand.fahreZu(f.lat, f.lon, if (zustand.zoom < 13.0) 15.0 else zustand.zoom, dichte)
        // Bis der Standort genau und frisch ist, rückt die Karte mit jeder Messung nach.
        if ((f.genauigkeitM ?: 999.0) <= 50.0 && System.currentTimeMillis() - f.zeitMs < 30_000) s.mitte = false
    }
    return s
}

/** Beginnt mit der zuletzt bekannten Position und lauscht dann auf GPS und Netz; liefert die Funktion zum Beenden. */
@SuppressLint("MissingPermission")
private fun starten(context: Context, s: Standort): () -> Unit {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    fun nehmen(l: Location) {
        val alt = s.fix
        val neu = Fix(
            l.latitude, l.longitude, if (l.hasAltitude()) l.altitude else null, if (l.hasAccuracy()) l.accuracy.toDouble() else null, l.time,
        )
        // Eine ungenauere Messung (Netz) ersetzt eine genaue (GPS) erst, wenn diese veraltet ist.
        val genauer = (neu.genauigkeitM ?: 999.0) <= (alt?.genauigkeitM ?: 999.0)
        if (alt == null || (neu.zeitMs >= alt.zeitMs && (genauer || neu.zeitMs - alt.zeitMs > 15_000))) { s.fix = neu; s.hinweis = null }
    }
    val hoerer = object : LocationListener {
        override fun onLocationChanged(location: Location) = nehmen(location)
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Wird von Android nicht mehr aufgerufen")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    val anbieter = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    anbieter.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }?.let(::nehmen)
    // Ein Anbieter kann fehlen, aus sein oder (nur ungefähre Freigabe) verweigert werden; dann bleibt der andere.
    val laufen = anbieter.count { a ->
        runCatching { lm.requestLocationUpdates(a, 2000L, 0f, hoerer, Looper.getMainLooper()); lm.isProviderEnabled(a) }.getOrDefault(false)
    }
    if (laufen == 0) s.hinweis = "Der Standort ist auf deinem Handy ausgeschaltet."
    return { runCatching { lm.removeUpdates(hoerer) } }
}
