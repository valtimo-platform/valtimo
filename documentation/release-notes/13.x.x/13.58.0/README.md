# 13.58.0

Release date: 16-12-2026

---

## New Features

### Upload a new version of a document

Replace a document in a case with a new file, without losing its history. In the **Documents** tab, choose **Upload new version** in the document's menu. The document keeps its title, status and link to the zaak, its version number goes up, and earlier versions stay available in the Documenten API.

<figure><img src="../../../assets/configuration-guides/cases/zgw/document-versions/03-documents-list-new-version.png" alt=""><figcaption>Document at version 2</figcaption></figure>

Processes can do the same with the new Documenten API plugin action **Upload new document version**.

**[Try it out →](../../../configuration-guides/cases/zgw/document-versions.md)**

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Documents | **Edit** is disabled for definitive documents even when the menu is opened before the page has finished loading |
| Documents | Editing a definitive document that cannot be changed shows a clear message instead of an unexpected error |
