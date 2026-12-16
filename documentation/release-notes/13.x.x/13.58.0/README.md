# 13.58.0

Release date: 16-12-2026

---

## New Features

### Configuration per case definition

Values that differ per environment, such as an email address or whether a step is switched on, no longer have to be built into a process. Add them on the new **Configuration** tab of a case definition, each with a default value. Each environment can then use its own value, also on a finalized version, without changing the case definition.

The tab shows the value each key has in this environment, and whether it is the environment value or the default value. Click a row to change the value, or click **Use default value** to go back to the default.

Each key has a type: text, number, yes/no or JSON. A value that does not match its type cannot be saved, so a typo shows up right away instead of when a process runs.

**[Try it out →](../../../configuration-guides/cases/configuration.md)**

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
| Building blocks | A call activity that chooses its process with an expression, for example from the case configuration, now keeps its expression version tag when a building block or case definition is deployed. Exporting a case definition with such a call activity no longer fails. |
