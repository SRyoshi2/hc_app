package de.sryoshi.hcapp.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationTest {
    // Gerade Route nach Norden: 0,01° Breite ≈ 1112 m je Schritt, Länge fest
    private fun gerade(n: Int = 5, schritt: Double = 0.01, ele: (Int) -> Double? = { null }) =
        List(n) { GeoPunkt(48.0 + it * schritt, 9.0, ele(it)) }

    @Test
    fun `Entfernung und Peilung`() {
        assertEquals(111_195.0, Geo.abstandM(48.0, 9.0, 49.0, 9.0), 150.0)
        assertEquals(0.0, Geo.abstandM(48.0, 9.0, 48.0, 9.0), 0.001)
        assertEquals(0.0, Geo.peilungGrad(48.0, 9.0, 49.0, 9.0), 0.5)
        assertEquals(90.0, Geo.peilungGrad(0.0, 9.0, 0.0, 10.0), 0.5)
        assertEquals(180.0, Geo.peilungGrad(49.0, 9.0, 48.0, 9.0), 0.5)
        assertEquals("N", Geo.richtung(0.0))
        assertEquals("O", Geo.richtung(92.0))
        assertEquals("NW", Geo.richtung(330.0))
        assertEquals("N", Geo.richtung(359.0))
    }

    @Test
    fun `Hoehenmeter mit Schwelle daempfen Rauschen`() {
        val (auf, ab) = Geo.hoehenmeter(listOf(100.0, 101.0, 100.5, 102.0, 110.0, 108.0, 105.0, 120.0))
        // Bis 102 nur Rauschen (< 3 m Abstand zum Referenzstand 100), dann 110 (+10), 105 (-5), 120 (+15)
        assertEquals(25.0, auf, 0.001)
        assertEquals(5.0, ab, 0.001)
        assertEquals(0.0 to 0.0, Geo.hoehenmeter(listOf(null, null)))
    }

    @Test
    fun `Projektion auf die Route liefert Abstand und Fortschritt`() {
        val route = Route(gerade())
        // 20 m östlich der Mitte des zweiten Abschnitts
        val p = route.projizieren(48.015, 9.0 + 20.0 / (111_320 * kotlin.math.cos(Math.toRadians(48.015)))) !!
        assertEquals(20.0, p.abstandM, 1.0)
        assertEquals(1.5 * route.gesamtM / 4, p.streckeM, 5.0)
        assertEquals(1, p.segment)
        assertEquals(4 * 1112.0, route.gesamtM, 10.0)
    }

    @Test
    fun `Hinweis loest Hin- und Rueckweg ueber dieselbe Strecke`() {
        val hin = gerade(3)
        val route = Route(hin + hin.reversed()) // Hin und zurück
        val mitteHin = route.projizieren(48.01, 9.0, hinweisM = 100.0)!!
        val mitteZurueck = route.projizieren(48.01, 9.0, hinweisM = route.gesamtM - 100.0)!!
        assertTrue(mitteHin.streckeM < route.gesamtM / 2)
        assertTrue(mitteZurueck.streckeM > route.gesamtM / 2)
    }

    @Test
    fun `Navigator zaehlt Rest, Aufstieg und Prozent`() {
        val route = Route(gerade(5, 0.01) { 100.0 + it * 50.0 }) // 200 m Aufstieg
        val nav = Navigator(route, planMinuten = 60.0)
        val z = nav.aktualisieren(Fix(48.02, 9.0, genauigkeitM = 5.0, zeitMs = 1_000))!!
        assertTrue(z.fortschrittProzent in 49..50, "Prozent: ${z.fortschrittProzent}")
        assertEquals(route.gesamtM / 2, z.restM, 5.0)
        assertEquals(100.0, z.restAufstiegM!!, 1.0)
        assertEquals(30.0, z.restMinuten!!, 0.5)
        assertFalse(z.abweichung)
        assertFalse(z.amZiel)
    }

    @Test
    fun `Abweichung braucht mehrere Werte und endet erst nach mehreren Werten zurueck`() {
        val nav = Navigator(Route(gerade()), aufeinanderfolgend = 3, schwelleM = 40.0)
        val daneben = Fix(48.01, 9.002, genauigkeitM = 5.0) // ≈ 150 m östlich
        val auf = Fix(48.01, 9.0, genauigkeitM = 5.0)
        assertFalse(nav.aktualisieren(daneben)!!.abweichung)
        assertFalse(nav.aktualisieren(daneben)!!.abweichung)
        val dritter = nav.aktualisieren(daneben)!!
        assertTrue(dritter.abweichung)
        assertTrue(dritter.abweichungGewechselt)
        assertTrue(nav.aktualisieren(daneben)!!.abweichung)
        assertFalse(nav.aktualisieren(daneben)!!.abweichungGewechselt, "kein erneuter Alarm")
        assertTrue(nav.aktualisieren(auf)!!.abweichung)
        assertTrue(nav.aktualisieren(auf)!!.abweichung)
        val zurueck = nav.aktualisieren(auf)!!
        assertFalse(zurueck.abweichung)
        assertTrue(zurueck.abweichungGewechselt)
    }

    @Test
    fun `Schlechte Genauigkeit hebt die Schwelle`() {
        val nav = Navigator(Route(gerade()), aufeinanderfolgend = 1, schwelleM = 40.0)
        // ≈ 70 m neben der Route, aber nur auf 80 m genau: keine Abweichung
        assertFalse(nav.aktualisieren(Fix(48.01, 9.00094, genauigkeitM = 80.0))!!.abweichung)
        assertTrue(nav.aktualisieren(Fix(48.01, 9.00094, genauigkeitM = 5.0))!!.abweichung)
    }

    @Test
    fun `Wegpunkte werden gemeldet und der naechste genannt`() {
        val wps = listOf(RouteWegpunkt(48.01, 9.0, "Hütte"), RouteWegpunkt(48.03, 9.0, "Gipfel"))
        val nav = Navigator(Route(gerade(), wps))
        val start = nav.aktualisieren(Fix(48.0, 9.0, genauigkeitM = 5.0))!!
        assertEquals("Hütte", start.naechsterWegpunkt?.name)
        assertEquals(1112.0, start.abstandNaechsterWegpunktM!!, 15.0)
        assertTrue(start.neuErreicht.isEmpty())
        val hier = nav.aktualisieren(Fix(48.01, 9.0, genauigkeitM = 5.0))!!
        assertEquals(listOf("Hütte"), hier.neuErreicht.map { it.name })
        assertEquals("Gipfel", hier.naechsterWegpunkt?.name)
        assertTrue(nav.aktualisieren(Fix(48.0101, 9.0, genauigkeitM = 5.0))!!.neuErreicht.isEmpty(), "nicht doppelt melden")
    }

    @Test
    fun `Ziel und fehlende Linie`() {
        val nav = Navigator(Route(gerade()))
        assertTrue(nav.aktualisieren(Fix(48.0399, 9.0, genauigkeitM = 5.0))!!.amZiel)
        assertNull(Navigator(Route(listOf(GeoPunkt(48.0, 9.0)))).aktualisieren(Fix(48.0, 9.0)))
    }

    @Test
    fun `Tempo aus den letzten Minuten bestimmt die Restzeit`() {
        val nav = Navigator(Route(gerade(5, 0.01)), planMinuten = 600.0)
        nav.aktualisieren(Fix(48.0, 9.0, zeitMs = 1))
        // 1112 m in 240 s ≈ 4,63 m/s (das Tempofenster reicht fünf Minuten zurück); Rest ≈ 3336 m ≈ 12 Minuten
        val z = nav.aktualisieren(Fix(48.01, 9.0, zeitMs = 240_001))!!
        assertEquals(12.0, z.restMinuten!!, 0.6)
    }

    @Test
    fun `Aufzeichnung nimmt nur genaue und bewegte Punkte auf`() {
        val a = TrackAufzeichnung()
        assertTrue(a.aufnehmen(Fix(48.0, 9.0, 500.0, 5.0, 1_000)))
        assertFalse(a.aufnehmen(Fix(48.0, 9.0, 500.0, 5.0, 3_000)), "kein Weg, keine Pause")
        assertFalse(a.aufnehmen(Fix(48.001, 9.0, 500.0, 80.0, 4_000)), "zu ungenau")
        assertTrue(a.aufnehmen(Fix(48.001, 9.0, 510.0, 10.0, 70_000)))
        assertTrue(a.aufnehmen(Fix(48.001, 9.0, 510.0, 10.0, 140_000)), "Rast: nach einer Minute trotzdem ein Punkt")
        assertEquals(3, a.punkte.size)
        assertEquals(111.0, a.distanzM, 2.0)
        assertEquals(10.0, a.aufstiegM, 0.01)
        assertEquals(139_000L, a.dauerMs)
        assertEquals(69_000L, a.bewegungMs)
    }

    @Test
    fun `Tatsaechliche Zeit steht in der Notiz und wird wieder gelesen`() {
        val zeit = TatsaechlicheZeit(205, 170)
        assertEquals("Tatsächliche Gehzeit: 3:25 Std (in Bewegung 2:50 Std)", zeit.zeile())
        val notiz = TatsaechlicheZeit.setzen("Schöne Aussicht", zeit)
        assertEquals(zeit, TatsaechlicheZeit.lesen(notiz))
        assertEquals("Schöne Aussicht", TatsaechlicheZeit.ohne(notiz))
        // Im Web gespeicherte Notizen haben andere Zeilenenden
        assertEquals(zeit, TatsaechlicheZeit.lesen("Vorher\r\n" + zeit.zeile() + "\r\nNachher"))
        // Ersetzen statt verdoppeln, entfernen
        val neu = TatsaechlicheZeit.setzen(notiz, TatsaechlicheZeit(60))
        assertEquals("Tatsächliche Gehzeit: 1:00 Std\nSchöne Aussicht", neu)
        assertEquals("Schöne Aussicht", TatsaechlicheZeit.setzen(neu, null))
        assertEquals(null, TatsaechlicheZeit.lesen("Gehzeit etwa 3:25 Std"))
        assertEquals(205, TatsaechlicheZeit.minuten(" 3:25 "))
        assertEquals(null, TatsaechlicheZeit.minuten("3:75"))
        assertEquals(null, TatsaechlicheZeit.minuten("0:00"))
        assertEquals(205, Tour(key = "a", title = "b", note = notiz).tatsaechlich?.dauerMin)
    }

    @Test
    fun `Tatsaechliche Zeit aus der Aufzeichnung`() {
        val t0 = 1_700_000_000_000L
        // 10 Minuten gehen (je Minute ~111 m), dann 5 Minuten Rast
        val punkte = (0..10).map { TrackPunkt(48.0 + it * 0.001, 9.0, null, t0 + it * 60_000L) } +
            (11..15).map { TrackPunkt(48.010, 9.0, null, t0 + it * 60_000L) }
        assertEquals(TatsaechlicheZeit(15, 10), TatsaechlicheZeit.ausTrack(punkte))
        assertEquals(TatsaechlicheZeit(10), TatsaechlicheZeit.ausTrack(punkte.take(11)), "ohne Rast nur eine Zeit")
        assertEquals(null, TatsaechlicheZeit.ausTrack(punkte.take(1)))
    }

    @Test
    fun `Pause zaehlt weder Zeit noch Weg`() {
        val a = TrackAufzeichnung()
        val t0 = 1_700_000_000_000L
        a.aufnehmen(Fix(48.000, 9.0, 500.0, 5.0, t0))
        a.aufnehmen(Fix(48.001, 9.0, 510.0, 5.0, t0 + 60_000))
        assertTrue(a.pausieren(Fix(48.001, 9.0, 510.0, 5.0, t0 + 80_000)), "der letzte Stand zählt bis zur Pause")
        assertFalse(a.pausieren(null))
        assertFalse(a.aufnehmen(Fix(48.050, 9.0, 900.0, 5.0, t0 + 600_000)), "in der Pause wird nichts aufgenommen")
        a.fortsetzen()
        assertTrue(a.aufnehmen(Fix(48.100, 9.0, 800.0, 5.0, t0 + 3_600_000)))
        assertTrue(a.aufnehmen(Fix(48.101, 9.0, 810.0, 5.0, t0 + 3_660_000)))
        assertEquals(140_000L, a.dauerMs)
        assertEquals(120_000L, a.bewegungMs)
        assertEquals(222.0, a.distanzM, 3.0)
        assertEquals(20.0, a.aufstiegM, 0.01)
        assertEquals(TatsaechlicheZeit(2), TatsaechlicheZeit.ausTrack(a.punkte))
        assertEquals(2, Regex("<trkseg>").findAll(a.alsGpx("x")).count())
        assertEquals(2, Regex("</trkseg>").findAll(a.alsGpx("x")).count())
    }

    @Test
    fun `GPX wird gueltig geschrieben`() {
        val a = TrackAufzeichnung()
        a.aufnehmen(Fix(48.0, 9.0, 500.0, 5.0, 1_700_000_000_000L))
        a.aufnehmen(Fix(48.001, 9.0, null, 5.0, 1_700_000_060_000L))
        val gpx = a.alsGpx("Rund um <Café> & \"Co\"")
        assertTrue("<name>Rund um &lt;Café&gt; &amp; &quot;Co&quot;</name>" in gpx)
        assertEquals(2, Regex("<trkpt ").findAll(gpx).count())
        assertTrue("<ele>500.0</ele>" in gpx)
        assertTrue("<time>2023-11-14T22:13:20Z</time>" in gpx)
        assertTrue("lat=\"48.001000\"" in gpx)
        assertTrue(gpx.trimEnd().endsWith("</gpx>"))
    }

    @Test
    fun `Kachelrechnung`() {
        assertEquals(550.1297777, Kachel.x(13.405, 10), 1e-5)
        assertEquals(335.8260846, Kachel.y(52.52, 10), 1e-5)
        assertEquals(1.0, Kachel.x(0.0, 1), 1e-9)
        assertEquals(1.0, Kachel.y(0.0, 1), 1e-9)
        assertEquals(13.405, Kachel.lon(Kachel.x(13.405, 12), 12), 1e-9)
        assertEquals(52.52, Kachel.lat(Kachel.y(52.52, 12), 12), 1e-9)
        assertEquals(550, Kachel.ganz(550.99))
        assertTrue(abs(Kachel.meterJePixel(0.0, 0.0) - 156_543.03392) < 1e-3)
        assertNotNull(Kachel.y(89.9, 5)) // wird auf den gültigen Bereich begrenzt
    }
}
