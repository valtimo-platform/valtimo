# 13.60.0

Release date: 30-12-2026

---

## New Features

### Set a substatus on a zaak

The Zaken API plugin has a new action, **Sub status zetten**, that adds a substatus to a zaak's
status — a short, timestamped note such as "Waiting for additional information" — without
changing the zaak's main status.

Configure:

- **Omschrijving** — the substatus text (up to 80 characters).
- **Doelgroep** — who can see the substatus: *Betrokkenen* (involved parties, the default) or
  *Intern*.
- **Tijdstip** — when the substatus was reached. Choose **Tekst** to enter a value directly, or
  **Datum/tijd** to pick one from a calendar. Leave empty to use the current moment; a moment in
  the future is rejected.
- **Status-URL** — the status the substatus belongs to; defaults to the zaak's current status.
  This must be a status the zaak has already had, otherwise the action fails instead of creating a
  new status for it.
- **Procesvariabele voor resultaat** — optionally stores the URL of the created substatus in a
  process variable.

---

## Enhancements

### Task list search

Searching on `task:assignee` now also finds tasks by the assignee's full name, as shown in the task list.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case migration | After migrating a case to a version with building blocks, task data is now saved in the right building block and shows up in the case again. |
| Case list | A selected date in a date/time search field no longer changes into a technical format such as `2026-12-17T09:30:00.000Z` after selecting another date. |
| Case list, Task list | Sorting on a column with a `date` search field now also orders cases on the same day by time. |
| Case management | Exporting a case definition now includes the fixed options of dropdown search fields, and importing it restores them. |
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
