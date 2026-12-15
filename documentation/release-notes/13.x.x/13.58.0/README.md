# 13.58.0

Release date: 16-12-2026

---

## New Features

### New feature title

New feature explanation.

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
| Building blocks | A building block input mapping can now target an array item, such as `doc:/applicants/0/bsn`, or append one with `doc:/applicants/-/bsn`. Switch the target to **Manual** to enter it. Existing mappings with such a target, for example from auto-deployment, can now be opened and saved, and are kept when you change the building block version. |
