<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin Host Release Notes

Release notes for the `ritense/valtimo-plugin-host` Docker image. Pick the version that matches your Valtimo version from [Version compatibility](../README.md#version-compatibility), and upgrade the host and Valtimo together: nothing at runtime checks the pairing.

## 1.1.0

Use with Valtimo 13.56.0 and up.

```bash
docker pull ritense/valtimo-plugin-host:1.1.0
```

### New

- **Contracts between plugins.** The host delivers contract calls, contract jobs and job replies to plugins, and lets plugins call contracts through Valtimo. See [Contracts](../develop-a-plugin.md#contracts--calling-and-serving-other-plugins) and [Contract calls and jobs](../../operations/plugin-host-deployment.md#contract-calls-and-jobs).
  - New HMAC-signed routes `POST /plugins/{pluginId}/{version}/contracts/{contract}/{operation}` and `POST /plugins/{pluginId}/{version}/contract-replies`. A plugin without the matching export answers `501` (`CONTRACT_NOT_IMPLEMENTED` / `CONTRACT_REPLY_NOT_IMPLEMENTED`).
  - New host function `plugin_contract`. It needs no capability: the host refuses every contract outside the configuration's pushed grant with `CONTRACT_NOT_GRANTED`.
  - The configuration push accepts `grantedContracts`. Absent or empty grants no contracts.
  - The action route accepts an optional `replyHandle`, which the host passes to the plugin unread.
  - An `X-Valtimo-Correlation-Id` header on a contract delivery labels the host's logs and is passed on with every contract call the plugin makes.
- **Downloads from frontend bundles.** The bundle Content Security Policy sandbox now includes `allow-downloads`.

### Fixed

- Uploading a plugin package and installing pre-installed packages at boot failed in the published 1.0.x images with a permission error. The host extracted packages under `/app/.tmp`, which the image's unprivileged user cannot write. Packages now extract under the OS temp directory (`/tmp/valtimo-plugin-host` in the image).

### Changed

- The image's base is pinned to `node:22.23.4-alpine` instead of the floating `node:22-alpine` (CVE-2026-111497).
- Dependency upgrades: Fastify 5.12, undici 7.30 and Zod 4.
- `WASM_TIMEOUT_MS` is also the deadline for the contract calls a plugin makes, and `GZAC_API_TIMEOUT_MS` also bounds them. Keep `WASM_TIMEOUT_MS` below Valtimo's `valtimo.external-plugin.contract.read-timeout` (40 s by default).
- Stricter manifest check: `permissions.endpoints` without the `gzac_api` capability, or `permissions.egress` without `http_request`, is now rejected even when `permissions.capabilities` is left out. 1.0.x skipped the check when `capabilities` was absent.

### Upgrade notes

- **Database migration.** One migration adds the `granted_contracts` column to `plugin_configurations`. The host applies it at boot; with `DB_MIGRATE_ON_BOOT=false`, run `node dist/migrate.js` from the 1.1.0 image before starting it. Existing configurations grant no contracts until Valtimo pushes them again.
- **Writable `/tmp`.** The host now writes to `/tmp` during uploads and pre-install. With a read-only root filesystem (Kubernetes `readOnlyRootFilesystem: true`), mount a writable volume such as an `emptyDir` at `/tmp`.
- **Manifest check at install.** The stricter capability check applies to uploads and boot-time pre-install. Plugin versions already stored on the host keep loading. To fix a rejected package, add the missing capability.
- **From the `1.0.2-externalcontracts` pre-release.** The database already has the 1.1.0 schema. Contract deliveries no longer carry `requestedBy`.
- **Upgrade together with Valtimo.** Valtimo 13.56.0 also works with a 1.0.x host, but contract calls to plugins on that host fail with `PROVIDER_UNSUPPORTED`, and a 1.0.x host cannot load plugins that use contracts.

## 1.0.2

Use with Valtimo 13.47.0 to 13.55.x.

```bash
docker pull ritense/valtimo-plugin-host:1.0.2
```

- Rebuilt with the release pipeline pinned to Node.js 22.23.4 (CVE-2026-111497). No functional changes.

## 1.0.1

Use with Valtimo 13.47.0 to 13.55.x.

```bash
docker pull ritense/valtimo-plugin-host:1.0.1
```

- Accepts the `side-panel` frontend bundle type, for the side panel in Valtimo 13.50.0 and up. Packing a plugin with a `side-panel` bundle needs plugin SDK 1.1.0.

## 1.0.0

Initial release.

```bash
docker pull ritense/valtimo-plugin-host:1.0.0
```
