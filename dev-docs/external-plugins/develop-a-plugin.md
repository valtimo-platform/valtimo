<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Developing an external plugin

> **Audience:** plugin developers. For the administrator side (connecting hosts, uploading,
> activating) see the [admin documentation](https://docs.valtimo.nl/configuration-guides/plugins/external-plugins).

An external plugin is a TypeScript project compiled to WebAssembly and packed into a `.zip`. The
plugin host runs the Wasm in a sandbox; the zip can additionally carry frontend screens (case
tabs, task forms, widgets, pages) that render inside GZAC as sandboxed iframes. This guide walks
you through building a plugin from scratch, from scaffolding to deployment.

## Prerequisites

Plugin development is standalone: you build against the published
[`@valtimo/plugin-sdk`](https://www.npmjs.com/package/@valtimo/plugin-sdk) npm package and test
against a plugin host running as a Docker container — the Valtimo repository is not involved.

- **Node.js 18+** — enough for the SDK CLIs and the build; only the host itself needs Node 22,
  and you run that as a container
- The Wasm toolchain (`extism-js` + `binaryen`) installs itself on first build, cached per user
- **To run your plugin:** a plugin host connected to a GZAC instance — run the
  `ritense/valtimo-plugin-host:<version>` image with its PostgreSQL
  ([host configuration & deployment](../operations/plugin-host-deployment.md)) and connect it from
  the admin UI ([Add a plugin host](https://docs.valtimo.nl/configuration-guides/plugins/external-plugins/add-a-plugin-host))

### Getting that environment to actually work

Three things trip up a first setup, none of them plugin code:

1. **The two sides resolve each other by URL.** In Docker the defaults are usually wrong in both
   directions: the host's **Base URL** must be reachable *from the GZAC container* (e.g.
   `http://plugin-host:8090`, not `localhost`), while the **GZAC callback URL** must be reachable
   *from the host container* (e.g. `http://gzac:8080`). The **event broker URL** is the same story —
   `host.docker.internal` rather than `localhost` when the broker runs on your machine.
2. **Your frontend origin must be allowed.** Before any of your screens render, the origin you open
   the Valtimo frontend on (e.g. `http://localhost:4200`) has to be listed under the integration's
   **Allowed frontend origins**. With none listed, plugin screens deliberately stay blank.
3. **Iterating means re-uploading.** `npm run build:pack`, then upload the zip through
   **Admin > Plugins > Upload plugin**. Re-uploading the same version with changed content asks you
   to confirm an overwrite — fine in development, and an identical re-upload is a no-op. Bump the
   version once anything else depends on it.

## How a plugin works with Valtimo

Read this section before the reference material that follows it. Every signature below makes
sense only against the lifecycle it is called from, and the most expensive mistake available here
is building the wrong surface for the job.

### Key Concepts

| Concept | Description |
|---------|-------------|
| **Plugin** | A TypeScript project compiled to WebAssembly, packaged as a `.zip` with manifest, Wasm binary, and optional frontend bundles |
| **Configuration** | A named instance of a plugin with its own settings and granted permissions — the unit of everything |
| **Action** | A plugin entry point invoked from a BPMN service task |
| **Event handler** | A plugin entry point invoked when a subscribed platform event occurs |
| **Frontend bundle** | An HTML/JS screen (case tab, task form, widget, page, config) that renders in a sandboxed iframe |
| **Service token** | A short-lived credential (~10 min) pushed with each configuration, used for GZAC API callbacks |
| **Plugin host** | The Node.js service that runs Wasm plugins in sandboxes and handles GZAC communication |

### The lifecycle

Nothing about a plugin is wired in at build time. It is discovered, granted, and driven at runtime:

1. **You pack and publish** a `.zip`. It gets installed on a plugin host — uploaded by an
   administrator, dropped in the host's pre-install directory, or declared in a deployment
   descriptor.
2. **GZAC discovers it.** Every ~60 seconds each GZAC instance asks the host which plugins and
   versions it serves, and records a fingerprint of the package bytes.
3. **An administrator activates it**, filling in your `configurationSchema` and accepting the
   permissions your manifest requests. The result is a *plugin configuration*: a named instance of
   your plugin with its own settings and its own granted permission set.
4. **GZAC pushes that configuration to the host** — settings, granted permissions, and a freshly
   minted service token (valid ~10 minutes) — and keeps re-pushing it every cycle. That loop is why
   a host that was down recovers unattended, and why nothing you are handed is worth caching.
5. **Your handlers run per configuration.** A service task invokes `action()`, a subscribed event
   invokes `onEvent()`, one of your own screens invokes `request()`, a task-form submission invokes
   `submit()`.

The unit of everything is therefore the **configuration**, not the plugin: settings, permissions,
KV data, logs and tokens are all per configuration, and two configurations of the same plugin are
fully independent. `input.configuration` is how each call tells you which one you are running for.

### The permission model

Three distinct things. Confusing them is the usual source of "why am I getting a 403":

| | What it is |
|---|---|
| `permissions` in `manifest.json` | What you **request**. Free to write, shown to the administrator verbatim. |
| The granted set | What an administrator **accepted**, stored per configuration. |
| Runtime enforcement | What actually happens. Dispatch, endpoint allowlists and egress all follow the *granted* set, never the manifest. |

Consequences worth designing around:

- **Declare the minimum you need.** Every entry appears on the acceptance screen, and an over-broad
  request is a reason not to install your plugin at all.
- **Adding a permission is a release event, not a code change.** A new version that requests more
  receives nothing extra until an administrator reviews and re-accepts it.
- **Your published bytes are pinned.** If the package on the host changes without an approved
  upload, the plugin is suspended on every surface until an administrator reviews the change — so
  never plan to hot-patch a version in place.

What is actually reachable — which API endpoints exist, which events are published — is its own
page: [The Valtimo API and event catalogue](./valtimo-api-and-events.md).

### Choosing a surface

Start from what you are trying to achieve, not from the API list:

| You want to… | Build | You implement |
|---|---|---|
| Do something at a point in a process — call a registry, generate a document, push to an archive | An **action** | `action()` + an `actions[]` entry |
| React to something that happened in Valtimo — a case was created, a task was completed | An **event handler** | `onEvent()` + `eventSubscriptions` |
| Show your own data on a case | A **case tab** (a whole tab) or **case widget** (a card among others) | a `case-tab` / `case-widget` bundle + `request()` |
| Give a user a form to fill in on a user task | A **task form** | a `task-form` bundle, optionally `submit()` |
| Add a screen to the main navigation, not tied to a case | A **page** | a `page` bundle + `request()` |
| Keep something at hand while the user moves through the whole app | A **side panel** | a `side-panel` bundle, offered from another surface with `offerPanel()` |
| Let an administrator configure your plugin | A **configuration schema** — GZAC generates the settings form from it | `configurationSchema` + `config.*` translations |
| Replace that generated settings form with your own | A **config bundle** | a `config` bundle |
| Replace the generated action-input form with your own | A **process-link-action bundle** | a `process-link-action` bundle |

Most plugins combine several. An action plus a `configurationSchema` is the common minimum; a case
tab is useless without a `request()` handler to feed it.

> **You get forms for free, within limits.** GZAC generates the **Enter data** form from a flat
> `configurationSchema` and the action-input form from `actions[].properties`, labelled from your
> `translations` — see [The generated forms](#the-generated-forms). Anything the generated form
> cannot hold (nested objects, arrays, `oneOf`, …) falls back to a raw JSON textarea the
> administrator fills in by hand. Ship a `config` or `process-link-action` bundle when you need
> more than flat fields — lookups, dependent fields, previews — not to get labels.

### Valtimo concepts your handlers receive

The identifiers arriving in your handlers are Valtimo domain concepts, not opaque strings. The
short version, with the full explanations one link away:

| Term | What it is |
|---|---|
| **Case** / document | A case is an instance of a case definition; its data lives in a JSON *document*. `documentId` identifies that document, and `document.content` is the JSON your plugin usually reads and writes. See [What is a case?](https://docs.valtimo.nl/fundamentals/case) |
| **Process** | The BPMN process driving the case. `processInstanceId` identifies the running instance, `activityId` the specific activity your action was invoked from. See [What is a process?](https://docs.valtimo.nl/fundamentals/process) |
| **Service task** / user task | A service task runs automation (your action); a user task waits for a person (your task form). `activityTypes` in the manifest is how you say which of the two an entry may be bound to. |
| **Process link** | The binding between a process activity and your action or form, made by an administrator. It is where your action's input values are entered. |
| **Case definition** | The blueprint a case is created from. `caseDefinitionKey` and `caseDefinitionVersionTag` reach your case tabs and widgets. |
| **Value resolvers** | The `doc:`, `pv:` and `case:` prefixes an administrator can use in your action's inputs, resolved *before* your handler runs — `properties` always arrives as plain values. The same prefixes work in reverse for output mapping and in `submitTask`, where `doc:/x` writes a document field and `pv:x` a process variable. |
| **Form** | Valtimo's own form mechanism. A plugin task form replaces it for that task. See [What is a form?](https://docs.valtimo.nl/fundamentals/form) |

### The sandbox and its limits

Your backend code does not run in Node. It is bundled to CommonJS, compiled to WebAssembly, and
executed by QuickJS inside Extism on the plugin host. Plan for that before choosing dependencies:

- **No `fetch`, no timers, no Node APIs.** No `setTimeout`/`setInterval`, no `fs`, no `net`, no
  `process`. Outbound HTTP is `httpRequest` and nothing else; any npm package that reaches for
  those at import time will fail to run.
- **Handlers look synchronous.** `gzacApi`, `httpRequest` and `kv` return their results directly —
  the host suspends the Wasm call while it does the work. Real `async`/`await` never settles inside
  the sandbox, so a promise-based library is not merely awkward here, it hangs.
- **Pure-computation libraries are fine.** Date maths, parsing, validation, templating — anything
  that does not touch I/O or the event loop bundles and runs normally.
- **No shared state between calls.** Instances are pooled and recycled; module-level variables are
  not a cache. Use `kv` when something must outlive a call.
- **Bounded.** A call is killed at `WASM_TIMEOUT_MS` (30 s by default) and capped on memory. Long
  work belongs behind an event handler that returns quickly, not inside one action.
- **Idempotence is required.** Event delivery is at-least-once and calls for one configuration can
  run concurrently.

A thrown exception becomes a structured error envelope — for an action, a failed invocation that
surfaces as a process incident — never a host crash. Note that this is deliberately *not* a BPMN
error, so a boundary event cannot catch it.

## Step 1: Scaffold a project

`valtimo-plugin-init` writes a complete, buildable project:

```bash
npx --package @valtimo/plugin-sdk valtimo-plugin-init my-plugin

# non-interactive, with chosen frontend bundles
npx --package @valtimo/plugin-sdk valtimo-plugin-init my-plugin --yes \
  --bundles config,case-tab,page
```

(Contributing to Valtimo itself? The [plugin-host README](../../plugin-host/README.md) covers scaffolding
against the in-repo SDK.)

The wizard asks for the plugin identity (id, version, provider), the locales, a name and
description for the primary locale (other locale buckets start as translate-me placeholders),
whether to add an event handler, and which of the six frontend bundle types to generate
(`--bundles all` / `none` / a comma list; default is `config` alone):

| Bundle type | Renders | Backend counterpart generated |
|---|---|---|
| `config` | Your own settings form in the admin's **Configure plugin** modal, in place of the generated one | `configurationSchema` in the manifest |
| `process-link-action` | Your own action-input form in the process-link modeler, in place of the generated one | – |
| `case-tab` | A tab on the case detail page | shared `request()` handler + `frontend_data` |
| `case-widget` | A card on a widgets tab | shared `request()` handler + `frontend_data` |
| `task-form` | The form for a user task | `submit()` hook (`submitHandler: true`) |
| `page` | A routed page in the navigation menu | shared `request()` handler + `frontend_data` |

The generated project builds and packs without edits:

```bash
cd my-plugin
npm run build:pack        # -> dist/my-plugin-0.1.0.zip
```

## Step 2: Project anatomy & manifest

```
my-plugin/
├── manifest.json          # identity, translations, permissions, actions, bundles, events
├── package.json           # depends on @valtimo/plugin-sdk; build:pack script
├── src/plugin.ts          # ALL backend logic — actions, events, requests, submit hooks
└── frontend/              # one .html + .tsx pair per frontend bundle
```

### The manifest

`manifest.json` is the plugin's complete self-description: identity, translations, permissions,
actions, frontend bundles, event subscriptions, and the configuration schema. GZAC reads it at
discovery, and everything the administrator sees and grants comes from here. A filled-in example,
broken down section by section below:

```json
{
  "pluginId": "my-plugin",
  "version": "0.1.0",
  "provider": "Acme",
  "translations": {
    "en": { "name": "My plugin", "description": "Does a thing.", "tab.title": "My tab" },
    "nl": { "name": "Mijn plugin", "description": "Doet een ding.", "tab.title": "Mijn tabblad" }
  },
  "compatibility": { "minGzacVersion": "13.0.0" },
  "permissions": {
    "capabilities": ["gzac_api", "http_request", "log"],
    "endpoints": [{ "method": "GET", "pattern": "/api/v1/document/*" }],
    "egress": ["api.example.com"]
  },
  "eventSubscriptions": ["com.ritense.valtimo.document.created"],
  "actions": [
    {
      "key": "my-action",
      "title": "My action",
      "description": "Builds a thing from the case.",
      "activityTypes": ["SERVICE_TASK_START"],
      "properties": [{ "key": "greeting", "type": "string", "required": true }],
      "outputs": ["summary", "total"]
    }
  ],
  "frontendBundles": [
    { "type": "case-tab", "path": "/bundles/case-tab.html", "title": "My tab" }
  ],
  "configurationSchema": { "type": "object", "properties": { } }
}
```

### Actions (`actions[]`)

| Field | Meaning |
|---|---|
| `key` | Identifies the action; the URL segment GZAC invokes (`…/actions/{key}`) and the value handed to your `action(key, …)` registration. |
| `title` / `description` | Shown in the process-link "choose action" step. |
| `activityTypes` | Where the action may be linked (e.g. `SERVICE_TASK_START`). GZAC only offers the action on matching activities — an action can never be bound where it cannot run. |
| `properties` | The action's input fields: `{key, type, required?}`. Without a `process-link-action` bundle GZAC generates the input form from them when every `type` is `string`, `number`, `integer` or `boolean` — any other type leaves a raw JSON textarea — labelled from your `action.*` translation keys ([The generated forms](#the-generated-forms)). Values arrive resolved in `ActionInput.properties`: the administrator may enter a value-resolver expression (`doc:/applicant/name`, `pv:amount`) instead of a literal, and a number field accepts either. |
| `outputs` | Keys your `result` object exposes. Declaring them gives the admin a guided output-mapping step (dropdown of these keys → `doc:`/`pv:`/`case:` targets). **Contract:** a completed action must return a `result` containing *every* declared key — missing keys fail the invocation; `null` values are fine (the runtime serialises `undefined` as `null`). |

### Frontend bundles (`frontendBundles[]`)

| Field | Meaning |
|---|---|
| `type` | One of the seven types above. |
| `path` | Bundle entry point; must start with `/bundles/`, which maps onto the package's `frontend/` directory (`/bundles/case-tab.html` → `frontend/case-tab.html`). The host serves it at `GET /plugins/{id}/{version}/bundles/…`. |
| `key` | Distinguishes multiple bundles of one type (e.g. three task forms). Optional for a plugin's sole bundle of a type. |
| `title` | Label in admin pickers. **For `page` bundles it is a translation key**, resolved against your locale buckets to build the menu label; every other type renders it literally. |
| `icon` | `page` bundles only — the menu icon class (e.g. `icon mdi mdi-view-dashboard`). |
| `submitHandler` | `task-form` bundles only — `true` invokes your `submit(key, …)` hook during submission (Level 1); the hook key equals the bundle's `key`. |
| `activityTypes` | `task-form` bundles: declared intent (typically `USER_TASK_CREATE`) — **not yet enforced**; the modeler currently offers every task-form bundle on user tasks. |

### Manifest rules

The pack tool validates the manifest (and the host re-checks at upload), so mistakes surface on
your machine, not the administrator's. Write it to these rules:

- **Put name and description per locale under `translations`** — there are no top-level fields,
  and every declared locale must carry both. Additional keys in a bucket are free-form strings
  for the frontend SDK's `t(key)`.
- **Keep the identity path-safe**: `pluginId` is lowercase, 1–64 chars, letters/digits at both
  ends, `.`/`-`/`_` inside; `version` additionally allows uppercase and `+` (semver metadata).
  These become directory names and URL segments, so nothing path-like is accepted.
- **Write `compatibility` bounds as strict semver** (`13.0.0`, not `13` or `v13.0.0`). Base the
  bounds on the Valtimo versions you support —
  [Version compatibility](./README.md#version-compatibility) maps those onto host and SDK versions.
- **Declare capabilities consistently**: `permissions.endpoints` requires the `gzac_api`
  capability, and `permissions.egress` requires `http_request`. Leaving `capabilities` out
  altogether grants nothing, so it fails the same check. An app's native code is not gated by
  these, but it declares them for the same reason: they are what the administrator accepts.
- **Name contracts `name@major`** in lowercase reverse-DNS form (`nl.ritense.openplan@1`), unique
  within `provides` and within `permissions.contracts`. A `permissions.contracts` entry is the name,
  or `{ "contract": "<name>", "operations": ["<key>", …] }` to declare exactly which operations you
  call. Each provided contract needs at least one operation; operation keys are lowercase
  (`[a-z][a-z0-9-]*`) and unique per contract, `mode` is `sync` (default) or `job`, `timeout` is only
  allowed — as an ISO-8601 duration in days to seconds — on `job`, and `input`/`output` must be JSON
  Schema objects.
- **Ship a logo** as `logo.svg`/`.png`/`.jpg`/`.jpeg` next to `manifest.json` — the pack tool
  picks it up automatically; GZAC shows it in the plugin pickers.
- **Leave `sdkVersion` out** — the pack tool stamps it from your project's resolved SDK.

### Configuration properties

`configurationSchema` is a JSON Schema; the admin's values are validated against it and arrive in
every handler as `input.configuration`. Three `x-` keywords change how GZAC treats a property:

- `"x-secret": true` — stored encrypted, omitted from every API response, never round-tripped
  to the browser on edit.
- `"x-egress-target": true` (on a `"format": "uri"` string) — the value's origin joins the
  plugin's outbound allowlist. Use it for per-environment endpoints only the admin knows; fixed
  endpoints belong in `permissions.egress`.
- `"x-external-link": true` (on a `"format": "uri"` string) — the value is a page your frontend
  bundles may open in a new browser tab with `sdk.openExternal` (see
  [Opening an external page](#opening-an-external-page-in-a-new-tab)). Matched on origin and path
  prefix, so `https://forms.example.nl/aanvragen` allows every page under it. As with egress targets,
  the admin entering the value is what allows the page; a manifest without the keyword can open
  none. A property may carry both keywords when the plugin calls and opens the same service.

### The generated forms

Without a `config` bundle, GZAC builds the **Enter data** step from `configurationSchema`; without
a `process-link-action` bundle, it builds the action-input step from `actions[].properties`. Both
work the same way and share one limit: a flat object whose every property is a `string`, `number`,
`integer` or `boolean` (a `["string", "null"]` union counts as a string). A schema with nested
objects, arrays, `$ref`, `oneOf`/`anyOf`/`allOf`, `if`/`then`, `const` or an
`additionalProperties` schema — or an action property of any other type — falls back to the raw
JSON textarea for the whole form. The same fallback applies on edit when a stored value no longer
fits the form, so nothing is lost.

What a property turns into:

| Declared | Rendered as |
|---|---|
| `"type": "string"` | Text input, trimmed on save |
| `"type": "number"` / `"integer"` | Number input; on an action property a text input that also takes a `pv:…`/`doc:…` expression |
| `"type": "boolean"` | Checkbox; `required` is ignored, unchecked saves `false` |
| `"enum": [...]` on a string or number | Dropdown; can be left empty unless `required` |
| `"x-secret": true` | Password input; on edit, leaving it empty keeps the stored value |
| `"format": "uri"` | Text input that must hold an absolute URL |
| `"x-egress-target": true` | Text input that must hold an `http://` or `https://` URL without credentials |
| `"x-external-link": true` | The same; the page is listed on the **Permissions** step under **Pages opened in a new tab** |
| `required`, `minLength`, `maxLength`, `minimum`, `maximum` | Checked as the administrator types, with messages in their language |
| `pattern` | Checked by GZAC on save, not while typing: a regex from the manifest could hang the browser |
| `default` | Prefilled when the configuration is created |

An empty optional field is left out of the saved object rather than sent as `""` or `null`, so the
schema's `required` keeps its meaning. GZAC validates the saved object against the schema
regardless of how it was entered.

#### Labelling the generated forms

Labels, tooltips and placeholders come from your `translations` buckets, so the administrator
sees them in their own language. Per property, the form looks up:

| Form | Key | Shown as |
|---|---|---|
| Configuration | `config.<property>.label` | The field label |
| | `config.<property>.tooltip` | The tooltip next to the label |
| | `config.<property>.placeholder` | The placeholder of a text, number or password input |
| | `config.<property>.options.<value>` | The dropdown label of that `enum` value |
| Action input | `action.<actionKey>.<property>.label` / `.tooltip` / `.placeholder` / `.options.<value>` | The same, for one specific action |
| | `action.<property>.label` / `.tooltip` / `.placeholder` / `.options.<value>` | Fallback shared by every action of the plugin |

The administrator's language is tried first, then `en`. Without a translation the label falls back
to the schema property's `title`, the tooltip to its `description`, and finally to the property
key; a missing placeholder is simply absent, and a missing option label shows the raw value.
Action properties carry no `title`/`description`, so without `action.*` keys the administrator
sees bare keys.

A `config` or `process-link-action` bundle reads the same buckets through `sdk.t(key)`, but nothing
forces it to use these names. Use them anyway: a bundle you later drop leaves a fully labelled
generated form behind, and the scaffold's bundles already read `config.<property>.*` and
`action.<property>.*`. Older bundles kept their explanatory text under `.help`; the generated form
reads `.tooltip`.

## Step 3: Backend handlers (`src/plugin.ts`)

Everything imports from `@valtimo/plugin-sdk`. The build tool generates the Wasm exports
(`handle_action`, `handle_event`, `handle_request`, `handle_submit`) from your registrations —
you only write handlers.

The execution rules these handlers run under — synchronous-looking host calls, no shared state
between calls, required idempotence, the timeout — are covered in
[The sandbox and its limits](#the-sandbox-and-its-limits). They are not optional reading before
writing a handler.

### `action(key, handler)` — process service tasks

An action is the plugin's unit of process work: an administrator links it to a BPMN activity
(within the manifest entry's `activityTypes`), and GZAC invokes it when the process reaches that
activity. Your handler receives an `ActionInput` and returns an `ActionOutput` — `variables` land
in the process, `result` feeds the link's output mappings, and a thrown error or `status:
"error"` fails the invocation: GZAC raises a process **incident** carrying your
`errorCode`/`errorMessage` (deliberately not a BPMN error — boundary events cannot catch it):

```ts
action("my-action", (input: ActionInput) => {
  const summary = `${input.properties.greeting} for case ${input.documentId}`;
  return { status: "completed" as const, result: { summary, total: 1 } };
});
```

```ts
interface ActionInput {
  actionKey: string;
  configurationId: string;
  configuration: Record<string, unknown>;   // this configuration's properties
  processInstanceId: string;
  documentId: string;                        // the case document (business key); "" without one
  activityId: string;
  properties: Record<string, unknown>;       // the process link's action inputs, resolved
}
interface ActionOutput {
  status: "completed" | "error";
  variables?: Record<string, unknown>;       // applied as process variables
  result?: unknown;                          // fed to the link's output mappings (see outputs)
  errorCode?: string;                        // surfaced on the process incident
  errorMessage?: string;
}
```

### `onEvent(handler)` — platform events

React to things happening in the platform — a document created, a task completed — without any
process link: the host invokes your handler for every event whose type is among the
configuration's **granted** subscriptions. The handler receives the flattened CloudEvent:

```ts
interface EventInput {
  type: string; id: string; source: string; time?: string;
  userId?: string; roles?: string[];
  resultType?: string; resultId?: string; result?: unknown;   // the event payload
  configuration: Record<string, unknown>;
}
interface EventOutput { status: "completed" | "ignored" | "error"; errorCode?: string; errorMessage?: string; }
```

Multiple `onEvent` registrations all run per event; the last handler that returns a status
determines what is reported. Return `"ignored"` when a handler decides the event is not for it,
and nothing at all counts as `"completed"`. The status is purely diagnostic — no status triggers
a redelivery, and it only reaches the host's own process logs; for a failure the administrator
should see in the Logs modal, call `log.error(…)` (needs the `log` capability).

Event types are the platform's CloudEvent `type` values. Which ones exist, what each `result`
payload contains, and how far you should trust it are in
[the event catalogue](./valtimo-api-and-events.md#part-2--events) — the usual shape of a handler is
to read `resultId` and call the API for the rest, rather than mining the payload.

### `request(path, handler)` — serving your own frontend

`request()` is how your own frontend bundles get data — an iframe's CSP allows no outside calls.
When a bundle calls `sdk.getPluginData("/summary")` or `postPluginData(…)` (see
[SDK surface](#sdk-surface)), the GZAC frontend forwards the call to the host's public `/data`
endpoint, which runs the handler registered for that path. Reaching your handler requires the
`frontend_data` grant, and the host has already introspected the caller's GZAC user token:

```ts
interface RequestInput {
  method: string; path: string;
  query?: Record<string, string>;
  body?: unknown;
  configurationId?: string;
  configuration: Record<string, unknown>;
  context?: Record<string, unknown>;         // what the iframe passed along (documentId, …)
}
interface RequestOutput { status: number; headers?: Record<string, string>; body?: unknown; }
```

Treat `RequestInput` as untrusted (any authenticated user of the GZAC instance can reach it) and
never return data you would not show every user of the configuration. When the handler itself
calls GZAC to build its response, prefer `gzacApi.asUser` over `gzacApi`: the call then runs
under the calling user's own permissions instead of the service token, so nobody can read more
through your plugin than they could directly.

### `submit(key, handler)` — task-form hook (Level 1)

Only relevant when a `task-form` bundle declares `submitHandler: true`
([task-form levels](#task-forms-three-levels)); the `key` equals that bundle's `key`. When the
user submits the form, GZAC calls this hook with the raw submission *before* completing the
task — the place to validate it (reject with `fieldErrors` and the form renders them inline) or
to transform loose form input into process variables and document content. Without the hook, the
form's data is applied as submitted (Level 0):

```ts
interface SubmitInput {
  submitKey: string;
  configurationId: string;
  configuration: Record<string, unknown>;
  taskId?: string; processInstanceId?: string; documentId?: string;   // backend-supplied, authoritative
  submission: Record<string, unknown>;        // the raw form data
}
interface SubmitOutput {
  status: "completed" | "error";
  variables?: Record<string, unknown>;        // process variables on completion
  documentContent?: Record<string, unknown>;  // JSON-pointer path → value, applied to the case document
  errorCode?: string; errorMessage?: string;
  fieldErrors?: Record<string, string>;       // field → message, rendered inline on the form
}
```

`status: "error"` means GZAC does **not** complete the task.

### Contracts — calling and serving other plugins

Plugins talk to each other through **contracts**, always brokered by GZAC. You name a contract
(`name@major`, e.g. `nl.ritense.openplan@1`), never a plugin or a host; the administrator binds a
providing configuration when activating yours, or leaves the contract unbound. Nothing is
transferred between the two: each side runs under its own grants, and the provider receives the
`caller` GZAC stamped from your token, never the token itself.

#### Provider

Declare what you serve. `input` and `output` are optional JSON Schemas that GZAC enforces as broker:
a payload that does not match `input` never reaches you, and a result that breaks `output` (or
lacks an `outputs` key, or exceeds the payload cap) fails the call with `PROVIDER_INVALID_RESULT`.
Schemas are self-contained — remote `$ref`s are not resolved.

GZAC checks every `input` and `output` schema when a package is uploaded and when a changed
package is accepted: a schema that does not compile, or is larger than 64 KiB (by default), is
refused, and no configuration can be created for a plugin that declares one. A validation that runs
longer than the time budget (200 ms by default) is stopped and counts as a failed check, so write
anchored, non-nested `pattern`s such as `^[A-Z]{3}-[0-9]{4}$`, and avoid constructs like `(.*a){8}$`.
An `output` schema that does not compile fails the call with `PROVIDER_INVALID_RESULT` before it
reaches you.

```json
"provides": [
  {
    "contract": "nl.ritense.openplan@1",
    "title": "OpenPlan",
    "operations": [
      {
        "key": "get",
        "title": "Get a resource",
        "input": {
          "type": "object",
          "required": ["resource", "uuid"],
          "properties": { "resource": { "type": "string" }, "uuid": { "type": "string" } }
        },
        "outputs": ["status", "body"]
      },
      { "key": "report", "title": "Generate a report", "mode": "job", "timeout": "PT2H" }
    ]
  }
]
```

Register one handler per operation:

```ts
import { completeJob, kv, onContractCall, onContractJob } from "@valtimo/plugin-sdk";

onContractCall("nl.ritense.openplan@1", "get", (input) => ({
  status: "completed",
  result: { status: 200, body: input.payload },
}));

onContractJob("nl.ritense.openplan@1", "report", (job) => {
  kv.set(`report:${job.jobId}`, job.payload);
  return { status: "accepted" };
});

// Later, from an action, event, request or submit handler:
export function finishReport(jobId: string, documentRef: string): void {
  completeJob(jobId, { status: "completed", result: { documentRef } });
}
```

| Input field | Meaning |
|---|---|
| `contract`, `operation` | What was called. |
| `configurationId`, `configuration` | Your configuration, as in actions. |
| `caller` | `{ pluginId, version, configurationId }` of the calling configuration, stamped by GZAC. |
| `payload` | The request, already validated against your `input` schema. |
| `deadline` | When the answer is due: a synchronous call's remaining budget on the host's clock, or a job's expiry. |
| `jobId` | Jobs only. Use it as the idempotency key: a delivery can arrive more than once. |
| `documentId` | Jobs only, when the requester named one: the case the job concerns. This is the requester's claim; GZAC does not verify it, except that it must match the requester's reply handle. Treat it like `payload`. |

Answer `{ status: "completed", result }`, `{ status: "accepted" }` (jobs only — finish later with
`completeJob(jobId, { status: "completed" | "failed", result?, errorCode?, errorMessage? })`), or
`{ status: "error", errorCode, errorMessage }`. Your `errorCode` reaches the requester as
`providerErrorCode`, so it can branch on your domain errors.

A Wasm plugin has no timer: a job you accept must be completed from a later invocation — an action,
event, request or submit handler — for instance by keeping the `jobId` in `kv` until the awaited
work is done. A job nobody completes expires at its `timeout` (default one hour, at most a day).

A job stays with the provider that was bound when it was requested. If an administrator changes or
removes that binding, or re-acceptance of the requester drops it, GZAC fails the job with
`BINDING_CHANGED`: it is not delivered again, and a later `completeJob` for it is refused. A delivery
that is already in flight at that moment still reaches you.

#### Requester

Declare the contracts you call; the object form also limits which operations you may call:

```json
"permissions": {
  "contracts": [
    { "contract": "nl.ritense.openplan@1", "operations": ["get"] },
    "nl.ritense.document.generate@1"
  ]
}
```

```ts
import { action, onContractReply, pluginCall, pluginRequest } from "@valtimo/plugin-sdk";

action("lookup-plan", (input) => {
  const res = pluginCall<{ status: number; body: unknown }>("nl.ritense.openplan@1", "get", {
    resource: "plan",
    uuid: input.properties.uuid,
  });
  if (res.status === "error") {
    return { status: "error", errorCode: res.providerErrorCode ?? res.errorCode, errorMessage: res.errorMessage };
  }
  return { status: "completed", result: res.result };
});

action("generate-letter", (input) => {
  const job = pluginRequest(
    "nl.ritense.document.generate@1",
    "generate",
    { templateKey: "letter" },
    { replyTo: input.replyHandle }
  );
  if (job.status === "error") {
    return { status: "error", errorCode: job.errorCode, errorMessage: job.errorMessage };
  }
  return { status: "completed", result: { jobId: job.jobId } };
});

onContractReply((reply) => {
  // reply.status: completed | failed | expired. Delivered at least once: key on reply.jobId.
  return { status: "completed" };
});
```

- **Failures are values, not exceptions.** `status: "error"` carries GZAC's `errorCode` and, when
  the provider reported one, `providerErrorCode`:

  | `errorCode` | Meaning |
  |---|---|
  | `CONTRACT_NOT_GRANTED` | Refused by the host before anything leaves it: the contract is not declared and bound for this configuration. |
  | `NO_PROVIDER_BOUND` | The administrator left the contract unbound. |
  | `OPERATION_NOT_DECLARED` | You declared operations for the contract, and this is not one of them. |
  | `CONTRACT_INPUT_INVALID` | The payload does not match the provider's `input` schema, or the schema is unusable or took too long to check. |
  | `OPERATION_NOT_PROVIDED`, `OPERATION_REQUIRES_JOB` | The bound provider lacks the operation, or it is a job: use `pluginRequest`. |
  | `PROVIDER_UNAVAILABLE`, `PROVIDER_CONTENT_CHANGED`, `PROVIDER_UNREACHABLE`, `PROVIDER_UNSUPPORTED` | The provider is not served or not loaded, awaits re-acceptance, its host is down, or its host has no contract route. |
  | `PROVIDER_ERROR` | The provider reported a failure; see `providerErrorCode`. |
  | `PROVIDER_INVALID_RESULT` | The provider's result broke its `outputs`, its `output` schema or the size cap, or the `output` schema is unusable or took too long to check (the provider is not called in the unusable case). |
  | `CONTRACT_CYCLE`, `CONTRACT_DEPTH_EXCEEDED` | Nested calls would loop back, or go deeper than the platform allows. |
  | `CONTRACT_DEADLINE_EXCEEDED` | The call's time budget ran out. |
  | `TOO_MANY_CONCURRENT_CALLS` | Your configuration already has the maximum number of synchronous calls in flight. |
  | `PAYLOAD_TOO_LARGE` | The request exceeds the payload cap (256 KiB by default). |
  | `IDEMPOTENCY_KEY_CONFLICT` | The `idempotencyKey` was already used for another request: another contract or operation, another case, or another reply target. |
  | `CALLER_UNAVAILABLE` | Your own configuration is not active. |
  | `CONTRACT_JOB_EXPIRED`, `CONTRACT_JOB_CANCELLED` | In job replies: the deadline passed, or an administrator cancelled the job. |
  | `BINDING_CHANGED` | In job replies: the contract's binding was changed or removed before the provider finished. Request the job again if you still need it. |
- **Time budgets.** A `pluginCall` blocks your handler like `gzacApi` and must finish within your
  invocation: it hands the time it has left to GZAC (as a relative timeout, so clock skew between
  machines cannot distort it), and the provider's own onward calls stay inside that budget. With
  less than 250 ms left a call is refused with `CONTRACT_DEADLINE_EXCEEDED`.
- **Idempotency.** `idempotencyKey` (1-255 visible ASCII characters, case-sensitive) is optional.
  Use it when you know a request can be sent twice and the second one must not start a new job.
  - A key identifies one logical request of your configuration. Repeating it for the same contract,
    operation, case and reply target returns the existing job as `{ status: "accepted", jobId, job }`.
    Using it for anything else is refused with `IDEMPOTENCY_KEY_CONFLICT`.
  - `job` tells you where that job stands: `status` is `pending` while the provider works on it, then
    `completed`, `failed` or `expired`, with `result`, `errorCode`, `providerErrorCode` and
    `errorMessage` as in a reply. A first request has no `job`.
  - With `replyTo`, a repeated key for a finished job also sends its reply to the process again, so a
    catch event that waits now still receives the outcome.
  - The outcome is final. A repeated key returns the job even when it already failed, so use a new
    key to try again.
  - Build the key from your own domain, such as an order number or the `jobId` of the reply you are
    acting on. A process instance id and an activity id together do not make a key: an activity can
    run several times in one process, in a loop or as a multi-instance activity.
  - A job is not part of the process's transaction. When the process rolls back after your action
    has requested a job, the job stays and runs, as with any call to an external system.
  - GZAC remembers a key as long as it keeps the job (30 days by default).
- **Replies.** `onContractReply` receives every job outcome of your configuration. Returning
  `status: "error"` makes GZAC redeliver it; a reply without a registered handler is logged as a
  warning and acknowledged.
- **Replies as BPMN messages.** With `replyTo: input.replyHandle`, GZAC also correlates a message
  into the process instance that ran your action. A catch event waiting for `contract-reply:<jobId>`
  wins — name its message with an expression such as `contract-reply:${letterJobId}`, mapping the
  job id from your action's `result` — otherwise `contract-reply:<contract>:<operation>` is used, and
  exactly one execution of that process instance may wait for it. The outcome arrives as the local
  variable `contractReply` (`{ jobId, contract, operation, status, result?, errorCode?,
  providerErrorCode?, errorMessage? }`): map what you need with an output parameter on the catch
  event, and mark the event *asynchronous after* so a failure further along the process does not
  count against the reply. A reply handle only works for the configuration whose action received
  it and expires after a day by default.
- **The case a job concerns.** Pass `documentId` in the options to tell the provider which case
  the job is about. With `replyTo`, it must equal that handle's case and defaults to it. GZAC does
  not verify a `documentId` you name yourself.
- **Jobs started from your screens.** A user token cannot reach the contract API: a contract job
  runs on the provider's authority, so your own code decides what a user may start. Let the screen
  call your `request()` handler, check the request there (for example, fetch the case with
  `gzacApi.asUser` to confirm the user may see it), and call `pluginRequest` from the handler.
  Never pass identifiers or an `idempotencyKey` from the screen through unchecked.
- **Titles shown to administrators** are localised from your `translations`:
  `contracts.<contract>.title` and `contracts.<contract>.operations.<key>.title` (and
  `.description`), e.g. `"contracts.nl.ritense.openplan@1.operations.get.title": "Registerobject
  opvragen"` in the `nl` bucket. The `title` in `provides` is the fallback.
- **No capability needed.** The bound `permissions.contracts` are the grant. The build imports the
  `plugin_contract` host function only when your manifest declares `provides` or
  `permissions.contracts`: every declared host function becomes a Wasm import, and a host without
  `plugin_contract` would refuse to instantiate a module importing it.

### Host functions

| API | Capability | Returns | Notes |
|---|---|---|---|
| `gzacApi.get/delete(path, headers?)`, `gzacApi.post/put(path, body?, headers?)` | `gzac_api` | `GzacApiResponse = { status, headers, body }` | Calls GZAC as the **service token** — reach is exactly the granted endpoint list (an ungranted path yields a 403-shaped response). Your own `Authorization` header is stripped. |
| `gzacApi.asUser.*` | `gzac_api` | same | As the **logged-in user** — only in `request()` invocations, the one flow that carries a user token; anywhere else it returns a 401-shaped response. Bounded by that user's permissions ∩ the endpoint list. |
| `httpRequest.{get,post,put,delete}(url, …)` | `http_request` | `HttpRequestResponse = { status, headers, body }` | Only declared egress origins; HTTPS by default; redirects re-validated; every call logged (redacted) for the admin. Timeout 30 s. |
| `kv.get(key)` | `kv` | `KvGetResult = { found, value }` | Per-configuration store; `found: false` ≠ stored `null`. Keys ≤ 256 chars. Also `kv.set(key, value)`, `kv.delete(key): boolean`, `kv.list(prefix?): string[]`. Entries persist until you delete them. |
| `log.{debug,info,warn,error}(message, data?)` | `log` | `void` | Structured entries in the admin Logs modal; messages truncated at 4 KB; retained 30 days by default. Fire-and-forget. |
| `config.getAll()` / `config.get(key)` | – | all properties / one value | Same data as `input.configuration` (`getAll()` returns a copy of the full object). |
| `pluginCall` / `pluginRequest` / `completeJob` | – (the bound `permissions.contracts`) | `{ status, result?, jobId?, errorCode?, providerErrorCode?, errorMessage? }` | GZAC-brokered contract calls; see [Contracts](#contracts--calling-and-serving-other-plugins). |

A host function invoked without its capability granted returns a structured
`Capability 'X' not granted for this configuration` error — deterministic, never silent access.

For `gzacApi`, the decision that matters is *which identity to call as*: the service token acts as
the configuration, `asUser` acts as the person on the screen and is additionally bounded by their
own permissions. [Two identities, two meanings](./valtimo-api-and-events.md#two-identities-two-meanings)
covers when each is correct, and which endpoints no grant can ever unlock.

## Step 4: Frontend bundles

A bundle is a `frontend/*.html` file that references `<script src="x.bundle.js">`; the pack tool
compiles the matching source file (`x.tsx`, `.ts`, `.jsx`, or `.js`) into that bundle with
esbuild. Bundles render at an **opaque origin** inside a sandboxed iframe and **never hold a
token** — all data access goes through the SDK's parent-proxy, and the parent enforces the
configuration's endpoint allowlist plus the user's own permissions.
The sandbox is `allow-scripts allow-forms allow-downloads`: a bundle may offer a file it holds
as a download (start it from a click: browsers do not guarantee to require one, but users expect
it), but cannot open popups or navigate the page itself — it asks the parent to
[open a case page](#opening-a-case-page) or [an external page](#opening-an-external-page-in-a-new-tab).

```tsx
import { ValtimoPluginSDK } from "@valtimo/plugin-sdk/frontend";

const sdk = new ValtimoPluginSDK();          // or: new ValtimoPluginSDK({ parentOrigin: "https://valtimo.example.com" })
sdk.ready().then(() => {                     // resolves once translations + parent init arrived
  const ctx = sdk.getContext();
  sdk.callValtimo("GET", `/api/v1/document/${ctx.documentId}`)     // as the logged-in user
    .then(({ status, body }) => render(body));
  sdk.getPluginData("/summary", { detail: "full" })                // your request() handler
    .then(({ status, body }) => renderSummary(body));
});
```

`parentOrigin` pins the browser origin of the Valtimo UI allowed to embed the bundle: messages
from any other origin are ignored, and nothing is ever posted elsewhere. Set it when you build
for one known installation; leave it unset for a bundle shipped to many installations — the SDK
then pins the origin of the first `init` message, after checking it against the host's frame
policy.

### SDK surface

| Member | Purpose |
|---|---|
| `ready(): Promise<void>` | Resolves when the manifest (translations) is fetched **and** the parent's `init` arrived (or a 2 s init timeout elapses, so a bundle still renders without a parent) — mount your UI inside it so the first render uses the right locale. |
| `getContext()` / `onContext(h)` | The surface context (table below). |
| `getLocale()` / `t(key, fallback?)` | Active UI language and translation lookup from `manifest.translations`. A locale without a bucket falls back to the whole `en` bucket; a key missing from the active bucket renders the fallback, then the key. |
| `getTheme()` / `onThemeChanged(h)` | The hosting UI's Carbon theme, for matching light/dark styling. |
| `callValtimo(method, path, body?, headers?)` | GZAC API call as the logged-in user → `Promise<{status, body}>`. Paths must be GZAC API paths (`/api/…`); the parent rejects anything else. |
| `getPluginData(path, query?)` / `postPluginData(path, body?)` | Calls your `request()` handlers through the host's `/data` route → `Promise<{status, body}>`. |
| `submitTask(data)` | Task forms (Levels 0/1): hand the form data to GZAC → `Promise<{ok, errors?, fieldErrors?}>`; on `ok: false` render the errors, the form stays up. |
| `emit("taskCompleted", {})` | Level 2 only: tell the parent *you* completed the task (via `gzacApi.asUser`), so it closes and refreshes. |
| `offerPanel({bundleKey?, key, title, subtitle?, pinned?, context?})` | Show one of your `side-panel` bundles in GZAC's app-wide side panel (next section). |
| `withdrawPanel(key, bundleKey?)` | Remove the panel content you offered under `key`. |
| `emit("navigate", {route})` | Open a GZAC case page, for example from a "Dossier" button (see [Opening a case page](#opening-a-case-page)). |
| `openExternal(url)` | Open a page of an `x-external-link` in a new browser tab → `Promise<{opened, reason?}>` (see [Opening an external page](#opening-an-external-page-in-a-new-tab)). |
| `emit("notification", …)` | **Reserved** — defined in the message schema, but current GZAC frontends do not act on it. |
| `setConfiguration(valid, title, data)` / `onPrefillConfiguration(h)` | The `config` bundle contract — next section. |
| `destroy()` | Detach listeners (hot-reload/dev). |

Context fields per surface:

| Surface | Context |
|---|---|
| `case-tab`, `case-widget` | `pluginConfigurationId`, `documentId`, `caseDefinitionKey`, `caseDefinitionVersionTag` |
| `task-form` | `pluginConfigurationId`, `taskId`, `processInstanceId`, `documentId` |
| `page` | `configurationId` (note the different key) — a page is not case-bound |
| `side-panel` | the offer's `context`, overlaid with the context of the surface that offered it (so `documentId` comes from the offering case tab, not from your offer) |
| `config`, `process-link-action` | empty — drive these via the contract below |

### Side panels

GZAC has one side panel at the right edge of the screen, below the header. It pushes the page
content aside and stays open while the user navigates, so a user can keep your content at hand
while looking things up elsewhere. The panel is generic: it does not know what it shows or why.

- **Offer, don't open.** Any of your surfaces calls `sdk.offerPanel({bundleKey, key, title,
  subtitle})`. The latest offer takes the panel over from whatever it showed. Re-offering the
  `key` that is already shown for the same case does not reload it; it only shows the panel again
  if the user had closed it. So a case tab can safely offer on every load. The same `key` offered
  for another case replaces the content with a fresh iframe that gets that case's context.
- **Closing only hides.** The user's close button hides the panel and keeps your iframe alive.
  Your content stays until you call `withdrawPanel(key)` (from any of your surfaces, whichever
  case it was offered for) or another offer replaces it.
- **The panel does not survive a reload.** It belongs to the browser tab. If your content must
  come back, offer it again from the surface where it belongs (for example the case tab of the
  case it is about), and keep its state in your backend.
- **Your own bundles only.** GZAC resolves the bundle from your configuration's manifest; an
  offer cannot point at a URL. `key`, `title`, `subtitle` and `bundleKey` are strings of at most
  200 characters, and `pinned` is a boolean; an invalid offer is ignored.
- **Context.** The panel iframe gets your offer's `context` plus the offering surface's own
  context, which wins on equal keys. `documentId` and `caseDefinitionKey` are GZAC's: values you
  put under those names are ignored.
- **Pinning is your choice.** Pass `pinned: true` to mark the panel with a pin, which tells the
  user it stays open on other pages. It is only a marker: GZAC does not withdraw content on
  navigation either way, so when your content closes is up to you.
- **The panel header shows what your content belongs to.** When the offering surface is
  case-bound (a case tab, case widget or task form), GZAC names that case below your title
  (for example "For Inwonerplan #12") and links back to it; your `subtitle` is shown as plain
  text. When the user is on another page, the case is marked "Not this page", so they do not
  mistake your content for the case they are looking at. GZAC resolves the case name itself, so
  you don't need to put it in your `subtitle`.

### Opening a case page

A bundle cannot navigate the GZAC page itself (the iframe is sandboxed). Instead it asks the
parent with `sdk.emit("navigate", {route})`, which GZAC follows through its own router:

```ts
button.addEventListener("click", () =>
  sdk.emit("navigate", { route: `/cases/${ctx.caseDefinitionKey}/document/${ctx.documentId}` })
);
```

- **Case pages only.** `route` must be one of `/cases/<caseDefinitionKey>`,
  `/cases/<caseDefinitionKey>/document/<documentId>` or
  `/cases/<caseDefinitionKey>/document/<documentId>/<tab>`. The key and tab are
  `[A-Za-z0-9][A-Za-z0-9_-]*` (at most 128 characters), the document id is a UUID. Query strings,
  fragments, encoded characters and anything else are ignored.
- **Only on a user action.** GZAC navigates only while the page has transient user activation,
  which a click inside your iframe gives it. Emit from the click handler itself: a request sent
  without a click, or after a slow async call, is ignored. Browsers without
  `navigator.userActivation` never navigate.
- The usual route guards and permissions of the target page apply.

### Opening an external page in a new tab

Sometimes the work continues outside GZAC — a form on a forms server, a document in a viewer — and
the bundle wants it in a new tab while the GZAC page stays. The sandbox blocks `window.open` from
the iframe, so the bundle asks the parent:

```ts
button.addEventListener("click", async () => {
  const url = `${formsUrl}/aanvraag/?ref=${ref}`;
  const { opened, reason } = await sdk.openExternal(url);
  if (!opened) showLinkToCopy(url, reason);   // the user opens it by hand
});
```

- **Only pages the admin allowed.** Mark the configuration property that holds the page's base URL
  with `"x-external-link": true` (a `"format": "uri"` string). GZAC opens a URL only when it lies
  within such a value: same origin, and the value's path or a path below it; the query string and
  fragment of the URL are free. There is nothing to accept — the admin entering the URL allows it —
  and the **Permissions** step lists the pages under **Pages opened in a new tab**. A configuration
  without a value, or a manifest without the keyword, allows no page.
- **Only on a user action.** As with `navigate`, the parent acts only during transient user
  activation. Call `openExternal` from the click handler, or right after the call that produces
  the URL; a slow call in between may outlive the activation.
- **The new tab is on its own.** It gets no `opener`, so the page cannot reach the GZAC window.
- **Always an answer.** The promise never rejects: `{opened: true}` once the tab is open, otherwise
  `{opened: false, reason}` with `invalid_url`, `not_allowed`, `no_activation`, `blocked` (the
  browser refused the tab) or `unsupported` (a GZAC frontend from before this feature does not
  answer; the SDK gives up after two seconds). Fall back on it — showing the link to copy is the
  usual choice.

### The `config` bundle contract

A `config` bundle **is** the **Enter data** step of the admin's **Configure plugin** modal
([admin guide](https://docs.valtimo.nl/configuration-guides/plugins/external-plugins/configure-a-plugin)).
It replaces the [generated form](#the-generated-forms) entirely, including the configuration-name
field, so your form controls the whole step:

1. On load, register `sdk.onPrefillConfiguration(({title, configuration}) => …)` — it fires in
   edit mode (and when a wizard step is revisited) with the current values. Secret properties are
   omitted from the prefill; leave a secret absent (or blank) in your `data` to keep the stored
   value.
2. On **every change**, call `sdk.setConfiguration(valid, title, data)` — `valid` gates the
   modal's next/save button, `title` is the configuration name, `data` must satisfy your
   `configurationSchema` (GZAC validates it server-side on save). GZAC saves the payload of your
   **last** call — there is no save-time callback (`onSave` is reserved; the `save` event is never
   sent), so keep the reported data current instead of deferring work to save time.

A `process-link-action` bundle works the same way for an action's input form in the process-link
modeler, replacing the form generated from `actions[].properties`: prefill in,
`setConfiguration(valid, "", properties)` out. A process link has nothing to
name, so the modeler reads only `valid` and `data` — pass an empty string for the title.

### Containment constraints

The bundle's CSP allows same-origin assets only — no third-party scripts, fonts, fetches, or form
posts; ship everything in the bundle. `getPluginData` requires the `frontend_data` capability;
`callValtimo` is pre-checked client-side against the granted endpoints and enforced server-side
regardless.

### Task forms: three levels

- **Level 0** — collect input, `sdk.submitTask({"pv:approved": true, "doc:/comment": text})`;
  value-resolver-prefixed keys become process variables (`pv:`, or unprefixed) and document
  values (`doc:`); GZAC completes the task. No plugin backend code needed.
- **Level 1** — add `submitHandler: true` + a `submit()` hook to validate/transform; reject with
  `fieldErrors` and the form renders them inline.
- **Level 2** — drive completion yourself: `postPluginData` → `request()` handler →
  `gzacApi.asUser.post('/api/v1/task/{id}/complete')` (needs that endpoint granted), then
  `emit("taskCompleted", {})`.

## Step 5: Build, pack, upload

```bash
npm run build:pack                     # esbuild → extism-js → plugin.wasm → dist/<id>-<version>.zip
```

The zip contains `manifest.json`, `plugin.wasm`, the optional logo, and `frontend/**` — nothing
else is accepted by the host. Get it onto a host through the admin UI (**Admin → Plugins →
Upload plugin**, [admin guide](https://docs.valtimo.nl/configuration-guides/plugins/external-plugins/upload-a-plugin)),
the host's boot-time
[pre-install directory](../operations/plugin-host-deployment.md#shipping-plugins-with-the-host),
or a deployment descriptor ([Auto-deployment](./auto-deployment.md)).

**Versioning is immutable.** A published `pluginId@version` means exactly those bytes: uploading
different content under an existing version is refused, and replacing it takes an explicit
admin-confirmed overwrite that re-reviews your requested permissions. Ship changes as a new
version — old and new versions run side by side, because published case definitions stay pinned
to the version they were built with. During development, iterate by confirming the overwrite in
the upload dialog (an identical re-upload is a friendly no-op), or bump the version.

**Permissions changes never apply silently.** A new version that declares more endpoints, events,
capabilities, or egress gets them only after an administrator re-accepts. Dispatch, allowlists,
and egress all follow the *granted* set, not the manifest.

## Troubleshooting

There is no console in the sandbox, so plan your feedback loop deliberately:

| Question | Where to look |
|---|---|
| What did my handler do? | `log.debug/info/warn/error(message, data?)` — the entries appear in the admin **Logs** modal for that configuration, with your structured `data` |
| Which outbound calls did it make? | The same Logs modal: every `httpRequest` call is recorded automatically (method, address with credentials stripped, status, duration) |
| Why did my action fail the process? | The process incident on the service task carries your `errorCode`/`errorMessage`. It is not a BPMN error, so look at the incident rather than a boundary event |
| Why is my screen blank? | Almost always the frontend origin is not on the integration's allowed list, or `frontend_data` was not granted. The browser console shows the CSP or proxy rejection |
| Why is my call 403? | The endpoint is not in the granted set, is on the [never-grantable denylist](./valtimo-api-and-events.md#endpoints-no-grant-can-unlock), or the acting user lacks the permission when using `asUser` |
| Is the host even receiving my configuration? | The integration's status in **Admin > Plugin hosts**; the host's own logs show each push |

Two habits that shorten the loop considerably:

- **Test handler logic before it is Wasm.** Your handlers are ordinary TypeScript functions until
  the build step. Unit-test them directly against plain `ActionInput`/`EventInput` objects, and keep
  the packed-and-uploaded cycle for integration checks. [`TESTING.md`](../../plugin-host/TESTING.md) sets out the
  layers.
- **Log the inputs you did not expect.** Because delivery is at-least-once and configurations are
  independent, most puzzling behaviour turns out to be a second configuration or a redelivery.
  Logging `configurationId` makes that obvious immediately.

## Next Steps

- [`sample-plugins/case-summary/`](../../plugin-host/sample-plugins/case-summary/) is the reference plugin:
  every capability, all bundle types, all three task-form levels, declared action outputs, i18n,
  logo.
- [The Valtimo API and event catalogue](./valtimo-api-and-events.md) — what your plugin can reach
  and react to.
- [`TESTING.md`](../../plugin-host/TESTING.md) explains the test layers and which test to write when.
- [SDK README](../../plugin-host/plugin-sdk/README.md) — full CLI and toolchain reference
  ([`valtimo-plugin-init`](../../plugin-host/plugin-sdk/README.md#valtimo-plugin-init)). The backend handler API is
  documented above, in [Step 3](#step-3-backend-handlers-srcplugints).
- [Host README](../../plugin-host/app/README.md) — the routes and checks your plugin runs under.
- Contributing to the plugin system itself? [`TESTING.md`](../../plugin-host/TESTING.md) explains its test
  layers.
