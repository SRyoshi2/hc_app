package de.sryoshi.hcapp.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import de.sryoshi.hcapp.core.ApiClient
import de.sryoshi.hcapp.core.ApiException
import de.sryoshi.hcapp.core.CalorieEntryPatch
import de.sryoshi.hcapp.core.TrainingPatch
import de.sryoshi.hcapp.core.WeightMetrics
import de.sryoshi.hcapp.healthconnect.HcEinstellungen.Art
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

/** Welche Rechte Health Connect für die gewählten Datenarten braucht (nur das, was eingeschaltet ist). */
object HcRechte {
    fun benoetigt(e: HcEinstellungen): Set<String> = buildSet {
        if (e.importieren(Art.GEWICHT)) { add(HealthPermission.getReadPermission(WeightRecord::class)); add(HealthPermission.getReadPermission(BodyFatRecord::class)) }
        if (e.exportieren(Art.GEWICHT)) { add(HealthPermission.getWritePermission(WeightRecord::class)); add(HealthPermission.getWritePermission(BodyFatRecord::class)) }
        if (e.importieren(Art.TRAINING)) { add(HealthPermission.getReadPermission(ExerciseSessionRecord::class)); add(HealthPermission.getReadPermission(DistanceRecord::class)) }
        if (e.exportieren(Art.TRAINING)) { add(HealthPermission.getWritePermission(ExerciseSessionRecord::class)); add(HealthPermission.getWritePermission(DistanceRecord::class)) }
        if (e.importieren(Art.ERNAEHRUNG)) add(HealthPermission.getReadPermission(NutritionRecord::class))
        if (e.exportieren(Art.ERNAEHRUNG)) add(HealthPermission.getWritePermission(NutritionRecord::class))
    }
}

/** Ergebnis eines Abgleichs: je Datenart eine Zeile, dazu Hinweise und Fehler. */
class HcBericht(val zeilen: List<String>) {
    val text: String get() = zeilen.joinToString("\n")
}

/**
 * Gleicht HomeCenter mit Health Connect ab, nur für die Datenarten und Richtungen, die der Nutzer eingeschaltet hat.
 *
 * Regeln, damit nichts doppelt oder kaputt geht:
 * - **Import** legt nur an, was in HomeCenter noch fehlt, und überschreibt nie einen vorhandenen Eintrag. Einträge, die diese App
 *   selbst nach Health Connect geschrieben hat, werden nicht zurückgelesen. Jeder gelesene Datensatz wird gemerkt und nie ein
 *   zweites Mal übernommen, auch wenn der Nutzer ihn in HomeCenter wieder löscht.
 * - **Export** schreibt mit fester Kennung (`clientRecordId`) je Eintrag: ein erneuter Abgleich aktualisiert statt zu verdoppeln,
 *   und unveränderte Einträge werden gar nicht erst geschrieben. In HomeCenter gelöschte Einträge bleiben in Health Connect stehen.
 * - Der Zeitraum ist begrenzt ([HcEinstellungen.tage]).
 */
class HcAbgleich(
    context: Context,
    private val api: ApiClient,
    private val instanzId: String,
    private val einstellungen: HcEinstellungen,
) {
    private val appContext = context.applicationContext
    private val client = HealthConnectClient.getOrCreate(appContext)
    private val zone: ZoneId = ZoneId.systemDefault()
    private val eigenesPaket = appContext.packageName

    /**
     * Gleicht ab. Ohne Angaben gilt der eingestellte Zeitraum bis heute; mit [von] und [bis] genau diese Tage (für einen einzelnen
     * Tag beide gleich).
     */
    suspend fun abgleichen(von: LocalDate? = null, bis: LocalDate? = null): HcBericht {
        val gewaehrt = client.permissionController.getGrantedPermissions()
        val zeilen = mutableListOf<String>()
        val heute = bis ?: LocalDate.now(zone)
        val vonTag = von ?: heute.minusDays(einstellungen.tage.toLong())

        for (art in Art.entries) {
            if (!einstellungen.aktiv(art)) continue
            if (!gewaehrt.containsAll(gewaehlteRechte(art))) {
                zeilen += "${art.titel}: Berechtigung in Health Connect fehlt – bitte „Rechte erteilen“ tippen."
                continue
            }
            try {
                when (art) {
                    Art.GEWICHT -> zeilen += gewicht(vonTag, heute)
                    Art.TRAINING -> zeilen += training(vonTag, heute, gewaehrt)
                    Art.ERNAEHRUNG -> zeilen += ernaehrung(vonTag, heute)
                }
            } catch (e: SecurityException) {
                zeilen += "${art.titel}: Berechtigung fehlt."
            } catch (e: IllegalArgumentException) {
                // Health Connect hat Werte abgelehnt (z. B. ungültiger Zeitpunkt): die übrigen Datenarten laufen weiter.
                zeilen += "${art.titel}: Health Connect hat Daten abgelehnt (${e.message})."
            } catch (e: ApiException) {
                // Anmeldung abgelaufen o. Ä. gehört dem Aufrufer; Fachfehler einer Datenart (z. B. Training ausgeschaltet) bleiben bei ihr.
                if (e.tokenUngueltig || e.code == ApiException.NETWORK) throw e
                zeilen += "${art.titel}: ${e.message}"
            }
        }
        if (zeilen.isEmpty()) zeilen += "Nichts eingeschaltet."
        return HcBericht(zeilen)
    }

    /** Die Rechte, die für genau diese Datenart nötig sind (die Strecke beim Training ist freiwillig). */
    private fun gewaehlteRechte(art: Art): Set<String> {
        val e = einstellungen
        return buildSet {
            when (art) {
                Art.GEWICHT -> {
                    if (e.importieren(art)) { add(HealthPermission.getReadPermission(WeightRecord::class)); add(HealthPermission.getReadPermission(BodyFatRecord::class)) }
                    if (e.exportieren(art)) { add(HealthPermission.getWritePermission(WeightRecord::class)); add(HealthPermission.getWritePermission(BodyFatRecord::class)) }
                }
                Art.TRAINING -> {
                    if (e.importieren(art)) add(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
                    if (e.exportieren(art)) add(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
                }
                Art.ERNAEHRUNG -> {
                    if (e.importieren(art)) add(HealthPermission.getReadPermission(NutritionRecord::class))
                    if (e.exportieren(art)) add(HealthPermission.getWritePermission(NutritionRecord::class))
                }
            }
        }
    }

    // ── Hilfen ──────────────────────────────────────────────────────────

    private fun anfang(tag: LocalDate): Instant = tag.atStartOfDay(zone).toInstant()

    /**
     * Health Connect lehnt Datensätze ab, die in der Zukunft beginnen. HomeCenter kennt für Gewicht und Mahlzeiten keine Uhrzeit
     * (angenommen wird z. B. 12:00 oder 15:30): Liegt diese heute noch voraus, rutscht der Zeitpunkt auf kurz vor „jetzt“.
     */
    private fun vergangen(i: Instant): Instant = minOf(i, Instant.now().minusSeconds(120))

    /** Ende des Tages (erster Moment des Folgetags): obere Grenze beim Lesen aus Health Connect. */
    private fun ende(tag: LocalDate): Instant = tag.plusDays(1).atStartOfDay(zone).toInstant()

    private fun versatz(i: Instant): ZoneOffset = zone.rules.getOffset(i)

    private fun lokalerTag(i: Instant): LocalDate = i.atZone(zone).toLocalDate()

    private fun metadata(kennung: String) = Metadata.manualEntry(clientRecordId = kennung, clientRecordVersion = System.currentTimeMillis())

    private fun fremd(r: Record) = r.metadata.dataOrigin.packageName != eigenesPaket

    private suspend inline fun <reified T : Record> lesen(von: Instant, bis: Instant): List<T> {
        val alle = mutableListOf<T>()
        var seite: String? = null
        do {
            val antwort = client.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.between(von, bis), pageSize = 500, pageToken = seite))
            alle += antwort.records
            seite = antwort.pageToken
        } while (seite != null)
        return alle
    }

    private suspend fun schreiben(records: List<Record>) {
        records.chunked(100).forEach { client.insertRecords(it) }
    }

    private fun kennung(art: String, schluessel: Any) = "hc:$instanzId:$art:$schluessel"

    /** Gerundet auf eine Stelle mit Punkt, wie der Server sie erwartet. */
    private fun eineStelle(x: Double) = String.format(Locale.US, "%.1f", x)

    private fun quelle(paket: String): String = when {
        paket.startsWith("com.fitbit") -> "Fitbit"
        paket.startsWith("com.google.android.apps.fitness") -> "Google Fit"
        paket.startsWith("com.google.android.apps.healthdata") -> "Health Connect"
        paket.startsWith("com.garmin") -> "Garmin"
        paket.startsWith("com.sec.android.app.shealth") -> "Samsung Health"
        paket.startsWith("com.huawei") -> "Huawei Health"
        paket.startsWith("com.xiaomi") || paket.startsWith("com.mi.") -> "Xiaomi"
        paket.startsWith("com.withings") -> "Withings"
        paket.startsWith("com.myfitnesspal") -> "MyFitnessPal"
        paket.startsWith("com.polar") -> "Polar"
        paket.startsWith("com.strava") -> "Strava"
        else -> paket
    }

    // ── Gewicht und Körperfett ──────────────────────────────────────────

    private suspend fun gewicht(vonTag: LocalDate, heute: LocalDate): List<String> {
        val meldungen = mutableListOf<String>()
        val hcEintraege = api.allWeights().filter { it.date >= vonTag.toString() && it.date <= heute.toString() }

        if (einstellungen.exportieren(Art.GEWICHT)) {
            val zuSchreiben = mutableListOf<Record>()
            val hashes = mutableMapOf<String, String>()
            for (w in hcEintraege) {
                val kg = w.weightKg.toDoubleOrNull() ?: continue
                val tag = runCatching { LocalDate.parse(w.date) }.getOrNull() ?: continue
                val hash = "${w.weightKg}|${w.bodyFatPct.orEmpty()}"
                if (einstellungen.exportHash("w:${w.date}") == hash) continue
                val zeit = vergangen(tag.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant())
                zuSchreiben += WeightRecord(time = zeit, zoneOffset = versatz(zeit), weight = Mass.kilograms(kg), metadata = metadata(kennung("w", w.date)))
                w.bodyFatPct?.toDoubleOrNull()?.let {
                    zuSchreiben += BodyFatRecord(time = zeit, zoneOffset = versatz(zeit), percentage = Percentage(it), metadata = metadata(kennung("bf", w.date)))
                }
                hashes["w:${w.date}"] = hash
            }
            schreiben(zuSchreiben)
            einstellungen.merkeExport(hashes)
            meldungen += "Gewicht: ${hashes.size} Tag${if (hashes.size == 1) "" else "e"} nach Health Connect geschrieben."
        }

        if (einstellungen.importieren(Art.GEWICHT)) {
            val von = anfang(vonTag)
            val bis = ende(heute)
            val gewichte = lesen<WeightRecord>(von, bis).filter(::fremd)
            val fett = lesen<BodyFatRecord>(von, bis).filter(::fremd)
            val vorhanden = hcEintraege.map { it.date }.toSet()
            var neu = 0
            val gemerkt = mutableListOf<String>()
            // Je Tag der jüngste Wert
            val jeTag = gewichte.groupBy { lokalerTag(it.time) }.mapValues { (_, l) -> l.maxBy { it.time } }
            for ((tag, rec) in jeTag.toSortedMap()) {
                val id = rec.metadata.id
                if (einstellungen.verarbeitet(id)) continue
                gemerkt += id
                if (tag.toString() in vorhanden) continue
                val kg = rec.weight.inKilograms
                if (kg !in 20.0..400.0) continue
                val fettWert = fett.filter { lokalerTag(it.time) == tag }.maxByOrNull { it.time }?.percentage?.value
                    ?.takeIf { it in 2.0..70.0 }
                val messwerte = fettWert?.let { WeightMetrics(bodyFatPct = eineStelle(it)) }
                api.addWeight(eineStelle(kg), tag.toString(), messwerte)
                neu++
            }
            einstellungen.merkeVerarbeitet(gemerkt)
            meldungen += "Gewicht: $neu neue${if (neu == 1) "r" else ""} Tag${if (neu == 1) "" else "e"} aus Health Connect übernommen."
        }
        return meldungen
    }

    // ── Training ────────────────────────────────────────────────────────

    private fun hcTyp(sport: String): Int = when (sport) {
        "laufen" -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        "radfahren" -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        "schwimmen" -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        "kraft" -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        "crosstrainer" -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
        "rudergeraet" -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
        "wandern" -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        "spaziergang" -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }

    private fun sportVon(typ: Int): String = when (typ) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "laufen"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "radfahren"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "schwimmen"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> "kraft"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "crosstrainer"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE, ExerciseSessionRecord.EXERCISE_TYPE_ROWING -> "rudergeraet"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "wandern"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "spaziergang"
        else -> "sonstiges"
    }

    private suspend fun training(vonTag: LocalDate, heute: LocalDate, gewaehrt: Set<String>): List<String> {
        val meldungen = mutableListOf<String>()
        val hcTrainings = api.trainings(from = vonTag.toString(), to = heute.toString()).results

        if (einstellungen.exportieren(Art.TRAINING)) {
            val zuSchreiben = mutableListOf<Record>()
            val hashes = mutableMapOf<String, String>()
            val darfStrecke = HealthPermission.getWritePermission(DistanceRecord::class) in gewaehrt
            for (t in hcTrainings) {
                val tag = runCatching { LocalDate.parse(t.date.orEmpty()) }.getOrNull() ?: continue
                val beginn = runCatching { LocalTime.parse(t.startTime.orEmpty()) }.getOrDefault(LocalTime.NOON)
                val start = vergangen(tag.atTime(beginn).atZone(zone).toInstant())
                val ende = minOf(start.plus(Duration.ofMinutes(t.minutes.coerceAtLeast(1).toLong())), Instant.now().minusSeconds(30))
                    .let { if (it.isAfter(start)) it else start.plusSeconds(1) }
                val hash = "${t.date}|${t.startTime}|${t.minutes}|${t.sport}|${t.distanceKm}|${t.note}"
                if (einstellungen.exportHash("t:${t.id}") == hash) continue
                zuSchreiben += ExerciseSessionRecord(
                    startTime = start, startZoneOffset = versatz(start), endTime = ende, endZoneOffset = versatz(ende),
                    exerciseType = hcTyp(t.sport), title = t.sportLabel.ifBlank { null }, notes = t.note.ifBlank { null },
                    metadata = metadata(kennung("t", t.id)),
                )
                t.distanceKm?.toDoubleOrNull()?.takeIf { darfStrecke && it > 0 }?.let {
                    zuSchreiben += DistanceRecord(
                        startTime = start, startZoneOffset = versatz(start), endTime = ende, endZoneOffset = versatz(ende),
                        distance = Length.kilometers(it), metadata = metadata(kennung("td", t.id)),
                    )
                }
                hashes["t:${t.id}"] = hash
            }
            schreiben(zuSchreiben)
            einstellungen.merkeExport(hashes)
            meldungen += "Training: ${hashes.size} Einheit${if (hashes.size == 1) "" else "en"} nach Health Connect geschrieben."
        }

        if (einstellungen.importieren(Art.TRAINING)) {
            val darfStrecke = HealthPermission.getReadPermission(DistanceRecord::class) in gewaehrt
            val sitzungen = lesen<ExerciseSessionRecord>(anfang(vonTag), ende(heute)).filter(::fremd)
            var neu = 0
            val gemerkt = mutableListOf<String>()
            for (s in sitzungen.sortedBy { it.startTime }) {
                val id = s.metadata.id
                if (einstellungen.verarbeitet(id)) continue
                gemerkt += id
                val tag = lokalerTag(s.startTime)
                val beginn = s.startTime.atZone(zone).toLocalTime().withSecond(0).withNano(0)
                val minuten = Duration.between(s.startTime, s.endTime).toMinutes().toInt().coerceAtLeast(1)
                val sport = sportVon(s.exerciseType)
                // Schon in HomeCenter (z. B. früher erfasst oder von einer anderen Quelle übernommen)? Gleicher Tag, gleiche Sportart, ähnlicher Beginn und Dauer.
                val doppelt = hcTrainings.any { t ->
                    t.date == tag.toString() && t.sport == sport && kotlin.math.abs(t.minutes - minuten) <= 5 &&
                        runCatching { kotlin.math.abs(Duration.between(LocalTime.parse(t.startTime.orEmpty()), beginn).toMinutes()) <= 15 }.getOrDefault(true)
                }
                if (doppelt) continue
                val strecke = if (darfStrecke) {
                    runCatching {
                        client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL), TimeRangeFilter.between(s.startTime, s.endTime)))[DistanceRecord.DISTANCE_TOTAL]
                            ?.inKilometers
                    }.getOrNull()?.takeIf { it > 0.0 && it < 1000.0 }
                } else null
                api.addTraining(
                    TrainingPatch().date(tag.toString()).startTime("%02d:%02d".format(beginn.hour, beginn.minute)).sport(sport).minutes(minuten)
                        .intensity("mittel").distanceKm(strecke?.let { String.format(Locale.US, "%.2f", it) })
                        .note("Aus Health Connect (${quelle(s.metadata.dataOrigin.packageName)})"),
                )
                neu++
            }
            einstellungen.merkeVerarbeitet(gemerkt)
            meldungen += "Training: $neu neue Einheit${if (neu == 1) "" else "en"} aus Health Connect übernommen."
        }
        return meldungen
    }

    private fun hcMahlzeit(art: String?): Int = when (art) {
        "breakfast" -> MealType.MEAL_TYPE_BREAKFAST
        "lunch" -> MealType.MEAL_TYPE_LUNCH
        "dinner" -> MealType.MEAL_TYPE_DINNER
        "snack" -> MealType.MEAL_TYPE_SNACK
        else -> MealType.MEAL_TYPE_UNKNOWN
    }

    /** Art der Mahlzeit in HomeCenter; Health Connect kennt „unbekannt“, das bleibt ohne Angabe. */
    private fun artVon(typ: Int): String? = when (typ) {
        MealType.MEAL_TYPE_BREAKFAST -> "breakfast"
        MealType.MEAL_TYPE_LUNCH -> "lunch"
        MealType.MEAL_TYPE_DINNER -> "dinner"
        MealType.MEAL_TYPE_SNACK -> "snack"
        else -> null
    }

    // ── Ernährung ───────────────────────────────────────────────────────

    private suspend fun ernaehrung(vonTag: LocalDate, heute: LocalDate): List<String> {
        val meldungen = mutableListOf<String>()

        if (einstellungen.exportieren(Art.ERNAEHRUNG)) {
            val zuSchreiben = mutableListOf<Record>()
            val hashes = mutableMapOf<String, String>()
            // Nur Tage mit Einträgen laden: Das Lesen eines Tages übernimmt dort beim ersten Mal den Speiseplan als Einträge.
            val tage = mutableListOf<String>()
            var monat = vonTag.withDayOfMonth(1)
            while (!monat.isAfter(heute)) {
                api.calorieMonth(monat.toString().take(7)).days
                    .filter { it.totalKcal > 0 && it.date >= vonTag.toString() && it.date <= heute.toString() }
                    .forEach { tage += it.date }
                monat = monat.plusMonths(1)
            }
            for (datum in tage) {
                val tag = runCatching { LocalDate.parse(datum) }.getOrNull() ?: continue
                for (e in api.calorieDay(datum).entries) {
                    val hash = "${e.title}|${e.kcalPerServing}|${e.servings}|${e.proteinG}|${e.fatG}|${e.carbsG}|${e.mealType}"
                    if (einstellungen.exportHash("n:${e.id}") == hash) continue
                    // Die Art der Mahlzeit bestimmt die Uhrzeit (HomeCenter kennt keine); ohne Angabe 12:00 Uhr.
                    val uhrzeit = when (e.mealType) {
                        "breakfast" -> LocalTime.of(8, 0)
                        "lunch" -> LocalTime.of(12, 30)
                        "dinner" -> LocalTime.of(18, 30)
                        "snack" -> LocalTime.of(15, 30)
                        else -> LocalTime.NOON
                    }
                    val start = vergangen(tag.atTime(uhrzeit).atZone(zone).toInstant())
                    val ende = start.plus(Duration.ofMinutes(1))
                    val portionen = e.servings.toDoubleOrNull() ?: 1.0
                    fun gramm(wert: String?) = wert?.toDoubleOrNull()?.let { Mass.grams(it * portionen) }
                    zuSchreiben += NutritionRecord(
                        startTime = start, startZoneOffset = versatz(start), endTime = ende, endZoneOffset = versatz(ende),
                        metadata = metadata(kennung("n", e.id)), name = e.title, mealType = hcMahlzeit(e.mealType),
                        energy = Energy.kilocalories(e.totalKcal.toDouble()),
                        protein = if (e.hasNutrients) gramm(e.proteinG) else null,
                        totalFat = if (e.hasNutrients) gramm(e.fatG) else null,
                        totalCarbohydrate = if (e.hasNutrients) gramm(e.carbsG) else null,
                    )
                    hashes["n:${e.id}"] = hash
                }
            }
            schreiben(zuSchreiben)
            einstellungen.merkeExport(hashes)
            meldungen += "Ernährung: ${hashes.size} Mahlzeit${if (hashes.size == 1) "" else "en"} nach Health Connect geschrieben."
        }

        if (einstellungen.importieren(Art.ERNAEHRUNG)) {
            val eintraege = lesen<NutritionRecord>(anfang(vonTag), ende(heute)).filter(::fremd)
            var neu = 0
            val gemerkt = mutableListOf<String>()
            for (n in eintraege.sortedBy { it.startTime }) {
                val id = n.metadata.id
                if (einstellungen.verarbeitet(id)) continue
                gemerkt += id
                val kcal = n.energy?.inKilocalories?.roundToInt() ?: continue
                if (kcal <= 0 || kcal > 20000) continue
                val tag = lokalerTag(n.startTime)
                val art = artVon(n.mealType)
                val patch = CalorieEntryPatch().title((n.name?.takeIf { it.isNotBlank() } ?: "Mahlzeit (${quelle(n.metadata.dataOrigin.packageName)})").take(150))
                    .kcalPerServing(kcal).servings("1")
                art?.let { patch.mealType(it) }
                val eiweiss = n.protein?.inGrams
                val fett = n.totalFat?.inGrams
                // Eiweiß und Fett gelten nur zusammen (sonst zählt der Eintrag nicht als bewertet).
                if (eiweiss != null && fett != null) {
                    patch.proteinG(eineStelle(eiweiss)).fatG(eineStelle(fett))
                    n.totalCarbohydrate?.inGrams?.let { patch.carbsG(eineStelle(it)) }
                }
                api.addCalorieEntry(tag.toString(), patch)
                neu++
            }
            einstellungen.merkeVerarbeitet(gemerkt)
            meldungen += "Ernährung: $neu neue Mahlzeit${if (neu == 1) "" else "en"} aus Health Connect übernommen."
        }
        return meldungen
    }
}
