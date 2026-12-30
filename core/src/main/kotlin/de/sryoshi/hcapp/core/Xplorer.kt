package de.sryoshi.hcapp.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Xplorer: Wanderungen (API 0.94.1035 ff.) ────────────────────────────

object TourStatus {
    val alle = listOf("idea" to "Idee", "planned" to "Geplant", "done" to "Gegangen")
    fun label(code: String) = alle.firstOrNull { it.first == code }?.second ?: code
}

/** Schwierigkeit nach SAC-Skala. */
object TourDifficulty {
    val alle = listOf(
        "T1" to "T1 Wandern", "T2" to "T2 Bergwandern", "T3" to "T3 anspruchsvolles Bergwandern",
        "T4" to "T4 Alpinwandern", "T5" to "T5 anspruchsvolles Alpinwandern", "T6" to "T6 schwieriges Alpinwandern",
    )
}

@Serializable
data class TourStats(
    @SerialName("distance_m") val distanceM: Double? = null,
    @SerialName("ascent_m") val ascentM: Double? = null,
    @SerialName("descent_m") val descentM: Double? = null,
    @SerialName("max_elevation_m") val maxElevationM: Double? = null,
    @SerialName("walking_minutes") val walkingMinutes: Double? = null,
    @SerialName("walking_time") val walkingTime: String = "",
)

/** Ein Wegpunkt einer Wanderung. `routed: false` heißt gerade Linie zum Vorgänger. */
@Serializable
data class TourPoint(
    val latitude: Double,
    val longitude: Double,
    val elevation: Double? = null,
    val name: String = "",
    val routed: Boolean = true,
)

/** Wanderung; die Liste liefert nur die Angaben bis [stats], das Detail zusätzlich Wegpunkte, Linie und Höhenprofil. */
@Serializable
data class Tour(
    val key: String,
    val title: String,
    val status: String = "idea",
    val difficulty: String = "",
    val date: String? = null,
    val note: String = "",
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("can_edit") val canEdit: Boolean = false,
    val owner: ShareUser? = null,
    val stats: TourStats = TourStats(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    /** Bearbeitungsstand für das Ersetzen der Wegpunkte. */
    val revision: Int = 0,
    val points: List<TourPoint> = emptyList(),
    /** Die ganze Linie als `[lat, lon, Höhe?]`. */
    val line: List<List<Double?>> = emptyList(),
    /** Höhenprofil als `[Strecke_m, Höhe_m, lat, lon]`. */
    val profile: List<List<Double?>> = emptyList(),
    @SerialName("routing_service") val routingService: String = "",
    @SerialName("max_points") val maxPoints: Int = 500,
) {
    /** Die gemessene Zeit, wenn die Wanderung aufgezeichnet wurde (oder von Hand eingetragen ist). */
    val tatsaechlich: TatsaechlicheZeit? get() = TatsaechlicheZeit.lesen(note)

    /** Die Linie als Punkte (ohne Einträge ohne Koordinate). */
    val linie: List<GeoPunkt>
        get() = line.mapNotNull { k -> if (k.size >= 2 && k[0] != null && k[1] != null) GeoPunkt(k[0]!!, k[1]!!, k.getOrNull(2)) else null }
}

class TourPatch : FeldPatch() {
    fun title(v: String) = apply { text("title", v) }
    fun status(v: String) = apply { text("status", v) }
    /** `T1` bis `T6`; leer entfernt. */
    fun difficulty(v: String) = apply { text("difficulty", v) }
    fun date(iso: String?) = apply { text("date", iso) }
    fun note(v: String) = apply { text("note", v) }
}

@Serializable
data class TourTrainingResult(val created: Boolean = false)

/** Vorschau eines Offline-Kartenausschnitts: wie viele Kacheln, wie groß, passt er in die Grenze. */
@Serializable
data class OfflinePlan(
    val source: String = "",
    @SerialName("zoom_min") val zoomMin: Int = 10,
    @SerialName("zoom_max") val zoomMax: Int = 10,
    val tiles: Int = 0,
    @SerialName("size_mb") val sizeMb: Double = 0.0,
    val limit: Int = 250,
    val fits: Boolean = true,
    @SerialName("suggested_zmax") val suggestedZmax: Int? = null,
    val sources: List<String> = emptyList(),
    @SerialName("cooldown_seconds") val cooldownSeconds: Int = 300,
)
