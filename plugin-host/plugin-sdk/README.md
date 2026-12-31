# External Plugin SDK (Backend)

NPM package (`@valtimo/plugin-sdk`) for building Valtimo external plugins that compile to WebAssembly.

> **Writing a plugin?** Start with
> [Developing an external plugin](../../dev-docs/external-plugins/develop-a-plugin.md), which explains how a plugin works
> with Valtimo and documents the backend handler API in context. This README is the reference for
> the SDK's CLIs, toolchain, and frontend SDK.

## What It Provides

1. **TypeScript types** — `ActionInput`/`ActionOutput`, `EventInput`/`EventOutput`,
   `RequestInput`/`RequestOutput`, `SubmitInput`/`SubmitOutput`, `PluginManifest`, etc.
2. **Handler registries** — `action()`, `onEvent()`, `request()`, `submit()`
3. **Host-function facades** — `gzacApi` (incl. `gzacApi.asUser`), `httpRequest`, `kv`, `log`,
   `config`
4. **Frontend (iframe) SDK** — `ValtimoPluginSDK` via `@valtimo/plugin-sdk/frontend`
5. **`valtimo-plugin-init` CLI** — Scaffolds a complete, buildable plugin project in one command
6. **`valtimo-plugin-build` CLI** — Compiles TypeScript plugin source to `.wasm` (via esbuild + extism-js)
7. **`valtimo-plugin-pack` CLI** — Assembles a `.zip` package (manifest, wasm, frontend bundles, logo) ready for upload
8. **`valtimo-plugin-sign` CLI** — Signs a packed `.zip` for the GZAC Exchange (also available as `valtimo-plugin-pack --key`)

## Project Structure

```
src/
  models/
    types.ts        # Core type definitions (manifest, handler input/output shapes)
    index.ts        # Barrel export
  actions.ts        # action() registry          events.ts    # onEvent() registry
  requests.ts       # request() registry         submit.ts    # submit() registry
  gzac-api.ts       # gzacApi (+ asUser)         http-request.ts # httpRequest
  kv.ts             # kv store facade            config.ts    # config.getAll()/get(key)
  host-functions.ts # log facade                 egress.ts    # egress-origin grammar
  contracts.ts      # contract handler registries + pluginCall/pluginRequest/completeJob
  manifest-validation.ts  # shared validator (pack time + host upload)
  signing.ts        # signature.json for the GZAC Exchange (Node-only, @valtimo/plugin-sdk/signing)
  runtime.ts        # Wasm dispatcher for every export (action/event/request/submit/contract call/contract reply)
  frontend/         # ValtimoPluginSDK (@valtimo/plugin-sdk/frontend)
  scaffold/         # The plugin generator behind valtimo-plugin-init (@valtimo/plugin-sdk/scaffold)
  index.ts          # Public API barrel export
templates/          # Files valtimo-plugin-init copies into a new project (see templates/README.md)
bin/
  valtimo-plugin-init.mjs   # templates/ + src/scaffold/ → a new plugin project
  valtimo-plugin-build.mjs  # TS → JS (esbuild) → .wasm (extism-js)
  valtimo-plugin-pack.mjs   # manifest + wasm + frontend/ + logo → .zip
  valtimo-plugin-sign.mjs   # .zip → .zip with signature.json (GZAC Exchange)
  sign-zip.mjs              # signing step shared by valtimo-plugin-sign and valtimo-plugin-pack --key
```

## Prerequisites

- Node.js 18+ (Node 22+ to also run the plugin host)

That's it — the Wasm toolchain (`extism-js` and binaryen's `wasm-merge`/`wasm-opt`, which
extism-js calls) is **provisioned automatically** by `valtimo-plugin-build` on first use, on
Linux, macOS, and Windows. Copies already on your `PATH` (e.g. from `brew install binaryen`) are
used as-is; anything missing is downloaded at a pinned version (sha256-verified) into:

- `plugin-host/.bin/` (gitignored) when the SDK lives in this repository
- `~/.valtimo-plugin-sdk/toolchain/` when installed from npm

The shared logic lives in [`bin/toolchain.mjs`](./bin/toolchain.mjs) (importable as
`@valtimo/plugin-sdk/toolchain`) and honours these environment overrides:

| Variable | Effect |
|---|---|
| `VALTIMO_PLUGIN_TOOLCHAIN_DIR` | Install/download directory for the toolchain |
| `VALTIMO_EXTISM_JS` | Absolute path to an `extism-js` binary to use as-is |
| `EXTISM_JS_VERSION` | extism-js release to download (default pinned in `toolchain.mjs`) |
| `BINARYEN_VERSION` | binaryen release to download (default pinned in `toolchain.mjs`) |

## Building the SDK

```bash
npm install
npm run build   # tsc → dist/
```

## CLI Tools

### `valtimo-plugin-init`

Scaffolds a new plugin project — `manifest.json`, `package.json`, `tsconfig.json`, `.gitignore`, a
README and `src/plugin.ts` with a registered action — wired so that `npm run build:pack` produces an
uploadable package with no edits.

```bash
npx --package @valtimo/plugin-sdk valtimo-plugin-init my-plugin
```

On a terminal it asks nine questions — the identity fields, then which frontend bundles to generate.
Everything has a default, so pressing Enter throughout is a valid answer:

```
? Plugin id                                  (my-plugin)
? Version                                    (0.1.0)
? Add an English ('en') translation bucket?  (Y/n)
? Add a Dutch ('nl') translation bucket?     (y/N)
? Display name (en)                          (My Plugin)
? Description (en)                           (A Valtimo external plugin)
? Provider
? Add an onEvent handler?                    (Y/n)

  Frontend bundles:  ↑/↓ move · space toggles · a all · n none · enter confirms

  > [x] config               admin — the plugin configuration form
    [ ] process-link-action  admin — the action's form in the process-link stepper
    [x] case-tab             user  — a tab on a case
    [ ] case-widget          user  — a widget on a case
    [ ] task-form            user  — a form on a user task (can validate the submission)
    [x] page                 user  — a menu-mounted page
```

Confirming collapses the list into one line, so the finished transcript reads like the rest:

```
? Frontend bundles                           config, case-tab, page

[valtimo-plugin-init] Created my-plugin/ (12 files)
...
Next steps:
  cd my-plugin
  npm run build:pack     # -> dist/my-plugin-0.1.0.zip
```

**If either end is redirected** — `valtimo-plugin-init > setup.log`, or anywhere raw mode is
unavailable — the same question is asked as a numbered list on one line instead, taking numbers
(`1,3,6`), names (`config,case-tab,page` — the same words `--bundles` takes), `all`, `none`, or
nothing at all for the default:

```
? Frontend bundles (numbers, 'all', 'none')  (1) 1,3,6
```

Either way the answer is a **set**: the project generated from `3,1` is byte-identical to the one
from `1,3`, and identical again to `--bundles case-tab,config`.

| Flag | Effect |
|---|---|
| `[directory]` | Target directory. Defaults to `.` (the plugin id then derives from the current directory name). |
| `--plugin-id <id>` | Plugin id; lowercase, alphanumeric at both ends. Skips the id prompt. |
| `--version <v>` | Manifest/package version (default `0.1.0`). |
| `--name <s>` / `--description <s>` / `--provider <s>` | `translations.<locale>.name`, `.description`, and `provider`. |
| `--locales en,nl` | Translation buckets to create (default `en`). Skips both locale prompts. |
| `--bundles <list>` | Frontend bundle types by name, or `all` / `none` (default `config`). Skips the bundle prompt. |
| `--with-config` / `--with-case-tab` | Aliases for `--bundles config` / `--bundles case-tab`. They compose: naming both selects both. |
| `--with-event` | Include an `onEvent` handler. |
| `--minimal` | No `onEvent` handler and no bundles (base only). |
| `--sdk <spec>` | Override the `@valtimo/plugin-sdk` dependency, e.g. `file:../../plugin-sdk`. Defaults to `^<this SDK's version>`. |
| `--yes`, `-y` | Never prompt; take defaults for anything not supplied. |
| `--no-install` | Skip `npm install` after generating. |
| `--force` | Write into a non-empty directory. |
| `--help`, `-h` | Usage. |

`--with-frontend` was retired when the other four bundle types were added: "the frontend" no longer
names one thing. It exits 1 pointing at `--bundles`.

**What each bundle adds.** The base project is one `action()` handler plus the manifest entry that
makes it selectable on a BPMN service task, with the `action.greeting.*` strings that label the
input form GZAC generates for it; `--with-event` adds an `onEvent()` handler with its
`eventSubscriptions` entry. Each bundle then contributes two `frontend/` files, a `frontendBundles`
entry, its translation keys, and — where it has one — a backend handler:

| Bundle | Generated | Backend |
|---|---|---|
| `config` | `frontend/config.{html,tsx}`, a `configurationSchema`, an unkeyed `config` bundle, `config.*` keys. The action then reads its `greeting` from the configuration as well as from the BPMN property. Replaces the settings form GZAC would otherwise generate from the schema. | — |
| `process-link-action` | `frontend/action-config.{html,tsx}`, a bundle keyed on the plugin id (which is how GZAC matches it to `actions[0]`). Reads the base project's `action.greeting.*` keys, so dropping the bundle later leaves a labelled generated form. Replaces the form GZAC would otherwise generate from `actions[].properties`. | — |
| `case-tab` | `frontend/case-tab.{html,tsx}`, a bundle keyed `summary`, `caseTab.*` keys, the `frontend_data` capability. | `request("/summary")` |
| `case-widget` | `frontend/case-widget.{html,tsx}`, a bundle keyed `summary`, `caseWidget.*` keys, the `frontend_data` capability. | `request("/summary")` |
| `task-form` | `frontend/task-form.{html,tsx}`, a bundle keyed `review` with `submitHandler: true`, `taskForm.*` keys. The only surface that can **reject** what a user did. | `submit("review")` |
| `page` | `frontend/page.{html,tsx}`, a bundle keyed `overview` with an `icon` and a **translation-key** `title`, `page.*` keys including `page.overview.title`, the `frontend_data` capability. | `request("/summary")` |

`case-tab`, `case-widget` and `page` share one `request()` handler and one `frontend_data`
declaration however many of them are selected — they run on identical machinery and differ only in
where they mount and what context they receive.

**Why `config` is the default, and nothing else.** It is the only bundle type with a structural
claim to it: unkeyed, at most one per plugin, and admin-facing plumbing — *how the plugin gets
configured* — rather than a choice about which product surface to build. GZAC generates a settings
form from a flat `configurationSchema` on its own, so the bundle is the worked example of going
beyond that, not a requirement. Defaulting any of the other five would privilege one user-facing
surface over its peers, which is exactly what `--bundles` exists to stop. `--minimal` opts out of everything and composes with the rest:
`--minimal --bundles page` gives the action plus a menu page and nothing else.

**Locales.** `en` and `nl` are asked about separately — neither is assumed — and declining both is
refused, because `name` and `description` exist only inside a locale bucket. The questions come
before the display name so the `Display name (en)` label names the bucket the answer lands in.
Declining `en` is allowed but warned about: `sdk.t()` resolves active locale → `en` → raw key, so a
plugin with no `en` bucket shows translation keys to anyone on a third locale. `--locales` covers
any other tag (`--locales en,nl,de`); locales the scaffold has no strings for reuse the English ones
for each bundle's fixed keys.

**Working inside this repository**, point the generated dependency at the local package instead
of the registry:

```bash
node bin/valtimo-plugin-init.mjs ~/tmp/my-plugin --sdk "file:$PWD"
```

### `valtimo-plugin-build`

Compiles a plugin's TypeScript source into a `.wasm` module.

```bash
valtimo-plugin-build [--input src/plugin.ts] [--output plugin.wasm]
```

Steps performed:
1. Bundles the source with esbuild (CJS format, required by QuickJS) using the esbuild installed
   in the plugin project
2. Compiles the bundle to `.wasm` via the `extism-js` CLI (with binaryen on its `PATH`)
3. If `index.d.ts` exists in the plugin directory, passes it to extism-js with `-i` to declare exports;
   otherwise generates the interface, importing `plugin_contract` only when `manifest.json` declares
   `provides` or `permissions.contracts`

The CLI locates `extism-js` in this order (see [Prerequisites](#prerequisites)):
1. `VALTIMO_EXTISM_JS` (explicit path)
2. System `PATH`
3. A previously downloaded copy (toolchain dir, `node_modules/.bin`, `plugin-host/.bin`)
4. Automatic download of the pinned release

### `valtimo-plugin-pack`

Assembles a plugin `.zip` ready for upload to the Plugin Host.

```bash
valtimo-plugin-pack [--wasm plugin.wasm] [--manifest manifest.json] [--output .] [--key private-key.pem]
```

Reads `pluginId` and `version` from `manifest.json` and produces `{pluginId}-{version}.zip` containing:
- `manifest.json` — with `sdkVersion` stamped on, so the host can tell which SDK/ABI a stored plugin
  targets. The value is the version the **plugin project** resolves for `@valtimo/plugin-sdk`
  (self-reported by the SDK, resolved from the plugin's `cwd` exactly as esbuild is) — i.e. the SDK
  the wasm was compiled against, not the one that happens to be running the pack tool. Those differ
  under `npx`, a global install, or two hoisted copies; the pack tool warns and stamps the plugin's
  copy. A logo found at the project root is recorded as `logo` in the stamped manifest.
- `plugin.wasm`
- `frontend/` (if the directory exists) — `*.bundle.js` scripts referenced by its HTML are
  compiled from their `.tsx`/`.ts`/`.jsx`/`.js` sources first and included
- `logo.svg` / `logo.png` / `logo.jpg` (if present at the project root)

With `--key <file>`, the finished zip is signed for the GZAC Exchange, exactly as
[`valtimo-plugin-sign`](#valtimo-plugin-sign) does. In CI, set `VALTIMO_PLUGIN_SIGNING_KEY` to the
key's path instead; `--key` wins when both are given. The key file is checked before anything is
built, so a wrong path fails fast.

### `valtimo-plugin-sign`

Signs a plugin `.zip` so the GZAC Exchange accepts it. The Exchange
rejects an external plugin unless its zip holds a valid `signature.json`, made with a signing key of
the uploader's organisation that an Exchange admin has approved.

```bash
valtimo-plugin-sign <plugin.zip> --key <private-key.pem> [--output signed.zip]
# [valtimo-plugin-sign] Signed 34 files with SHA256:BuP9j9opu2CrWVV95h7bCuzbIxE0vjDnW0Vfjht5L6k=
```

Without `--output` the zip is signed in place. Re-signing replaces an existing `signature.json`.

**The key.** Request one on the Exchange under **Profile ▸ Signing keys**. The dialog downloads an
Ed25519 private key as a PKCS#8 PEM (`-----BEGIN PRIVATE KEY-----`); the Exchange keeps only the
public half. Uploads are accepted once an Exchange admin has approved the key. Keep the PEM out of
version control; other key types are refused.

**Sign after packing.** `valtimo-plugin-pack` rewrites `manifest.json` while zipping, so the
signature covers the zip's entries, not your source tree. Either sign the finished zip, or let
pack do it with `--key`.

**Format.** `signature.json` sits at the zip root:

```json
{
  "algorithm": "Ed25519",
  "keyFingerprint": "SHA256:<base64>",
  "files": { "frontend/main.js": "sha256:<lowercase hex>", "manifest.json": "sha256:…" },
  "signature": "<base64>"
}
```

- `files` lists every entry in the zip except `signature.json` itself, by its `/`-separated path,
  with the SHA-256 of its bytes. The Exchange requires the set to match exactly: no extra entries,
  none missing.
- `signature` is an Ed25519 signature over the UTF-8 bytes of the
  [RFC 8785](https://www.rfc-editor.org/rfc/rfc8785) canonical JSON of `files`.
- `keyFingerprint` is `SHA256:` + base64 of the SHA-256 of the public key's X.509 SPKI DER, the
  fingerprint the Exchange shows next to the key.

The implementation is importable as `@valtimo/plugin-sdk/signing` (Node only). The shared test
vector in [`test-fixtures/signing-vector.json`](../test-fixtures/signing-vector.json) pins the
format; the Exchange tests against the same file. The plugin host extracts `signature.json` along
with the other root files but does not read it, so a signed zip installs as before.

## SDK API (for plugin authors)

The canonical handler and host-function reference is
[Developing an external plugin](../../dev-docs/external-plugins/develop-a-plugin.md) —
this section only sketches the surface:

```typescript
import { action, onEvent, request, submit, config, gzacApi, httpRequest, kv, log } from "@valtimo/plugin-sdk";

// Handler registries — the build tool wires each into its Wasm export:
action("my-action", (input) => {              // handle_action: process work from a process link
  const myConfigValue = config.get("someKey");
  log.info("Executing my-action");
  return { status: "completed", variables: { result: "done" } };
});
onEvent((event) => ({ status: "ignored" }));  // handle_event: granted platform events
request("/summary", (req) => ({ status: 200, body: {} })); // handle_request: data for own iframes
submit("review", (input) => ({ status: "completed" }));    // handle_submit: task-form hook

// Host functions (capability-gated): gzacApi.get/post/put/delete (+ gzacApi.asUser in request()
// flows), httpRequest.* (declared egress only), kv.get/set/delete/list, log.debug/info/warn/error,
// config.getAll() / config.get(key).
```

| Member | Purpose |
|---|---|
| `action(key, handler)` | Handles a process action declared in `actions[]` |
| `onEvent(handler)` | Handles subscribed platform events; several registrations all run |
| `request(path, handler)` / `onRequest(handler)` | Serves your own frontend bundles through the host's `/data` route |
| `submit(key, handler)` | Validates/transforms a task-form submission before GZAC completes the task |
| `config.getAll()` / `config.get(key)` | The configuration's properties for this call |
| `log.debug/info/warn/error(msg, data?)` | Structured entries in the admin Logs modal |
| `gzacApi.{get,post,put,delete}` / `gzacApi.asUser.*` | Calls back into GZAC as the configuration, or as the logged-in user |
| `httpRequest.{get,post,put,patch,delete,request}` | Outbound HTTP, restricted to declared egress origins |
| `kv.{get,set,delete,list}` | Per-configuration key/value store |
| `onContractCall(contract, op, handler)` / `onContractJob(contract, op, handler)` | Serves an operation declared under `provides` (see [Contracts](#contracts)) |
| `pluginCall` / `pluginRequest` / `completeJob` / `onContractReply` | Calls a contract declared under `permissions.contracts`, starts or completes a job, receives job outcomes |

Handler input/output types, execution semantics, and the sandbox's limits are documented in
[Developing an external plugin](../../dev-docs/external-plugins/develop-a-plugin.md#step-3-backend-handlers-srcplugints).

### Capabilities

Host functions only work when the admin granted the matching capability at activation:
`gzac_api`, `http_request`, `kv`, `log`. A fifth capability, `frontend_data`, gates the host's
`POST /plugins/:id/:version/data` route — without it the host refuses to execute the
plugin's `handle_request` for that configuration, so declare it under
`permissions.capabilities` in `manifest.json` when the plugin serves data to its own iframes.
The `/data` route also requires a GZAC-minted downscoped user token, which the host validates
against GZAC before executing any Wasm; the Angular parent-proxy attaches it automatically, so
`sdk.getPluginData(...)` calls only succeed for authenticated users of the configuration's GZAC
instance.

### Declaring `http_request` destinations

`http_request` is deny-by-default: the capability alone reaches nothing. Every destination has to be
declared, from one of two places depending on who knows its value.

```json
{
  "permissions": {
    "capabilities": ["http_request"],
    "egress": ["api.kvk.nl", "https://svc.vendor.com:8443"]
  },
  "configurationSchema": {
    "properties": {
      "smartDocumentsUrl": { "type": "string", "format": "uri", "x-egress-target": true }
    }
  }
}
```

- **`permissions.egress`** — origins that are the same in every environment. The admin accepts them
  on the **Permissions** step, and they cannot change without re-accepting the plugin version.
- **`x-egress-target`** — put it on the configuration property that holds a URL which differs per
  customer or environment. The admin typing the value *is* the grant, so there is nothing extra to
  accept and the destination follows the configuration when it is edited. The property must be a
  string with `"format": "uri"`.

Entries are **origins**, matched on scheme + host + port:

- A scheme-less entry means https on 443. Write `http://…` explicitly for a plain-http target.
- A missing port means the scheme's default port, not any port — declare
  `https://svc.internal:8443` if that is the port you call.
- The path is ignored; a grant covers the whole origin. Do not include one.
- A leading `*.` wildcard is allowed with at least two labels after it (`*.vendor.com`, never
  `*.com`) and matches exactly one label — `api.vendor.com` but not `vendor.com` or
  `a.b.vendor.com`. Prefer explicit hosts: a wildcard under your own DNS is a much wider grant, and
  it is flagged as such on the admin's **Permissions** step.

Declaring `egress` alongside a `capabilities` list that lacks `http_request` fails validation, as
does an unparseable entry — the pack tool catches both before the package is built.

### Contracts

Plugins call each other through **contracts**, always brokered by GZAC. A plugin names a contract
(`name@major`, e.g. `nl.ritense.openplan@1`), never another plugin; the admin binds a providing
configuration at activation. No authority moves between plugins: each side runs under its own
grants, and the provider sees the caller GZAC stamped, never its token.

```json
{
  "provides": [
    {
      "contract": "nl.ritense.openplan@1",
      "operations": [
        {
          "key": "list",
          "title": "List resources",
          "input": { "type": "object", "required": ["resource"], "properties": { "resource": { "type": "string" } } },
          "output": { "type": "object", "required": ["items"] }
        },
        { "key": "report", "title": "Generate a report", "mode": "job", "timeout": "PT2H", "outputs": ["documentRef"] }
      ]
    }
  ],
  "permissions": {
    "contracts": [
      "nl.ritense.bsn-lookup@1",
      { "contract": "nl.ritense.document.generate@1", "operations": ["render", "generate"] }
    ]
  }
}
```

- **Consumer side** — each `permissions.contracts` entry is a `name@major` string (call any
  operation the bound provider offers) or `{contract, operations}` (call only these; GZAC refuses
  any other with `OPERATION_NOT_DECLARED` and only binds a provider that offers all of them). A
  contract name appears once, in either form. A declared contract may stay unbound.
- **Provider side** — `input` and `output` are optional JSON Schemas (2020-12). GZAC refuses a
  request whose `payload` fails `input` with `CONTRACT_INPUT_INVALID`, and fails a completed
  `result` that does not satisfy `output` with `PROVIDER_INVALID_RESULT`. The pack tool only checks
  that both are objects; GZAC compiles them. `mode: "job"` operations need a `timeout` (ISO-8601,
  days to seconds — `PT2H`, `P1D`); `outputs` lists keys a completed result must contain (`null`
  allowed; `undefined` values are sent as `null`).

```typescript
import { action, completeJob, kv, onContractCall, onContractJob, onContractReply, pluginCall, pluginRequest } from "@valtimo/plugin-sdk";

// Provider: one handler per declared operation.
onContractCall("nl.ritense.openplan@1", "list", (input) => ({ status: "completed", result: { items: [] } }));
onContractJob("nl.ritense.openplan@1", "report", (job) => {
  kv.set(`job:${job.jobId}`, job.payload);
  return { status: "accepted" };   // a later invocation calls completeJob(job.jobId, { status: "completed", result })
});

// Consumer: a sync call, or a job whose outcome arrives later.
action("prepare-letter", (input) => {
  const person = pluginCall("nl.ritense.bsn-lookup@1", "lookup", { bsn: "999993653" });
  if (person.status === "error") {
    return { status: "error", errorCode: person.providerErrorCode ?? person.errorCode, errorMessage: person.errorMessage };
  }
  const job = pluginRequest("nl.ritense.document.generate@1", "generate", { person: person.result }, {
    replyTo: input.replyHandle,                            // outcome back to this process instance
    idempotencyKey: `letter-${input.processInstanceId}`,   // a retried action gets the same job back
  });
  return job.status === "accepted"
    ? { status: "completed", variables: { letterJobId: job.jobId } }
    : { status: "error", errorCode: job.errorCode, errorMessage: job.errorMessage };
});
onContractReply((reply) => ({ status: "completed" }));   // outcomes of jobs requested without replyTo
```

- `pluginCall` / `pluginRequest` / `completeJob` never throw for remote failures: an unbound
  contract, an unavailable provider or a provider error comes back as
  `{status: "error", errorCode, errorMessage}`, with the provider's own code as `providerErrorCode`
  next to `errorCode: "PROVIDER_ERROR"`. The host refuses a contract outside the pushed grant with
  `CONTRACT_NOT_GRANTED` ("Contract '…' is not declared and bound for this configuration") before
  anything leaves it.
- **Replies to a process.** Every action input carries `replyHandle`, an opaque, expiring handle
  naming the process instance; it authenticates nothing. Passed as `replyTo`, the job's outcome is
  correlated to that process instance as a BPMN message — `contract-reply:<jobId>` when a catch event
  waits for that name, otherwise `contract-reply:<contract>:<operation>` — with the outcome in the
  local variable `contractReply` (`jobId`, `contract`, `operation`, `status`, `result`, `errorCode`,
  `providerErrorCode`, `errorMessage`). Without `replyTo` the outcome goes to `onContractReply`.
- **Idempotency.** `idempotencyKey` is 1-255 visible ASCII characters. Repeating a request with the
  same key, contract and operation returns the existing job instead of starting another; the same
  key for another contract or operation answers `IDEMPOTENCY_KEY_CONFLICT`. GZAC remembers a key as
  long as it keeps the job.
- **Deadlines.** Every invocation runs against a deadline: the host's Wasm timeout, or the time a
  synchronous caller still waits when that ends first (`input.deadline` tells a provider when its
  answer is due). Contract hops fit inside it — with less than 250 ms left, or still waiting at the
  deadline, they answer `CONTRACT_DEADLINE_EXCEEDED`. A `pluginCall` hands the time it has left to
  GZAC, so the provider's own onward calls stay within the caller's budget.
- **Jobs have no timer.** A Wasm provider that answers `accepted` completes the job from a later
  invocation — an action, event, request or submit handler — for instance by keeping the `jobId` in
  `kv` until the awaited work is done. A job nobody completes expires at its `timeout`.
- A reply that arrives without a registered `onContractReply` handler is logged as a warning and
  acknowledged as `ignored`.
- Contracts need no capability. The build only imports the `plugin_contract` host function when
  `manifest.json` declares `provides` or `permissions.contracts`, so a contract-free plugin's module
  never imports it. A plugin with its own `index.d.ts` must declare
  `plugin_contract(input: PTR): PTR;` itself, plus the `handle_contract_call` /
  `handle_contract_reply` exports.

## Frontend SDK (`@valtimo/plugin-sdk/frontend`)

The browser-side `ValtimoPluginSDK` runs inside the plugin's iframe and talks to the Valtimo
(Angular) parent via `postMessage`.

```typescript
import { ValtimoPluginSDK } from "@valtimo/plugin-sdk/frontend";

// Recommended for production: pin the hosting Valtimo frontend's origin. Inbound messages from
// any other origin are ignored and every outgoing message is posted to this origin only.
const sdk = new ValtimoPluginSDK({ parentOrigin: "https://valtimo.example.com" });
```

When `parentOrigin` is omitted (e.g. one bundle deployed under several Valtimo frontends), the
SDK pins the origin of the first `init` message it receives and ignores other origins from then
on. Until that pin exists, only the credential-free handshake events (`ready`, `resize`) are sent
with a `"*"` target; anything carrying data is queued and flushed to the pinned origin after
`init`. Pass `parentOrigin` whenever the hosting origin is known at build/deploy time.
