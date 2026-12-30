package de.sryoshi.hcapp.navi

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.sryoshi.hcapp.MainActivity
import de.sryoshi.hcapp.R
import de.sryoshi.hcapp.core.Fix
import de.sryoshi.hcapp.core.Navigator
import de.sryoshi.hcapp.core.TrackAufzeichnung
import java.util.Locale

/**
 * Wander-Navi und Track-Aufzeichnung als Vordergrunddienst: läuft auch bei gesperrtem Bildschirm weiter, zeigt Restweg und
 * Warnungen in einer Benachrichtigung und meldet Abweichungen von der Route mit Vibration und Signalton.
 * Der Standort kommt vom GPS des Telefons (`LocationManager`, keine Google-Dienste nötig).
 */
class NaviDienst : Service(), LocationListener {
    private var navigator: Navigator? = null
    private var track = TrackAufzeichnung()
    private var aufzeichnen = false
    private var titel = ""
    private var laeuft = false
    private var ankunftGemeldet = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var letzteBenachrichtigung = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AKTION_STOPP -> { beenden(); return START_NOT_STICKY }
            AKTION_AUFZEICHNEN -> {
                aufzeichnen = intent.getBooleanExtra(EXTRA_AN, !aufzeichnen)
                anhalten(!aufzeichnen)
                return START_NOT_STICKY
            }
            AKTION_PAUSE -> {
                if (laeuft && aufzeichnen) anhalten(intent.getBooleanExtra(EXTRA_AN, !track.pausiert))
                return START_NOT_STICKY
            }
            else -> starten()
        }
        return START_NOT_STICKY
    }

    /** Pause der Aufzeichnung an oder aus; der Standort und die Navigation laufen weiter, nur ohne Warnungen. */
    private fun anhalten(pause: Boolean) {
        if (pause) {
            if (track.pausieren(NaviStatus.zustand.value.fix)) NaviSpeicher.anhaengen(this, track.punkte.last())
        } else {
            track.fortsetzen()
        }
        NaviStatus.aendere { mitTrack(it) }
        letzteBenachrichtigung = 0L
        val z = NaviStatus.zustand.value.zustand
        benachrichtigung(z?.let { kurzText(it) })
        // Warnungen aus der Pause sind verstummt; wer beim Weitergehen noch abseits ist, soll es wissen
        if (!pause && z != null && z.abweichung) abseitsMelden(z)
    }

    private fun mitTrack(s: NaviSnapshot) = s.copy(
        aufzeichnen = aufzeichnen, pausiert = aufzeichnen && track.pausiert, track = track.punkte.toList(), distanzM = track.distanzM,
        aufstiegM = track.aufstiegM, abstiegM = track.abstiegM, dauerMs = track.dauerMs, bewegungMs = track.bewegungMs,
    )

    private fun abseitsMelden(z: de.sryoshi.hcapp.core.NavZustand) =
        alarm("Abseits der Route", "Du bist ${meter(z.abstandZurRouteM)} von der Route entfernt.", longArrayOf(0, 400, 150, 400, 150, 400))

    private fun starten() {
        if (laeuft) return
        val auftrag = NaviStatus.auftrag
        if (auftrag == null) { stopSelf(); return }
        kanaeleAnlegen()
        titel = auftrag.titel
        aufzeichnen = auftrag.aufzeichnen
        navigator = auftrag.route?.let { Navigator(it, auftrag.planMinuten) }
        track = TrackAufzeichnung()
        ankunftGemeldet = false
        NaviSpeicher.loeschen(this)

        val n = baueBenachrichtigung("Suche GPS-Signal …")
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID_LAUFEND, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID_LAUFEND, n)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hcapp:navi").apply { acquire(12 * 60 * 60 * 1000L) }

        val ok = standortStarten()
        laeuft = ok
        NaviStatus.setze(NaviSnapshot(laeuft = ok, aufzeichnen = aufzeichnen, titel = titel, hinweis = if (ok) "Suche GPS-Signal …" else "Kein Standortzugriff."))
        if (!ok) beenden()
    }

    @SuppressLint("MissingPermission")
    private fun standortStarten(): Boolean {
        val fein = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fein) return false
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper())
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false // kein GPS-Empfänger
        }
    }

    override fun onLocationChanged(location: Location) {
        val fix = Fix(
            lat = location.latitude, lon = location.longitude,
            ele = if (location.hasAltitude()) location.altitude else null,
            genauigkeitM = if (location.hasAccuracy()) location.accuracy.toDouble() else null,
            zeitMs = location.time,
        )
        val z = navigator?.aktualisieren(fix)
        if (aufzeichnen && track.aufnehmen(fix)) NaviSpeicher.anhaengen(this, track.punkte.last())
        val kurs = if (location.hasBearing() && location.hasSpeed() && location.speed > 0.5f) location.bearing else null
        NaviStatus.aendere {
            mitTrack(it).copy(
                laeuft = true, titel = titel, fix = fix, kurs = kurs ?: it.kurs,
                tempoMs = if (location.hasSpeed()) location.speed else null, zustand = z ?: it.zustand, hinweis = null,
            )
        }
        if (!(aufzeichnen && track.pausiert)) z?.let { hinweiseGeben(it) }
        benachrichtigung(z?.let { kurzText(it) })
    }

    private fun hinweiseGeben(z: de.sryoshi.hcapp.core.NavZustand) {
        if (z.abweichungGewechselt && z.abweichung) {
            abseitsMelden(z)
        } else if (z.abweichungGewechselt && !z.abweichung) {
            vibrieren(longArrayOf(0, 120))
        }
        z.neuErreicht.forEach { w ->
            alarm("Wegpunkt erreicht", w.name.ifBlank { "Wegpunkt" }, longArrayOf(0, 200, 100, 200))
        }
        if (z.amZiel && !ankunftGemeldet) {
            ankunftGemeldet = true
            alarm("Ziel erreicht", titel, longArrayOf(0, 500, 200, 500))
        }
    }

    private fun kurzText(z: de.sryoshi.hcapp.core.NavZustand): String {
        if (z.abweichung) return "Abseits der Route: ${meter(z.abstandZurRouteM)}"
        val rest = "Rest ${km(z.restM)}" + (z.restAufstiegM?.let { " · +${it.toInt()} m" } ?: "")
        return rest + (z.restMinuten?.let { " · ca. ${dauer(it)}" } ?: "")
    }

    private fun benachrichtigung(text: String?) {
        // Höchstens alle 3 Sekunden aktualisieren (kein Flackern, spart Strom).
        val jetzt = System.currentTimeMillis()
        if (jetzt - letzteBenachrichtigung < 3000 && text != null) return
        letzteBenachrichtigung = jetzt
        val s = NaviStatus.zustand.value
        val zeile = text ?: s.hinweis ?: ""
        val rec = if (aufzeichnen) " · Aufzeichnung ${km(track.distanzM)}" + (if (track.pausiert) " (Pause)" else "") else ""
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID_LAUFEND, baueBenachrichtigung(zeile + rec))
    }

    private fun baueBenachrichtigung(text: String): Notification {
        val oeffnen = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stopp = PendingIntent.getService(this, 1, Intent(this, NaviDienst::class.java).setAction(AKTION_STOPP), PendingIntent.FLAG_IMMUTABLE)
        // Der Knopf trägt den gewünschten Zustand, damit doppeltes Tippen nichts umkehrt
        val pause = PendingIntent.getService(
            this, 2, Intent(this, NaviDienst::class.java).setAction(AKTION_PAUSE).putExtra(EXTRA_AN, !track.pausiert),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, KANAL_LAUFEND)
            .setSmallIcon(R.drawable.ic_navi).setContentTitle(if (titel.isBlank()) "Wander-Navi" else "Wander-Navi: $titel")
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(oeffnen)
            .apply { if (aufzeichnen) addAction(0, if (track.pausiert) "Weiter" else "Pause", pause) }
            .addAction(0, "Beenden", stopp).build()
    }

    private fun alarm(titelText: String, text: String, muster: LongArray) {
        vibrieren(muster)
        val n = NotificationCompat.Builder(this, KANAL_ALARM).setSmallIcon(R.drawable.ic_navi).setContentTitle(titelText).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_ALARM).build()
        runCatching { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID_ALARM, n) }
    }

    @Suppress("DEPRECATION")
    private fun vibrieren(muster: LongArray) {
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(muster, -1))
    }

    private fun kanaeleAnlegen() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL_LAUFEND, "Wander-Navi (läuft)", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(KANAL_ALARM, "Wander-Navi: Hinweise", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Abweichung von der Route, Wegpunkt und Ziel erreicht"
            enableVibration(true)
        })
    }

    private fun beenden() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        runCatching { lm.removeUpdates(this) }
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        laeuft = false
        // Der letzte Stand (Track) bleibt für die Oberfläche erhalten; nur „läuft“ endet.
        NaviStatus.aendere { it.copy(laeuft = false, aufzeichnen = false, pausiert = false, hinweis = null) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this) }
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }

    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) NaviStatus.aendere { it.copy(hinweis = "GPS ist ausgeschaltet.") }
    }

    @Deprecated("Wird von Android nicht mehr aufgerufen")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    companion object {
        private const val AKTION_STOPP = "de.sryoshi.hcapp.navi.STOPP"
        private const val AKTION_AUFZEICHNEN = "de.sryoshi.hcapp.navi.AUFZEICHNEN"
        private const val AKTION_PAUSE = "de.sryoshi.hcapp.navi.PAUSE"
        private const val EXTRA_AN = "an"
        private const val KANAL_LAUFEND = "navi_laufend"
        private const val KANAL_ALARM = "navi_alarm"
        private const val ID_LAUFEND = 4711
        private const val ID_ALARM = 4712

        /** Startet Navigation und/oder Aufzeichnung. Der Standortzugriff muss vorher erteilt sein. */
        fun starten(context: Context, auftrag: NaviAuftrag) {
            NaviStatus.auftrag = auftrag
            ContextCompat.startForegroundService(context, Intent(context, NaviDienst::class.java))
        }

        fun stoppen(context: Context) {
            context.startService(Intent(context, NaviDienst::class.java).setAction(AKTION_STOPP))
        }

        fun aufzeichnen(context: Context, an: Boolean) {
            context.startService(Intent(context, NaviDienst::class.java).setAction(AKTION_AUFZEICHNEN).putExtra(EXTRA_AN, an))
        }

        /** Hält die laufende Aufzeichnung an oder setzt sie fort. */
        fun pausieren(context: Context, an: Boolean) {
            context.startService(Intent(context, NaviDienst::class.java).setAction(AKTION_PAUSE).putExtra(EXTRA_AN, an))
        }

        fun km(m: Double): String = if (m >= 1000) String.format(Locale.GERMANY, "%.1f km", m / 1000) else "${m.toInt()} m"
        fun meter(m: Double): String = if (m >= 1000) km(m) else "${m.toInt()} m"
        fun dauer(minuten: Double): String {
            val m = minuten.toInt().coerceAtLeast(0)
            return if (m >= 60) "${m / 60}:${"%02d".format(m % 60)} h" else "$m min"
        }
    }
}
