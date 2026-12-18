# 13.58.0

Release date: 16-12-2026

{% hint style="warning" %}
This release contains security fixes. See [Security](#security) for details.
{% endhint %}

---

## Security

### Dependency updates

Spring Boot, Operaton, Tomcat, Hibernate, the PostgreSQL driver, Apache Tika, Bouncy Castle and
several other libraries were updated to versions that carry the latest security fixes.

---

## Migration

{% hint style="warning" %}
The changes in this section are technical in nature and are intended for developers and operators
who deploy and maintain Valtimo.
{% endhint %}

Valtimo now runs on new versions of its underlying frameworks and libraries, including Spring Boot 4
and Operaton 2. Functionality, configuration and stored data stay the same. Implementations with
their own code or plugins, or with a MySQL database, need to make changes before upgrading.

* [Upgrade to Valtimo 13.58.0](https://ritense-1.gitbook.io/valtimo-dev-docs/upgrading/13.58.0) —
  what developers and operators need to change.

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

### Each user chooses how their task list refreshes

Users now decide for themselves whether their task list refreshes automatically when tasks change. Before, an administrator set this for everyone with a feature toggle.

- Click **More** next to the task list title and choose **Turn off automatic refresh** or **Turn on automatic refresh**. The choice is saved per user and applies to every task list.
- With automatic refresh off, the list keeps its rows while the user works. The button next to **More** shows when the list was last updated. Click it to refresh the tasks; while the list refreshes, the button shows **Refreshing…**.
- With automatic refresh on, a burst of task changes now refreshes the list once instead of once per change.

The **Enable manual task list refresh** feature toggle (`enableManualTaskListRefresh`) is deprecated and no longer shown under **Admin** > **Settings** > **Feature toggles**. Nothing changes for users: the first time a user opens the task list, the current value of the toggle is saved as their own choice. The toggle will be removed in Valtimo 14.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Building blocks | Input mappings that point to an item in a list, such as `doc:/applicants/0/bsn` now work: choose **Manual** as the target to enter one. |
