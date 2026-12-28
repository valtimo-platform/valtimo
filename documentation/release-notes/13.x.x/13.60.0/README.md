# 13.60.0

Release date: 30-12-2026

---

## New Features

### Delete a building block version

Remove building block versions that were created for testing or by mistake. Open the building block version, click
**More** and choose **Delete building block**. After you confirm, the version is deleted together with its processes,
decision tables, forms, form flows and document definition. Both draft and final versions can be deleted.

A building block version that is still in use cannot be deleted. Valtimo then lists what uses it: case definitions,
case actions, process links or running instances. Remove those references first and try again.

{% hint style="info" %}
Building block versions can only be deleted in environments where building blocks can be edited, such as development
and test environments.
{% endhint %}

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
