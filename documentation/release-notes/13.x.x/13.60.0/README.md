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

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Area name | New bugfix. |
