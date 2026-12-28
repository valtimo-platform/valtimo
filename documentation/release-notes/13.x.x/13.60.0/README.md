# 13.60.0

Release date: 30-12-2026

---

## New Features

### New feature title

New feature explanation.

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Building blocks | When a building block starts, an input mapping with an empty value is now checked against the building block version the process link points to. Before, Valtimo used the newest version. When the newest version allowed an empty value and the linked version did not, the empty value was written anyway and the building block failed to start with `expected type: ..., found: Null`. |
| IKO | A required search field of type number no longer keeps the search button disabled after a value is entered. |
