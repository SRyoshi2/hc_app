package de.sryoshi.hcapp.core

import kotlin.math.floor

/** Eine Zutat für die Rechnung. Alle Werte sind Zahlen oder `null` (= unbekannt, nicht 0). */
data class RechenZutat(
    val name: String,
    val menge: Double?,
    val einheit: String,
    val kcal100: Double?,
    val eiweiss100: Double?,
    val fett100: Double?,
    val kh100: Double?,
    val gramm: Double? = null,
)

/**
 * „Aus Zutaten berechnen“ wie im Web (`rezept_form.html`, 0.93.1119): rechnet die Nährwerte je Portion aus Menge und Werten
 * je 100 g. Zutaten ohne Werte oder ohne Gewicht zählen nicht mit und werden genannt: still als 0 gerechnet wäre eine falsche
 * Zahl. Fehlt bei einer Zutat Eiweiß oder Fett (bzw. Kohlenhydrate), bleibt das jeweilige Feld leer statt zu niedrig.
 */
object Zutatenrechner {
    /** g, kg, ml, l brauchen kein Gewicht je Einheit (1 ml = 1 g als Näherung). */
    val GEWICHT_JE_EINHEIT = mapOf("g" to 1.0, "kg" to 1000.0, "ml" to 1.0, "l" to 1000.0)

    data class Ergebnis(
        val kcal: Double,
        val eiweiss: Double?,
        val fett: Double?,
        val kohlenhydrate: Double?,
        val gerechnet: Int,
        val portionen: Int,
        /** Zutaten, die nicht mitgerechnet wurden, mit Grund. */
        val offen: List<String>,
        val eiweissFettFehlt: Boolean,
        val kohlenhydrateFehlen: Boolean,
    )

    /** `null`, wenn keine Zutat rechenbar ist; [Keine] nennt dann die offenen. */
    sealed interface Antwort {
        data class Keine(val offen: List<String>) : Antwort
        data class Wert(val ergebnis: Ergebnis) : Antwort
    }

    /** Wie JavaScripts `Math.round(x * 10) / 10` für positive Werte. */
    private fun eineStelle(x: Double) = floor(x * 10 + 0.5) / 10

    fun rechnen(zutaten: List<RechenZutat>, portionen: Int): Antwort {
        val p = portionen.coerceAtLeast(1)
        var kcal = 0.0; var eiweiss = 0.0; var fett = 0.0; var kh = 0.0
        var gerechnet = 0; var pfFehlt = false; var khFehlt = false
        val offen = mutableListOf<String>()
        for (z in zutaten) {
            val name = z.name.trim()
            if (name.isEmpty()) continue
            val kc = z.kcal100
            if (kc == null) { offen += "$name (keine Werte je 100 g)"; continue }
            var gramm: Double? = null
            if (z.menge != null && z.menge > 0) {
                val faktorEinheit = GEWICHT_JE_EINHEIT[z.einheit]
                gramm = when {
                    faktorEinheit != null -> z.menge * faktorEinheit
                    z.gramm != null && z.gramm > 0 -> z.menge * z.gramm
                    else -> null
                }
            }
            if (gramm == null) { offen += "$name (${if (z.menge == null) "keine Menge" else "Gewicht unbekannt"})"; continue }
            val faktor = gramm / 100
            kcal += kc * faktor
            if (z.eiweiss100 == null || z.fett100 == null) pfFehlt = true else { eiweiss += z.eiweiss100 * faktor; fett += z.fett100 * faktor }
            if (z.kh100 == null) khFehlt = true else kh += z.kh100 * faktor
            gerechnet++
        }
        if (gerechnet == 0) return Antwort.Keine(offen)
        return Antwort.Wert(
            Ergebnis(
                kcal = eineStelle(kcal / p),
                eiweiss = if (pfFehlt) null else eineStelle(eiweiss / p),
                fett = if (pfFehlt) null else eineStelle(fett / p),
                kohlenhydrate = if (khFehlt) null else eineStelle(kh / p),
                gerechnet = gerechnet, portionen = p, offen = offen, eiweissFettFehlt = pfFehlt, kohlenhydrateFehlen = khFehlt,
            ),
        )
    }
}
