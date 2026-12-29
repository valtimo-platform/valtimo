# 13.60.0

Release date: 30-12-2026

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
