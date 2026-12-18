# 13.59.0

Release date: 23-12-2026

---

## New Features

### Zaakeigenschappen from the Zaken and Catalogi API plugins

Two new plugin actions make a zaak's properties and a zaaktype's property definitions available to a process:

- **Get zaakeigenschappen** (Zaken API plugin) stores every zaakeigenschap of the zaak linked to the case that matches a given property URL and/or name in a process variable. Leaving both empty returns every zaakeigenschap of the zaak.
- **Get eigenschappen from zaaktype** (Catalogi API plugin) stores the property definitions configured on a zaaktype — name, definition, explanation, group, format, length, cardinality, and value set — in a process variable. Optionally filter by zaaktype identification, validity date, or publication status, and page through the results.

{% hint style="success" %}
The Zaken API and Catalogi API plugins are ZGW plugins and can only be used in the GZAC edition.
{% endhint %}

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Cases | The audit trail of a case now also shows the task and process events of its building blocks, such as a completed task. |
