<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin Host Release Notes

Release notes for the `ritense/valtimo-plugin-host` Docker image. Pick the version that matches your Valtimo version from [Version compatibility](../README.md#version-compatibility), and upgrade the host and Valtimo together.

## 1.1.0

Use with Valtimo 13.56.0 and up.

```bash
docker pull ritense/valtimo-plugin-host:1.1.0
```

### New

- **Contracts between plugins.** Plugins can offer services to other plugins and use them, for example one plugin generating a letter for another. Valtimo brokers every call, and a plugin can only use the contracts an administrator bound for it. See [Contracts](../develop-a-plugin.md#contracts--calling-and-serving-other-plugins) for plugin authors and [Contract calls and jobs](../../operations/plugin-host-deployment.md#contract-calls-and-jobs) for the Valtimo settings.
- **File downloads from plugin screens.** A plugin screen can let the user download a file, such as a generated document.

### Fixed

- Uploading a plugin and installing pre-installed plugins at startup failed with a permission error in the 1.0.x images.

### Security

- Updated third-party dependencies with known vulnerabilities.

### Upgrade notes

- **Upgrade together with Valtimo 13.56.0.** Valtimo 13.56.0 keeps working with a 1.0.x host, but plugins that use contracts do not run on it.
- **Database update.** The host updates its database at startup. If you set `DB_MIGRATE_ON_BOOT=false`, run `node dist/migrate.js` from the 1.1.0 image before starting the host.
- **Writable `/tmp`.** The host now unpacks uploaded and pre-installed plugins in `/tmp`. With a read-only root filesystem (Kubernetes `readOnlyRootFilesystem: true`), mount a writable volume such as an `emptyDir` at `/tmp`.
- **Stricter plugin check.** The host now rejects a plugin that declares Valtimo API endpoints without the `gzac_api` capability, or outbound URLs without `http_request`, also when the manifest lists no capabilities at all. Plugins already installed keep working; add the missing capability before uploading a new version.
- **Timeouts.** If you changed `WASM_TIMEOUT_MS`, keep it below Valtimo's `valtimo.external-plugin.contract.read-timeout` (40 seconds by default).

## 1.0.2

Use with Valtimo 13.47.0 to 13.55.x.

```bash
docker pull ritense/valtimo-plugin-host:1.0.2
```

- Maintenance release without functional changes. Runs on Node.js 22.23.4, which fixes CVE-2026-111497.

## 1.0.1

Use with Valtimo 13.47.0 to 13.55.x.

```bash
docker pull ritense/valtimo-plugin-host:1.0.1
```

- Supports plugin screens in the side panel, introduced in Valtimo 13.50.0.

## 1.0.0

Initial release.

```bash
docker pull ritense/valtimo-plugin-host:1.0.0
```
