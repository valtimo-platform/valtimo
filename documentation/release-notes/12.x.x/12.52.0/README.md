# 12.52.0

## New Features

* **New feature title**

  New feature explanation.

## Enhancements

* **S3 resource and AWS modules now ship with Valtimo**

  The `com.ritense.valtimo:s3-resource` and `com.ritense.valtimo:aws` modules, which store uploaded files in Amazon S3,
  now ship with Valtimo and use the Valtimo version, for example `12.52.0`. They are also in the Valtimo dependency
  BOM. Before, they were released separately from valtimo-backend-plus-libraries with their own version, such as
  `12.2.0.RELEASE`.

  **Hint:** if your project uses `s3-resource` or `aws` with a `12.x.y.RELEASE` version from
  valtimo-backend-plus-libraries, switch to the Valtimo version. If you use the Valtimo BOM, remove the version from
  these dependencies. Apart from the fixes under [Security](#security), the modules work the same as in
  `12.2.0.RELEASE`.

## Bugfixes

* New bugfix.

## Security

* **Changing and downloading case documents requires access to the case**

  Access checks on the documents of a case are stricter. Downloading, viewing the details of, changing and deleting a
  document now also requires permission to view the case the document belongs to. Previously a signed-in user who could
  not open a case could still download, change or delete its documents by referencing them directly.
  
* **Form files can no longer be opened without logging in**

  Files can no longer be opened through the old form file link (`GET /api/v1/form-file`) without logging in, and
  files can no longer be deleted through this link. This link is deprecated; use the case document endpoints instead.

* **Deprecated Documenten API endpoints check access more strictly**

  The deprecated endpoints for downloading, changing and deleting a document
  (`/api/v1/documenten-api/{pluginConfigurationId}/files/{documentId}`) now check access more strictly. A document is
  only available through these endpoints when it is linked to a case the user can view. This applies whether or not
  `valtimo.authorization.zgwDocuments.enabled` is set. These endpoints will be removed in Valtimo 14.0. Use the
  endpoints that take the case as input instead
  (`/api/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}`).
  
* **Objecten API plugin only accepts objects of its own Objecten API**

  The Objecten API plugin now validates object URLs more strictly and only accepts URLs that belong to the Objecten API it is configured with. If your Objecten API returns object URLs with a different host, port or path than the URL in the plugin configuration, update the plugin configuration to match, otherwise those objects can no longer be opened, changed or deleted.

* **Files in Amazon S3 can only be opened by users with access**

  When files are stored in Amazon S3 with the `s3-resource` module, a file attached to a case can now only be opened by
  users who are allowed to view that case, and can only be removed from within the case. A file that is not yet
  attached to a case can only be opened or removed by the person who uploaded it.

* **Files in Amazon S3 can only be attached by the person who uploaded them**

  When files are stored in Amazon S3 with the `s3-resource` module, a user can no longer attach a file that someone
  else uploaded to a case, either while uploading or through a form. Users can also no longer add a file to Valtimo
  that they did not upload themselves.

* **Completing a task no longer deletes files**

  Completing a task can no longer delete files. The `filesToDelete` field in the request to complete a task is
  deprecated and ignored. Remove files from within the case instead.

* **Details of uploaded files are no longer readable by other users**

  Details stored with an uploaded file can no longer be read by other users, apart from the link needed to download
  it. The person who uploads a file is now always recorded correctly.

* **Task forms are checked against their case before uploaded files are processed**

  Submitting a task form for a case that the task does not belong to is now rejected before any uploaded files in it
  are processed. Before, these files could already be added to that case before the submission was rejected.

{% hint style="warning" %}
If you store files in Amazon S3 with the `s3-resource` module, after upgrading:

* Files uploaded before this version that were never attached to a case can only be opened by administrators.
* Anyone who was in the middle of uploading a file during the upgrade has to upload it again.
* In the rare case that one file was attached to more than one case, it stays available in only one of them.
{% endhint %}
