# 13.57.0

Release date: 02-12-2026

{% hint style="warning" %}
This release contains security fixes. See [Security](#security) for details.
{% endhint %}

---

## New Features

### New feature title

New feature explanation.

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
| Building blocks | When a building block starts, an input mapping with an empty value is now checked against the building block version the process link points to. Before, Valtimo used the newest version. When the newest version allowed an empty value and the linked version did not, the empty value was written anyway and the building block failed to start with `expected type: ..., found: Null`. |

---

## Security

| Severity | Fix |
|----------|-----|
| Medium | The list of allowed plugin host addresses (`valtimo.external-plugin.allowed-host-origins`) was ignored when it was written as a list or as one environment variable per address. Valtimo then allowed every address, so an administrator account could point a plugin host at any server and send it the secrets of its configurations. The list is now always used. If you wrote it in one of those forms, check that it contains the addresses of all your plugin hosts and apps (`scheme://host[:port]`). Valtimo does not start when a plugin host in a deployment file (`*.externalplugin.json`) is not on the list. |
| Medium | Without a list, Valtimo still accepts every plugin host address, but now logs a warning at startup. **A future major version will refuse every address when there is no list.** Add your plugin host and app addresses to `valtimo.external-plugin.allowed-host-origins` or `valtimo.external-plugin.additional-allowed-host-origins` now. To refuse unlisted addresses already, set `valtimo.external-plugin.allow-any-host-origin=false`; to keep accepting every address, set it to `true`. Plugin hosts that are already connected keep working either way, and Valtimo logs a warning for each one that is not on the list. |
