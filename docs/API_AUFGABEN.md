# API-Vorschlag: Aufgaben (für HomeCenter `mobile_api`)

Stand: 2026-11-04 · Status: **Vorschlag**, noch nicht gebaut. Die Android-App (`hc_app`) ist gegen diese Beschreibung
geschrieben; die Kachel „Aufgaben“ erscheint erst, wenn `GET /me/` den Schlüssel `aufgaben` unter `apps` meldet.

Grundlage ist die Web-App `tasks/` (HomeCenter 0.93.1123: `models.py`, `services.py`, `views.py`, `forms.py`). Die Fachlogik
(Gruppieren, Filtern, Abhaken mit Folgeaufgabe, Benachrichtigungen) bleibt in `tasks/services.py` und wird von der API mitgenutzt,
wie bei den übrigen Apps (`tools/services/einkaufsliste.py` usw.).

## Allgemein

- App-Schlüssel `aufgaben` in `APP_SCHLUESSEL` (`mobile_api/permissions.py`), gekoppelt an die Kachel und `abo_1`
  (403 `app_disabled` / `abo_required`), erscheint in `GET /me/` unter `apps.aufgaben`.
- Unter `/api/v1/tasks/`, Schlüssel `key` (16 Zeichen) statt Nummer. Fehlerformat, Seiten (`count`, `results`, `limit`, `offset`)
  und Token wie in den übrigen Phasen.
- Rechte wie im Web: Der Ersteller (`owner`) darf alles. Der Zuständige (`assignee`) darf abhaken und wieder öffnen. Für alle
  anderen gibt es die Aufgabe nicht (404).

## Aufgabe

```json
{
  "key": "Ab12Cd34Ef56Gh78",
  "title": "Müll rausbringen",
  "note": "",
  "due_date": "2026-11-05",
  "due_time": "18:30",
  "priority": "normal",
  "priority_label": "Normal",
  "recurrence": "weekly",
  "recurrence_label": "Wöchentlich",
  "owner": {"id": 1, "display_name": "Sven"},
  "assignee": {"id": 2, "display_name": "Anna"},
  "is_owner": true,
  "can_edit": true,
  "for_others": true,
  "link": "/apps/einkaufsliste/xyz/",
  "link_label": "Einkaufsplan",
  "done": false,
  "done_at": null,
  "done_by": null,
  "next_key": null,
  "created_at": "2026-11-04T10:00:00+01:00",
  "updated_at": "2026-11-04T10:00:00+01:00"
}
```

- `priority`: `low`, `normal`, `high` (im Modell 0 / 1 / 2). `recurrence`: `""`, `daily`, `weekly`, `monthly`.
- `due_date` ISO, `due_time` `HH:MM`, beides `null` ohne Angabe. `done_by` wie `owner`/`assignee` oder `null`.
- `for_others`: `assignee != owner`. `next_key`: die aus der Wiederholung entstandene Folgeaufgabe (`folge`), sonst `null`.
- `link` / `link_label`: Herkunft aus einer anderen App; die App zeigt nur die Beschriftung (der Link ist ein Web-Pfad).

## Endpunkte

| Methode | Pfad | Zweck |
|---|---|---|
| GET | `/tasks/` | Liste, siehe unten |
| POST | `/tasks/` | Anlegen (Titel genügt; `assignee_id` fehlt = man selbst) |
| GET | `/tasks/<key>/` | Eine Aufgabe (Ersteller und Zuständiger) |
| PATCH | `/tasks/<key>/` | Ändern, nur der Ersteller; nur gesendete Felder |
| DELETE | `/tasks/<key>/` | Löschen, nur der Ersteller; 204 |
| POST | `/tasks/<key>/complete/` | Abhaken (Ersteller und Zuständiger); idempotent; bei Wiederholung entsteht die Folgeaufgabe |
| POST | `/tasks/<key>/reopen/` | Wieder öffnen; idempotent; eine schon angelegte Folgeaufgabe bleibt |

`complete` und `reopen` statt eines Umschalters: Ein doppelter Tipp oder eine wiederholte Anfrage darf den Zustand nicht
zurückdrehen. Antwort: die Aufgabe; bei `complete` zusätzlich `{"task": {...}, "next": {...}|null}` (die Folgeaufgabe, wenn eine
entstand).

### Liste

`GET /tasks/?view=mine|assigned|archive&q=&due=overdue|today|week|none&priority=low|normal|high&limit=&offset=`

- `view`: `mine` (was ich erledigen soll, Standard), `assigned` (was ich anderen gegeben habe), `archive` (alles Erledigte, neueste
  zuerst, nur mit `q`). Unbekannte Werte gelten als Standard.
- `mine` und `assigned` liefern **nur Offenes**; Reihenfolge wie im Web (`_sortiert`: Fälligkeit, Uhrzeit ohne Angabe zuletzt,
  hohe Priorität zuerst, Anlage). Die App gruppiert selbst nach `today` (siehe unten) in Überfällig, Heute, Nächste 7 Tage,
  Später und Ohne Datum – dieselben Abschnitte wie im Web.
- `q` sucht in Titel und Notiz; `due` und `priority` wie `services.filtern`. Alle Filter gelten zugleich.
- Antwort zusätzlich zu `count` und `results`:

```json
{
  "today": "2026-11-04",
  "counts": {"open_mine": 5, "open_assigned": 2, "archive": 31, "overdue": 1},
  "ring": {"done": 2, "total": 4, "percent": 50},
  "recent_done": [ {Aufgabe}, {Aufgabe}, {Aufgabe} ]
}
```

  - `today`: das Datum nach Ortszeit des Servers; der Client rechnet die Abschnitte damit, nicht mit der Uhr des Handys.
  - `ring` und `recent_done` nur bei `view=mine` ohne `q`, `due`, `priority` und nur auf der ersten Seite (`offset=0`), sonst `null`.
    `ring` ist `services.tagesring` (`null`, wenn es nichts gibt); `recent_done` ist `services.zuletzt_erledigt` (höchstens drei).
  - `counts` immer (`services.aufgaben_fuer`).

### Anlegen und Ändern

Felder: `title` (Pflicht beim Anlegen, höchstens 200 Zeichen), `assignee_id`, `note`, `due_date`, `due_time`, `priority`,
`recurrence`. Validierung wie `TaskForm`:

- Eine wiederkehrende Aufgabe braucht `due_date`; eine Uhrzeit ohne Datum ist ein Fehler (`due_date`).
- Zuständig kann sein, wer aktiv ist und `abo_1` hat, dazu man selbst (`TaskForm.__init__`); sonst `validation_error` an
  `assignee_id`. Die Auswahl liefert schon `GET /users/` (aktive Benutzer ohne einen selbst, Phase 7a); die App ergänzt „ich“.
- Ändert sich der Zuständige, geht dieselbe Benachrichtigung hinaus wie im Web (`melde_zuweisung`).
- `null` löscht `note`, `due_date`, `due_time`; ein leeres `recurrence` (`""`) schaltet die Wiederholung ab.

### Benachrichtigungen

Die Typen `TASK_ASSIGNED`, `TASK_DONE`, `TASK_OVERDUE` stehen schon in `GET /notifications/`. Damit ein Tipp in der App zur
Aufgabe führt, soll `benachrichtigungen._ziel` auch `/apps/aufgaben/…#a-<key>` auslesen und `target` als
`{"kind": "task", "key": "<key>"}` liefern (`?ansicht=archiv#a-<key>` ebenso). `TASK_OVERDUE` zeigt auf die Liste
(`/apps/aufgaben/`) ohne Schlüssel: `target: null`.
Die tägliche Sammelmeldung der Überfälligen (`melde_ueberfaellige`) soll wie die OweMe-Fälligkeiten beim ersten Abruf des Tages
geprüft werden (`faelligkeiten_pruefen`).

## Bewusst nicht dabei

- Kein Umschalter, keine Unteraufgaben, keine Projekte – die Web-App kennt sie nicht.
- Kein Push (wie bei allen Meldungen, siehe `benachrichtigungen.py`).
- Keine Bearbeitung der Herkunft (`link`): sie entsteht in anderen Apps.
