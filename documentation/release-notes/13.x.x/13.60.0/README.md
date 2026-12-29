# 13.60.0

Release date: 30-12-2026

---

## New Features

### Delete a building block version

Remove building block versions that were created for testing or by mistake. Open the building block version, click
**More** and choose **Delete building block**. After you confirm, the version is deleted together with its processes,
decision tables, forms, form flows and document definition, including older versions of its processes. Both draft and
final versions can be deleted.

A building block version that is still in use cannot be deleted. Valtimo then lists what uses it: case definitions,
case actions, process links, process links that use one of its forms, migration plans or instances. Remove those
references first and try again.

{% hint style="info" %}
Building block versions can only be deleted in environments where building blocks can be edited, such as development
and test environments.
{% endhint %}

---

## Enhancements

### Process links are kept when a process is uploaded again

When you upload a new version of a process in a draft case definition or building block, the process links of the
version it replaces are now copied to the new version.

---

## Bugfixes

| Area | Fix |
|------|-----|
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
