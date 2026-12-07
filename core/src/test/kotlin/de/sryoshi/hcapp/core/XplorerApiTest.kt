package de.sryoshi.hcapp.core

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import java.io.ByteArrayOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XplorerApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: ApiClient

    @BeforeTest
    fun start() {
        server = MockWebServer().also { it.start() }
        client = ApiClient(server.url("/").toString().trimEnd('/'), { "t" })
    }

    @AfterTest
    fun stop() = server.shutdown()

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code)
        .setHeader("Content-Type", "application/json").setBody(body)

    private val tour = """{"key":"abc","title":"Rundweg","status":"planned","difficulty":"T2","date":"2026-12-24","note":"","is_owner":true,"can_edit":true,
        "owner":{"id":1,"display_name":"Sven"},"stats":{"distance_m":12345.6,"ascent_m":420,"descent_m":418,"max_elevation_m":912,"walking_minutes":225,"walking_time":"3 h 45 min"},
        "created_at":"x","updated_at":"y","revision":7,
        "points":[{"latitude":48.0,"longitude":9.0,"elevation":500,"name":"Start","routed":true},{"latitude":48.01,"longitude":9.01,"elevation":null,"name":"","routed":false}],
        "line":[[48.0,9.0,500.0],[48.005,9.005,null],[48.01,9.01,520.5]],"profile":[[0,500.0,48.0,9.0],[1500,520.5,48.01,9.01]],
        "routing_service":"luftlinie","max_points":500}"""

    @Test
    fun `Liste mit Filter und Detail`() = runTest {
        server.enqueue(json("""{"count":1,"results":[{"key":"abc","title":"Rundweg","status":"done","stats":{"distance_m":5000}}]}"""))
        val l = client.tours(status = "done")
        assertTrue("status=done" in server.takeRequest().path!!)
        assertEquals(5000.0, l.results[0].stats.distanceM)
        assertTrue(l.results[0].line.isEmpty())

        server.enqueue(json(tour))
        val t = client.tour("abc")
        assertEquals("/api/v1/xplorer/tours/abc/", server.takeRequest().path)
        assertEquals(7, t.revision)
        assertEquals(2, t.points.size)
        assertNull(t.points[1].elevation)
        assertEquals(3, t.linie.size)
        assertNull(t.linie[1].ele)
        assertEquals(520.5, t.linie[2].ele)
        assertEquals("3 h 45 min", t.stats.walkingTime)
        assertEquals("Sven", t.owner?.displayName)
    }

    @Test
    fun `Anlegen, Aendern und Loeschen`() = runTest {
        server.enqueue(json(tour, 201))
        client.createTour(TourPatch().title("Neu").status("idea").difficulty("T1"))
        val r = server.takeRequest()
        assertEquals("POST /api/v1/xplorer/tours/", "${r.method} ${r.path}")
        assertEquals(setOf("title", "status", "difficulty"), Json.parseToJsonElement(r.body.readUtf8()).jsonObject.keys)

        server.enqueue(json(tour))
        client.updateTour("abc", TourPatch().date(null))
        val p = server.takeRequest()
        assertEquals("PATCH", p.method)
        assertTrue(Json.parseToJsonElement(p.body.readUtf8()).jsonObject["date"] is JsonNull)

        server.enqueue(MockResponse().setResponseCode(204))
        client.deleteTour("abc")
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun `Wegpunkte ersetzen mit Bearbeitungsstand und Konflikt`() = runTest {
        server.enqueue(json(tour))
        client.setTourPoints("abc", 7, listOf(TourPoint(48.0, 9.0, 500.0, "Start"), TourPoint(48.1, 9.1, null, "", routed = false)))
        val r = server.takeRequest()
        assertEquals("PUT /api/v1/xplorer/tours/abc/points/", "${r.method} ${r.path}")
        val b = Json.parseToJsonElement(r.body.readUtf8()).jsonObject
        assertEquals("7", b["revision"]!!.jsonPrimitive.content)
        val pts = b["points"]!!.jsonArray
        assertEquals("500.0", pts[0].jsonObject["elevation"]!!.jsonPrimitive.content)
        assertNull(pts[1].jsonObject["elevation"])
        assertEquals("false", pts[1].jsonObject["routed"]!!.jsonPrimitive.content)

        server.enqueue(json("""{"error":{"code":"conflict","message":"Neu laden","fields":{"current_revision":["8"]}}}""", 409))
        val e = assertFailsWith<ApiException> { client.setTourPoints("abc", 7, emptyList()) }
        assertEquals("conflict", e.code)
        assertEquals(listOf("8"), e.fields["current_revision"])
    }

    @Test
    fun `GPX importieren und laden`() = runTest {
        server.enqueue(json(tour, 201))
        client.importGpx("<gpx/>", "meine.gpx")
        val r = server.takeRequest()
        assertEquals("/api/v1/xplorer/tours/import-gpx/", r.path)
        val b = Json.parseToJsonElement(r.body.readUtf8()).jsonObject
        assertEquals("<gpx/>", b["gpx"]!!.jsonPrimitive.content)
        assertEquals("meine.gpx", b["filename"]!!.jsonPrimitive.content)

        server.enqueue(MockResponse().setBody("<gpx>Köln</gpx>").setHeader("Content-Type", "application/gpx+xml; charset=utf-8"))
        assertEquals("<gpx>Köln</gpx>", client.tourGpx("abc"))
        assertEquals("/api/v1/xplorer/tours/abc/gpx/", server.takeRequest().path)
    }

    @Test
    fun `Kacheln und Training`() = runTest {
        val png = byteArrayOf(-119, 80, 78, 71)
        server.enqueue(MockResponse().setBody(Buffer().write(png)))
        assertTrue(png.contentEquals(client.tile("opentopo", 12, 2200, 1340)))
        val k = server.takeRequest()
        assertEquals("/api/v1/xplorer/tiles/opentopo/12/2200/1340/", k.path)
        assertEquals("Bearer t", k.getHeader("Authorization"))

        server.enqueue(json("""{"created":true,"training":{"id":1}}""", 201))
        assertTrue(client.sendTourAsTraining("abc", "2026-12-07", 225, "mittel").created)
        assertEquals("POST /api/v1/xplorer/tours/abc/training/", server.takeRequest().let { "${it.method} ${it.path}" })
    }

    @Test
    fun `Offline-Ausschnitt Vorschau und ZIP`() = runTest {
        server.enqueue(json("""{"source":"opentopo","zoom_min":10,"zoom_max":14,"tiles":180,"size_mb":3.4,"limit":250,"fits":true,"suggested_zmax":14,
            "sources":["opentopo","osm"],"cooldown_seconds":300,"bbox":[1,2,3,4]}"""))
        val p = client.tourOfflinePlan("abc", "opentopo", 10)
        assertTrue("zoom_min=10" in server.takeRequest().path!!)
        assertEquals(180, p.tiles)
        assertTrue(p.fits)
        assertEquals(14, p.suggestedZmax)

        val zip = ByteArray(100_000) { (it % 200).toByte() }
        server.enqueue(MockResponse().setBody(Buffer().write(zip)).setHeader("Content-Type", "application/zip"))
        val aus = ByteArrayOutputStream()
        assertEquals(zip.size.toLong(), client.downloadTourOfflineMap("abc", "opentopo", 10, 14, aus))
        assertTrue(zip.contentEquals(aus.toByteArray()))
        val r = server.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("14", Json.parseToJsonElement(r.body.readUtf8()).jsonObject["zoom_max"]!!.jsonPrimitive.content)

        server.enqueue(json("""{"error":{"code":"rate_limited","message":"Zu oft"}}""", 429))
        assertEquals("rate_limited", assertFailsWith<ApiException> { client.downloadTourOfflineMap("abc", "osm", 10, 12, ByteArrayOutputStream()) }.code)
    }
}
