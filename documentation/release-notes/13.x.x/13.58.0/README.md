# 13.58.0

Release date: 16-12-2026

---

## New Features

### Building block references

Building block versions no longer have to be traced and updated by hand. The new **References** tab of a
building block version lists every case and building block that references it, with a link to the process
or actions tab where the reference is configured. **Update references**, on the building blocks list, opens a
wizard that moves those references onto another version — newer or older — of the same building block,
or onto another building block. See the [references documentation](../../../configuration-guides/building-blocks/references.md).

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
| Area name | New bugfix. |
