# 13.58.0

Release date: 16-12-2026

---

## New Features

### Retrieve zaakrollen in a process

Processes using the Zaken API plugin can now fetch the rollen (parties) linked to a zaak with the new **Retrieve zaakrollen** action. Optionally filter by generic role description (such as initiator or behandelaar) or by role type, and store the result in a process variable for later steps — for example, to find a specific role before deleting it.

---

## Enhancements

### Each user chooses how their task list refreshes

Users now decide for themselves whether their task list refreshes automatically when tasks change. Before, an administrator set this for everyone with a feature toggle.

- Click **More** next to the task list title and choose **Turn off automatic refresh** or **Turn on automatic refresh**. The choice is saved per user and applies to every task list.
- With automatic refresh off, the list keeps its rows while the user works. The button next to **More** shows when the list was last updated. Click it to refresh the tasks; while the list refreshes, the button shows **Refreshing…**.
- With automatic refresh on, a burst of task changes now refreshes the list once instead of once per change.

The **Enable manual task list refresh** feature toggle (`enableManualTaskListRefresh`) is deprecated and no longer shown under **Admin** > **Settings** > **Feature toggles**. Nothing changes for users: the first time a user opens the task list, the current value of the toggle is saved as their own choice. The toggle will be removed in Valtimo 14.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Building blocks | Input mappings that point to an item in a list, such as `doc:/applicants/0/bsn` now work: choose **Manual** as the target to enter one. |
