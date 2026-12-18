# 13.59.0

Release date: 23-12-2026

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
| Cases | The audit trail of a case now also shows the task and process events of its building blocks, such as a completed task. |

---

## Security

| Severity | Fix |
|----------|-----|
| High | A plugin host deployment file (`*.externalplugin.json`) in an uploaded import archive could read the server's settings through `${…}` placeholders, and make Valtimo read local files or call any address through a package's `resource`. An administrator account could use this to read secrets such as database passwords. An uploaded deployment file with a `${…}` placeholder is now refused; write the values out instead. Placeholders still work in deployment files that Valtimo reads from its own resources at startup. A package's `resource` must now start with `classpath:`. |
