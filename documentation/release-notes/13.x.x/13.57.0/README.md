# 13.57.0

Release date: 02-12-2026

{% hint style="warning" %}
This release contains security fixes. See [Security](#security) for details.
{% endhint %}

---

## New Features

### External plugin screens can open a page in a new tab

A screen of an external plugin can now open a page outside Valtimo in a new browser tab, for example a form on a forms server, while the Valtimo page stays open. Which pages are allowed is decided by you: the plugin marks one of its configuration settings as the address of such pages, and the pages under the address you enter there are the only ones it can open. The **Permissions & plugins** step lists them under **Pages opened in a new tab**. A page only opens after the user clicks in the plugin screen, and the new tab has no access to Valtimo.

Plugins that open pages this way are built with plugin SDK 1.2.0; a plugin that does not use it is not affected.

More information: [Reviewing permissions](../../../configuration-guides/plugins/external-plugins/configure-a-plugin.md#reviewing-permissions).

---

## Enhancements

### Add plugin host addresses without replacing the default list

Operators can now allow extra plugin host addresses with the new setting `valtimo.external-plugin.additional-allowed-host-origins`. These addresses are added to the list in `valtimo.external-plugin.allowed-host-origins` instead of replacing it. A platform can ship its own addresses, and a customer can add theirs without copying the platform's.

Both settings now accept the addresses in any form: one value with commas between the addresses, a list, or one environment variable per address. Before, only the value with commas worked, and addresses written in another form were ignored without a warning.

More information: [Plugin host deployment, security considerations](https://ritense-1.gitbook.io/valtimo-dev-docs/operations/plugin-host-deployment#security-considerations).

### Timer start events create a case

A process with a timer start event, linked to a case definition with **Process creates new case** on, now creates a new, empty case every time the timer fires. Before, only the process started, and the first step that needed a case failed.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Case | The case log now shows the team name when a team is assigned to a case, instead of an unresolved `{{assigneeName}}` placeholder. |

---

## Security

| Severity | Fix |
|----------|-----|
| Medium | The list of allowed plugin host addresses (`valtimo.external-plugin.allowed-host-origins`) was ignored when it was written as a list or as one environment variable per address. Valtimo then allowed every address, so an administrator account could point a plugin host at any server and send it the secrets of its configurations. The list is now always used. If you wrote it in one of those forms, check that it contains the addresses of all your plugin hosts and apps (`scheme://host[:port]`). Valtimo does not start when a plugin host in a deployment file (`*.externalplugin.json`) is not on the list. |
| Medium | Without a list, Valtimo still accepts every plugin host address, but now logs a warning at startup. **A future major version will refuse every address when there is no list.** Add your plugin host and app addresses to `valtimo.external-plugin.allowed-host-origins` or `valtimo.external-plugin.additional-allowed-host-origins` now. To refuse unlisted addresses already, set `valtimo.external-plugin.allow-any-host-origin=false`; to keep accepting every address, set it to `true`. Plugin hosts that are already connected keep working either way, and Valtimo logs a warning for each one that is not on the list. |
