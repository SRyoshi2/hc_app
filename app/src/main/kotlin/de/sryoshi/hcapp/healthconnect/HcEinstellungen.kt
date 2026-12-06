package de.sryoshi.hcapp.healthconnect

import android.content.Context

/**
 * Was zwischen dieser Instanz und Health Connect ausgetauscht wird. Alles ist **aus**, bis der Nutzer es einschaltet; je
 * Datenart getrennt nach Import (aus Health Connect nach HomeCenter) und Export (von HomeCenter nach Health Connect).
 * Die Einstellungen gelten je Instanz und liegen nur auf diesem Gerät.
 */
class HcEinstellungen(context: Context, private val instanzId: String) {
    private val prefs = context.applicationContext.getSharedPreferences("healthconnect", Context.MODE_PRIVATE)

    enum class Art(val schluessel: String, val titel: String) {
        GEWICHT("gewicht", "Gewicht und Körperfett"),
        TRAINING("training", "Training"),
        ERNAEHRUNG("ernaehrung", "Ernährung (Mahlzeiten)"),
    }

    private fun k(name: String) = "${instanzId}_$name"

    fun importieren(art: Art): Boolean = prefs.getBoolean(k("${art.schluessel}_import"), false)
    fun exportieren(art: Art): Boolean = prefs.getBoolean(k("${art.schluessel}_export"), false)
    fun setImport(art: Art, an: Boolean) = prefs.edit().putBoolean(k("${art.schluessel}_import"), an).apply()
    fun setExport(art: Art, an: Boolean) = prefs.edit().putBoolean(k("${art.schluessel}_export"), an).apply()

    fun aktiv(art: Art): Boolean = importieren(art) || exportieren(art)
    val irgendetwasAktiv: Boolean get() = Art.entries.any(::aktiv)

    /** Zeitraum in Tagen, der bei jedem Abgleich betrachtet wird (7, 30 oder 90). */
    var tage: Int
        get() = prefs.getInt(k("tage"), 30)
        set(wert) = prefs.edit().putInt(k("tage"), wert).apply()

    /** Zeitpunkt (ms) und Kurzbericht des letzten Abgleichs. */
    var letzterAbgleich: Long
        get() = prefs.getLong(k("zuletzt"), 0L)
        set(wert) = prefs.edit().putLong(k("zuletzt"), wert).apply()

    var letzterBericht: String
        get() = prefs.getString(k("bericht"), "").orEmpty()
        set(wert) = prefs.edit().putString(k("bericht"), wert).apply()

    // ── Gedächtnis des Abgleichs ────────────────────────────────────────

    /** Schon verarbeitete Datensätze aus Health Connect (Kennungen): sie werden nicht ein zweites Mal übernommen, auch wenn der Nutzer den Eintrag in HomeCenter gelöscht hat. */
    fun verarbeitet(kennung: String): Boolean = kennung in prefs.getStringSet(k("verarbeitet"), emptySet()).orEmpty()

    fun merkeVerarbeitet(kennungen: Collection<String>) {
        if (kennungen.isEmpty()) return
        val alle = prefs.getStringSet(k("verarbeitet"), emptySet()).orEmpty().toMutableSet().apply { addAll(kennungen) }
        // Begrenzen: ältere Kennungen verlieren sich, die Zeiträume des Abgleichs sind ohnehin kurz.
        val begrenzt = if (alle.size > GRENZE) alle.toList().takeLast(GRENZE).toSet() else alle
        prefs.edit().putStringSet(k("verarbeitet"), begrenzt).apply()
    }

    /** Inhalts-Fingerabdruck dessen, was zuletzt nach Health Connect geschrieben wurde: unveränderte Einträge werden nicht erneut geschrieben. */
    fun exportHash(schluessel: String): String? = prefs.getString(k("hash_$schluessel"), null)

    fun merkeExport(eintraege: Map<String, String>) {
        if (eintraege.isEmpty()) return
        prefs.edit().apply { eintraege.forEach { (schluessel, hash) -> putString(k("hash_$schluessel"), hash) } }.apply()
    }

    private companion object {
        const val GRENZE = 4000
    }
}
