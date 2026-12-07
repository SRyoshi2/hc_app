package de.sryoshi.hcapp.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen

private fun standortErlaubt(context: android.content.Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Startet den Hintergrunddienst [de.sryoshi.hcapp.navi.LiveDienst], solange das Teilen läuft (und fragt dafür die Rechte ab);
 * beendet ihn, wenn das Teilen aus ist. Der Dienst läuft weiter, wenn der Dialog geschlossen oder die App verlassen wird.
 */
@Composable
internal fun LivePositionsMelder(vm: AppViewModel, s: Screen.XplorerReise, aktiv: Boolean) {
    val context = LocalContext.current
    var erlaubt by remember { mutableStateOf(standortErlaubt(context)) }
    val anfordern = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { erlaubt = standortErlaubt(context) }
    val ende = vm.rz.live?.expiresAt?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L
    LaunchedEffect(aktiv, erlaubt) {
        if (!aktiv) {
            de.sryoshi.hcapp.navi.LiveDienst.stoppen(context)
        } else if (!erlaubt) {
            val rechte = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (android.os.Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            anfordern.launch(rechte.toTypedArray())
        } else {
            de.sryoshi.hcapp.navi.LiveDienst.starten(context, s.instance.id, s.key, s.title, ende)
        }
    }
}
