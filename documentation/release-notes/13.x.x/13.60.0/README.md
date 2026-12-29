# 13.60.0

Release date: 30-12-2026

---

## New Features

### Building block references

Building block versions no longer have to be traced and updated by hand. The new **References** tab of a
building block version lists every case and building block that references it, with a link to the process
or actions tab where the reference is configured. **Update references**, on the building blocks list, opens a
wizard that moves those references onto another version — newer or older — of the same building block,
or onto another building block. See the [references documentation](../../../configuration-guides/building-blocks/references.md).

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
