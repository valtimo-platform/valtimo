# 13.59.0

Release date: 23-12-2026

---

## New Features

### Finalize all building blocks of a case definition at once

A case definition can only be finalized once all building blocks it uses are final, including building blocks nested in other building blocks. On the version management page of a draft case definition, the new **Finalize building blocks** action in the warning finalizes all of these draft building blocks in one go, instead of one by one.

Before anything is changed, a confirmation window lists:

* every draft building block that will be made final, and which building block it is nested in;
* the other case definitions, building blocks and processes that also use the same building block version. Finalizing a building block makes it final for them as well, so they can no longer change it.

Building blocks that are already final stay unchanged. If one building block cannot be finalized, for example because it still contains a draft process, nothing is finalized and the window shows which building blocks are blocking and why.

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

