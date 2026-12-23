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
  these dependencies. The modules work the same as in `12.2.0.RELEASE`.

## Bugfixes

* New bugfix.

## Security

* **Objecten API plugin only accepts objects of its own Objecten API**

  The Objecten API plugin now validates object URLs more strictly and only accepts URLs that belong to the Objecten API it is configured with. If your Objecten API returns object URLs with a different host, port or path than the URL in the plugin configuration, update the plugin configuration to match, otherwise those objects can no longer be opened, changed or deleted.
