package de.sryoshi.hcapp.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.healthconnect.HcEinstellungen
import de.sryoshi.hcapp.healthconnect.HcEinstellungen.Art
import de.sryoshi.hcapp.healthconnect.HcRechte
import de.sryoshi.hcapp.ui.theme.Hc
import java.text.DateFormat
import java.util.Date

/**
 * Austausch mit Health Connect (Android): Fitbit, Pixel Watch, Garmin, Samsung Health und andere Apps schreiben dort ihre Daten hin.
 * Alles ist zunächst aus. Je Datenart wählt der Nutzer, ob importiert (nach HomeCenter), exportiert (nach Health Connect) oder beides
 * wird; Android fragt die Rechte einzeln ab, und der Nutzer kann sie in den Health-Connect-Einstellungen jederzeit entziehen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthConnectScreen(vm: AppViewModel, s: Screen.HealthConnect) {
    val context = LocalContext.current
    val einstellungen = remember { HcEinstellungen(context, s.instance.id) }
    val status = remember { HealthConnectClient.getSdkStatus(context) }
    val verfuegbar = status == HealthConnectClient.SDK_AVAILABLE

    // Die Schalter kommen aus den Einstellungen; ihr Stand wird hier gespiegelt, damit die Oberfläche sofort reagiert.
    val importiert = remember { mutableStateOf(Art.entries.associateWith { einstellungen.importieren(it) }) }
    val exportiert = remember { mutableStateOf(Art.entries.associateWith { einstellungen.exportieren(it) }) }
    var tage by remember { mutableStateOf(einstellungen.tage) }
    var gewaehrt by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pruefen by remember { mutableStateOf(0) }
    // Der Tag für „Nur diesen Tag abgleichen“ (Vorgabe heute)
    var einTag by remember { mutableStateOf<String?>(java.time.LocalDate.now().toString()) }

    LaunchedEffect(verfuegbar, pruefen) {
        if (verfuegbar) gewaehrt = HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
    }
    val rechte = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { pruefen++ }

    val benoetigt = HcRechte.benoetigt(einstellungen).also { _ -> importiert.value; exportiert.value }
    val rechteFehlen = !gewaehrt.containsAll(benoetigt)
    val bericht = vm.hcBericht ?: einstellungen.letzterBericht.takeIf { it.isNotBlank() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ErrorText(vm) }
        item {
            HcKarte(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Health Connect", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Fitbit, Pixel Watch, Garmin, Samsung Health und andere Apps legen ihre Daten in Health Connect ab. Hier wählst du, " +
                            "was zwischen HomeCenter und Health Connect ausgetauscht wird. Die Daten bleiben auf deinem Handy und gehen nur " +
                            "an deine HomeCenter-Instanz; ein Google-Server ist nicht beteiligt.",
                        style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                    )
                    Text(
                        "Damit Fitbit-Daten ankommen, muss die Fitbit-App ihre Daten in Health Connect schreiben (in den Einstellungen der " +
                            "Fitbit-App bzw. unter Health Connect > App-Berechtigungen). Welche Datenarten sie liefert, hängt von ihrer Version ab.",
                        style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                    )
                }
            }
        }
        if (!verfuegbar) {
            item {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) "Health Connect muss installiert oder aktualisiert werden."
                            else "Health Connect gibt es auf diesem Gerät nicht.",
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
                            OutlinedButton(onClick = {
                                val ziel = Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding")
                                try { context.startActivity(Intent(Intent.ACTION_VIEW, ziel).setPackage("com.android.vending")) } catch (_: ActivityNotFoundException) { }
                            }) { Text("Im Play Store öffnen") }
                        }
                    }
                }
            }
            return@LazyColumn
        }

        Art.entries.forEach { art ->
            item(key = art.schluessel) {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(art.titel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            when (art) {
                                Art.GEWICHT -> "Gewicht und Körperfett. Viszeralfett, subkutanes Fett und Muskelmasse gibt es in Health Connect nicht."
                                Art.TRAINING -> "Trainingseinheiten mit Sportart, Beginn, Dauer und (falls erlaubt) Strecke."
                                Art.ERNAEHRUNG -> "Mahlzeiten mit Kalorien, Eiweiß, Fett und Kohlenhydraten. HomeCenter kennt keine Uhrzeit; geschrieben wird 12:00 Uhr."
                            },
                            style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                        )
                        SchalterZeile("Aus Health Connect übernehmen", importiert.value[art] == true) {
                            einstellungen.setImport(art, it)
                            importiert.value = importiert.value + (art to it)
                        }
                        SchalterZeile("Nach Health Connect schreiben", exportiert.value[art] == true) {
                            einstellungen.setExport(art, it)
                            exportiert.value = exportiert.value + (art to it)
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Zeitraum je Abgleich", style = MaterialTheme.typography.labelLarge, color = Hc.farben.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "7 Tage", 30 to "30 Tage", 90 to "90 Tage").forEach { (n, name) ->
                        FilterChip(tage == n, { tage = n; einstellungen.tage = n }, label = { Text(name) })
                    }
                }
                Text(
                    "Übernommen wird nur, was in HomeCenter noch fehlt; vorhandene Einträge werden nie überschrieben. Einträge, die diese App selbst " +
                        "nach Health Connect geschrieben hat, werden nicht zurückgelesen. In HomeCenter gelöschte Einträge bleiben in Health Connect stehen.",
                    style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (einstellungen.irgendetwasAktiv && rechteFehlen) {
                    Button(onClick = { rechte.launch(benoetigt) }, modifier = Modifier.fillMaxWidth()) { Text("Rechte in Health Connect erteilen") }
                }
                Button(
                    onClick = { vm.hcAbgleichen(s) },
                    enabled = !vm.busy && einstellungen.irgendetwasAktiv && !rechteFehlen, modifier = Modifier.fillMaxWidth(),
                ) { Text("Jetzt abgleichen") }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nur ein Tag", style = MaterialTheme.typography.labelLarge, color = Hc.farben.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val heute = java.time.LocalDate.now().toString()
                        val gestern = java.time.LocalDate.now().minusDays(1).toString()
                        FilterChip(einTag == heute, { einTag = heute }, label = { Text("Heute") })
                        FilterChip(einTag == gestern, { einTag = gestern }, label = { Text("Gestern") })
                    }
                    DatumFeld("Tag", einTag, { if (it != null) einTag = it }, Modifier.fillMaxWidth())
                    Button(
                        onClick = { einTag?.let { vm.hcAbgleichen(s, java.time.LocalDate.parse(it)) } },
                        enabled = !vm.busy && einTag != null && einstellungen.irgendetwasAktiv && !rechteFehlen, modifier = Modifier.fillMaxWidth(),
                    ) { Text("Nur diesen Tag abgleichen") }
                }
                OutlinedButton(
                    onClick = { try { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) } catch (_: ActivityNotFoundException) { } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Health Connect öffnen (Rechte und Daten verwalten)") }
            }
        }

        if (bericht != null) {
            item {
                HcKarte(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Letzter Abgleich", style = MaterialTheme.typography.titleSmall)
                        einstellungen.letzterAbgleich.takeIf { it > 0 }?.let {
                            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)), style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted)
                        }
                        Text(bericht, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SchalterZeile(text: String, an: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(an, onChange)
    }
}
