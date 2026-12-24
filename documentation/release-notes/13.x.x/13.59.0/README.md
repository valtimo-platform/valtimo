# 13.59.0

Release date: 23-12-2026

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

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix                                                                                                                                                                        |
|------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Cases | The audit trail of a case now also shows the task and process events of its building blocks, such as a completed task.                                                     |
| Cases | Changing a case and starting a process in one request now checks if the user may modify the case as it was and may start the process up front, rather than after the fact. |
| Case management | Opening a search field right after closing another one no longer shows an empty form. |
| Case management | The types of list columns and search fields in a case group are now shown in the selected language, in the lists and in the add and edit windows. |
| Tasks | A completed task now disappears from the case task list of other users who have the case open, also when completing it ends the process. |
| Tasks | Task search fields with the field type single select dropdown or multi select dropdown can now be saved.                                                                   |

---

## Security

| Severity | Fix |
|----------|-----|
| Medium | Fixed exposure of server settings and files, and requests to unintended addresses, through a plugin host deployment file (`*.externalplugin.json`) in an uploaded import. Uploaded deployment files can no longer contain `${…}` placeholders, and plugin packages must be referenced with `classpath:`. |

