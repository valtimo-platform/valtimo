# 13.60.0

Release date: 30-12-2026

---

## New Features

### Upload temporary files as JSON

`POST /api/v1/resource/temp` now also accepts a JSON body with the file content as base64, next to the existing multipart upload. Callers that can only send JSON, such as external plugins, can use it to store a file with metadata and then start the upload process of a case. The documents are then stored with the Documenten API and Zaken API plugins that are already configured, without separate credentials for the plugin.

```json
{
  "fileName": "letter.pdf",
  "contentType": "application/pdf",
  "content": "JVBERi0xLjQK...",
  "metaData": {"titel": "Letter", "informatieobjecttype": "https://..."}
}
```

A JSON body is read into memory as a whole, so its size is limited separately: by default to files of 10 MiB. Change this with `valtimo.temporaryResourceStorage.maxJsonUploadSizeInBytes`. Larger requests are refused with status 413. The accepted MIME types (`valtimo.upload.acceptedMimeTypes`) and the virus scan apply as with a multipart upload.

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
