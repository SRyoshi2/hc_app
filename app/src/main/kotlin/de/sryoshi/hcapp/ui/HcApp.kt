package de.sryoshi.hcapp.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.sryoshi.hcapp.R
import de.sryoshi.hcapp.AppViewModel
import de.sryoshi.hcapp.Screen
import de.sryoshi.hcapp.core.AppKey
import de.sryoshi.hcapp.core.ShoppingItem
import de.sryoshi.hcapp.core.ShoppingList
import de.sryoshi.hcapp.data.Instance
import de.sryoshi.hcapp.ui.theme.Hc
import de.sryoshi.hcapp.ui.theme.kategorieFarbe
import de.sryoshi.hcapp.ui.theme.kopf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HcApp(vm: AppViewModel) {
    val s = vm.screen
    val titel = when (s) {
        Screen.Instances -> "Instanzen"
        Screen.AddInstance -> "Instanz hinzufügen"
        is Screen.Login -> s.meta.productName
        is Screen.Home -> s.instance.anzeigename
        is Screen.Lists -> "Einkaufslisten"
        is Screen.Items -> s.title
        is Screen.Recipes -> "Rezeptverwaltung"
        is Screen.Recipe -> s.title
        is Screen.RecipeShopping -> "In die Einkaufsliste"
        is Screen.RecipeEdit -> if (s.key == null) "Neues Rezept" else "Rezept bearbeiten"
        is Screen.OweMeUebersicht -> "OweMe"
        is Screen.OweMeKonto -> s.title
        is Screen.OweMeRatenplan -> "Rückzahlungsplan"
        is Screen.Health -> "Health"
        is Screen.HealthDay -> "Kalorientracker"
        is Screen.HealthMonth -> "Monatsübersicht"
        is Screen.HealthWeight -> "Gewicht"
        is Screen.HealthMetrics -> "Messwerte"
        is Screen.HealthTemplates -> "Mahlzeitvorlagen"
        is Screen.HealthChecks -> "Arztbesuche"
        is Screen.HealthCheckDetail -> s.title
        is Screen.HealthVaccinations -> "Impfbuch"
        is Screen.HealthLabs -> "Laborwerte"
        is Screen.HealthLabTrend -> s.name
        is Screen.HealthTraining -> "Training"
        is Screen.HealthTrainingTemplates -> "Trainingsvorlagen"
        is Screen.HealthTrainingGoals -> "Trainingsziele"
        is Screen.HealthTraffic -> "Ernährungsampel"
        is Screen.RecipeOffers -> "Rezept-Angebote"
        is Screen.Notifications -> "Meldungen"
        is Screen.Downloads -> "Download Center"
        is Screen.DownloadDetail -> s.title
        is Screen.Tasks -> "Aufgaben"
        is Screen.HealthConnect -> "Health Connect"
        is Screen.XplorerTouren -> "Xplorer"
        is Screen.XplorerTour -> s.title
        is Screen.XplorerReisen -> "Xplorer · Reisen"
        is Screen.XplorerReise -> s.title
        is Screen.XplorerZiele -> "Xplorer · Reiseziele"
        is Screen.XplorerNavi -> "Wander-Navi"
    }
    val welt = s.welt()
    val (kopfFarbe, kopfText) = Hc.farben.kopf(welt)
    val zurueck = s !is Screen.Instances && !(s is Screen.AddInstance && vm.instances.isEmpty())

    val hinweise = remember { SnackbarHostState() }
    LaunchedEffect(vm.info) {
        vm.info?.let { hinweise.showSnackbar(it); vm.clearInfo() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hinweise) },
        topBar = {
            TopAppBar(
                title = { Text(titel, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (zurueck) {
                        IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                    }
                },
                actions = {
                    if (s is Screen.Home) {
                        IconButton(onClick = { vm.show(Screen.Notifications(s.instance, s.me)) }) {
                            BadgedBox(badge = { if (vm.ungelesen > 0) Badge { Text(vm.ungelesen.toString()) } }) {
                                Icon(Icons.Default.Notifications, "Meldungen")
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = kopfFarbe, titleContentColor = kopfText,
                    navigationIconContentColor = kopfText, actionIconContentColor = kopfText,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        vm.teilen?.let { TeilenDialog(vm, it) }
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (s) {
                Screen.Instances -> InstancesScreen(vm)
                Screen.AddInstance -> AddInstanceScreen(vm)
                is Screen.Login -> LoginScreen(vm, s)
                is Screen.Home -> HomeScreen(vm, s)
                is Screen.Lists -> ListsScreen(vm, s)
                is Screen.Items -> ItemsScreen(vm, s)
                is Screen.Recipes -> RecipesScreen(vm, s)
                is Screen.Recipe -> RecipeScreen(vm, s)
                is Screen.RecipeShopping -> RecipeShoppingScreen(vm, s)
                is Screen.RecipeEdit -> RecipeEditScreen(vm, s)
                is Screen.OweMeUebersicht -> OweMeUebersichtScreen(vm, s)
                is Screen.OweMeKonto -> OweMeKontoScreen(vm, s)
                is Screen.OweMeRatenplan -> OweMeRatenplanScreen(vm, s)
                is Screen.Health -> HealthScreen(vm, s)
                is Screen.HealthDay -> HealthDayScreen(vm, s)
                is Screen.HealthMonth -> HealthMonthScreen(vm, s)
                is Screen.HealthWeight -> HealthWeightScreen(vm, s)
                is Screen.HealthMetrics -> HealthMetricsScreen(vm, s)
                is Screen.HealthTemplates -> HealthTemplatesScreen(vm, s)
                is Screen.HealthChecks -> HealthChecksScreen(vm, s)
                is Screen.HealthCheckDetail -> HealthCheckScreen(vm, s)
                is Screen.HealthVaccinations -> HealthVaccinationsScreen(vm, s)
                is Screen.HealthLabs -> HealthLabsScreen(vm, s)
                is Screen.HealthLabTrend -> HealthLabTrendScreen(vm, s)
                is Screen.HealthTraining -> HealthTrainingScreen(vm, s)
                is Screen.HealthTrainingTemplates -> HealthTrainingTemplatesScreen(vm, s)
                is Screen.HealthTrainingGoals -> HealthTrainingGoalsScreen(vm, s)
                is Screen.HealthTraffic -> HealthTrafficScreen(vm, s)
                is Screen.RecipeOffers -> RecipeOffersScreen(vm, s)
                is Screen.Notifications -> NotificationsScreen(vm, s)
                is Screen.Downloads -> DownloadsScreen(vm, s)
                is Screen.DownloadDetail -> DownloadDetailScreen(vm, s)
                is Screen.Tasks -> TasksScreen(vm, s)
                is Screen.HealthConnect -> HealthConnectScreen(vm, s)
                is Screen.XplorerTouren -> XplorerTourenScreen(vm, s)
                is Screen.XplorerTour -> XplorerTourScreen(vm, s)
                is Screen.XplorerReisen -> XplorerReisenScreen(vm, s)
                is Screen.XplorerReise -> XplorerReiseScreen(vm, s)
                is Screen.XplorerZiele -> XplorerZieleScreen(vm, s)
                is Screen.XplorerNavi -> XplorerNaviScreen(vm, s)
            }
            if (vm.busy) CircularProgressIndicator(Modifier.align(Alignment.TopCenter).padding(8.dp))
        }
    }
}

/** Karte wie im neuen Design: Kartenfläche, 26 dp rund, weicher Schatten statt Rand (im Dunkeln eine feine Linie); [rand] setzt z. B. die Koralle bei Überfälligem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HcKarte(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, rand: BorderStroke? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val farben = CardDefaults.cardColors(containerColor = Hc.farben.card)
    val umrandung = rand ?: if (Hc.farben.dunkel) BorderStroke(1.dp, Hc.farben.line) else null
    val form = RoundedCornerShape(26.dp)
    val schatten = CardDefaults.cardElevation(defaultElevation = 2.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = form, colors = farben, elevation = schatten, border = umrandung, content = content)
    } else {
        Card(modifier = modifier, shape = form, colors = farben, elevation = schatten, border = umrandung, content = content)
    }
}

@Composable
internal fun ErrorText(vm: AppViewModel) {
    vm.error?.let {
        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
    }
}

@Composable
private fun InstancesScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        ErrorText(vm)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(vm.instances, key = { it.id }) { i -> InstanceCard(vm, i) }
        }
        Button(onClick = { vm.show(Screen.AddInstance) }, modifier = Modifier.fillMaxWidth()) {
            Text("Instanz hinzufügen")
        }
    }
}

@Composable
private fun InstanceCard(vm: AppViewModel, i: Instance) {
    var entfernen by remember { mutableStateOf(false) }
    var umbenennen by remember { mutableStateOf(false) }
    val angemeldet = i.id in vm.angemeldet
    HcKarte(Modifier.fillMaxWidth(), onClick = { vm.open(i) }) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Text(i.anzeigename, style = MaterialTheme.typography.titleMedium)
            Text(
                if (i.alias.isNotBlank() && i.alias != i.name) "${i.name} · ${i.url}" else i.url,
                style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
            )
            Text(
                if (angemeldet) "Angemeldet als ${i.displayName}" else "Abgemeldet – zum Anmelden antippen",
                style = MaterialTheme.typography.bodySmall, color = if (angemeldet) Hc.farben.muted else MaterialTheme.colorScheme.primary,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (angemeldet) TextButton(onClick = { vm.signOut(i) }) { Text("Abmelden") }
                TextButton(onClick = { umbenennen = true }) { Text("Bearbeiten") }
                TextButton(onClick = { entfernen = true }) { Text("Entfernen") }
            }
        }
    }
    if (umbenennen) {
        var alias by remember { mutableStateOf(i.alias) }
        AlertDialog(
            onDismissRequest = { umbenennen = false },
            title = { Text("Instanz bearbeiten") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        alias, { alias = it.take(40) }, label = { Text("Name der Instanz (optional)") }, singleLine = true,
                        placeholder = { Text(i.name) }, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Der Name erscheint nur in dieser App, damit du mehrere Instanzen unterscheiden kannst. Leer lassen zeigt „${i.name}“.",
                        style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { umbenennen = false; vm.renameInstance(i, alias) }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { umbenennen = false }) { Text("Abbrechen") } },
        )
    }
    if (entfernen) {
        AlertDialog(
            onDismissRequest = { entfernen = false },
            title = { Text("Instanz entfernen?") },
            text = { Text("Die Instanz verschwindet aus der Liste, die Anmeldung dieses Geräts wird auf der Instanz widerrufen. Zum erneuten Verwenden musst du die Adresse neu eingeben. Die Daten auf der Instanz bleiben unberührt.") },
            confirmButton = { TextButton(onClick = { entfernen = false; vm.removeInstance(i) }) { Text("Entfernen") } },
            dismissButton = { TextButton(onClick = { entfernen = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun AddInstanceScreen(vm: AppViewModel) {
    var adresse by rememberSaveable { mutableStateOf("") }
    var alias by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Adresse deiner HomeCenter-Instanz, z. B. homecenter.example.de oder http://192.168.1.20:8000 im lokalen Netz.")
        OutlinedTextField(
            value = adresse, onValueChange = { adresse = it; vm.clearError() },
            label = { Text("Adresse") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(
            value = alias, onValueChange = { alias = it.take(40) },
            label = { Text("Name der Instanz (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("Nur für die Übersicht in der App. Leer: Family Manager bzw. Office Manager.") },
        )
        ErrorText(vm)
        Button(onClick = { vm.connect(adresse, alias) }, enabled = !vm.busy && adresse.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Verbinden")
        }
    }
}

@Composable
private fun LoginScreen(vm: AppViewModel, s: Screen.Login) {
    var benutzer by rememberSaveable { mutableStateOf(s.username) }
    var passwort by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            (s.existing?.alias?.takeIf { it.isNotBlank() } ?: s.alias).let { if (it.isBlank()) s.meta.productName else "$it (${s.meta.productName})" } + " · ${s.url}",
            style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
        )
        OutlinedTextField(
            value = benutzer, onValueChange = { benutzer = it; vm.clearError() },
            label = { Text("Benutzername") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = passwort, onValueChange = { passwort = it; vm.clearError() },
            label = { Text("Passwort") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        ErrorText(vm)
        Button(
            onClick = { vm.login(s, benutzer, passwort) },
            enabled = !vm.busy && benutzer.isNotBlank() && passwort.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Anmelden") }
    }
}

/** Eine App im App-Center: Name je Betriebsmodus, Bereich, Symbol und ob die App schon umgesetzt ist. */
private class AppEintrag(
    val schluessel: String,
    val titel: String,
    val titelOffice: String,
    val bereich: String,
    @DrawableRes val symbol: Int,
    val umgesetzt: Boolean,
    val oeffnen: ((Screen.Home) -> Screen)? = null,
)

/** Die Bereiche des App-Centers in der Reihenfolge des Webs (nur die, in denen die App Apps hat). */
private val BEREICHE = listOf("Alltag & Organisation", "Küche & Einkauf", "Gesundheit", "Finanzen & Verträge", "Produktivität", "Freizeit")

private val APPS = listOf(
    AppEintrag(AppKey.TASKS, "Aufgaben", "Aufgaben", "Alltag & Organisation", R.drawable.app_aufgaben, true) { Screen.Tasks(it.instance, it.me) },
    AppEintrag(AppKey.SHOPPING, "Einkaufsliste", "Einkaufsliste", "Küche & Einkauf", R.drawable.app_einkaufsliste, true) { Screen.Lists(it.instance, it.me) },
    AppEintrag(AppKey.RECIPES, "Rezeptverwaltung", "Rezeptverwaltung", "Küche & Einkauf", R.drawable.app_rezepte, true) { Screen.Recipes(it.instance, it.me) },
    AppEintrag(AppKey.HEALTH, "Health", "Health", "Gesundheit", R.drawable.app_health, true) { Screen.Health(it.instance, it.me) },
    AppEintrag(AppKey.OWEME, "OweMe", "OweMe", "Finanzen & Verträge", R.drawable.app_oweme, true) { Screen.OweMeUebersicht(it.instance, it.me) },
    AppEintrag(AppKey.DOWNLOADS, "Download Center", "Download Center", "Produktivität", R.drawable.app_downloads, true) { Screen.Downloads(it.instance, it.me) },
    AppEintrag(AppKey.XPLORER, "Xplorer", "Xplorer", "Freizeit", R.drawable.app_xplorer, true) { Screen.XplorerTouren(it.instance, it.me) },
)

/**
 * Startseite wie das „App-Center“ im neuen Design: Kopfband mit Suche, Chips mit Zähler je Bereich, darunter die Bereiche
 * mit ihren Kacheln. Gezeigt werden nur Apps, die die Instanz für dieses Konto freigibt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(vm: AppViewModel, s: Screen.Home) {
    LaunchedEffect(s) { vm.loadUnread(s.instance) }
    var suche by rememberSaveable { mutableStateOf("") }
    var bereich by rememberSaveable { mutableStateOf("") }
    val office = s.instance.mode == "office"
    val sichtbar = APPS
        .filter { s.me.appAktiv(it.schluessel) }
        .map { it to (if (office) it.titelOffice else it.titel) }
    val nachSuche = sichtbar.filter { suche.isBlank() || it.second.lowercase().contains(suche.trim().lowercase()) }
    val bereiche = BEREICHE.filter { b -> nachSuche.any { it.first.bereich == b } }
    val gewaehlt = bereich.takeIf { it in bereiche } ?: ""

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 96.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Hc.farben.hero).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column {
                    Text("App-Center", style = MaterialTheme.typography.headlineMedium, color = Hc.farben.ink)
                    Text(
                        "Alle Anwendungen deiner ${s.instance.anzeigename}-Installation",
                        style = MaterialTheme.typography.bodyMedium, color = Hc.farben.muted,
                    )
                }
                OutlinedTextField(
                    value = suche, onValueChange = { suche = it },
                    placeholder = { Text("App suchen…") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Hc.farben.muted) },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                ErrorText(vm)
            }
        }
        if (bereiche.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(gewaehlt.isEmpty(), { bereich = "" }, label = { Text("Alle (${nachSuche.size})") })
                    bereiche.forEach { b ->
                        FilterChip(gewaehlt == b, { bereich = if (gewaehlt == b) "" else b }, label = { Text("$b (${nachSuche.count { it.first.bereich == b }})") })
                    }
                }
            }
        }
        if (nachSuche.isNotEmpty()) {
            bereiche.filter { gewaehlt.isEmpty() || it == gewaehlt }.forEach { b ->
                val apps = nachSuche.filter { it.first.bereich == b }.sortedBy { it.second.lowercase() }
                item(span = { GridItemSpan(maxLineSpan) }, key = "bereich-$b") { AbschnittKopf(b, apps.size) }
                items(apps, key = { it.first.schluessel }) { (app, name) ->
                    AppKachel(name, app.symbol, app.umgesetzt) { app.oeffnen?.let { vm.show(it(s)) } }
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (sichtbar.isEmpty()) "Für dieses Konto sind keine Apps freigeschaltet." else "Keine App gefunden.",
                    color = Hc.farben.muted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
    }
}

/** Bereichsüberschrift mit Zähler-Pille und Trennlinie. */
@Composable
private fun AbschnittKopf(titel: String, anzahl: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titel.uppercase(), style = MaterialTheme.typography.labelMedium, color = Hc.farben.muted, letterSpacing = 0.9.sp)
        Pille(anzahl.toString(), Hc.farben.card2, Hc.farben.muted, Modifier.padding(start = 10.dp))
        Box(Modifier.padding(start = 10.dp).weight(1f).height(1.dp).background(Hc.farben.line))
    }
}

/** Kachel wie `.app-tile`: runde Karte mit Symbol, Name darunter. Nicht umgesetzte Apps sind abgeblendet. */
@Composable
private fun AppKachel(name: String, @DrawableRes symbol: Int, umgesetzt: Boolean, onClick: () -> Unit) {
    val form = RoundedCornerShape(26.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().clip(form).clickable(enabled = umgesetzt, onClick = onClick),
    ) {
        Box(
            Modifier.size(80.dp).shadow(3.dp, form).background(Hc.farben.card, form)
                .then(if (Hc.farben.dunkel) Modifier.border(1.dp, Hc.farben.line, form) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(symbol), contentDescription = name,
                modifier = Modifier.size(46.dp).alpha(if (umgesetzt) 1f else 0.45f),
            )
        }
        Text(
            name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2,
            color = if (umgesetzt) Hc.farben.ink else Hc.farben.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!umgesetzt) Text("bald", fontSize = 11.sp, color = Hc.farben.muted)
    }
}

@Composable
private fun ListsScreen(vm: AppViewModel, s: Screen.Lists) {
    LaunchedEffect(s) { vm.loadLists(s) }
    var neu by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf<ShoppingList?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            ErrorText(vm)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.lists, key = { it.key }) { l ->
                    HcKarte(Modifier.fillMaxWidth(), onClick = { vm.show(Screen.Items(s.instance, s.me, l.key, l.title)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${l.openCount} offen" + if (!l.isOwner) " · von ${l.owner}" else "",
                                    style = MaterialTheme.typography.bodySmall, color = Hc.farben.muted,
                                )
                            }
                            if (l.isOwner) {
                                IconButton(onClick = { vm.teilenOeffnen(s.instance, "list", l.key, l.title) }) { Icon(Icons.Default.Share, "Liste teilen") }
                                IconButton(onClick = { loeschen = l }) { Icon(Icons.Default.Delete, "Liste löschen") }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(onClick = { neu = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(Icons.Default.Add, "Neue Liste")
        }
    }
    if (neu) {
        TitelDialog("Neue Liste", onOk = { neu = false; vm.createList(s, it) }, onCancel = { neu = false })
    }
    loeschen?.let { l ->
        AlertDialog(
            onDismissRequest = { loeschen = null },
            title = { Text("Liste löschen?") },
            text = { Text("„${l.title}“ wird mit allen Artikeln gelöscht, auch bei Mitnutzern.") },
            confirmButton = { TextButton(onClick = { loeschen = null; vm.deleteList(s, l) }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { loeschen = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
internal fun TitelDialog(titel: String, onOk: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(titel) },
        text = { OutlinedTextField(text, { text = it }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onOk(text) }, enabled = text.isNotBlank()) { Text("Anlegen") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}

@Composable
private fun ItemsScreen(vm: AppViewModel, s: Screen.Items) {
    LaunchedEffect(s) { vm.loadItems(s) }
    var neu by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                neu, { neu = it; vm.clearError() }, label = { Text("Artikel hinzufügen") },
                singleLine = true, modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { vm.addItem(s, neu); neu = "" },
                enabled = neu.isNotBlank() && !vm.busy,
                modifier = Modifier.padding(start = 8.dp),
            ) { Text("Hinzufügen") }
        }
        ErrorText(vm)
        Spacer(Modifier.height(8.dp))
        // Offene Artikel zuerst, erledigte darunter.
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.items.sortedBy { it.done }, key = { it.id }) { a -> ArtikelZeile(vm, s, a) }
        }
    }
}

/** Artikelzeile mit Kante in der Kategoriefarbe (wie im Web: neun Töne, stabil je Kategoriename). */
@Composable
private fun ArtikelZeile(vm: AppViewModel, s: Screen.Items, a: ShoppingItem) {
    val kante = Hc.farben.kategorieFarbe(a.category)
    HcKarte(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(if (a.done) Hc.farben.line else kante))
            Checkbox(checked = a.done, onCheckedChange = { vm.toggle(s, a) })
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    a.name,
                    textDecoration = if (a.done) TextDecoration.LineThrough else null,
                    color = if (a.done) Hc.farben.muted else Hc.farben.ink,
                    style = MaterialTheme.typography.bodyLarge,
                )
                val zusatz = listOf(a.amount, a.category, a.store).filter { it.isNotBlank() }.joinToString(" · ")
                if (zusatz.isNotEmpty()) {
                    Text(zusatz, style = MaterialTheme.typography.bodySmall, color = if (a.done) Hc.farben.muted else kante)
                }
            }
            IconButton(onClick = { vm.deleteItem(s, a) }) { Icon(Icons.Default.Delete, "Artikel löschen", tint = Hc.farben.muted) }
        }
    }
}
