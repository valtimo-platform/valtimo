<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin SDK Release Notes

Release notes for the [`@valtimo/plugin-sdk`](https://www.npmjs.com/package/@valtimo/plugin-sdk) npm package. Pick the version that matches your Valtimo version and plugin host from [Version compatibility](../README.md#version-compatibility).

## Unreleased

### New

- **Signing for the GZAC Exchange.** The Exchange only accepts external plugins whose zip is signed with an approved key of your organisation. Sign the packed zip with the new `valtimo-plugin-sign` command, or while packing with `valtimo-plugin-pack --key <pem>` (or the `VALTIMO_PLUGIN_SIGNING_KEY` environment variable). Signing is optional: unsigned zips still pack and install on a plugin host as before. See [`valtimo-plugin-sign`](../../../plugin-host/plugin-sdk/README.md#valtimo-plugin-sign).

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
