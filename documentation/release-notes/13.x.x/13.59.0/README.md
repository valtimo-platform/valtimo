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

| Area | Fix |
|------|-----|
| Cases | The audit trail of a case now also shows the task and process events of its building blocks, such as a completed task. |
