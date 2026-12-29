# 13.60.0

Release date: 30-12-2026

---

## New Features

### Delete a building block version

Remove building block versions that were created for testing or by mistake. Open the building block version, click
**More** and choose **Delete building block**. After you confirm, the version is deleted together with its processes,
decision tables, forms, form flows and document definition, including older versions of its processes. Finished runs
of the version are deleted with their data. Both draft and final versions can be deleted.

A building block version that is still in use cannot be deleted. Valtimo then lists what uses it: case definitions,
case actions, process links, process links that use one of its forms, migration plans or running instances. Remove
those references first and try again.

{% hint style="info" %}
Building block versions can only be deleted in environments where building blocks can be edited, such as development
and test environments.
{% endhint %}

---

## Enhancements

### Task list search

Searching on `task:assignee` now also finds tasks by the assignee's full name, as shown in the task list.

### Process links are kept when a process is uploaded again

When you upload a new version of a process in a draft case definition or building block, the process links of the
version it replaces are now copied to the new version. A process link to a building block version that no longer
exists is not copied.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case migration | After migrating a case to a version with building blocks, task data is now saved in the right building block and shows up in the case again. |
| Case list | A selected date in a date/time search field no longer changes into a technical format such as `2026-12-17T09:30:00.000Z` after selecting another date. |
| Case list, Task list | Sorting on a column with a `date` search field now also orders cases on the same day by time. |
| Case management | Exporting a case definition now includes the fixed options of dropdown search fields, and importing it restores them. |
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
