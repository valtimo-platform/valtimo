# 12.52.0

## New Features

* **New feature title**

  New feature explanation.

## Enhancements

* **New enhancement title**

  New enhancement explanation.

## Bugfixes

* New bugfix.

## Security

* **Deprecated Documenten API endpoints check access more strictly**

  The deprecated endpoints for downloading, changing and deleting a document
  (`/api/v1/documenten-api/{pluginConfigurationId}/files/{documentId}`) now check access more strictly. A document is
  only available through these endpoints when it is linked to a case the user can view. This applies whether or not
  `valtimo.authorization.zgwDocuments.enabled` is set. These endpoints will be removed in Valtimo 14.0. Use the
  endpoints that take the case as input instead
  (`/api/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}`).
