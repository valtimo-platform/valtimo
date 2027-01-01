# 13.60.0

Release date: 30-12-2026

---

## New Features

### Show documents in a form

The new **Document preview** form component shows a document, such as a generated PDF or an uploaded file, in a user task. As the source, choose a process variable with a download URL (`pv:`) or an upload field in the case (`doc:`). PDF files and images are shown in the form; other file types can be opened in a new tab.

More information: [Document preview component](https://ritense-1.gitbook.io/valtimo-dev-docs/configuration-guides/cases/forms/document-preview-component).

### Interactive table on the case detail page

The interactive table is now available as a widget on case detail tabs. It shows IKO data on a case with
filters, sortable columns and paging. Clicking a row can open the matching IKO view.
See [Tabs](../../../configuration-guides/cases/case-details/tabs.md) for how to configure it.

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
