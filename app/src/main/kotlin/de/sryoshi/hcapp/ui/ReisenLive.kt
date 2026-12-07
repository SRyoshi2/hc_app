package de.sryoshi.hcapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.meldeLive
import kotlinx.coroutines.launch

private fun standortErlaubt(context: android.content.Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Meldet die eigene Position (höchstens alle 45 Sekunden) an die Reise, solange [aktiv] ist und die App im Vordergrund läuft. */
@Composable
internal fun LivePositionsMelder(vm: AppViewModel, s: Screen.XplorerReise, aktiv: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var erlaubt by remember { mutableStateOf(standortErlaubt(context)) }
    val anfordern = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { erlaubt = standortErlaubt(context) }
    LaunchedEffect(aktiv) {
        if (aktiv && !erlaubt) anfordern.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    DisposableEffect(aktiv, erlaubt) {
        if (!aktiv || !erlaubt) return@DisposableEffect onDispose { }
        val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
        var letzte = 0L
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val jetzt = System.currentTimeMillis()
                if (jetzt - letzte < 45_000L) return
                letzte = jetzt
                scope.launch { vm.meldeLive(s, location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy.toDouble() else null) }
            }
        }
        val anbieter = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        try {
            anbieter.forEach { lm.requestLocationUpdates(it, 30_000L, 10f, listener, Looper.getMainLooper()) }
        } catch (_: SecurityException) { }
        onDispose { lm.removeUpdates(listener) }
    }
}
