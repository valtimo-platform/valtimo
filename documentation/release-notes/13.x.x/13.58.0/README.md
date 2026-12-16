# 13.58.0

Release date: 16-12-2026

{% hint style="warning" %}
This release contains security fixes. See [Security](#security) for details.
{% endhint %}

---

## Security

### Dependency updates

Spring Boot, Operaton, Tomcat, Hibernate, the PostgreSQL driver, Apache Tika, Bouncy Castle and
several other libraries were updated to versions that carry the latest security fixes.

---

## Migration

{% hint style="warning" %}
The changes in this section are technical in nature and are intended for developers and operators
who deploy and maintain Valtimo.
{% endhint %}

Valtimo now runs on new versions of its underlying frameworks and libraries, including Spring Boot 4
and Operaton 2. Functionality, configuration and stored data stay the same. Implementations with
their own code or plugins, or with a MySQL database, need to make changes before upgrading.

* [Upgrade to Valtimo 13.58.0](https://ritense-1.gitbook.io/valtimo-dev-docs/upgrading/13.58.0) —
  what developers and operators need to change.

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
| Building blocks | Input mappings that point to an item in a list, such as `doc:/applicants/0/bsn` now work: choose **Manual** as the target to enter one. |
