# 13.57.0

Release date: 02-12-2026

---

## New Features

### New feature title

New feature explanation.

---

## Enhancements

### Automatic task list refresh per user

Each user can now choose whether their task list refreshes automatically when tasks change. Open the menu (⋮) in the task list toolbar and choose **Turn on automatic refresh** or **Turn off automatic refresh**. The choice is saved for each user and applies to every task list.

With automatic refresh off, the list stays as it is while you work. When tasks change, the toolbar shows **Tasks have changed**, and you update the list with **Refresh tasks**.

The task list also refreshes once for a burst of task changes, instead of once per change.

The **Refresh task list manually by default** feature toggle under **Admin** > **Settings** > **Feature toggles**, previously called **Enable manual task list refresh**, now only sets the default for users who have not made a choice yet.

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
