package de.sryoshi.hcapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZutatenrechnerTest {
    private fun wert(a: Zutatenrechner.Antwort) = assertIs<Zutatenrechner.Antwort.Wert>(a).ergebnis

    @Test
    fun `rechnet je Portion aus Gramm und Werten je 100 g`() {
        val e = wert(
            Zutatenrechner.rechnen(
                listOf(
                    RechenZutat("Haferflocken", 80.0, "g", 372.0, 13.5, 7.0, 59.0),
                    RechenZutat("Milch", 0.2, "l", 64.0, 3.4, 3.6, 4.8),
                ),
                portionen = 2,
            ),
        )
        // Hafer 80 g: 297,6 kcal; Milch 200 g: 128 kcal; zusammen 425,6 -> je Portion 212,8
        assertEquals(212.8, e.kcal)
        assertEquals(8.8, e.eiweiss) // (10,8 + 6,8) / 2
        assertEquals(2, e.gerechnet)
    }

    @Test
    fun `Stueck braucht das Gewicht je Einheit`() {
        val a = Zutatenrechner.rechnen(listOf(RechenZutat("Ei", 2.0, "stk", 137.0, 12.0, 9.0, 1.0)), 1)
        val k = assertIs<Zutatenrechner.Antwort.Keine>(a)
        assertEquals(listOf("Ei (Gewicht unbekannt)"), k.offen)

        val e = wert(Zutatenrechner.rechnen(listOf(RechenZutat("Ei", 2.0, "stk", 137.0, 12.0, 9.0, 1.0, gramm = 60.0)), 1))
        assertEquals(164.4, e.kcal) // 120 g * 1,37
    }

    @Test
    fun `fehlende Werte werden genannt und nicht als 0 gerechnet`() {
        val e = wert(
            Zutatenrechner.rechnen(
                listOf(
                    RechenZutat("Reis", 100.0, "g", 350.0, 7.0, 1.0, null),
                    RechenZutat("Salz", null, "prise", 0.0, 0.0, 0.0, 0.0),
                    RechenZutat("Geheimzutat", 50.0, "g", null, null, null, null),
                ),
                1,
            ),
        )
        assertEquals(350.0, e.kcal)
        assertNull(e.kohlenhydrate)
        assertTrue(e.kohlenhydrateFehlen)
        assertEquals(listOf("Salz (keine Menge)", "Geheimzutat (keine Werte je 100 g)"), e.offen)
    }

    @Test
    fun `Eiweiss und Fett nur zusammen`() {
        val e = wert(Zutatenrechner.rechnen(listOf(RechenZutat("X", 100.0, "g", 100.0, 5.0, null, 10.0)), 1))
        assertNull(e.eiweiss)
        assertNull(e.fett)
        assertEquals(10.0, e.kohlenhydrate)
    }

    @Test
    fun `nichts rechenbar`() {
        val k = assertIs<Zutatenrechner.Antwort.Keine>(Zutatenrechner.rechnen(listOf(RechenZutat("X", 1.0, "g", null, null, null, null)), 2))
        assertEquals(1, k.offen.size)
        assertIs<Zutatenrechner.Antwort.Keine>(Zutatenrechner.rechnen(emptyList(), 1))
    }

    @Test
    fun `Portionen unter 1 zaehlen als 1`() {
        assertEquals(100.0, wert(Zutatenrechner.rechnen(listOf(RechenZutat("X", 100.0, "g", 100.0, null, null, null)), 0)).kcal)
    }
}
