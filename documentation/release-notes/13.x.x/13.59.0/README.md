# 13.59.0

Release date: 23-12-2026

---

## New Features

### Show documents in a form

The new **Document preview** form component shows a document in a user task, such as a generated PDF or a file that was uploaded through a form. Configure one source: a process variable with a download URL, such as the `downloadUrl` that the Documenten API plugin sets (`pv:beschikkingUrl`), or the upload field in the case (`doc:pad.naar.bestand`). PDF files and images are shown in the form; per form you choose whether the document loads right away or after a click. The component replaces the combination of hidden fields, a button with custom JavaScript and an HTML element that was needed before.

More information: [Document preview component](https://ritense-1.gitbook.io/valtimo-dev-docs/configuration-guides/cases/forms/document-preview-component).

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

