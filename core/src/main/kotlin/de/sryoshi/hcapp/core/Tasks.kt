package de.sryoshi.hcapp.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Aufgaben (Vorschlag `docs/API_AUFGABEN.md`; wird gebaut, sobald die Instanz `apps.aufgaben` meldet) ──

/** Wer eine Aufgabe erstellt hat, wem sie zugewiesen ist, wer sie erledigt hat. */
@Serializable
data class TaskPerson(val id: Long, @SerialName("display_name") val displayName: String)

object TaskPriority {
    const val LOW = "low"
    const val NORMAL = "normal"
    const val HIGH = "high"
    val alle = listOf(HIGH to "Hoch", NORMAL to "Normal", LOW to "Niedrig")
}

object TaskRecurrence {
    val alle = listOf("" to "Keine", "daily" to "Täglich", "weekly" to "Wöchentlich", "monthly" to "Monatlich")
}

@Serializable
data class Task(
    val key: String,
    val title: String,
    val note: String = "",
    @SerialName("due_date") val dueDate: String? = null,
    /** `HH:MM` */
    @SerialName("due_time") val dueTime: String? = null,
    val priority: String = TaskPriority.NORMAL,
    @SerialName("priority_label") val priorityLabel: String = "",
    val recurrence: String = "",
    @SerialName("recurrence_label") val recurrenceLabel: String = "",
    val owner: TaskPerson? = null,
    val assignee: TaskPerson? = null,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("can_edit") val canEdit: Boolean = false,
    @SerialName("for_others") val forOthers: Boolean = false,
    val link: String = "",
    @SerialName("link_label") val linkLabel: String = "",
    val done: Boolean = false,
    @SerialName("done_at") val doneAt: String? = null,
    @SerialName("done_by") val doneBy: TaskPerson? = null,
    @SerialName("next_key") val nextKey: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class TaskCounts(
    @SerialName("open_mine") val openMine: Int = 0,
    @SerialName("open_assigned") val openAssigned: Int = 0,
    val archive: Int = 0,
    val overdue: Int = 0,
)

/** Der Tagesring: heute Erledigtes im Verhältnis zu allem, was heute oder früher fällig war. */
@Serializable
data class TaskRing(val done: Int = 0, val total: Int = 0, val percent: Int = 0)

@Serializable
data class TaskPage(
    val count: Int = 0,
    val results: List<Task> = emptyList(),
    /** Das Datum nach Ortszeit des Servers; Grundlage für die Abschnitte statt der Uhr des Handys. */
    val today: String = "",
    val counts: TaskCounts = TaskCounts(),
    val ring: TaskRing? = null,
    @SerialName("recent_done") val recentDone: List<Task>? = null,
)

/** Antwort auf „abhaken“: die Aufgabe und, bei Wiederholung, die neu entstandene Folgeaufgabe. */
@Serializable
data class TaskCompletion(val task: Task, val next: Task? = null)

/** Aufgabe anlegen oder ändern; gesendet wird nur, was gesetzt wurde (`null` löscht Notiz, Datum, Uhrzeit). */
class TaskPatch : FeldPatch() {
    fun title(v: String) = apply { text("title", v) }
    /** Zuständig; ohne Angabe beim Anlegen ist man selbst zuständig. */
    fun assigneeId(id: Long) = apply { zahl("assignee_id", id) }
    fun note(v: String?) = apply { text("note", v) }
    fun dueDate(iso: String?) = apply { text("due_date", iso) }
    /** `HH:MM` */
    fun dueTime(v: String?) = apply { text("due_time", v) }
    fun priority(v: String) = apply { text("priority", v) }
    /** `""` schaltet die Wiederholung ab. */
    fun recurrence(v: String) = apply { text("recurrence", v) }
}

/** Einzeln zu Abschnitten der Liste: wie im Web (Überfällig, Heute, Nächste 7 Tage, Später, Ohne Datum). */
enum class TaskSection(val label: String) {
    OVERDUE("Überfällig"), TODAY("Heute"), WEEK("Nächste 7 Tage"), LATER("Später"), NONE("Ohne Datum");

    companion object {
        /** Ordnet eine Aufgabe nach ihrer Fälligkeit ein; [today] kommt vom Server (`TaskPage.today`). */
        fun of(dueDate: String?, today: String): TaskSection {
            if (dueDate.isNullOrBlank()) return NONE
            val heute = runCatching { java.time.LocalDate.parse(today) }.getOrNull() ?: return NONE
            val tag = runCatching { java.time.LocalDate.parse(dueDate) }.getOrNull() ?: return NONE
            return when {
                tag.isBefore(heute) -> OVERDUE
                tag == heute -> TODAY
                !tag.isAfter(heute.plusDays(6)) -> WEEK
                else -> LATER
            }
        }

        /** Die Abschnitte in fester Reihenfolge, leere entfallen; innerhalb eines Abschnitts bleibt die Reihenfolge des Servers. */
        fun gruppieren(aufgaben: List<Task>, today: String): List<Pair<TaskSection, List<Task>>> {
            val je = aufgaben.groupBy { of(it.dueDate, today) }
            return entries.mapNotNull { s -> je[s]?.takeIf { it.isNotEmpty() }?.let { s to it } }
        }
    }
}
