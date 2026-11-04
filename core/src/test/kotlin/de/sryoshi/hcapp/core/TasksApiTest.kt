package de.sryoshi.hcapp.core

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TasksApiTest {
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

    private fun aufgabe(key: String, due: String? = null, extra: String = "") =
        """{"key":"$key","title":"A $key","due_date":${due?.let { "\"$it\"" }},"due_time":null,"priority":"normal","priority_label":"Normal",
            "recurrence":"","recurrence_label":"","owner":{"id":1,"display_name":"Sven"},"assignee":{"id":1,"display_name":"Sven"},
            "is_owner":true,"can_edit":true,"for_others":false,"done":false,"created_at":"x","updated_at":"y"$extra}"""

    @Test
    fun `Liste mit Filtern, Zaehlern und Ring`() = runTest {
        server.enqueue(json("""{"count":2,"results":[${aufgabe("a", "2026-11-03")},${aufgabe("b")}],"today":"2026-11-04",
            "counts":{"open_mine":2,"open_assigned":1,"archive":9,"overdue":1},"ring":{"done":1,"total":3,"percent":33},
            "recent_done":[${aufgabe("c", extra = ""","done_at":"z"""")}]}"""))
        val p = client.tasks(view = "mine", q = "müll", due = "overdue", priority = "high")
        val path = server.takeRequest().path!!
        assertTrue("view=mine" in path && "due=overdue" in path && "priority=high" in path && "q=m%C3%BCll" in path)
        assertEquals("2026-11-04", p.today)
        assertEquals(1, p.counts.overdue)
        assertEquals(33, p.ring?.percent)
        assertEquals(1, p.recentDone?.size)
        assertEquals("A a", p.results[0].title)
    }

    @Test
    fun `Archiv ohne Ring`() = runTest {
        server.enqueue(json("""{"count":0,"results":[],"today":"2026-11-04","counts":{},"ring":null,"recent_done":null}"""))
        val p = client.tasks(view = "archive")
        assertNull(p.ring)
        assertNull(p.recentDone)
    }

    @Test
    fun `Anlegen sendet nur gesetzte Felder`() = runTest {
        server.enqueue(json(aufgabe("n"), 201))
        client.createTask(TaskPatch().title("Müll").dueDate("2026-11-05").priority(TaskPriority.HIGH).recurrence("weekly"))
        val r = server.takeRequest()
        assertEquals("POST /api/v1/tasks/", "${r.method} ${r.path}")
        assertEquals(setOf("title", "due_date", "priority", "recurrence"), Json.parseToJsonElement(r.body.readUtf8()).jsonObject.keys)
    }

    @Test
    fun `Aendern loescht mit null`() = runTest {
        server.enqueue(json(aufgabe("n")))
        client.updateTask("n", TaskPatch().dueDate(null).dueTime(null).assigneeId(4))
        val r = server.takeRequest()
        assertEquals("PATCH", r.method)
        val b = Json.parseToJsonElement(r.body.readUtf8()).jsonObject
        assertTrue(b["due_date"] is JsonNull)
        assertEquals("4", b["assignee_id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `Abhaken liefert die Folgeaufgabe`() = runTest {
        server.enqueue(json("""{"task":${aufgabe("a", extra = ""","next_key":"b"""")},"next":${aufgabe("b", "2026-11-11")}}"""))
        val c = client.completeTask("a")
        assertEquals("POST /api/v1/tasks/a/complete/", server.takeRequest().let { "${it.method} ${it.path}" })
        assertEquals("b", c.next?.key)

        server.enqueue(json("""{"task":${aufgabe("b")},"next":null}"""))
        assertNull(client.completeTask("b").next)

        server.enqueue(json(aufgabe("a")))
        client.reopenTask("a")
        server.takeRequest()
        assertEquals("/api/v1/tasks/a/reopen/", server.takeRequest().path)
    }

    @Test
    fun `Fehler und Loeschen`() = runTest {
        server.enqueue(json("""{"error":{"code":"validation_error","message":"x","fields":{"due_date":["Eine wiederkehrende Aufgabe braucht ein erstes Fälligkeitsdatum."]}}}""", 400))
        val e = assertFailsWith<ApiException> { client.createTask(TaskPatch().title("x").recurrence("daily")) }
        assertEquals(1, e.fields["due_date"]?.size)
        server.enqueue(MockResponse().setResponseCode(204))
        client.deleteTask("x")
        server.takeRequest()
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun `Abschnitte nach Faelligkeit`() {
        val t = { k: String, d: String? -> Json { ignoreUnknownKeys = true }.decodeFromString<Task>("""{"key":"$k","title":"$k","due_date":${d?.let { "\"$it\"" }}}""") }
        val g = TaskSection.gruppieren(
            listOf(t("ohne", null), t("spaeter", "2026-12-24"), t("heute", "2026-11-04"), t("alt", "2026-10-30"), t("woche", "2026-11-10"), t("ende", "2026-11-11")),
            "2026-11-04",
        )
        assertEquals(listOf(TaskSection.OVERDUE, TaskSection.TODAY, TaskSection.WEEK, TaskSection.LATER, TaskSection.NONE), g.map { it.first })
        assertEquals(listOf("woche"), g[2].second.map { it.key }, "heute + 6 Tage gehört noch zu den nächsten 7 Tagen")
        assertEquals(listOf("ende", "spaeter"), g[3].second.map { it.key }.sorted())
    }
}
