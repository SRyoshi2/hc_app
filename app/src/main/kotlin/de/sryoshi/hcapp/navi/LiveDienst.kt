package de.sryoshi.hcapp.navi

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import de.sryoshi.hcapp.MainActivity
import de.sryoshi.hcapp.R
import de.sryoshi.hcapp.core.ApiClient
import de.sryoshi.hcapp.core.ApiException
import de.sryoshi.hcapp.data.InstanceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Live-Standort einer Reise als Vordergrunddienst: meldet die Position etwa alle 45 Sekunden an die Reise, auch bei gesperrtem
 * Bildschirm. Endet beim Beenden in der Benachrichtigung, nach Ablauf der gewählten Dauer oder wenn der Server das Teilen beendet hat.
 * Beim Beenden durch den Nutzer wird auch die gespeicherte Position auf dem Server gelöscht.
 */
class LiveDienst : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: ApiClient? = null
    private var reiseKey = ""
    private var titel = ""
    private var endeMs = 0L
    private var letzte = 0L
    private var laeuft = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == AKTION_STOPP) { beenden(serverBeenden = true); return START_NOT_STICKY }
        if (laeuft) return START_NOT_STICKY
        val store = InstanceStore(this)
        val id = intent?.getStringExtra(EXTRA_INSTANZ)
        val instanz = store.alle().firstOrNull { it.id == id }
        reiseKey = intent?.getStringExtra(EXTRA_REISE).orEmpty()
        titel = intent?.getStringExtra(EXTRA_TITEL).orEmpty()
        endeMs = intent?.getLongExtra(EXTRA_ENDE, 0L) ?: 0L
        if (instanz == null || reiseKey.isBlank()) { stopSelf(); return START_NOT_STICKY }
        client = ApiClient(instanz.url, { store.token(instanz.id) })

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Live-Standort", NotificationManager.IMPORTANCE_LOW))
        val n = benachrichtigung()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, n)
        laeuft = standortStarten()
        if (!laeuft) { beenden(serverBeenden = false); return START_NOT_STICKY }
        if (endeMs > 0) scope.launch {
            val rest = endeMs - System.currentTimeMillis()
            if (rest > 0) delay(rest)
            beenden(serverBeenden = false)
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun standortStarten(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var ok = false
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (lm.isProviderEnabled(p)) { lm.requestLocationUpdates(p, 30_000L, 10f, this, Looper.getMainLooper()); ok = true }
            } catch (_: SecurityException) { } catch (_: IllegalArgumentException) { }
        }
        return ok
    }

    override fun onLocationChanged(location: Location) {
        val jetzt = System.currentTimeMillis()
        if (jetzt - letzte < 45_000L) return
        letzte = jetzt
        val c = client ?: return
        scope.launch {
            try {
                c.reportLive(reiseKey, location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy.toDouble() else null)
            } catch (e: ApiException) {
                if (e.code == "sharing_off" || e.httpStatus == 401 || e.httpStatus == 404) beenden(serverBeenden = false)
            } catch (_: Exception) { /* kurzer Netzausfall: nächste Meldung versuchen */ }
        }
    }

    private fun beenden(serverBeenden: Boolean) {
        laeuft = false
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        runCatching { lm.removeUpdates(this) }
        val c = client
        val key = reiseKey
        if (serverBeenden && c != null) {
            // Die gespeicherte Position löschen, bevor der Dienst endet
            CoroutineScope(Dispatchers.IO).launch { runCatching { c.stopLive(key) } }
        }
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this) }
        scope.cancel()
        super.onDestroy()
    }

    private fun benachrichtigung(): Notification {
        val oeffnen = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stopp = PendingIntent.getService(this, 2, Intent(this, LiveDienst::class.java).setAction(AKTION_STOPP), PendingIntent.FLAG_IMMUTABLE)
        val text = "Deine Position wird mit den Mitreisenden geteilt" + if (endeMs > 0) " (bis ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(endeMs))})." else "."
        return NotificationCompat.Builder(this, KANAL)
            .setSmallIcon(R.drawable.ic_navi).setContentTitle(if (titel.isBlank()) "Live-Standort" else "Live-Standort: $titel")
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(oeffnen).addAction(0, "Teilen beenden", stopp).build()
    }

    companion object {
        private const val KANAL = "live_standort"
        private const val ID = 4711
        private const val AKTION_STOPP = "de.sryoshi.hcapp.live.STOPP"
        private const val EXTRA_INSTANZ = "instanz"
        private const val EXTRA_REISE = "reise"
        private const val EXTRA_TITEL = "titel"
        private const val EXTRA_ENDE = "ende"

        /** Startet den Dienst; [endeMs] ist das Ende des Teilens (0 = unbekannt). */
        fun starten(context: Context, instanzId: String, reiseKey: String, titel: String, endeMs: Long) {
            val i = Intent(context, LiveDienst::class.java).putExtra(EXTRA_INSTANZ, instanzId).putExtra(EXTRA_REISE, reiseKey)
                .putExtra(EXTRA_TITEL, titel).putExtra(EXTRA_ENDE, endeMs)
            androidx.core.content.ContextCompat.startForegroundService(context, i)
        }

        fun stoppen(context: Context) {
            context.stopService(Intent(context, LiveDienst::class.java))
        }
    }
}
