# 13.57.0

Release date: 02-12-2026

---

## New Features

### New feature title

New feature explanation.

---

## Enhancements

### Timer start events create a case

A process with a timer start event, linked to a case definition with **Process creates new case** on, now creates a new, empty case every time the timer fires. Before, only the process started, and the first step that needed a case failed.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case | The case log now shows the team name when a team is assigned to a case, instead of an unresolved `{{assigneeName}}` placeholder. |
| Task | Task search fields with the field type single select dropdown or multi select dropdown can now be saved, instead of failing with a bad request error. |
