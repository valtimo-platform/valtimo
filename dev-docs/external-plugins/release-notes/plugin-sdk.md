<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin SDK Release Notes

Release notes for the [`@valtimo/plugin-sdk`](https://www.npmjs.com/package/@valtimo/plugin-sdk) npm package. Pick the version that matches your Valtimo version and plugin host from [Version compatibility](../README.md#version-compatibility).

## 1.1.0

Use with Valtimo 13.56.0 and up and plugin host 1.1.0.

```bash
npm install --save-dev @valtimo/plugin-sdk@1.1.0
```

### New

- **Contracts between plugins.** See [Contracts](../develop-a-plugin.md#contracts--calling-and-serving-other-plugins).
  - Serve an operation with `onContractCall(contract, operation, handler)`, or with `onContractJob(contract, operation, handler)` for a `mode: "job"` operation.
  - Call an operation with `pluginCall(contract, operation, payload)`. Start a job with `pluginRequest(contract, operation, payload, options)` and finish an accepted job with `completeJob(jobId, outcome)`. Receive job outcomes with `onContractReply(handler)`.
  - Failures never throw. They return `{ status: "error", errorCode, errorMessage }`.
  - Actions receive an optional `input.replyHandle`. Pass it as `replyTo` to return a job's outcome to the process as a BPMN message.
  - Manifest: `provides` declares the contracts a plugin offers, `permissions.contracts` the contracts it calls. Contract names are `name@major`, for example `nl.ritense.openplan@1`.
  - `valtimo-plugin-build` exports `handle_contract_call` and `handle_contract_reply`. It imports the `plugin_contract` host function only when the manifest declares `provides` or `permissions.contracts`.
- **Side panel.** The `side-panel` frontend bundle type, `sdk.offerPanel(offer)`, `sdk.withdrawPanel(key, bundleKey?)` and the `PanelOffer` type. Valtimo has had the side panel since 13.50.0, but SDK 1.0.0 rejected the bundle type at pack time. See [Side panels](../develop-a-plugin.md#side-panels).
- **More HTTP methods.** `httpRequest.patch(url, body?, headers?)` and the generic `httpRequest.request(input)`, with the `HttpRequestInput` type.

### Changed

- **Opening a case page.** Valtimo 13.56.0 acts on the `navigate` event, which was reserved in 1.0.0. A bundle emits `sdk.emit("navigate", { route })` from a click handler. See [Opening a case page](../develop-a-plugin.md#opening-a-case-page).
- **Generated forms.** Valtimo 13.56.0 generates a plugin's settings form from a flat `configurationSchema` and the action-input form from `actions[].properties`, so the `config` and `process-link-action` bundles are optional. The types and README document the translation keys the generated forms read: `config.<property>.label`, `.tooltip`, `.placeholder` and `.options.<value>`, and the same under `action.<property>`. See [The generated forms](../develop-a-plugin.md#the-generated-forms).
- **Scaffold.** `valtimo-plugin-init` writes the sample action's labels as `action.greeting.label`, `.placeholder` and `.tooltip` in the base translations. The `process-link-action` template reads those keys; its own `actionConfig.greeting.*` keys are gone.
- `undefined` values in an object result are serialized as `null` for contract results, as they already were for action results.

### Upgrade notes

- **Stricter capability check.** `permissions.endpoints` without the `gzac_api` capability, or `permissions.egress` without `http_request`, is now rejected even when `permissions.capabilities` is left out. 1.0.0 skipped the check when `capabilities` was absent. Add the missing capability; plugin host 1.1.0 applies the same check at upload.
- **Contracts need host 1.1.0.** A plugin that uses contracts imports the `plugin_contract` host function, which plugin host 1.0.x does not provide. Rebuilding a plugin without contracts adds the two exports but no import, so it still runs on host 1.0.x.
- **Own `index.d.ts`.** A project that ships its own `index.d.ts` instead of the generated interface must declare `plugin_contract(input: PTR): PTR;` itself, plus the `handle_contract_call` and `handle_contract_reply` exports, to use contracts.
- **Existing projects.** Existing `actionConfig.*` translation keys keep working; renaming them is not required.

## 1.0.0

Initial release.

```bash
npm install --save-dev @valtimo/plugin-sdk@1.0.0
```
