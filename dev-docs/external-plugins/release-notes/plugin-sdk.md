<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin SDK Release Notes

Release notes for the [`@valtimo/plugin-sdk`](https://www.npmjs.com/package/@valtimo/plugin-sdk) npm package. Pick the version that matches your Valtimo version and plugin host from [Version compatibility](../README.md#version-compatibility).

## 1.2.0

Use with Valtimo 13.57.0 and up and plugin host 1.1.0.

```bash
npm install --save-dev @valtimo/plugin-sdk@1.2.0
```

### New

- **Opening a page in a new tab.** A plugin screen can open a page outside Valtimo in a new browser tab with `sdk.openExternal(url)`, for example a form on a forms server. Mark the configuration property that holds the page's base URL with `"x-external-link": true`; Valtimo opens only pages under the value the administrator entered, only after a click, and answers `{ opened, reason }` so the screen can fall back. Needs Valtimo 13.57.0 and up — an older Valtimo does not answer, and the call resolves as `unsupported`. See [Opening an external page in a new tab](../develop-a-plugin.md#opening-an-external-page-in-a-new-tab).

### Changed

- Packing now checks `x-external-link` the way it checks `x-egress-target`: the property must be a string with `"format": "uri"`.

## 1.1.0

Use with Valtimo 13.56.0 and up and plugin host 1.1.0.

```bash
npm install --save-dev @valtimo/plugin-sdk@1.1.0
```

### New

- **Contracts between plugins.** Offer operations to other plugins with `onContractCall` and `onContractJob`, and declare them under `provides` in the manifest. Use another plugin's operations with `pluginCall` for an immediate answer, or `pluginRequest` for a long-running job, and declare them under `permissions.contracts`. See [Contracts](../develop-a-plugin.md#contracts--calling-and-serving-other-plugins).
- **Side panel.** Show content in Valtimo's side panel with a `side-panel` bundle, `sdk.offerPanel()` and `sdk.withdrawPanel()`. Needs Valtimo 13.50.0 and up. See [Side panels](../develop-a-plugin.md#side-panels).
- **Opening a case page.** A plugin screen can open a case page with `sdk.emit("navigate", { route })` from a click handler. Needs Valtimo 13.56.0 and up. See [Opening a case page](../develop-a-plugin.md#opening-a-case-page).
- **Generated forms.** Valtimo 13.56.0 and up builds the settings form and the action form from the manifest, so simple plugins no longer need a `config` or `process-link-action` bundle. Labels, tooltips and placeholders come from your translations. See [The generated forms](../develop-a-plugin.md#the-generated-forms).
- **More HTTP methods.** `httpRequest.patch()`, and `httpRequest.request()` for any method.

### Changed

- New projects from `valtimo-plugin-init` label the sample action with `action.<property>.label`, `.placeholder` and `.tooltip` translation keys, which Valtimo's generated action form also reads. Existing projects keep working unchanged.

### Upgrade notes

- **Stricter capability check.** Packing now fails when the manifest declares Valtimo API endpoints without the `gzac_api` capability, or outbound URLs without `http_request`, also when it lists no capabilities at all. Add the missing capability.
- **Contracts need host 1.1.0.** A plugin that uses contracts runs only on plugin host 1.1.0 and up.
- **Own `index.d.ts`.** If your project has its own `index.d.ts`, add the contract declarations listed in the [SDK README](../../../plugin-host/plugin-sdk/README.md#contracts) before using contracts.

## 1.0.0

Initial release.

```bash
npm install --save-dev @valtimo/plugin-sdk@1.0.0
```
