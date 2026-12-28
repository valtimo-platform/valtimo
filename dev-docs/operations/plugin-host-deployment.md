<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Plugin host configuration & deployment

> **Audience:** operators running the plugin host as a service. (Contributors working in the
> Valtimo repository: `cd plugin-host && npm run dev` is the local one-liner — see the
> [plugin-host README](../../plugin-host/README.md).) Full reference: [app README](../../plugin-host/app/README.md).

The plugin host is a stateful Node.js service (Fastify + Extism). Plugin packages live on disk;
plugin configurations, plugin KV data, and logs live in its own PostgreSQL database. Both must be
persisted and backed up.

Nothing GZAC-owned is *authored* on the host, though. Service tokens, granted permissions, secret
properties, and broker details all arrive in GZAC's configuration pushes and are stored as a local
replica of what GZAC holds. GZAC remains the source of truth and re-pushes every ~60 seconds, so a
lost `plugin_configurations` table is restored within one polling cycle. The host's own
configuration is the environment variables below — nothing else.

## Overview

```
┌─────────────────┐         ┌─────────────────┐         ┌─────────────────┐
│   GZAC (Java)   │◀───────▶│   Plugin Host   │◀───────▶│   PostgreSQL    │
│                 │  HMAC   │   (Node.js)     │         │   (host's DB)   │
└─────────────────┘         └─────────────────┘         └─────────────────┘
                                    │
                                    ▼
                            ┌─────────────────┐
                            │  /data/plugins  │
                            │  (package store)│
                            └─────────────────┘
```

The host receives configuration pushes from GZAC every ~60 seconds, including service tokens,
granted permissions, and broker details. It runs Wasm plugins in sandboxes and serves frontend
bundles to the browser.

## Prerequisites

- Docker (or Kubernetes)
- PostgreSQL 14+ (dedicated database for the host)
- Network connectivity between GZAC, the plugin host, and PostgreSQL
- (Optional) TLS certificates for HTTPS — required for non-loopback deployments
- (Optional) RabbitMQ if plugins consume platform events

Pick the host version that matches your Valtimo version — see
[Version compatibility](../external-plugins/README.md#version-compatibility). Nothing at runtime
checks this pairing, so a mismatched host still reports healthy.

## Configuration

### Required

| Variable | Type | Description |
|----------|------|-------------|
| `ADMIN_TOKEN` | string | The shared secret GZAC signs every request with (HMAC). The value the admin enters as **Secret** when adding the host. **Minimum 16 characters** — the host refuses to start below that, and GZAC refuses to register or update a connection with a shorter one. Generate with `openssl rand -hex 32`. |
| `DB_HOST` | string | PostgreSQL hostname |
| `DB_NAME` | string | Database name |
| `DB_USER` | string | Database user |
| `DB_PASSWORD` | string | Database password |

Miss any of them and the host exits at startup listing what it needs.

### Optional

| Variable | Type | Default | Description |
|----------|------|---------|-------------|
| `PORT` | number | `8090` | HTTP(S) listen port |
| `PLUGIN_STORAGE_DIR` | string | `/data/plugins` | Where installed packages live (persist this). Set by the image; outside it the code default is `./plugins`. |
| `DB_PORT` | number | `5432` | PostgreSQL port |
| `DB_MIGRATE_ON_BOOT` | boolean | `true` | Apply pending migrations at boot. Set `false` when a pre-deploy job runs migrations. |
| `HOST_ID` | string | OS hostname | Event-queue identity — replicas of one host must share this value |
| `TLS_CERT_PATH` | string | unset | Path to TLS certificate. Required for non-loopback hosts. |
| `TLS_KEY_PATH` | string | unset | Path to TLS private key |
| `TLS_CA_PATH` | string | unset | Path to CA certificate (optional) |
| `TRUST_PROXY` | boolean | `false` | Honour `X-Forwarded-For` for client addresses. Enable behind a reverse proxy. |
| `PLUGIN_PREINSTALL_DIR` | string | `/data/preinstalled` | Boot-time package directory. Set by the image; outside it the code default is `./preinstalled`. |
| `PLUGIN_PREINSTALL_OVERWRITE` | boolean | `false` | Replace an installed version whose content differs — throwaway environments only |
| `LOG_LEVEL` | string | `info` | Logging level |
| `LOG_RETENTION_DAYS` | number | `30` | `plugin_logs` retention (cleanup runs 6-hourly) |
| `WASM_TIMEOUT_MS` | number | `30000` | Hard wall-clock cap per plugin call |
| `WASM_MAX_MEMORY_PAGES` | number | `4096` | Per-instance guest memory cap (4096 = 256 MiB; 0 uncaps) |
| `WASM_POOL_MIN_INSTANCES` | number | `1` | Per-plugin-version instance pool minimum |
| `WASM_POOL_MAX_INSTANCES` | number | `10` | Per-plugin-version instance pool maximum |
| `WASM_POOL_ACQUIRE_TIMEOUT_MS` | number | `30000` | Max wait for a free instance under load |
| `WASM_INSTANCE_IDLE_TTL_MS` | number | `600000` | Idle instances are evicted; a quiet host returns to zero |
| `GZAC_API_TIMEOUT_MS` | number | `60000` | Bound on plugin→GZAC callbacks |
| `UPLOAD_MAX_BYTES` | number | `104857600` | Package size cap (100 MiB), on the compressed zip |
| `PLUGIN_MAX_UNCOMPRESSED_BYTES` | number | `268435456` | Cap on what a package *expands to* (256 MiB). A small zip declaring gigabytes is refused with a 400 before anything is inflated. Raise only for genuinely large frontend bundles. |
| `DATA_RATE_LIMIT_PER_MINUTE` | number | `120` | Per-configuration rate limit on the public `/data` route |
| `ADMIN_RATE_LIMIT_PER_MINUTE` | number | `120` | Per-IP budget for HMAC-authenticated admin routes |
| `BUNDLE_RATE_LIMIT_PER_MINUTE` | number | `600` | Per-IP budget for public bundle/logo/manifest routes |
| `USER_TOKEN_INTROSPECTION_TIMEOUT_MS` | number | `10000` | Bound on the `/data` token check against GZAC |
| `CONFIG_CACHE_TTL_MS` | number | `10000` | Config read-cache; also bounds cross-replica visibility of pushes |
| `HOST_ALLOWED_INTERNAL_CIDRS` | string | unset | Comma-separated CIDRs plugins may reach despite being private address space |
| `HOST_ALLOW_HTTP` | boolean | `false` | Allow plain-http egress targets — local development only |
| `HOST_ALLOW_PRIVATE_NETWORK` | boolean | `false` | Disables the SSRF classifier — local development only |
| `ALLOWED_FRAME_ANCESTORS` | string | unset | Extra browser origins allowed to frame plugin screens |
| `FRAME_ANCESTOR_STALE_MS` | number | `604800000` | How long an announced GZAC stays in the frame allowlist (7 days) |

### Example Configuration

```bash
# .env
ADMIN_TOKEN=your-strong-shared-secret   # min 16 chars; openssl rand -hex 32
DB_HOST=db
DB_PORT=5432
DB_NAME=pluginhost
DB_USER=pluginhost
DB_PASSWORD=your-db-password
HOST_ID=plugin-host-prod
TLS_CERT_PATH=/tls/tls.crt
TLS_KEY_PATH=/tls/tls.key
```

## Deployment

### Docker

The host ships as the `ritense/valtimo-plugin-host` image on Docker Hub (port 8090), released on
its own cadence with the version as the tag — `ritense/valtimo-plugin-host:1.1.0`. **No `latest`
tag is ever published**: pin the version from the
[compatibility table](../external-plugins/README.md#version-compatibility). A minimal deployment
is the image plus its own PostgreSQL:

```yaml
services:
  plugin-host:
    image: ritense/valtimo-plugin-host:1.1.0
    environment:
      ADMIN_TOKEN: ${ADMIN_TOKEN:?set a strong shared secret}
      DB_HOST: db
      DB_PORT: "5432"            # the in-network port — 5434 is only the dev compose host mapping
      DB_NAME: pluginhost
      DB_USER: pluginhost
      DB_PASSWORD: ${DB_PASSWORD:?}
      # HOST_ID: my-host         # replicas of one host must share this value
      # TLS_CERT_PATH: /tls/tls.crt   # required for any non-loopback GZAC connection
      # TLS_KEY_PATH: /tls/tls.key
    ports: ["8090:8090"]
    volumes:
      - plugin-storage:/data/plugins           # installed packages — must persist
      # - ./my-plugins:/data/preinstalled:ro   # packages installed at boot (see below)
      # - ./tls:/tls:ro                        # the cert/key the TLS_* paths point at
    depends_on:
      db:
        condition: service_healthy
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_USER: pluginhost
      POSTGRES_PASSWORD: ${DB_PASSWORD:?}
      POSTGRES_DB: pluginhost
    volumes:
      - plugin-host-db:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U pluginhost -d pluginhost"]
      interval: 5s
      timeout: 5s
      retries: 5
volumes:
  plugin-storage:
  plugin-host-db:
```

The image applies pending migrations at boot; in production prefer `DB_MIGRATE_ON_BOOT=false`
with a pre-deploy job or init container running `node dist/migrate.js` from the same image, given
the same `DB_*` variables (it needs no `ADMIN_TOKEN`). The
image ships no plugins — `/data/preinstalled` starts empty (see
[Shipping plugins](#shipping-plugins-with-the-host)). Replicas of one host must share the
database, the `/data/plugins` volume, and `HOST_ID`.

The container runs as the unprivileged `node` user (uid 1000), so a Kubernetes deployment can set
`runAsNonRoot`. The host writes only to `/data`, owned by that uid in the image, and to `/tmp`,
where uploads and pre-installed packages are extracted. With a read-only root filesystem, mount a
writable volume such as an `emptyDir` at `/tmp`. A mounted `/data/plugins` volume or read-only
`/data/preinstalled` directory must be readable — and for `/data/plugins`, writable — by uid 1000.

Building from a checkout instead: `docker build -f app/Dockerfile -t valtimo-plugin-host .` from
`plugin-host/` — not `plugin-host/app/`; the context must contain `plugin-sdk/` — or
`cd plugin-host/app && ADMIN_TOKEN=your-secret npm run docker:up` for a local PostgreSQL + host
pair (note: the dev compose falls back to `ADMIN_TOKEN=dev-only-insecure-secret` when the variable
is unset — long enough to clear the 16-character floor, and a development value only).

### Shipping plugins with the host

The published image contains **no plugins**. Every `.zip` in the pre-install directory is
installed at boot through the same validated pipeline as an upload:

```yaml
volumes:
  - ./my-plugins:/data/preinstalled:ro
```

or baked into a derived image:

```dockerfile
FROM ritense/valtimo-plugin-host:1.1.0
COPY --chown=node:node my-plugin-1.0.0.zip /data/preinstalled/
```

An already-installed version with identical content is a no-op; one with **different** content is
kept, not replaced — GZAC pinned the content an admin accepted, so replacing code is an explicit
act (a new version, or an admin-confirmed overwrite). A corrupt package is skipped with a
warning; nothing in pre-install can stop the host from starting.

For declaring the GZAC side of an environment (integrations, uploads, configurations) in code,
see [Auto-deployment](../external-plugins/auto-deployment.md).

## Health Checks

| Endpoint | Expected | Description |
|----------|----------|-------------|
| `GET /health` | 200 | Liveness probe (unauthenticated). GZAC polls this every ~60 seconds. |

The `/health` endpoint is a liveness probe only; GZAC's **Connected** status means the full
authenticated cycle succeeded, which is the signal that matters.

## Scaling

### Horizontal Scaling

- **Replicas of one host** share the database, the package storage, and the same `HOST_ID`: they
  form a competing-consumer group — each event is handled by exactly one replica.
- **Distinct hosts** (different `HOST_ID`) each receive a copy of every event.
- Configuration pushes land in the shared database; other replicas see them within
  `CONFIG_CACHE_TTL_MS`.
- All rate limits are per replica — the per-configuration `/data` budget and the per-IP admin
  and bundle budgets alike; effective limits multiply by replica count behind a load balancer.
- With multiple replicas and `DB_MIGRATE_ON_BOOT=true`, one replica wins the migration advisory
  lock while the others wait — the pre-deploy migration job avoids the stampede.

### Resource Requirements

| Resource | Minimum | Recommended | Notes |
|----------|---------|-------------|-------|
| CPU | 0.5 | 2 | Depends on plugin workload |
| Memory | 512 MB | 2 GB | Baseline for the Node process — add the plugin ceiling below |

The Wasm instance pool is **per plugin version**, not per host. The ceiling is
`WASM_POOL_MAX_INSTANCES` x `WASM_MAX_MEMORY_PAGES` x 64 KB *for each loaded plugin version* — at
the defaults, 10 x 256 MiB = 2.5 GB per plugin version. A host running five plugin versions has a
theoretical ceiling of 12.5 GB.

Real usage is far lower and highly variable. Instances are created lazily, a plugin only occupies
its memory cap if it actually allocates that much, and idle instances are evicted after
`WASM_INSTANCE_IDLE_TTL_MS` — including below the pool minimum, so a quiet host returns to zero.
Size from measured usage rather than from the ceiling, and lower `WASM_POOL_MAX_INSTANCES` or
`WASM_MAX_MEMORY_PAGES` on hosts that carry many plugin versions.

## Monitoring

### Logs

The host logs to stdout in JSON format. Key log messages:

```
{"level":"info","msg":"Plugin host started","port":8090}
{"level":"info","msg":"Configuration pushed","configurationId":"...","pluginId":"..."}
{"level":"warn","msg":"GZAC unreachable","gzacBaseUrl":"..."}
{"level":"error","msg":"Plugin execution failed","configurationId":"...","error":"..."}
```

Plugin-level logs (from `log.debug/info/warn/error()` calls) are stored in `plugin_logs` and
retained for `LOG_RETENTION_DAYS` (default 30). Administrators view them in the GZAC **Logs**
modal per configuration.

### Event queues

When plugins consume platform events, the host declares one queue per logical host on the GZAC
broker:

```
valtimo-external-plugins.{exchange}.{HOST_ID}.live
valtimo-external-plugins.{exchange}.{HOST_ID}.durable.t{ttlMs}
```

The queue mode — and for durable queues the TTL — is **part of the name**, deliberately: RabbitMQ
answers a re-declaration of an existing durable queue with different `x-expires` with a 406
`PRECONDITION_FAILED`, and encoding the value sidesteps that entirely.

The consequence is what to watch for. An admin who changes the queue mode or the TTL moves the
host onto a *new, empty* queue; whatever was banked in the old one is never consumed. A superseded
`.live` queue auto-deletes as soon as its consumer closes, but an orphaned `.durable` queue sits on
the broker until its own `x-expires` fires — up to 30 days — holding whatever it accumulated. On a
broker where that matters, watch for `valtimo-external-plugins.*` queues with no consumers and
delete them once the events in them are known to be stale.

## Contract calls and jobs

Plugins and apps that use contracts reach each other only through GZAC, so a host needs no extra
network routes or environment variables for them. GZAC needs none either: every setting has an
inline default.

| Property | Default | Meaning |
|---|---|---|
| `valtimo.external-plugin.contract.max-depth` | `4` | Longest chain of nested contract calls |
| `valtimo.external-plugin.contract.max-payload-bytes` | `262144` | Size cap for a request payload and any result; request bodies above it plus 64 KiB are refused with `413` before authentication |
| `valtimo.external-plugin.contract.read-timeout` | `PT40S` | Read timeout for contract deliveries and job replies, and the upper bound of a synchronous call's budget. Keep it above the host's `WASM_TIMEOUT_MS` (30 s by default), or GZAC gives up on answers the host still produces |
| `valtimo.external-plugin.contract.max-concurrent-calls` | `8` | Synchronous calls one configuration may have in flight per GZAC replica; more are refused with `TOO_MANY_CONCURRENT_CALLS` |
| `valtimo.external-plugin.schema-validation-budget` | `200ms` | Longest time one JSON Schema validation may run before it is cut off. Applies to contract `input`/`output` schemas and to configuration schemas |
| `valtimo.external-plugin.max-schema-bytes` | `65536` | Largest contract or configuration schema GZAC accepts, in UTF-8 bytes of its JSON |
| `valtimo.external-plugin.contract-job.dispatcher-enabled` | `true` | Runs the job dispatcher (one replica at a time, via ShedLock) |
| `valtimo.external-plugin.contract-job.dispatch-interval` | `PT5S` | How often the dispatcher delivers, expires and replies |
| `valtimo.external-plugin.contract-job.default-timeout` | `PT1H` | Deadline when the provider's operation declares no `timeout` |
| `valtimo.external-plugin.contract-job.max-deadline` | `P1D` | Upper bound for any job deadline |
| `valtimo.external-plugin.contract-job.retry-base` / `retry-max` | `PT5S` / `PT10M` | Exponential delivery backoff |
| `valtimo.external-plugin.contract-job.max-reply-attempts` | `20` | Reply attempts before a job becomes `UNDELIVERABLE` |
| `valtimo.external-plugin.contract-job.reply-handle-ttl` | `P1D` | How long the reply handle in an action invocation stays usable for requesting a job with a BPMN reply |
| `valtimo.external-plugin.contract-job.retention` | `P30D` | How long delivered and undeliverable jobs stay visible |
| `valtimo.external-plugin.contract-job.batch-size` | `50` | Jobs handled per dispatcher tick |

How the dispatcher behaves when something is down:

- **A host that fails at transport level** (unreachable, 502/503/504) is skipped for the rest of
  that dispatcher run; its other due jobs move to the next run without spending a delivery attempt,
  so one hanging host cannot stall every other plugin's jobs.
- **A provider that is not loaded or has no configuration on its host yet** (`PLUGIN_NOT_LOADED`,
  `CONFIGURATION_NOT_FOUND`) is retried until the job's deadline — the next discovery cycle usually
  heals it.
- **A requester that awaits re-acceptance or is unavailable** does not use up reply attempts: the
  reply waits (rechecked every `retry-max`) until an administrator re-accepts the plugin or cancels
  the job.
- Administrators can **cancel** an open job and **redeliver** an undeliverable reply from the
  contract jobs page; open jobs block deleting either configuration until they are delivered,
  undeliverable or cancelled. Viewing a job's decrypted payloads is recorded in the audit log.

Job payloads are encrypted at rest with the same key as plugin secrets. A provider should store
large results (documents) where the platform keeps documents and return a reference.

Contract time budgets travel between GZAC and hosts as relative timeouts (`X-Valtimo-Contract-Timeout-Ms`),
never as instants, so clock skew between machines cannot shrink them. Job deadlines and reply-handle
expiry are evaluated on GZAC's clock only.

## Security Considerations

- **TLS required for non-loopback deployments.** GZAC refuses to register or repoint to a plain-HTTP
  remote address — the configuration push carries a service token, decrypted secret properties, and
  any broker credentials. Set `TLS_CERT_PATH` and `TLS_KEY_PATH`.
- **GZAC-side switches.** These Spring properties govern which hosts may be connected:
  - `valtimo.external-plugin.allowed-host-origins` — the platform's allowed `scheme://host[:port]`
    entries. `https://*.example.com` matches subdomains but not the bare apex.
  - `valtimo.external-plugin.additional-allowed-host-origins` — the customer's extra entries, same
    format. **Merged with** `allowed-host-origins`, never replaces it, so a customer can allow one
    more host without knowing or repeating the platform's value.
  - `valtimo.external-plugin.allow-any-host-origin` — `true` accepts any address (allowlist
    ignored, startup warning); `false` enforces the allowlist even when it is empty, so every
    address is refused. Unset: see below.
  - `valtimo.external-plugin.allow-plaintext-host-transport=true` — re-allows plain-HTTP remote hosts
    on a fully trusted network (defaults to strict).
- **How the host allowlist behaves.** The check runs when a host is registered (admin screen or
  deployment descriptor) and when its base URL changes. Calls to already registered hosts are never
  blocked; GZAC logs a startup warning for each registered host outside the list.

  | Configuration | Result |
  |---|---|
  | Nothing set | Any address accepted, with a startup warning. **A future major version will refuse every address here.** |
  | One or both lists set | Only listed origins accepted |
  | `allow-any-host-origin=true` | Any address accepted, with a startup warning |
  | `allow-any-host-origin=false`, lists empty | Every address refused |

  A refused deployment descriptor host (`*.externalplugin.json`) **stops GZAC from starting** — the
  descriptor import runs at startup and fails on it. Add the descriptor's base URL origin to the list.
  Set the list now; `allow-any-host-origin=false` already gives the future default.

  All standard Spring forms bind:

  ```yaml
  valtimo:
      external-plugin:
          allowed-host-origins: https://plugin-host.platform.example   # comma-separated also works
          additional-allowed-host-origins:
              - https://plugin-host.customer.example
              - https://*.apps.customer.example
  ```

  ```bash
  VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS=https://a.example,https://b.example
  VALTIMO_EXTERNALPLUGIN_ADDITIONALALLOWEDHOSTORIGINS_0=https://c.example
  # VALTIMO_EXTERNAL_PLUGIN_ADDITIONAL_ALLOWED_HOST_ORIGINS_0 binds too
  ```

  **Platform and customer both setting env vars.** All env vars of a container are one property
  source, even when they are configured in two places, so indexed entries combine: platform
  `VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS_0` plus customer `…_1` allows both. It is fragile: a
  customer `_0` silently replaces the platform host, a gap (`_0`, `_2`) stops GZAC from starting,
  and next to a comma-separated platform value a customer `_1` is silently ignored. A list in
  another source (YAML file, profile, `-D`) replaces the whole list. Customers should therefore use
  `additional-allowed-host-origins`, which never touches the platform's value.
- **Secret rotation is two-sided.** The host reads `ADMIN_TOKEN` once at boot. Order that minimises
  the outage: restart the host with the new token first (GZAC's pushes fail as warnings, the host
  may show Unreachable), then update the secret on the GZAC side via **Edit connection** — the next
  poll reconnects and re-pushes everything. The rotation also revokes every token previously issued
  for the host's configurations.
- **SSRF protection.** Plugins cannot reach private address space by default. Use
  `HOST_ALLOWED_INTERNAL_CIDRS` (narrow CIDRs only) for internal services; in Kubernetes prefer
  NetworkPolicy. `169.254.0.0/16` (cloud metadata) is never allowlistable.
- **Never point a database-cloned GZAC environment at the same host as its source** — clones share
  configuration ids and will fight over the same rows.

## Troubleshooting

### Host shows "Unreachable" in GZAC

**Symptom:** The plugin host integration shows "Unreachable" status in the admin UI.

**Cause:** GZAC cannot complete the authenticated poll cycle.

**Resolution:**
- Verify network connectivity: can GZAC reach the host's URL?
- Check `ADMIN_TOKEN` matches between host and GZAC
- For non-loopback: verify TLS is configured
- Check host logs for HMAC verification failures

### Plugins not appearing after upload

**Symptom:** Plugin uploaded successfully but doesn't appear in the plugin list.

**Cause:** Discovery cycle hasn't run, or the plugin has validation errors.

**Resolution:**
- Wait up to 60 seconds for the next discovery poll
- Check host logs for manifest validation errors
- Verify the zip contains a valid `manifest.json`

### Host exits at boot with an `ADMIN_TOKEN` error

**Symptom:** The container starts and immediately exits; the log names `ADMIN_TOKEN`.

**Cause:** The token is unset or shorter than 16 characters — the HMAC key behind every GZAC→host
call, so the host refuses to run with a weak one rather than fail later.

**Resolution:** Set a token of at least 16 characters (`openssl rand -hex 32`) and enter the same
value as **Secret** on the GZAC side. GZAC enforces the same floor, so a connection saved there
cannot be too short for the host.

### Secret rotation not taking effect

**Symptom:** After changing `ADMIN_TOKEN`, connections still fail.

**Cause:** The host reads `ADMIN_TOKEN` only at boot.

**Resolution:**
1. Restart the host with the new token (GZAC shows Unreachable)
2. Update the secret in GZAC via **Edit connection**
3. Wait for the next poll cycle to reconnect

## Operational Notes

- **Moving a host** (new address, new broker) is done from GZAC via **Edit connection**; the host
  itself needs no change. Repointing GZAC at a *different physical host* revokes all outstanding
  tokens and deletes the pushed configurations from the old address — best-effort, authenticated
  with the *old* admin token, right after the edit is saved. An old host that is unreachable at
  that moment keeps its rows (logged, not retried) — clean those manually if it ever comes back —
  but every token they carry has already been revoked.
- **Reverse proxies must forward the exact signed path**: the HMAC signature covers the request
  path, so a proxy may mount the host under a prefix only if it strips that prefix before
  forwarding — the host must see the same path GZAC signed. Root-mounted (the default) is fine;
  TLS termination is fine too.
- **No broker variables.** The host never configures RabbitMQ itself — broker details arrive per
  configuration from GZAC.
