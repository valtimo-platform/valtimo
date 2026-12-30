# Document preview component

Show a document, such as a generated PDF or an uploaded file, inside a form.

## Overview

The Document preview component is a custom Form.io component that shows a document in a user
task. A case worker can check a generated decision letter or an uploaded attachment without
leaving the form. PDF files and images are shown in the form. Other file types can be
downloaded.

The component only displays. It does not collect input, and the backend ignores its value when
a form is submitted. A submission never overwrites the process variable or case field it reads,
also when the component is placed inside a datagrid, editgrid or container.

## How it works

You configure one **Source key**. When the form opens, Valtimo fills the component with the
value at that source, and the component loads the document from the Valtimo backend with the
user's own access token. The backend checks that the user may view the case that the document
is linked to.

| Source | Example | Value |
|--------|---------|-------|
| Process variable | `pv:beschikkingUrl` | A download URL, such as the `downloadUrl` variable that the Documenten API plugin sets after it stores a document |
| Case field | `doc:bijlagen` or `doc:pad.naar.bestand` | The value of an upload field: one or more uploaded files. `doc:/pad/naar/bestand` works too |

<figure><img src="../../../assets/configuration-guides/cases/forms/document-preview-component/03-rendered-preview.png" alt="A PDF shown by the Document preview component in a user task"><figcaption><p>A PDF shown by the Document preview component in a user task</p></figcaption></figure>

The component only loads URLs on the Valtimo backend (`/api/...`). A URL on another host, such
as a Documenten API URL, is not loaded, so the user's token is never sent elsewhere.

### Documents uploaded through a form

An upload field that stores files in the Documenten API puts each file in temporary storage
first, and the form stores the file, with its temporary `resourceId`, in the case. When the form
is submitted, Valtimo starts the document upload process. That process stores the file in the
Documenten API, links it to the zaak, and remembers the download URL for the `resourceId`. The
Document preview component looks up that download URL. This keeps working after the temporary
file has been removed.

This requires:

* an upload field that stores files in the Documenten API;
* a case property at the path of the upload field in the case definition;
* the **Document upload** process link and configured Documenten API and Zaken API plugins, and
  a zaak for the case;
* the standard document upload process, or your own process with the **Publish File Uploaded
  Event** step (`${uploadProcessDelegate.publishFileUploadedEvent(execution)}`).

The document can only be shown after the upload process has finished, so place the component in
a later task or another form, not in the form with the upload field.

For an upload field that stores files elsewhere, for example locally or in S3, the component uses
the file's own URL when that URL is on the Valtimo backend.

## Registration

The component must be registered in the application module before it can be used in forms.

```typescript
import {registerFormioDocumentPreviewComponent} from '@valtimo/components';

@NgModule({
  // ...
})
export class AppModule {
  constructor(private readonly injector: Injector) {
    registerFormioDocumentPreviewComponent(injector);
  }
}
```

After registration, the **Document preview** component appears in the Form.io form builder
under the **Advanced** section.

## Adding the component to a form

{% stepper %}
{% step %}
Open a form in the form editor, for example from the case's [Forms](../forms.md) tab
{% endstep %}
{% step %}
In the form builder, expand the **Advanced** group in the component palette and drag
**Document preview** onto the form

<figure><img src="../../../assets/configuration-guides/cases/forms/document-preview-component/01-form-builder.png" alt="The Document preview component in the form builder"><figcaption><p>The Document preview component in the form builder</p></figcaption></figure>
{% endstep %}
{% step %}
Fill in **Source key** and, if needed, the other settings described under [Configuration](#configuration)
{% endstep %}
{% step %}
Press **Save** in the component settings, then save the form
{% endstep %}
{% endstepper %}

## Configuration

<figure><img src="../../../assets/configuration-guides/cases/forms/document-preview-component/02-component-settings.png" alt="The Document preview component settings"><figcaption><p>The Document preview component settings</p></figcaption></figure>

| Field | Required | Description |
|-------|----------|-------------|
| Label | No | Label above the preview. Defaults to `Document preview`. |
| Hide Label | No | Hides the label. |
| Property Name | Yes | Unique key of the component in the form. Its value is never stored. |
| Source key | Yes | Where the document comes from: `pv:<name>` or `doc:<path>`. |
| Display | No | **Show immediately** (default) loads the document when the form opens. **After clicking a button** shows a button first. |
| Button text | No | Text of the button when **After clicking a button** is chosen. Defaults to `Show document`. |
| Height (px) | No | Height of the PDF viewer. Defaults to 680. |

With **After clicking a button**, the user task shows a button, and the document loads after the case
worker clicks it.

<figure><img src="../../../assets/configuration-guides/cases/forms/document-preview-component/04-load-button.png" alt="The Document preview component with a button to load the document"><figcaption><p>The Document preview component with a button to load the document</p></figcaption></figure>

### Form JSON example

A generated decision letter that the case worker loads with a button:

```json
{
  "type": "valtimo-document-preview",
  "key": "beschikkingPreview",
  "label": "Concept beschikking",
  "input": true,
  "properties": {
    "sourceKey": "pv:beschikkingUrl"
  },
  "customOptions": {
    "sourceKey": "pv:beschikkingUrl",
    "loadMode": "button",
    "buttonLabel": "Beschikking weergeven",
    "height": 680
  }
}
```

The process stores the document and its download URL first, for example with the Documenten API
plugin actions **Store temp document** and **Link document to zaak**, followed by
`${execution.setVariable("beschikkingUrl", downloadUrl)}`.

An uploaded attachment from the case:

```json
{
  "type": "valtimo-document-preview",
  "key": "aanvraagPreview",
  "label": "Aanvraag",
  "input": true,
  "properties": {
    "sourceKey": "doc:bijlagen.aanvraag"
  },
  "customOptions": {
    "sourceKey": "doc:bijlagen.aanvraag",
    "loadMode": "auto"
  }
}
```

## Messages

The component shows a message instead of the document when:

* the user has no access to the case of the document;
* the document is not found;
* the upload process has not finished yet, so no download URL is available;
* the source contains a URL that is not on the Valtimo backend.

## Related

* [Forms](../forms.md)
* [What is a form?](../../../fundamentals/form.md)
