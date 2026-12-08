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

### Allow an extra plugin host without overriding the platform default

Operators can now allow extra plugin host addresses with the new property `valtimo.external-plugin.additional-allowed-host-origins`. Its entries are added to `valtimo.external-plugin.allowed-host-origins` instead of replacing them, so a platform can ship a default host and a customer can add their own without repeating the platform's value.

Both properties now accept every standard Spring list form: a comma-separated value, a YAML list, and indexed environment variables such as `VALTIMO_EXTERNALPLUGIN_ADDITIONALALLOWEDHOSTORIGINS_0`. Before, only the comma-separated form was read and the other forms were silently ignored.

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
| Medium | The list of allowed plugin host addresses (`valtimo.external-plugin.allowed-host-origins`) is now also read when it is written as a YAML list or as indexed environment variables. Before, those forms were silently ignored, which left the list empty and allowed every address, so an administrator account could point a plugin host at any server and send it the service token, secret plugin settings and event broker credentials of its configurations. If you configured the list in one of those forms, it is now enforced: check that it contains the addresses of all your plugin hosts and apps (`scheme://host[:port]`). A deployment descriptor (`*.externalplugin.json`) whose host is not on the list stops Valtimo from starting. |
| Medium | Without a list, Valtimo still accepts every plugin host address, but now logs a warning at startup. **A future major version will refuse every address when no list is configured.** Add your plugin host and app addresses to `valtimo.external-plugin.allowed-host-origins` or `valtimo.external-plugin.additional-allowed-host-origins` now. To refuse every address that is not listed already, set `valtimo.external-plugin.allow-any-host-origin=false`; to keep accepting every address, set it to `true`. Hosts that are already registered keep working in all cases; Valtimo logs a warning for each one outside the list. |
