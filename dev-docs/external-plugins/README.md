<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# External Plugin System

Developer and operator documentation for the external plugin system. The administrator-facing
documentation (connecting integrations, uploading, configuring, permissions) lives in the main
docs under
[Plugin configuration guides](https://docs.valtimo.nl/configuration-guides/plugins);
the concept introduction is
[What is an external plugin?](https://docs.valtimo.nl/fundamentals/external-plugins)

**New to the external plugin system?** Read
[How a plugin works with Valtimo](./develop-a-plugin.md#how-a-plugin-works-with-valtimo) first —
the lifecycle, the permission model, and how to pick a surface. It applies to apps just as much as
to packaged plugins, and the reference material below is hard to use without it.

| Document | For | Covers |
|---|---|---|
| [Developing an external plugin](./develop-a-plugin.md) | Plugin developers | How a plugin works with Valtimo, choosing a surface, the sandbox and its limits, scaffolding with `valtimo-plugin-init`, the manifest, the SDK backend API, frontend bundles, build/pack/upload, debugging, versioning |
| [Developing an app](./develop-an-app.md) | App developers | The GZAC↔integration contract a standalone service must implement, and the minimum subset of it |
| [The Valtimo API and event catalogue](./valtimo-api-and-events.md) | Plugin and app developers | Which API endpoints a plugin can reach and how to discover them, service vs user identity, endpoints no grant unlocks, and every event type with its payload |
| [Plugin host deployment](../operations/plugin-host-deployment.md) | Operators | Docker, environment reference, TLS, pre-installed packages, scaling, operational runbook |
| [Auto-deployment](./auto-deployment.md) | Implementation developers | Declaring integrations, packages, and configurations in `*.externalplugin.json` descriptors |

Reference material in the plugin-host directory: the [plugin-host README](../../plugin-host/README.md) (quick start,
bootstrap commands), the [host app README](../../plugin-host/app/README.md) (API reference, HMAC scheme,
transport security), the [SDK README](../../plugin-host/plugin-sdk/README.md) (CLI reference, toolchain,
frontend SDK), [TESTING.md](../../plugin-host/TESTING.md) (test layers and when to use which), and the
reference implementations [`sample-plugins/case-summary/`](../../plugin-host/sample-plugins/case-summary/)
(plugin) and [`sample-apps/demo-app/`](../../plugin-host/sample-apps/demo-app/) (app).

## Version compatibility

Valtimo, the plugin host, and the plugin SDK release separately. Each row below is a combination
Ritense builds, tests, and supports together — pick a row and keep all three components on it.

| Valtimo (GZAC) | Plugin host | Plugin SDK | Status |
|---|---|---|---|
| 13.56.0 and up | 1.1.0 | 1.1.0 | Current |
| 13.47.0 – 13.55.x | 1.0.2 | 1.0.0 | Previous |

Building a plugin with a side panel for Valtimo 13.50.0 – 13.55.x? Use SDK 1.1.0, because SDK
1.0.0 does not support side panels, and leave out contracts: they need Valtimo 13.56.0 and host
1.1.0.

Where each comes from: the host is the Docker Hub image `ritense/valtimo-plugin-host:<version>`
(version-tagged only — no `latest`), and the SDK is the npm package
[`@valtimo/plugin-sdk`](https://www.npmjs.com/package/@valtimo/plugin-sdk). Both are released on
their own cadence, independently of Valtimo and of each other, so pin both explicitly. What
changed in each version is in the [release notes](./release-notes/README.md).

How the three relate in practice:

- **SDK → plugin package.** A plugin is built against one SDK version, and `valtimo-plugin-pack`
  stamps that version into `manifest.sdkVersion`. It is diagnostic metadata — nothing rejects a
  package over it — so quote it when raising a support question.
- **Plugin package → Valtimo.** The manifest's `compatibility.minGzacVersion` /
  `maxGzacVersion` are checked against the running Valtimo version at upload and wherever the
  plugin surfaces in admin. A mismatch warns, never blocks — see
  [the manifest rules](./develop-a-plugin.md#manifest-rules).
- **Host ↔ Valtimo.** There is no version handshake; `/health` only reports that the host is up.
  A host from a different row can therefore look perfectly healthy while missing API surface
  Valtimo expects, so upgrade the two together.
