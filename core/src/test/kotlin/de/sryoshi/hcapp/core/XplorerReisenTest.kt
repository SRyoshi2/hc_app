package de.sryoshi.hcapp.core

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class XplorerReisenTest {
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

    private val reise = """{"key":"r1","title":"Alpen","status":"planned","start_date":"2027-07-01","end_date":"2027-07-03","currency":"EUR","note":"",
        "is_owner":true,"can_edit":true,"owner":{"id":1,"display_name":"Sven"},"days_count":1,"stops_count":1,
        "days":[{"id":10,"position":0,"number":1,"date":"2027-07-01","title":"","note":"","stops":[{"id":100,"day_id":10,"position":0,"kind":"hike","name":"Gipfel",
        "place":"","latitude":47.1,"longitude":11.2,"country_code":"AT","start_time":"09:00","duration_minutes":180,"url":"","note":"",
        "tour":{"key":"abc","title":"Rundweg","distance_m":12000.0,"walking_minutes":225.0},"lodging_id":null}]}],
        "legs":[{"id":5,"from_stop_id":100,"to_stop_id":101,"mode":"train","departure_time":"08:00","arrival_time":null,"duration_minutes":null,"distance_km":"12.50","booking_ref":"","note":""}],
        "lodgings":[{"id":7,"kind":"hut","name":"Hütte","place":"","latitude":null,"longitude":null,"country_code":"","check_in":"2027-07-01","check_out":"2027-07-02","nights":1,"price":"80.00","currency":"EUR","platform":"","booking_ref":"","cancel_until":null,"url":"","note":""}],
        "limits":{"days":120,"stops_per_day":50,"legs":200,"lodgings":60},"guest_link":{"active":false,"expired":false,"url":null,"until":null,"suggested_until":"2027-08-02"}}"""

    @Test
    fun `Reise laden mit Tagen Stopps Etappen Unterkuenften`() = runTest {
        server.enqueue(json(reise))
        val r = client.trip("r1")
        assertEquals("/api/v1/xplorer/trips/r1/", server.takeRequest().path)
        assertEquals("Gipfel", r.stopp(100)?.name)
        assertEquals("abc", r.days[0].stops[0].tour?.key)
        assertEquals("12.50", r.legs[0].distanceKm)
        assertEquals("80.00", r.lodgings[0].price)
        assertEquals("2027-08-02", r.guestLink?.suggestedUntil)
    }

    @Test
    fun `Liste filtert nach Status und Aenderung sendet nur gesetzte Felder`() = runTest {
        server.enqueue(json("""{"count":1,"results":[{"key":"r1","title":"Alpen","status":"booked"}]}"""))
        client.trips("booked")
        assertTrue("status=booked" in server.takeRequest().path!!)
        server.enqueue(json(reise))
        client.updateTrip("r1", ReisePatch().title("Neu").endDate(null))
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(setOf("title", "end_date"), body.keys)
    }

    @Test
    fun `Stopp anlegen mit Tour und Tag verschieben`() = runTest {
        server.enqueue(json("""{"id":101,"day_id":10,"kind":"hike","name":"Rundweg"}""", 201))
        client.addStop("r1", 10, StoppPatch().kind("hike").tourKey("abc"))
        val r = server.takeRequest()
        assertEquals("/api/v1/xplorer/trips/r1/days/10/stops/", r.path)
        assertEquals("abc", Json.parseToJsonElement(r.body.readUtf8()).jsonObject["tour_key"]?.jsonPrimitive?.content)
        server.enqueue(json("""{"days":[{"id":10,"position":0}]}"""))
        client.moveDay("r1", 10, up = false)
        val m = server.takeRequest()
        assertEquals("/api/v1/xplorer/trips/r1/days/10/move/", m.path)
        assertEquals("down", Json.parseToJsonElement(m.body.readUtf8()).jsonObject["direction"]?.jsonPrimitive?.content)
    }

    @Test
    fun `Packliste Vorlage und Wettervorschlaege`() = runTest {
        server.enqueue(json("""{"items":[{"id":1,"name":"Regenjacke","quantity":1,"category":"clothing","packed":false,"to_buy":true,"assigned_to":null}],
            "progress":{"packed":0,"total":1,"percent":0},"categories":[],"limit":400}"""))
        val p = client.packing("r1")
        assertTrue(p.items[0].toBuy)
        server.enqueue(json("""{"added":3,"already_present":2,"truncated":false}"""))
        assertEquals(3, client.applyPackTemplate("r1", "b:wandern").added)
        assertEquals("b:wandern", Json.parseToJsonElement(server.also { it.takeRequest() }.takeRequest().body.readUtf8()).jsonObject["template"]?.jsonPrimitive?.content)
    }

    @Test
    fun `Budget Abrechnung und Kosten`() = runTest {
        server.enqueue(json("""{"currency":"EUR","summary":{"planned":"500.00","actual":"120.00","difference":"380.00","percent_spent":24.0,"over_plan":false},
            "categories":[{"key":"food","name":"Essen","planned":"100.00","actual":"50.00","percent_spent":50.0,"over_plan":false,
            "items":[{"id":3,"lodging_id":null,"title":"Pizza","planned":"100.00","actual":"50.00","currency":"EUR","converted":false,"from_lodging":false}]}],
            "without_rate":[],"category_keys":["food"],"limit":300}"""))
        val b = client.budget("r1")
        assertEquals("380.00", b.summary.difference)
        assertEquals("Pizza", b.categories[0].items[0].title)
        server.enqueue(json("""{"currency":"EUR","has_data":true,"people":[{"user":{"id":1,"display_name":"A"},"paid":"50.00","share":"25.00","balance":"25.00"}],
            "transfers":[{"from":{"id":2,"display_name":"B"},"to":{"id":1,"display_name":"A"},"amount":"25.00"}],"without_payer":[],"without_rate":[]}"""))
        val a = client.settlement("r1")
        assertEquals("25.00", a.transfers[0].amount)
        server.enqueue(json("""{"id":9,"category":"food","title":"Pizza","planned":null,"actual":"50.00","currency":"EUR","paid_by":1,"split_among":[1,2]}""", 201))
        val k = client.addCost("r1", KostenPatch().category("food").title("Pizza").actual("50.00").splitAmong(listOf(1, 2)))
        assertEquals(listOf(1L, 2L), k.splitAmong)
    }

    @Test
    fun `Ideen Tagebuch Live und Ziele`() = runTest {
        server.enqueue(json("""{"count":1,"results":[{"id":4,"title":"Seilbahn","kind":"activity","status":"open","votes":{"up":2,"down":1,"score":1},"my_vote":1}],"limit":200}"""))
        assertEquals(1, client.ideas("r1").results[0].myVote)
        server.enqueue(json("""{"count":1,"results":[{"id":1,"date":"2027-07-01","text":"Schön","private":false,"author":1,"author_name":"Sven","mine":true}]}"""))
        assertTrue(client.journal("r1").results[0].mine)
        server.enqueue(json("""{"sharing":true,"expires_at":"2027-07-01T10:00:00Z","durations_hours":[1,2,4,8],"others":[{"user_id":2,"name":"B","latitude":47.0,"longitude":11.0,"accuracy_m":12.0,"age_minutes":3,"stale":false}]}"""))
        val l = client.live("r1")
        assertEquals(1, l.others.size)
        server.enqueue(json("""{"count":1,"results":[{"key":"z1","country_code":"AT","name":"Österreich","note":"","map_status":null}]}"""))
        assertEquals("AT", client.destinations().results[0].countryCode)
        server.enqueue(json("""{"key":"z1","country_code":"AT","name":"Österreich","facts":{"capitals":["Wien"],"exchange_rate":null},"climate":null,"trips":[{"key":"r1","title":"Alpen"}],"messages":[]}"""))
        assertNotNull(client.destination("z1").facts.capitals.firstOrNull())
    }
}
