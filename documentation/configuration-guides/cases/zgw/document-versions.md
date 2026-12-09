# Document versions

Users can replace a document in a case with a new file while keeping the document and its history.

## Overview

Uploading a new version replaces the content of a document stored in the Documenten API. The Documenten API raises the version number of the document by one. The document stays linked to the zaak, and its metadata, such as title, status and information object type, is kept.

The document list in a case always shows the latest version of each document. Earlier versions are not shown in Valtimo, but they remain available in the Documenten API.

{% hint style="info" %}
The Documenten API also creates a new version when only the metadata of a document is changed with **Edit**.
{% endhint %}

---

## Uploading a new version

{% stepper %}
{% step %}
Open a case and click the **Documents** tab
{% endstep %}
{% step %}
Open the overflow menu (⋮) of the document and click **Upload new version**

<figure><img src="../../../assets/configuration-guides/cases/zgw/document-versions/01-row-menu-upload-new-version.png" alt=""><figcaption>Upload new version in the menu</figcaption></figure>
{% endstep %}
{% step %}
Select the new file. Files larger than the configured upload limit are rejected before they are sent.
{% endstep %}
{% step %}
Check the file names in the confirmation and click **Upload version**

<figure><img src="../../../assets/configuration-guides/cases/zgw/document-versions/02-new-version-confirmation.png" alt=""><figcaption>Upload confirmation</figcaption></figure>
{% endstep %}
{% endstepper %}

The document list reloads and shows the new file name and version number:

<figure><img src="../../../assets/configuration-guides/cases/zgw/document-versions/03-documents-list-new-version.png" alt=""><figcaption>Document at version 2</figcaption></figure>

### Showing the version number

The version number is only visible when the document list has a **Version** column. Add this column under **ZGW** → **Document columns** of the case definition. See [Document columns](document-columns.md).

---

## When the action is unavailable

**Upload new version** is disabled in the overflow menu when:

- The user does not have permission to modify the document. See [Access control](#access-control).
- The document has the status **Definitive** and the Documenten API version does not support changing definitive documents. Changing definitive documents requires Documenten API version 1.4.0 or later. The detected version is shown on the [General](general.md#documenten-api-version) sub-tab.

In both situations **Edit** is disabled as well.

<figure><img src="../../../assets/configuration-guides/cases/zgw/document-versions/04-disabled-for-definitive-document.png" alt=""><figcaption>Actions disabled for a definitive document</figcaption></figure>

---

## Earlier versions

Valtimo does not list earlier versions of a document. Download, preview and the document list always use the latest version. Earlier versions are kept in the Documenten API, which can return a specific version of a document and its audit trail.

---

## Access control

Access to uploading a new version can be configured through access control. It uses the same permission as editing a document.
More information about access control can be found [here](../../access-control/README.md).

### Resources and actions

| Resource type | Action | Effect |
|---------------|--------|--------|
| `com.ritense.documentenapi.authorization.ZgwDocument` | `modify` | Allows editing a document and uploading a new version of it |

### Examples

<details>
<summary>Permission to upload new versions of all documents</summary>

```json
{
    "resourceType": "com.ritense.documentenapi.authorization.ZgwDocument",
    "action": "modify",
    "conditions": []
}
```

</details>

<details>
<summary>Permission to upload new versions of documents that are not definitive</summary>

```json
{
    "resourceType": "com.ritense.documentenapi.authorization.ZgwDocument",
    "action": "modify",
    "conditions": [
        {
            "type": "field",
            "field": "status",
            "operator": "!=",
            "value": "definitief"
        }
    ]
}
```

</details>

---

## Uploading a new version from a process

The Documenten API plugin has an **Upload new document version** action that does the same from a process. It replaces an existing document with a file uploaded earlier in the process and stores the new version number in a process variable. See the developer documentation for its configuration.
