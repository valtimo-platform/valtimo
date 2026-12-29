# 13.60.0

Release date: 30-12-2026

---

## New Features

### Show documents in a form

The new **Document preview** form component shows a document in a user task, such as a generated PDF or a file that was uploaded through a form. Configure one source: a process variable with a download URL, such as the `downloadUrl` that the Documenten API plugin sets (`pv:beschikkingUrl`), or the upload field in the case (`doc:pad.naar.bestand`). PDF files and images are shown in the form; per form you choose whether the document loads right away or after a click. The component replaces the combination of hidden fields, a button with custom JavaScript and an HTML element that was needed before.

More information: [Document preview component](https://ritense-1.gitbook.io/valtimo-dev-docs/configuration-guides/cases/forms/document-preview-component).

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
