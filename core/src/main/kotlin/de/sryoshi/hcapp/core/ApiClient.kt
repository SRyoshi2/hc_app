package de.sryoshi.hcapp.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Client für `/api/v1/` einer HomeCenter-Instanz.
 *
 * @param baseUrl normalisierte Basisadresse, siehe [InstanceUrl.normalisieren]
 * @param token liefert das Token der Instanz; `null` heißt nicht angemeldet
 */
class ApiClient(
    baseUrl: String,
    private val token: () -> String? = { null },
    http: OkHttpClient = standardHttp(),
) {
    private val basis: HttpUrl = baseUrl.toHttpUrl()
    private val http = http

    // ── Meta und Anmeldung ──────────────────────────────────────────────

    suspend fun meta(): Meta = get("meta/")

    suspend fun login(username: String, password: String, deviceName: String): LoginResponse =
        post("auth/login/", obj("username" to username, "password" to password, "device_name" to deviceName), mitToken = false)

    suspend fun logout() = ohneAntwort("POST", "auth/logout/")

    suspend fun me(): Me = get("me/")

    suspend fun devices(): Page<Device> = get("auth/devices/")

    suspend fun removeDevice(id: Long) = ohneAntwort("DELETE", "auth/devices/$id/")

    // ── Einkaufsliste ───────────────────────────────────────────────────

    suspend fun shoppingLists(limit: Int = 200, offset: Int = 0): Page<ShoppingList> =
        get("shopping-lists/", "limit" to limit.toString(), "offset" to offset.toString())

    suspend fun createList(title: String): ShoppingList = post("shopping-lists/", obj("title" to title))

    suspend fun renameList(key: String, title: String): ShoppingList =
        send("PATCH", "shopping-lists/$key/", obj("title" to title))

    suspend fun deleteList(key: String) = ohneAntwort("DELETE", "shopping-lists/$key/")

    suspend fun items(key: String, limit: Int = 200, offset: Int = 0): ItemPage =
        get("shopping-lists/$key/items/", "limit" to limit.toString(), "offset" to offset.toString())

    suspend fun addItem(key: String, eingabe: ItemInput): ShoppingItem =
        post(
            "shopping-lists/$key/items/",
            obj(
                "name" to eingabe.name, "amount" to eingabe.amount, "category" to eingabe.category,
                "store" to eingabe.store, "price" to eingabe.price,
            ),
        )

    /** Ändert nur die übergebenen Felder (`name`, `amount`, `category`, `store`, `price`). */
    suspend fun updateItem(id: Long, felder: Map<String, String?>): ShoppingItem =
        send("PATCH", "shopping-items/$id/", obj(*felder.toList().toTypedArray()))

    suspend fun toggleItem(id: Long): ShoppingItem = post("shopping-items/$id/toggle/", null)

    suspend fun deleteItem(id: Long) = ohneAntwort("DELETE", "shopping-items/$id/")

    // ── Rezepte ─────────────────────────────────────────────────────────

    /** Eigene Rezepte. [q] sucht in Titel und Kategorie, [categories] sind Kategorienamen (alle zutreffenden). */
    suspend fun recipes(q: String = "", categories: List<String> = emptyList(), limit: Int = 50, offset: Int = 0): Page<RecipeSummary> =
        get("recipes/", *rezeptAbfrage(q, categories, limit, offset))

    /** „Entdecken“: öffentliche Rezepte anderer Nutzer. */
    suspend fun publicRecipes(q: String = "", categories: List<String> = emptyList(), limit: Int = 50, offset: Int = 0): Page<RecipeSummary> =
        get("recipes/public/", *rezeptAbfrage(q, categories, limit, offset))

    suspend fun recipe(key: String): RecipeDetail = get("recipes/$key/")

    suspend fun recipeCategories(): Page<RecipeCategory> = get("recipe-categories/", "limit" to "200")

    /** Öffentliches Rezept als eigene Kopie übernehmen; liefert die Kopie. */
    suspend fun copyRecipe(key: String): RecipeDetail = post("recipes/$key/copy/", null)

    /** Zutaten auf [servings] Portionen hochgerechnet, nichts wird gespeichert. `null` = Portionen des Rezepts. */
    suspend fun shoppingPreview(key: String, servings: String? = null): ShoppingPreview =
        post("recipes/$key/shopping-preview/", obj("servings" to servings))

    /**
     * Zeilen in eine Einkaufsliste übernehmen: entweder [targetListKey] (bestehende Liste) **oder** [newListTitle]
     * (neue Liste) – nie beides, der Server lehnt das ab.
     */
    suspend fun toShoppingList(key: String, targetListKey: String?, newListTitle: String?, items: List<ItemInput>): ToShoppingResult {
        val zeilen = JsonArray(items.map {
            obj("name" to it.name, "amount" to it.amount, "category" to it.category, "store" to it.store, "price" to it.price)
        })
        val felder = mutableMapOf<String, JsonElement>("items" to zeilen)
        targetListKey?.let { felder["target_list_key"] = JsonPrimitive(it) }
        newListTitle?.let { felder["new_list_title"] = JsonPrimitive(it) }
        return post("recipes/$key/to-shopping-list/", JsonObject(felder))
    }

    /** Neues Rezept. Nur gesetzte Felder werden gesendet; `title` ist Pflicht. Liefert das gespeicherte Rezept. */
    suspend fun createRecipe(patch: RecipePatch): RecipeDetail = post("recipes/", patch.alsJson())

    /** Ändert nur die in [patch] gesetzten Felder (nur der Besitzer; sonst 403 `forbidden`). */
    suspend fun updateRecipe(key: String, patch: RecipePatch): RecipeDetail = send("PATCH", "recipes/$key/", patch.alsJson())

    suspend fun deleteRecipe(key: String) = ohneAntwort("DELETE", "recipes/$key/")

    /**
     * Bild hochladen: [asTitle] setzt das Titelbild, sonst kommt es in die Galerie. Der Server lehnt Dateien über
     * 10 MB ab. Liefert das Rezept mit dem neuen Bild.
     */
    suspend fun uploadRecipeImage(
        key: String, bild: ByteArray, dateiname: String, mimeType: String, asTitle: Boolean, caption: String = "",
    ): RecipeDetail {
        val teile = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("image", dateiname, bild.toRequestBody(mimeType.toMediaType()))
            .addFormDataPart("title", if (asTitle) "true" else "false")
            .apply { if (caption.isNotBlank()) addFormDataPart("caption", caption) }
            .build()
        val url = basis.newBuilder().addPathSegments("api/v1/recipes/$key/images/").build()
        val request = Request.Builder().url(url).post(teile).header("Accept", "application/json")
            .apply { token()?.let { header("Authorization", "Bearer $it") } }
            .build()
        return antwort(request)
    }

    suspend fun deleteRecipeImage(key: String, bildId: Long) = ohneAntwort("DELETE", "recipes/$key/images/$bildId/")

    suspend fun deleteRecipeTitleImage(key: String) = ohneAntwort("DELETE", "recipes/$key/title-image/")

    /** Legt eine Kategorie an; gibt es sie schon, kommt die vorhandene zurück. */
    suspend fun createRecipeCategory(name: String): RecipeCategory = post("recipe-categories/", obj("name" to name))

    // ── OweMe ───────────────────────────────────────────────────────────

    suspend fun oweMe(): OweMeOverview = get("oweme/")

    /** Neues Konto: `direction` und `person_name` sind Pflicht. Liefert das Konto mit leerem Auszug. */
    suspend fun createOweMeAccount(patch: OweMeAccountPatch): OweMeAccountDetail = konto(anfrage("POST", "oweme/accounts/", patch.alsJson()))

    suspend fun oweMeAccount(key: String): OweMeAccountDetail = konto(anfrage("GET", "oweme/accounts/$key/", null))

    /** Nur der Besitzer; sonst 403 `forbidden`. */
    suspend fun updateOweMeAccount(key: String, patch: OweMeAccountPatch): OweMeAccountDetail =
        konto(anfrage("PATCH", "oweme/accounts/$key/", patch.alsJson()))

    suspend fun deleteOweMeAccount(key: String) = ohneAntwort("DELETE", "oweme/accounts/$key/")

    /** [kind] ist [OweMeKind.GIVEN] oder [OweMeKind.RETURNED]; `date`, `title` und `amount` müssen gesetzt sein. */
    suspend fun addOweMeEntry(key: String, kind: String, patch: OweMeEntryPatch): OweMeEntryResult =
        post("oweme/accounts/$key/entries/$kind/", patch.alsJson())

    suspend fun updateOweMeEntry(id: Long, patch: OweMeEntryPatch): OweMeEntryResult = send("PATCH", "oweme/entries/$id/", patch.alsJson())

    /** Löscht die Bewegung und liefert den neuen Kontostand. */
    suspend fun deleteOweMeEntry(id: Long): OweMeBalance = antwort(anfrage("DELETE", "oweme/entries/$id/", null))

    /** Legt den Rückzahlungsplan an oder ersetzt ihn. */
    suspend fun setOweMePlan(key: String, plan: OweMePlanInput): OweMeAccountDetail =
        konto(anfrage("PUT", "oweme/accounts/$key/plan/", plan.alsJson()))

    suspend fun deleteOweMePlan(key: String) = ohneAntwort("DELETE", "oweme/accounts/$key/plan/")

    /** Das Konto steht auf oberster Ebene der Antwort, Auszug und Plan daneben: beides aus demselben Text lesen. */
    private suspend fun konto(request: Request): OweMeAccountDetail {
        val (status, text) = ausfuehren(request)
        return try {
            val teil = JSON.decodeFromString<OweMeDetailTeil>(text)
            OweMeAccountDetail(JSON.decodeFromString<OweMeAccount>(text), teil.entries, teil.plan)
        } catch (e: Exception) {
            throw ApiException(ApiException.BAD_RESPONSE, "Unerwartete Antwort der Instanz.", status, cause = e)
        }
    }

    // ── Health ──────────────────────────────────────────────────────────

    suspend fun healthProfile(): HealthProfile = get("health/profile/")

    suspend fun updateHealthProfile(patch: HealthProfilePatch): HealthProfile = send("PATCH", "health/profile/", patch.alsJson())

    /** Schaltet Health ein oder aus. Einschalten braucht vollständige Stammdaten und ein Gewicht (sonst `profile_incomplete`). */
    suspend fun setHealthEnabled(enabled: Boolean): HealthProfile =
        post("health/profile/enable/", JsonObject(mapOf("enabled" to JsonPrimitive(enabled))))

    suspend fun weights(limit: Int = 200, offset: Int = 0): Page<WeightEntry> =
        get("health/weights/", "limit" to limit.toString(), "offset" to offset.toString())

    /** Alle Gewichtseinträge (der Server liefert höchstens 200 je Seite). */
    suspend fun allWeights(): List<WeightEntry> {
        val alle = mutableListOf<WeightEntry>()
        while (true) {
            val seite = weights(limit = 200, offset = alle.size)
            alle += seite.results
            if (seite.results.isEmpty() || alle.size >= seite.count) return alle
        }
    }

    /** Erneutes Wiegen am selben Tag ersetzt den Wert. [date] `null` = heute (Server). */
    suspend fun addWeight(kg: String, date: String? = null, metrics: WeightMetrics? = null): WeightEntry =
        post("health/weights/", JsonObject(buildMap<String, JsonElement> {
            put("weight_kg", JsonPrimitive(kg))
            date?.let { put("date", JsonPrimitive(it)) }
            metrics?.bodyFatPct?.let { put("body_fat_pct", JsonPrimitive(it)) }
            metrics?.subcutaneousFatPct?.let { put("subcutaneous_fat_pct", JsonPrimitive(it)) }
            metrics?.visceralFat?.let { put("visceral_fat", JsonPrimitive(it)) }
            metrics?.muscleKg?.let { put("muscle_kg", JsonPrimitive(it)) }
        }))

    suspend fun deleteWeight(id: Long) = ohneAntwort("DELETE", "health/weights/$id/")

    /** [month] als `JJJJ-MM`; `null` = laufender Monat. */
    suspend fun calorieMonth(month: String? = null): CalorieMonth =
        get("health/calories/", *(if (month == null) emptyArray<Pair<String, String>>() else arrayOf("month" to month)))

    suspend fun calorieDay(date: String): CalorieDay = get("health/calories/$date/")

    suspend fun addCalorieEntry(date: String, patch: CalorieEntryPatch): CalorieEntry =
        post("health/calories/$date/entries/", patch.alsJson())

    suspend fun updateCalorieEntry(id: Long, patch: CalorieEntryPatch): CalorieEntry =
        send("PATCH", "health/calorie-entries/$id/", patch.alsJson())

    /**
     * Kopiert eine Mahlzeit auf [date] (`JJJJ-MM-TT`), mit Art der Mahlzeit und Nährwerten; [servings] überschreibt die Portionen.
     * Gibt es den Endpunkt auf der Instanz nicht (älterer Stand), meldet das [ApiException.NO_API].
     */
    suspend fun copyCalorieEntry(id: Long, date: String, servings: String? = null): CalorieEntry =
        post("health/calorie-entries/$id/copy/", JsonObject(buildMap<String, JsonElement> {
            put("date", JsonPrimitive(date))
            servings?.let { put("servings", JsonPrimitive(it)) }
        }))

    suspend fun deleteCalorieEntry(id: Long) = ohneAntwort("DELETE", "health/calorie-entries/$id/")

    suspend fun mealTemplates(): Page<MealTemplate> = get("health/meal-templates/", "limit" to "200")

    suspend fun createMealTemplate(patch: MealTemplatePatch): MealTemplate = post("health/meal-templates/", patch.alsJson())

    suspend fun updateMealTemplate(id: Long, patch: MealTemplatePatch): MealTemplate =
        send("PATCH", "health/meal-templates/$id/", patch.alsJson())

    suspend fun deleteMealTemplate(id: Long) = ohneAntwort("DELETE", "health/meal-templates/$id/")

    /** Die Vorlage als Eintrag für den Tag übernehmen (eine Kopie). */
    suspend fun applyMealTemplate(id: Long, date: String): CalorieEntry =
        post("health/meal-templates/$id/apply/$date/", null)

    /**
     * Vorschläge aus dem Bundeslebensmittelschlüssel während der Eingabe (höchstens acht, ab zwei Zeichen).
     * Setzt den Endpunkt `GET /api/v1/health/foods/?q=` voraus (siehe docs/API_KONZEPT.md); gibt es ihn auf der
     * Instanz nicht, wirft der Aufruf eine [ApiException] – der Aufrufer zeigt dann einfach keine Vorschläge.
     */
    suspend fun searchFoods(q: String): List<FoodSuggestion> =
        get<FoodSuggestions>("health/foods/suggest/", "q" to q.trim()).results

    // ── Health: Arztbesuche, Dokumente, Impfbuch, Labor (Phase 6) ───────

    suspend fun healthChecks(limit: Int = 200, offset: Int = 0): Page<HealthCheck> =
        get("health/checks/", "limit" to limit.toString(), "offset" to offset.toString())

    suspend fun healthCheck(id: Long): HealthCheck = get("health/checks/$id/")

    suspend fun createHealthCheck(patch: HealthCheckPatch): HealthCheck = post("health/checks/", patch.alsJson())

    suspend fun updateHealthCheck(id: Long, patch: HealthCheckPatch): HealthCheck = send("PATCH", "health/checks/$id/", patch.alsJson())

    suspend fun deleteHealthCheck(id: Long) = ohneAntwort("DELETE", "health/checks/$id/")

    /** Datei an einen Arztbesuch hängen (höchstens 25 MB, der Server prüft). [categoryId] ist optional. */
    suspend fun uploadHealthDocument(
        checkId: Long, datei: ByteArray, dateiname: String, mimeType: String, title: String, categoryId: Long? = null,
    ): HealthDocument {
        val teile = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", dateiname, datei.toRequestBody(mimeType.toMediaType()))
            .addFormDataPart("title", title)
            .apply { if (categoryId != null) addFormDataPart("category_id", categoryId.toString()) }
            .build()
        val url = basis.newBuilder().addPathSegments("api/v1/health/checks/$checkId/documents/").build()
        val request = Request.Builder().url(url).post(teile).header("Accept", "application/json")
            .apply { token()?.let { header("Authorization", "Bearer $it") } }
            .build()
        return antwort(request)
    }

    /** Lädt die Datei eines Dokuments (nur mit Token; es gibt keine öffentliche Adresse). */
    suspend fun downloadHealthDocument(key: String): ByteArray = withContext(Dispatchers.IO) {
        val url = basis.newBuilder().addPathSegments("api/v1/health/documents/$key/").build()
        val request = Request.Builder().url(url).get()
            .apply { token()?.let { header("Authorization", "Bearer $it") } }
            .build()
        try {
            http.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw fehler(r.code, r.body?.string().orEmpty())
                r.body?.bytes() ?: ByteArray(0)
            }
        } catch (e: IOException) {
            throw ApiException(ApiException.NETWORK, "Die Instanz ist nicht erreichbar.", cause = e)
        }
    }

    suspend fun deleteHealthDocument(id: Long) = ohneAntwort("DELETE", "health/documents/$id/")

    suspend fun addHealthComment(checkId: Long, text: String): HealthComment =
        post("health/checks/$checkId/comments/", obj("text" to text))

    suspend fun deleteHealthComment(id: Long) = ohneAntwort("DELETE", "health/comments/$id/")

    suspend fun documentCategories(): Page<DocumentCategory> = get("health/document-categories/", "limit" to "200")

    suspend fun createDocumentCategory(name: String): DocumentCategory = post("health/document-categories/", obj("name" to name))

    suspend fun deleteDocumentCategory(id: Long) = ohneAntwort("DELETE", "health/document-categories/$id/")

    suspend fun vaccinations(limit: Int = 200, offset: Int = 0): Page<Vaccination> =
        get("health/vaccinations/", "limit" to limit.toString(), "offset" to offset.toString())

    suspend fun createVaccination(patch: VaccinationPatch): Vaccination = post("health/vaccinations/", patch.alsJson())

    suspend fun updateVaccination(id: Long, patch: VaccinationPatch): Vaccination =
        send("PATCH", "health/vaccinations/$id/", patch.alsJson())

    suspend fun deleteVaccination(id: Long) = ohneAntwort("DELETE", "health/vaccinations/$id/")

    suspend fun labs(limit: Int = 200, offset: Int = 0): LabOverview =
        get("health/labs/", "limit" to limit.toString(), "offset" to offset.toString())

    suspend fun labTrend(name: String): LabTrend = get("health/labs/trend/", "name" to name)

    suspend fun addLab(patch: LabPatch): LabMeasurement = post("health/labs/", patch.alsJson())

    /** Messung am Arztbesuch erfassen (Herkunft = der Besuch). */
    suspend fun addLabToCheck(checkId: Long, patch: LabPatch): LabMeasurement = post("health/checks/$checkId/labs/", patch.alsJson())

    suspend fun updateLab(id: Long, patch: LabPatch): LabMeasurement = send("PATCH", "health/labs/$id/", patch.alsJson())

    suspend fun deleteLab(id: Long) = ohneAntwort("DELETE", "health/labs/$id/")

    /** Die abgelegte KI-Einordnung (nur lesen). */
    suspend fun labAnalysis(): LabAnalysis = get("health/labs/analysis/")

    // ── Health: Training und Ernährungsampel (Phase 6) ──────────────────

    /** Einheiten, neueste zuerst; [from]/[to] als `JJJJ-MM-TT`. Ist das Training im Profil aus, antwortet der Server mit 403 `training_disabled`. */
    suspend fun trainings(from: String? = null, to: String? = null, limit: Int = 200, offset: Int = 0): Page<TrainingSession> =
        get("health/trainings/", *buildList {
            add("limit" to limit.toString()); add("offset" to offset.toString())
            from?.let { add("from" to it) }; to?.let { add("to" to it) }
        }.toTypedArray())

    suspend fun addTraining(patch: TrainingPatch): TrainingSession = post("health/trainings/", patch.alsJson())

    suspend fun updateTraining(id: Long, patch: TrainingPatch): TrainingSession = send("PATCH", "health/trainings/$id/", patch.alsJson())

    suspend fun deleteTraining(id: Long) = ohneAntwort("DELETE", "health/trainings/$id/")

    suspend fun trainingTemplates(): Page<TrainingTemplate> = get("health/training-templates/", "limit" to "200")

    suspend fun createTrainingTemplate(patch: TrainingTemplatePatch): TrainingTemplate = post("health/training-templates/", patch.alsJson())

    suspend fun updateTrainingTemplate(id: Long, patch: TrainingTemplatePatch): TrainingTemplate =
        send("PATCH", "health/training-templates/$id/", patch.alsJson())

    suspend fun deleteTrainingTemplate(id: Long) = ohneAntwort("DELETE", "health/training-templates/$id/")

    suspend fun applyTrainingTemplate(id: Long, date: String): TrainingSession = post("health/training-templates/$id/apply/$date/", null)

    suspend fun trainingGoals(): TrainingGoals = get("health/training-goals/")

    suspend fun setTrainingGoals(patch: TrainingGoalsPatch): TrainingGoals = send("PUT", "health/training-goals/", patch.alsJson())

    /** Wochenrückblick; [week] ist ein beliebiger Tag der Woche, [month] `JJJJ-MM`. */
    suspend fun trainingReview(week: String? = null, month: String? = null): TrainingReview =
        get("health/training/review/", *buildList {
            week?.let { add("week" to it) }; month?.let { add("month" to it) }
        }.toTypedArray())

    /** Ernährungsampel einer Woche; [source] ist `tracker` oder `plan`. */
    suspend fun trafficLight(week: String? = null, source: String = "tracker"): TrafficLight =
        get("health/traffic-light/", *buildList {
            add("source" to source); week?.let { add("week" to it) }
        }.toTypedArray())

    // ── Teilen, Export, Benachrichtigungen (Phase 7) ────────────────────

    /** Benutzer, mit denen sich teilen lässt (ohne dich selbst); [q] sucht in Benutzername und Nickname. */
    suspend fun shareUsers(q: String = "", limit: Int = 200): Page<ShareUser> =
        get("users/", *buildList { add("limit" to limit.toString()); if (q.isNotBlank()) add("q" to q.trim()) }.toTypedArray())

    suspend fun listSharing(key: String): SharingState = get("shopping-lists/$key/sharing/")

    /** Ersetzt die Freigabe der Liste (nur der Besitzer). */
    suspend fun setListSharing(key: String, userIds: List<Long>): SharingState =
        send("PUT", "shopping-lists/$key/sharing/", userIdsJson(userIds))

    suspend fun oweMeSharing(key: String): SharingState = get("oweme/accounts/$key/sharing/")

    suspend fun setOweMeSharing(key: String, userIds: List<Long>): SharingState =
        send("PUT", "oweme/accounts/$key/sharing/", userIdsJson(userIds))

    /** Kontoauszug als CSV (Semikolon, mit BOM) wie im Web. */
    suspend fun exportOweMe(key: String): ByteArray = herunterladen("oweme/accounts/$key/export/")

    suspend fun shareRecipe(key: String, userIds: List<Long>): RecipeShareResult =
        post("recipes/$key/share/", userIdsJson(userIds))

    suspend fun recipeOffers(): Page<RecipeOffer> = get("recipe-shares/", "limit" to "200")

    /** Übernimmt das Angebot als eigene Kopie. */
    suspend fun acceptRecipeOffer(id: Long): RecipeDetail = post("recipe-shares/$id/accept/", null)

    suspend fun declineRecipeOffer(id: Long) { ausfuehren(anfrage("POST", "recipe-shares/$id/decline/", null)) }

    /** Meldungen, neueste zuerst. Der erste Abruf des Tages lässt den Server fällige OweMe-Erinnerungen erzeugen. */
    suspend fun notifications(unreadOnly: Boolean = false, limit: Int = 100): NotificationPage =
        get("notifications/", *buildList { add("limit" to limit.toString()); if (unreadOnly) add("unread" to "1") }.toTypedArray())

    suspend fun unreadCount(): Int = get<UnreadCount>("notifications/unread-count/").unreadCount

    suspend fun markNotificationRead(id: Long): AppNotification = post("notifications/$id/read/", null)

    suspend fun markAllNotificationsRead(): Int = post<MarkedCount>("notifications/read-all/", null).marked

    suspend fun deleteNotification(id: Long) = ohneAntwort("DELETE", "notifications/$id/")

    private fun userIdsJson(ids: List<Long>): JsonObject =
        JsonObject(mapOf("user_ids" to JsonArray(ids.distinct().map { JsonPrimitive(it) })))

    // ── Xplorer: Reisen (API 0.94.1036 ff.) ───────────────────────────────

    suspend fun trips(status: String = ""): Page<Reise> =
        get("xplorer/trips/", *buildList { add("limit" to "200"); if (status.isNotBlank()) add("status" to status) }.toTypedArray())

    suspend fun trip(key: String): Reise = get("xplorer/trips/$key/")

    suspend fun createTrip(patch: ReisePatch): Reise = post("xplorer/trips/", patch.alsJson())

    suspend fun updateTrip(key: String, patch: ReisePatch): Reise = send("PATCH", "xplorer/trips/$key/", patch.alsJson())

    suspend fun deleteTrip(key: String) = ohneAntwort("DELETE", "xplorer/trips/$key/")

    suspend fun tripToday(key: String): ReiseHeute = get("xplorer/trips/$key/today/")

    suspend fun tripSharing(key: String): ReiseFreigabe = get("xplorer/trips/$key/sharing/")

    suspend fun setTripSharing(key: String, editorIds: List<Long>, viewerIds: List<Long>): ReiseFreigabe =
        send("PUT", "xplorer/trips/$key/sharing/", JsonObject(mapOf(
            "editor_ids" to JsonArray(editorIds.distinct().map { JsonPrimitive(it) }),
            "viewer_ids" to JsonArray(viewerIds.distinct().map { JsonPrimitive(it) }),
        )))

    suspend fun addDay(key: String): ReiseTag = post("xplorer/trips/$key/days/", null)

    suspend fun generateDays(key: String): ReiseTageErzeugt = post("xplorer/trips/$key/days/generate/", null)

    suspend fun updateDay(key: String, dayId: Long, patch: TagPatch): ReiseTag = send("PATCH", "xplorer/trips/$key/days/$dayId/", patch.alsJson())

    suspend fun deleteDay(key: String, dayId: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/days/$dayId/")

    /** [up] = einen Tag nach vorn. */
    suspend fun moveDay(key: String, dayId: Long, up: Boolean) {
        ausfuehren(anfrage("POST", "xplorer/trips/$key/days/$dayId/move/", obj("direction" to if (up) "up" else "down")))
    }

    suspend fun addStop(key: String, dayId: Long, patch: StoppPatch): ReiseStopp = post("xplorer/trips/$key/days/$dayId/stops/", patch.alsJson())

    suspend fun updateStop(key: String, stopId: Long, patch: StoppPatch): ReiseStopp = send("PATCH", "xplorer/trips/$key/stops/$stopId/", patch.alsJson())

    suspend fun deleteStop(key: String, stopId: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/stops/$stopId/")

    suspend fun moveStop(key: String, stopId: Long, up: Boolean) {
        ausfuehren(anfrage("POST", "xplorer/trips/$key/stops/$stopId/move/", obj("direction" to if (up) "up" else "down")))
    }

    suspend fun addLeg(key: String, patch: EtappePatch): ReiseEtappe = post("xplorer/trips/$key/legs/", patch.alsJson())

    suspend fun updateLeg(key: String, legId: Long, patch: EtappePatch): ReiseEtappe = send("PATCH", "xplorer/trips/$key/legs/$legId/", patch.alsJson())

    suspend fun deleteLeg(key: String, legId: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/legs/$legId/")

    suspend fun addLodging(key: String, patch: UnterkunftPatch): ReiseUnterkunft = post("xplorer/trips/$key/lodgings/", patch.alsJson())

    suspend fun updateLodging(key: String, id: Long, patch: UnterkunftPatch): ReiseUnterkunft =
        send("PATCH", "xplorer/trips/$key/lodgings/$id/", patch.alsJson())

    suspend fun deleteLodging(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/lodgings/$id/")

    suspend fun guestLink(key: String): GastLink = get("xplorer/trips/$key/guest-link/")

    /** Neuer Link; [until] null = Vorgabe des Servers, [ohneAblauf] = ohne Ablaufdatum. */
    suspend fun createGuestLink(key: String, until: String? = null, ohneAblauf: Boolean = false): GastLink =
        post("xplorer/trips/$key/guest-link/", when {
            ohneAblauf -> JsonObject(mapOf("until" to JsonNull))
            until != null -> obj("until" to until)
            else -> null
        })

    suspend fun revokeGuestLink(key: String) = ohneAntwort("DELETE", "xplorer/trips/$key/guest-link/")

    suspend fun tripReminders(key: String): Boolean = get<JsonObject>("xplorer/trips/$key/reminders/")["enabled"]?.jsonPrimitive?.booleanOrNull ?: true

    suspend fun setTripReminders(key: String, an: Boolean) {
        ausfuehren(anfrage("PUT", "xplorer/trips/$key/reminders/", JsonObject(mapOf("enabled" to JsonPrimitive(an)))))
    }

    /** Die Reisemappe als PDF; [abschnitte] aus plan, lodging, packing, budget. */
    suspend fun tripDossier(key: String, abschnitte: List<String>): ByteArray =
        herunterladen("xplorer/trips/$key/dossier/?sections=${abschnitte.joinToString(",")}")

    suspend fun tripWeather(key: String): ReiseWetter = get("xplorer/trips/$key/weather/")

    // Packliste

    suspend fun packing(key: String): Packliste = get("xplorer/trips/$key/packing/")

    suspend fun addPackItem(key: String, patch: PackPatch): PackStueck = post("xplorer/trips/$key/packing/", patch.alsJson())

    suspend fun updatePackItem(key: String, id: Long, patch: PackPatch): PackStueck = send("PATCH", "xplorer/trips/$key/packing/$id/", patch.alsJson())

    suspend fun deletePackItem(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/packing/$id/")

    suspend fun togglePacked(key: String, id: Long): PackStueck = post("xplorer/trips/$key/packing/$id/toggle/", null)

    suspend fun toggleToBuy(key: String, id: Long): PackStueck = post("xplorer/trips/$key/packing/$id/to-buy/", null)

    suspend fun packTemplates(key: String): PackVorlagen = get("xplorer/trips/$key/packing/templates/")

    suspend fun applyPackTemplate(key: String, templateId: String): PackAnwendung =
        post("xplorer/trips/$key/packing/templates/apply/", obj("template" to templateId))

    suspend fun savePackTemplate(key: String, name: String) {
        ausfuehren(anfrage("POST", "xplorer/trips/$key/packing/templates/", obj("name" to name)))
    }

    suspend fun deletePackTemplate(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/packing/templates/$id/")

    suspend fun packWeatherSuggestions(key: String): PackWetter = post("xplorer/trips/$key/packing/weather-suggestions/", null)

    // Ideenpool

    suspend fun ideas(key: String): Ideen = get("xplorer/trips/$key/ideas/")

    suspend fun addIdea(key: String, patch: IdeePatch): Idee = post("xplorer/trips/$key/ideas/", patch.alsJson())

    suspend fun updateIdea(key: String, id: Long, patch: IdeePatch): Idee = send("PATCH", "xplorer/trips/$key/ideas/$id/", patch.alsJson())

    suspend fun deleteIdea(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/ideas/$id/")

    /** [wert]: up, down oder none. */
    suspend fun voteIdea(key: String, id: Long, wert: String): Idee = post("xplorer/trips/$key/ideas/$id/vote/", obj("value" to wert))

    suspend fun adoptIdea(key: String, id: Long, dayId: Long): IdeeUebernommen =
        post("xplorer/trips/$key/ideas/$id/adopt/", JsonObject(mapOf("day_id" to JsonPrimitive(dayId))))

    /** [aktion]: drop oder reopen. */
    suspend fun ideaStatus(key: String, id: Long, aktion: String): Idee = post("xplorer/trips/$key/ideas/$id/status/", obj("action" to aktion))

    // Budget und Abrechnung

    suspend fun budget(key: String): Budget = get("xplorer/trips/$key/budget/")

    suspend fun settlement(key: String): Abrechnung = get("xplorer/trips/$key/settlement/")

    suspend fun addCost(key: String, patch: KostenPatch): Kosten = post("xplorer/trips/$key/costs/", patch.alsJson())

    suspend fun updateCost(key: String, id: Long, patch: KostenPatch): Kosten = send("PATCH", "xplorer/trips/$key/costs/$id/", patch.alsJson())

    suspend fun deleteCost(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/costs/$id/")

    // Dokumente

    suspend fun tripDocuments(key: String): ReiseDokumente = get("xplorer/trips/$key/documents/")

    suspend fun uploadTripDocument(
        key: String, datei: ByteArray, dateiname: String, mimeType: String, title: String, kind: String, validUntil: String?, shared: Boolean,
    ): ReiseDokument {
        val teile = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", dateiname, datei.toRequestBody(mimeType.toMediaType()))
            .addFormDataPart("title", title)
            .addFormDataPart("kind", kind)
            .addFormDataPart("shared", if (shared) "true" else "false")
            .apply { if (!validUntil.isNullOrBlank()) addFormDataPart("valid_until", validUntil) }
            .build()
        val url = basis.newBuilder().addPathSegments("api/v1/xplorer/trips/$key/documents/").build()
        val request = Request.Builder().url(url).post(teile).header("Accept", "application/json")
            .apply { token()?.let { header("Authorization", "Bearer $it") } }
            .build()
        return antwort(request)
    }

    suspend fun updateTripDocument(key: String, id: Long, titel: String, kind: String, validUntil: String?, note: String, shared: Boolean): ReiseDokument =
        send("PATCH", "xplorer/trips/$key/documents/$id/", JsonObject(mapOf(
            "title" to JsonPrimitive(titel), "kind" to JsonPrimitive(kind), "valid_until" to (validUntil?.let { JsonPrimitive(it) } ?: JsonNull),
            "note" to JsonPrimitive(note), "shared" to JsonPrimitive(shared),
        )))

    suspend fun deleteTripDocument(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/documents/$id/")

    suspend fun downloadTripDocument(key: String, id: Long): ByteArray = herunterladen("xplorer/trips/$key/documents/$id/file/")

    // Tagebuch

    suspend fun journal(key: String): Page<TagebuchEintrag> = get("xplorer/trips/$key/journal/", "limit" to "200")

    suspend fun addJournal(key: String, patch: TagebuchPatch): TagebuchEintrag = post("xplorer/trips/$key/journal/", patch.alsJson())

    suspend fun updateJournal(key: String, id: Long, patch: TagebuchPatch): TagebuchEintrag = send("PATCH", "xplorer/trips/$key/journal/$id/", patch.alsJson())

    suspend fun deleteJournal(key: String, id: Long) = ohneAntwort("DELETE", "xplorer/trips/$key/journal/$id/")

    // Live-Standort

    suspend fun live(key: String): LiveZustand = get("xplorer/trips/$key/live/")

    suspend fun startLive(key: String, hours: Int): LiveZustand = post("xplorer/trips/$key/live/", JsonObject(mapOf("hours" to JsonPrimitive(hours))))

    suspend fun stopLive(key: String) = ohneAntwort("DELETE", "xplorer/trips/$key/live/")

    /** Meldet die Position; bei 409 `sharing_off` ist das Teilen beendet. */
    suspend fun reportLive(key: String, lat: Double, lon: Double, genauigkeitM: Double?): LiveZustand =
        post("xplorer/trips/$key/live/position/", JsonObject(buildMap {
            put("latitude", JsonPrimitive(lat)); put("longitude", JsonPrimitive(lon))
            genauigkeitM?.let { put("accuracy_m", JsonPrimitive(it)) }
        }))

    // Reiseziele

    suspend fun countries(): List<Land> = get<Page<Land>>("xplorer/countries/").results

    suspend fun destinations(): Page<Reiseziel> = get("xplorer/destinations/", "limit" to "300")

    suspend fun destination(key: String): ReisezielDetail = get("xplorer/destinations/$key/")

    suspend fun createDestination(code: String): ReisezielDetail = post("xplorer/destinations/", obj("country_code" to code))

    suspend fun setDestinationNote(key: String, note: String): ReisezielDetail = send("PATCH", "xplorer/destinations/$key/", obj("note" to note))

    suspend fun refreshDestination(key: String): ReisezielDetail = post("xplorer/destinations/$key/refresh/", null)

    suspend fun destinationClimate(key: String): ReisezielDetail = post("xplorer/destinations/$key/climate/", null)

    suspend fun deleteDestination(key: String) = ohneAntwort("DELETE", "xplorer/destinations/$key/")

    // Wetter einer Wanderung, Orte suchen

    suspend fun tourWeather(key: String, date: String? = null, start: String? = null): TourWetter =
        get("xplorer/tours/$key/weather/", *buildList { date?.let { add("date" to it) }; start?.let { add("start" to it) } }.toTypedArray())

    suspend fun searchPlaces(q: String): List<OrtTreffer> = get<OrtSuche>("xplorer/places/search/", "q" to q).results

    // KI für Xplorer: erst die Vorschau (was gesendet wird), dann nach Bestätigung die Anfrage

    private fun wunschQuery(wish: String) = if (wish.isBlank()) emptyArray<Pair<String, String>>() else arrayOf("wish" to wish.trim())

    private fun bestaetigt(wish: String = ""): JsonObject =
        JsonObject(buildMap { put("confirmed", JsonPrimitive(true)); if (wish.isNotBlank()) put("wish", JsonPrimitive(wish.trim())) })

    suspend fun packAiPreview(key: String, wish: String = ""): String =
        get<KiVorschau>("xplorer/trips/$key/packing/ai/", *wunschQuery(wish)).requestPreview.text

    suspend fun packAi(key: String, wish: String = ""): List<PackVorschlag> =
        post<PackVorschlaege>("xplorer/trips/$key/packing/ai/", bestaetigt(wish)).suggestions

    suspend fun packAiAdopt(key: String, items: List<PackVorschlag>): KiUebernommen =
        post("xplorer/trips/$key/packing/ai/adopt/", JsonObject(mapOf("items" to JsonArray(items.map {
            JsonObject(mapOf("name" to JsonPrimitive(it.name), "quantity" to JsonPrimitive(it.quantity), "category" to JsonPrimitive(it.category)))
        }))))

    suspend fun ideaAiPreview(key: String, wish: String = ""): String =
        get<KiVorschau>("xplorer/trips/$key/ideas/ai/", *wunschQuery(wish)).requestPreview.text

    suspend fun ideaAi(key: String, wish: String = ""): List<IdeeVorschlag> =
        post<IdeeVorschlaege>("xplorer/trips/$key/ideas/ai/", bestaetigt(wish)).suggestions

    suspend fun ideaAiAdopt(key: String, ideen: List<IdeeVorschlag>): KiUebernommen =
        post("xplorer/trips/$key/ideas/ai/adopt/", JsonObject(mapOf("ideas" to JsonArray(ideen.map {
            JsonObject(mapOf("title" to JsonPrimitive(it.title), "kind" to JsonPrimitive(it.kind), "place" to JsonPrimitive(it.place), "note" to JsonPrimitive(it.note)))
        }))))

    suspend fun destinationAiPreview(key: String): String = get<KiVorschau>("xplorer/destinations/$key/ai-summary/").requestPreview.text

    suspend fun destinationAi(key: String): String =
        post<JsonObject>("xplorer/destinations/$key/ai-summary/", bestaetigt())["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()

    suspend fun destinationAiToNote(key: String, summary: String) {
        ausfuehren(anfrage("POST", "xplorer/destinations/$key/ai-summary/to-note/", obj("summary" to summary)))
    }

    suspend fun tourAiPreview(key: String): String = get<KiVorschau>("xplorer/tours/$key/ai-assessment/").requestPreview.text

    suspend fun tourAi(key: String): String =
        post<JsonObject>("xplorer/tours/$key/ai-assessment/", bestaetigt())["assessment"]?.jsonPrimitive?.contentOrNull.orEmpty()

    private suspend fun herunterladen(pfad: String): ByteArray = withContext(Dispatchers.IO) {
        val request = anfrage("GET", pfad, null).newBuilder().removeHeader("Accept").build()
        try {
            http.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw fehler(r.code, r.body?.string().orEmpty())
                r.body?.bytes() ?: ByteArray(0)
            }
        } catch (e: IOException) {
            throw ApiException(ApiException.NETWORK, "Die Instanz ist nicht erreichbar.", cause = e)
        }
    }

    // ── KI-Funktionen (Phase 7c) ────────────────────────────────────────

    private fun bestaetigt(vararg weitere: Pair<String, JsonElement>) =
        JsonObject(mapOf<String, JsonElement>("confirmed" to JsonPrimitive(true)) + weitere)

    /** Fordert die KI-Einordnung der Laborwerte an; [checksum] stammt aus [LabAnalysis.requestPreview] (sonst 409 `checksum_mismatch`). */
    suspend fun requestLabAnalysis(checksum: String): LabAnalysis =
        post("health/labs/analysis/", bestaetigt("checksum" to JsonPrimitive(checksum)))

    suspend fun requestTrainingReview(week: String): AiText =
        post<TrainingReviewResponse>("health/training/review/", bestaetigt("week" to JsonPrimitive(week))).review

    suspend fun requestTrafficAdvice(week: String, source: String): TrafficAdvice =
        post<TrafficAdviceResponse>(
            "health/traffic-light/", bestaetigt("week" to JsonPrimitive(week), "source" to JsonPrimitive(source)),
        ).advice

    /** Schätzt die Nährwerte einer Mahlzeit; liefert sie mit den neuen Werten zurück. */
    suspend fun estimateEntryNutrients(id: Long): NutrientEstimate = post("health/calorie-entries/$id/estimate-nutrients/", bestaetigt())

    /** Schätzt alles an diesem Tag (`JJJJ-MM-TT`), was noch keine Nährwerte hat. */
    suspend fun estimateDayNutrients(date: String): NutrientEstimate = post("health/calories/$date/estimate-nutrients/", bestaetigt())

    /** Nimmt eine Schätzung wieder zurück. */
    suspend fun discardEntryEstimate(id: Long): CalorieEntry = send("DELETE", "health/calorie-entries/$id/estimate-nutrients/", null)

    /** Rezeptvorschlag aus Zutaten; speichert nichts. [servings] 1 bis 99, [note] höchstens 300 Zeichen. */
    suspend fun generateRecipe(ingredientsText: String, servings: Int = 2, note: String = ""): GeneratedRecipe =
        post<GeneratedRecipeResponse>(
            "recipes/ai/generate/",
            bestaetigt(
                "ingredients_text" to JsonPrimitive(ingredientsText),
                "servings" to JsonPrimitive(servings),
                "note" to JsonPrimitive(note),
            ),
        ).recipe

    /** Nährwerte je Portion aus Titel und Zutaten (noch nicht gespeichert). */
    suspend fun estimateRecipeNutrition(title: String, ingredients: List<IngredientInput>, servings: Int): NutritionEstimate =
        post<NutritionEstimateResponse>(
            "recipes/ai/estimate-nutrition/",
            bestaetigt(
                "title" to JsonPrimitive(title),
                "servings" to JsonPrimitive(servings),
                "ingredients" to JsonArray(ingredients.map {
                    JsonObject(mapOf(
                        "name" to JsonPrimitive(it.name),
                        "amount" to (it.amount?.let(::JsonPrimitive) ?: JsonNull),
                        "unit" to JsonPrimitive(it.unit),
                    ))
                }),
            ),
        ).nutrition

    // ── Download Center ─────────────────────────────────────────────────

    /** Die sichtbaren Downloads nach Typ, Kategorie und Titel; [type] und [category] sind Nummern aus [DownloadPage.types]/[DownloadPage.categories]. */
    suspend fun downloads(q: String = "", type: Long? = null, category: Long? = null, limit: Int = 100, offset: Int = 0): DownloadPage =
        get("downloads/", *buildList {
            add("limit" to limit.toString()); add("offset" to offset.toString())
            if (q.isNotBlank()) add("q" to q.trim())
            type?.let { add("type" to it.toString()) }
            category?.let { add("category" to it.toString()) }
        }.toTypedArray())

    suspend fun download(key: String): DownloadItem = get("downloads/$key/")

    /**
     * Lädt die Datei streamend in [ziel] (ohne sie im Speicher zu halten; Dateien können Gigabyte groß sein), meldet den
     * Fortschritt in Bytes und liefert Größe und SHA-256 des Empfangenen. Der Aufrufer vergleicht mit [DownloadItem.sha256].
     * Der Abruf wird auf dem Server gezählt; er lässt sich nicht fortsetzen (kein Range). Schließt [ziel] nicht.
     */
    suspend fun downloadFile(key: String, ziel: java.io.OutputStream, onProgress: (Long) -> Unit = {}): DownloadResult =
        withContext(Dispatchers.IO) {
            val request = anfrage("GET", "downloads/$key/file/", null).newBuilder().removeHeader("Accept").build()
            try {
                http.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) throw fehler(r.code, r.body?.string().orEmpty())
                    val quelle = r.body?.byteStream() ?: throw ApiException(ApiException.BAD_RESPONSE, "Die Antwort enthält keine Datei.", r.code)
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                    val puffer = ByteArray(64 * 1024)
                    var gesamt = 0L
                    while (true) {
                        val n = quelle.read(puffer)
                        if (n < 0) break
                        ensureActive()
                        digest.update(puffer, 0, n)
                        ziel.write(puffer, 0, n)
                        gesamt += n
                        onProgress(gesamt)
                    }
                    ziel.flush()
                    DownloadResult(gesamt, digest.digest().joinToString("") { "%02x".format(it) })
                }
            } catch (e: IOException) {
                throw ApiException(ApiException.NETWORK, "Die Übertragung wurde unterbrochen.", cause = e)
            }
        }

    // ── Aufgaben (Vorschlag docs/API_AUFGABEN.md) ───────────────────────

    /**
     * Aufgaben einer Ansicht: [view] `mine` (Standard), `assigned` oder `archive`. Filter [due] (`overdue`, `today`, `week`, `none`)
     * und [priority] (`low`, `normal`, `high`) gelten zugleich; [q] sucht in Titel und Notiz.
     */
    suspend fun tasks(
        view: String = "mine", q: String = "", due: String = "", priority: String = "", limit: Int = 200, offset: Int = 0,
    ): TaskPage = get("tasks/", *buildList {
        add("view" to view); add("limit" to limit.toString()); add("offset" to offset.toString())
        if (q.isNotBlank()) add("q" to q.trim())
        if (due.isNotBlank()) add("due" to due)
        if (priority.isNotBlank()) add("priority" to priority)
    }.toTypedArray())

    suspend fun task(key: String): Task = get("tasks/$key/")

    suspend fun createTask(patch: TaskPatch): Task = post("tasks/", patch.alsJson())

    suspend fun updateTask(key: String, patch: TaskPatch): Task = send("PATCH", "tasks/$key/", patch.alsJson())

    suspend fun deleteTask(key: String) = ohneAntwort("DELETE", "tasks/$key/")

    /** Abhaken (idempotent). Bei einer Wiederholung kommt die Folgeaufgabe in [TaskCompletion.next] mit. */
    suspend fun completeTask(key: String): TaskCompletion = post("tasks/$key/complete/", null)

    suspend fun reopenTask(key: String): Task = post("tasks/$key/reopen/", null)

    // ── Xplorer: Wanderungen ────────────────────────────────────────────

    /** Die eigenen und mit dir geteilten Wanderungen; [status] `idea`, `planned` oder `done` filtert. */
    suspend fun tours(status: String = "", limit: Int = 200, offset: Int = 0): Page<Tour> =
        get("xplorer/tours/", *buildList {
            add("limit" to limit.toString()); add("offset" to offset.toString())
            if (status.isNotBlank()) add("status" to status)
        }.toTypedArray())

    suspend fun tour(key: String): Tour = get("xplorer/tours/$key/")

    suspend fun createTour(patch: TourPatch): Tour = post("xplorer/tours/", patch.alsJson())

    suspend fun updateTour(key: String, patch: TourPatch): Tour = send("PATCH", "xplorer/tours/$key/", patch.alsJson())

    suspend fun deleteTour(key: String) = ohneAntwort("DELETE", "xplorer/tours/$key/")

    /** Ersetzt alle Wegpunkte (höchstens 500). [revision] ist der Stand aus dem Laden; sonst 409 `conflict`. */
    suspend fun setTourPoints(key: String, revision: Int, punkte: List<TourPoint>): Tour =
        send("PUT", "xplorer/tours/$key/points/", JsonObject(mapOf(
            "revision" to JsonPrimitive(revision),
            "points" to JsonArray(punkte.map {
                JsonObject(buildMap<String, JsonElement> {
                    put("latitude", JsonPrimitive(it.latitude))
                    put("longitude", JsonPrimitive(it.longitude))
                    it.elevation?.let { h -> put("elevation", JsonPrimitive(h)) }
                    put("name", JsonPrimitive(it.name))
                    put("routed", JsonPrimitive(it.routed))
                })
            }),
        )))

    /** Legt aus dem GPX-Text eine neue Wanderung an (höchstens 8 MB und 500 Punkte; Größeres wird ausgedünnt). */
    suspend fun importGpx(gpx: String, filename: String = "import.gpx"): Tour =
        post("xplorer/tours/import-gpx/", obj("gpx" to gpx, "filename" to filename))

    /** Die Wanderung als GPX-Text. */
    suspend fun tourGpx(key: String): String = String(herunterladen("xplorer/tours/$key/gpx/"), Charsets.UTF_8)

    /** Sendet die Wanderung als Training an dein Health ([date] nicht in der Zukunft, [minutes] 1–1440, [intensity] `locker`/`mittel`/`intensiv`). */
    suspend fun sendTourAsTraining(key: String, date: String, minutes: Int, intensity: String = "mittel"): TourTrainingResult =
        post("xplorer/tours/$key/training/", JsonObject(mapOf(
            "date" to JsonPrimitive(date), "minutes" to JsonPrimitive(minutes), "intensity" to JsonPrimitive(intensity),
        )))

    /** Eine Kartenkachel (PNG) aus dem Zwischenspeicher der Instanz; [source] `opentopo`, `osm` oder `wanderwege`. */
    suspend fun tile(source: String, z: Int, x: Int, y: Int): ByteArray = herunterladen("xplorer/tiles/$source/$z/$x/$y/")

    /** Vorschau eines Offline-Ausschnitts um die Wanderung; holt nichts. */
    suspend fun tourOfflinePlan(key: String, source: String = "opentopo", zoomMin: Int = 10, zoomMax: Int? = null, art: String = "tours"): OfflinePlan =
        get("xplorer/$art/$key/offline-map/", *buildList {
            add("source" to source); add("zoom_min" to zoomMin.toString())
            zoomMax?.let { add("zoom_max" to it.toString()) }
        }.toTypedArray())

    /**
     * Holt den Offline-Ausschnitt als ZIP (`tiles/z/x/y.png`) und schreibt ihn streamend in [ziel]. Höchstens 250 Kacheln
     * (400 `too_many_tiles`), ein Ausschnitt je Nutzer alle fünf Minuten (429 `rate_limited`).
     */
    suspend fun downloadTourOfflineMap(key: String, source: String, zoomMin: Int, zoomMax: Int, ziel: java.io.OutputStream, art: String = "tours"): Long =
        withContext(Dispatchers.IO) {
            val body = JsonObject(mapOf("source" to JsonPrimitive(source), "zoom_min" to JsonPrimitive(zoomMin), "zoom_max" to JsonPrimitive(zoomMax)))
            val request = anfrage("POST", "xplorer/$art/$key/offline-map/", body).newBuilder().removeHeader("Accept").build()
            try {
                http.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) throw fehler(r.code, r.body?.string().orEmpty())
                    val quelle = r.body?.byteStream() ?: throw ApiException(ApiException.BAD_RESPONSE, "Die Antwort enthält keine Datei.", r.code)
                    val puffer = ByteArray(64 * 1024)
                    var gesamt = 0L
                    while (true) {
                        val n = quelle.read(puffer)
                        if (n < 0) break
                        ensureActive()
                        ziel.write(puffer, 0, n)
                        gesamt += n
                    }
                    ziel.flush()
                    gesamt
                }
            } catch (e: IOException) {
                throw ApiException(ApiException.NETWORK, "Die Übertragung wurde unterbrochen.", cause = e)
            }
        }

    private fun rezeptAbfrage(q: String, categories: List<String>, limit: Int, offset: Int): Array<Pair<String, String>> =
        buildList {
            add("limit" to limit.toString())
            add("offset" to offset.toString())
            if (q.isNotBlank()) add("q" to q.trim())
            categories.forEach { add("category" to it) }
        }.toTypedArray()

    // ── Technik ─────────────────────────────────────────────────────────

    private suspend inline fun <reified T> get(pfad: String, vararg query: Pair<String, String>): T =
        antwort(anfrage("GET", pfad, null, query.toList()))

    private suspend inline fun <reified T> post(pfad: String, body: JsonObject?, mitToken: Boolean = true): T =
        antwort(anfrage("POST", pfad, body, mitToken = mitToken))

    private suspend inline fun <reified T> send(methode: String, pfad: String, body: JsonObject?): T =
        antwort(anfrage(methode, pfad, body))

    private suspend fun ohneAntwort(methode: String, pfad: String) {
        ausfuehren(anfrage(methode, pfad, null))
    }

    private suspend inline fun <reified T> antwort(request: Request): T {
        val (status, text) = ausfuehren(request)
        return try {
            JSON.decodeFromString<T>(text)
        } catch (e: Exception) {
            throw ApiException(ApiException.BAD_RESPONSE, "Unerwartete Antwort der Instanz.", status, cause = e)
        }
    }

    private fun anfrage(
        methode: String,
        pfad: String,
        body: JsonObject?,
        query: List<Pair<String, String>> = emptyList(),
        mitToken: Boolean = true,
    ): Request {
        val url = basis.newBuilder().addPathSegments("api/v1/$pfad").apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val rumpf = when {
            body != null -> JSON.encodeToString(JsonObject.serializer(), body).toRequestBody(JSON_TYP)
            methode == "GET" || methode == "DELETE" -> null
            else -> "".toRequestBody(null) // POST ohne Inhalt
        }
        return Request.Builder().url(url).method(methode, rumpf)
            .header("Accept", "application/json")
            .apply { if (mitToken) token()?.let { header("Authorization", "Bearer $it") } }
            .build()
    }

    /**
     * Führt die Anfrage aus und liest den Antworttext **vollständig im IO-Kontext**: Wer den Text erst
     * später liest, tut es auf dem Aufrufer-Thread, und Android wirft dort bei Netzwerkzugriff eine
     * `NetworkOnMainThreadException`. Fehlerantworten werden zu [ApiException]. Ergebnis: Status und Text.
     */
    private suspend fun ausfuehren(request: Request): Pair<Int, String> = withContext(Dispatchers.IO) {
        try {
            http.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw fehler(r.code, text)
                r.code to text
            }
        } catch (e: IOException) {
            throw ApiException(ApiException.NETWORK, "Die Instanz ist nicht erreichbar.", cause = e)
        }
    }

    private fun fehler(status: Int, text: String): ApiException {
        val fehler = runCatching { JSON.parseToJsonElement(text).jsonObject["error"]?.jsonObject }.getOrNull()
        if (fehler != null) {
            val felder = fehler["fields"]?.let { f ->
                runCatching {
                    f.jsonObject.mapValues { (_, v) -> (v as? kotlinx.serialization.json.JsonArray)?.map { it.jsonPrimitive.content }.orEmpty() }
                }.getOrNull()
            }.orEmpty()
            return ApiException(
                code = fehler["code"]?.jsonPrimitive?.contentOrNull ?: "error",
                message = fehler["message"]?.jsonPrimitive?.contentOrNull ?: "Fehler $status",
                httpStatus = status,
                fields = felder,
            )
        }
        // Keine JSON-Fehlerantwort: bei 404 gibt es die API auf dieser Instanz nicht (zu alter Stand oder falsche Adresse).
        return if (status == 404) {
            ApiException(ApiException.NO_API, "Diese Instanz unterstützt die App noch nicht.", 404)
        } else {
            ApiException("http_$status", "Unerwartete Antwort der Instanz ($status).", status)
        }
    }

    private fun obj(vararg paare: Pair<String, String?>): JsonObject =
        JsonObject(paare.associate { (k, v) -> k to (v?.let { JsonPrimitive(it) } ?: JsonNull) as JsonElement })

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true; explicitNulls = false }
        private val JSON_TYP = "application/json; charset=utf-8".toMediaType()

        fun standardHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            // Weiterleitungen würden bei POST den Inhalt verlieren; die API leitet nicht um.
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
