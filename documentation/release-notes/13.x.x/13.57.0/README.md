# 13.57.0

Release date: 02-12-2026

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

### Timer start events create a case

A process with a timer start event, linked to a case definition with **Process creates new case** on, now creates a new, empty case every time the timer fires. Before, only the process started, and the first step that needed a case failed.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case | The case log now shows the team name when a team is assigned to a case, instead of an unresolved `{{assigneeName}}` placeholder. |
