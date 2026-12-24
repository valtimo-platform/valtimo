# 13.59.0

Release date: 23-12-2026

---

## New Features

### New feature title

New feature explanation.

---

## Enhancements

### More resultaattype fields in process variables

The **Retrieve resultaattypen** action now stores the full set of resultaattype fields for every entry — including the archiving fields, linked besluittypen and informatieobjecttypen, and validity dates — instead of only the URL and description as before.

The **Retrieve resultaattype** action can now also store the full details of the resolved resultaattype in a second, optional process variable, so a process no longer needs a separate lookup to get its fields after resolving the URL.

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

