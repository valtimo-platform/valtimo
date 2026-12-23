# 13.59.0

Release date: 23-12-2026

---

## New Features

### Finalize all building blocks of a case definition at once

A case definition can only be finalized once all building blocks it uses are final, including building blocks nested in other building blocks. On the version management page of a draft case definition, the new **Finalize building blocks** action in the warning finalizes all of these draft building blocks in one go, instead of one by one.

Before anything is changed, a confirmation window lists:

* every draft building block that will be made final, and which building block it is nested in;
* the other case definitions, building blocks and processes that also use the same building block version. Finalizing a building block makes it final for them as well, so they can no longer change it.

Building blocks that are already final stay unchanged. If one building block cannot be finalized, for example because it still contains a draft process, nothing is finalized and the window shows which building blocks are blocking and why.

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Cases | The audit trail of a case now also shows the task and process events of its building blocks, such as a completed task. |
