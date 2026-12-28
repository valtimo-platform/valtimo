# 13.60.0

Release date: 30-12-2026

---

## New Features

### New feature title

New feature explanation.

---

## Enhancements

### Task list search

Searching on `task:assignee` now also finds tasks by the assignee's full name, as shown in the task list.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case list, Task list | Sorting on a column with a `date` search field now also orders cases on the same day by time. |
| Case management | Exporting a case definition now includes the fixed options of dropdown search fields, and importing it restores them. |
| Choice fields | Deleting a choice field now also deletes its values. Before, a new choice field with the same key showed the values of the deleted one. Values left behind by choice fields that were deleted earlier are removed during the upgrade. |
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
