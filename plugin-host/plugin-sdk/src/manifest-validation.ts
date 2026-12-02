/*
 * Copyright 2015-2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/**
 * Validates a plugin manifest. Shared by the pack tool (`valtimo-plugin-pack`, build-time gate) and
 * the plugin host's upload route (runtime gate) so the rules are defined once.
 *
 * The plugin's display name and description are sourced exclusively from per-locale translation
 * buckets — there are no top-level `name`/`description` fields — so every locale declared under
 * `translations` must carry both a non-empty `name` and a non-empty `description`. This guarantees
 * the GZAC management UI can always render a localised name/description for whichever language the
 * operator is using.
 *
 * Operates on the raw parsed JSON (untrusted input), not the typed `PluginManifest`. Its only import
 * is the dependency-free {@link FRONTEND_BUNDLE_TYPES} list, so it still pulls in none of the
 * plugin-author runtime and can be consumed by the pack tool and host upload route alike.
 *
 * @returns a list of human-readable error messages; an empty array means the manifest is valid.
 */

import {FRONTEND_BUNDLE_TYPES, HOST_CAPABILITIES} from "./models/types.js";
import {validateEgressEntry} from "./egress.js";

/**
 * `pluginId` and `version` become path components (`<storage>/<pluginId>/<version>/`) and URL
 * segments, so they are restricted to a charset that cannot express a traversal or a hidden
 * directory: alphanumerics at both ends, and `.` `-` `_` only inside. That rejects `.`, `..`,
 * anything containing `/` or `\`, and any leading-dot name outright.
 *
 * `pluginId` is lowercase-only because a case-insensitive filesystem would fold `Foo` and `foo`
 * into one package directory while the database treats them as two distinct definitions.
 * `version` additionally allows uppercase and `+` so semver prerelease/build metadata such as
 * `1.0.0-RC1+build.5` stays expressible.
 */
export const PLUGIN_ID_PATTERN = /^[a-z0-9](?:[a-z0-9._-]*[a-z0-9])?$/;
export const PLUGIN_VERSION_PATTERN = /^[A-Za-z0-9](?:[A-Za-z0-9._+-]*[A-Za-z0-9])?$/;
/** A logo is a plain file at the package root, in a format a browser renders as an image. */
export const PLUGIN_LOGO_PATTERN = /^[A-Za-z0-9][A-Za-z0-9._-]*\.(?:svg|png|jpe?g)$/i;
export const MAX_PLUGIN_IDENTIFIER_LENGTH = 64;

/** `name@major`, reverse-DNS style, e.g. `nl.ritense.openplan@1`. */
export const CONTRACT_PATTERN = /^[a-z0-9]+(\.[a-z0-9-]+)+@[0-9]+$/;
export const CONTRACT_OPERATION_KEY_PATTERN = /^[a-z][a-z0-9-]*$/;
export const CONTRACT_OPERATION_MODES = ["sync", "job"] as const;
/**
 * The ISO-8601 duration subset `java.time.Duration.parse` accepts — days, hours, minutes, seconds —
 * because GZAC parses the timeout with it. Years, months and weeks are rejected.
 */
export const CONTRACT_TIMEOUT_PATTERN = /^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?$/;

export function isValidContract(value: unknown): value is string {
  return typeof value === "string" && CONTRACT_PATTERN.test(value);
}

/** True for a positive duration in the {@link CONTRACT_TIMEOUT_PATTERN} subset. */
export function isValidContractTimeout(value: unknown): value is string {
  if (typeof value !== "string" || value.endsWith("T")) return false;
  const match = CONTRACT_TIMEOUT_PATTERN.exec(value);
  if (!match) return false;
  const parts = match.slice(1).filter((part) => part !== undefined);
  return parts.length > 0 && parts.some((part) => Number(part) > 0);
}

/**
 * The official strict-semver pattern from semver.org, inlined because this module is deliberately
 * dependency-free. Applies to the `compatibility` bounds only — the plugin's own `version` stays on
 * the looser {@link PLUGIN_VERSION_PATTERN} charset rule.
 */
export const SEMVER_PATTERN =
  /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-((?:0|[1-9]\d*|\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\.(?:0|[1-9]\d*|\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?(?:\+([0-9a-zA-Z-]+(?:\.[0-9a-zA-Z-]+)*))?$/;

/**
 * The `..` check is redundant against the anchored patterns for the dangerous cases (`.` and `..`
 * are already rejected because both ends must be alphanumeric), but it is kept so the rule reads as
 * "never `..`, anywhere" without the reader having to re-derive it from the regex.
 */
export function isValidPluginId(value: unknown): value is string {
  return (
    typeof value === "string" &&
    value.length <= MAX_PLUGIN_IDENTIFIER_LENGTH &&
    !value.includes("..") &&
    PLUGIN_ID_PATTERN.test(value)
  );
}

export function isValidPluginVersion(value: unknown): value is string {
  return (
    typeof value === "string" &&
    value.length <= MAX_PLUGIN_IDENTIFIER_LENGTH &&
    !value.includes("..") &&
    PLUGIN_VERSION_PATTERN.test(value)
  );
}

/**
 * The identifier rules in prose, as a sentence that reads on from whatever names the offending
 * field. They are constants rather than inline strings because a third caller states them outside
 * a manifest context: `valtimo-plugin-init` rejects a bad `--plugin-id` before any manifest exists,
 * and an author who then fixes it must not be told a *different* rule by the pack tool.
 */
export const PLUGIN_ID_RULE = `must be 1-${MAX_PLUGIN_IDENTIFIER_LENGTH} characters of lowercase letters, digits, '.', '-' or '_', starting and ending with a letter or digit (it is used as a directory and URL path segment)`;
export const PLUGIN_VERSION_RULE = `must be 1-${MAX_PLUGIN_IDENTIFIER_LENGTH} characters of letters, digits, '.', '-', '_' or '+', starting and ending with a letter or digit (it is used as a directory and URL path segment)`;

export function isValidPluginLogo(value: unknown): value is string {
  return (
    typeof value === "string" &&
    value.length <= MAX_PLUGIN_IDENTIFIER_LENGTH &&
    !value.includes("..") &&
    PLUGIN_LOGO_PATTERN.test(value)
  );
}

export function validatePluginManifest(manifest: unknown): string[] {
  const errors: string[] = [];

  if (typeof manifest !== "object" || manifest === null || Array.isArray(manifest)) {
    return ["manifest.json must be a JSON object"];
  }

  const m = manifest as Record<string, unknown>;

  if (!isValidPluginId(m.pluginId)) {
    errors.push(`manifest.json 'pluginId' ${PLUGIN_ID_RULE}`);
  }
  if (!isValidPluginVersion(m.version)) {
    errors.push(`manifest.json 'version' ${PLUGIN_VERSION_RULE}`);
  }
  // Optional — only the pack tool sets it. When present it names a file the host copies into the
  // stored package, so it may not name a path.
  if (m.logo !== undefined && !isValidPluginLogo(m.logo)) {
    errors.push(
      "manifest.json 'logo' must be a file name at the package root ending in .svg, .png, .jpg or .jpeg"
    );
  }
  // Written by the pack tool; optional so hand-rolled/older manifests stay valid.
  if (m.sdkVersion !== undefined && (typeof m.sdkVersion !== "string" || m.sdkVersion.trim() === "")) {
    errors.push("manifest.json 'sdkVersion' must be a non-empty string when present");
  }

  errors.push(...validateCompatibility(m.compatibility));

  const translations = m.translations;
  if (typeof translations !== "object" || translations === null || Array.isArray(translations)) {
    errors.push(
      "manifest.json must contain a 'translations' object with at least one locale; 'name' and 'description' are defined per locale, not at the top level"
    );
    return errors;
  }

  const locales = Object.keys(translations as Record<string, unknown>);
  if (locales.length === 0) {
    errors.push("manifest.json 'translations' must declare at least one locale");
    return errors;
  }

  for (const locale of locales) {
    const bucket = (translations as Record<string, unknown>)[locale];
    if (typeof bucket !== "object" || bucket === null || Array.isArray(bucket)) {
      errors.push(`manifest.json translations.${locale} must be an object`);
      continue;
    }
    const b = bucket as Record<string, unknown>;
    if (typeof b.name !== "string" || b.name.trim() === "") {
      errors.push(`manifest.json translations.${locale} must contain a non-empty 'name'`);
    }
    if (typeof b.description !== "string" || b.description.trim() === "") {
      errors.push(`manifest.json translations.${locale} must contain a non-empty 'description'`);
    }
  }

  const permissions = m.permissions;
  if (permissions !== undefined) {
    if (typeof permissions !== "object" || permissions === null || Array.isArray(permissions)) {
      errors.push("manifest.json 'permissions' must be an object when present");
    } else {
      const p = permissions as Record<string, unknown>;
      const capabilities = p.capabilities;
      if (capabilities !== undefined) {
        if (!Array.isArray(capabilities)) {
          errors.push("manifest.json 'permissions.capabilities' must be an array when present");
        } else {
          for (let i = 0; i < capabilities.length; i++) {
            const cap = capabilities[i];
            if (typeof cap !== "string" || !(HOST_CAPABILITIES as readonly string[]).includes(cap)) {
              errors.push(
                `manifest.json permissions.capabilities[${i}] must be one of: ${HOST_CAPABILITIES.join(", ")}`
              );
            }
          }
        }
      }
      // An absent list grants nothing, so it fails the pairing rules like an empty one. A non-array
      // is already reported above and skips them.
      const declaredCapabilities = capabilities === undefined ? [] : capabilities;
      const endpoints = p.endpoints;
      if (endpoints !== undefined) {
        if (!Array.isArray(endpoints)) {
          errors.push("manifest.json 'permissions.endpoints' must be an array when present");
        }
        if (Array.isArray(declaredCapabilities) && !declaredCapabilities.includes("gzac_api")) {
          errors.push(
            "manifest.json declares 'permissions.endpoints' but does not include 'gzac_api' in 'permissions.capabilities' — endpoints require the gzac_api capability"
          );
        }
      }
      const egress = p.egress;
      if (egress !== undefined) {
        if (!Array.isArray(egress)) {
          errors.push("manifest.json 'permissions.egress' must be an array when present");
        } else {
          egress.forEach((entry, i) => {
            const reason = validateEgressEntry(entry);
            if (reason !== null) {
              errors.push(`manifest.json permissions.egress[${i}] ${reason}`);
            }
          });
          // Same shape as the endpoints→gzac_api rule: declaring destinations without the capability
          // that reaches them is always an authoring mistake.
          if (
            egress.length > 0 &&
            Array.isArray(declaredCapabilities) &&
            !declaredCapabilities.includes("http_request")
          ) {
            errors.push(
              "manifest.json declares 'permissions.egress' but does not include 'http_request' in 'permissions.capabilities' — egress targets require the http_request capability"
            );
          }
        }
      }
      if (p.contracts !== undefined) {
        errors.push(...validateDeclaredContracts(p.contracts));
      }
    }
  }

  if (m.provides !== undefined) {
    errors.push(...validateProvidedContracts(m.provides));
  }

  errors.push(...validateEgressTargetProperties(m.configurationSchema));
  errors.push(...validateExternalLinkProperties(m.configurationSchema));

  const actions = m.actions;
  if (actions !== undefined) {
    if (!Array.isArray(actions)) {
      errors.push("manifest.json 'actions' must be an array when present");
    } else {
      actions.forEach((action, index) => {
        if (typeof action !== "object" || action === null || Array.isArray(action)) {
          errors.push(`manifest.json actions[${index}] must be an object`);
          return;
        }
        const a = action as Record<string, unknown>;
        const outputs = a.outputs;
        if (outputs !== undefined) {
          if (!Array.isArray(outputs)) {
            errors.push(`manifest.json actions[${index}].outputs must be an array when present`);
          } else {
            const seen = new Set<string>();
            outputs.forEach((output, outputIndex) => {
              if (typeof output !== "string" || output.trim() === "") {
                errors.push(
                  `manifest.json actions[${index}].outputs[${outputIndex}] must be a non-empty string`
                );
                return;
              }
              if (seen.has(output)) {
                errors.push(
                  `manifest.json actions[${index}].outputs must contain unique keys; '${output}' is duplicated`
                );
              }
              seen.add(output);
            });
          }
        }
      });
    }
  }

  const frontendBundles = m.frontendBundles;
  if (frontendBundles !== undefined) {
    if (!Array.isArray(frontendBundles)) {
      errors.push("manifest.json 'frontendBundles' must be an array when present");
    } else {
      frontendBundles.forEach((bundle, index) => {
        if (typeof bundle !== "object" || bundle === null || Array.isArray(bundle)) {
          errors.push(`manifest.json frontendBundles[${index}] must be an object`);
          return;
        }
        const fb = bundle as Record<string, unknown>;
        if (typeof fb.type !== "string" || !(FRONTEND_BUNDLE_TYPES as readonly string[]).includes(fb.type)) {
          errors.push(
            `manifest.json frontendBundles[${index}].type must be one of: ${FRONTEND_BUNDLE_TYPES.join(", ")}`
          );
        }
        if (typeof fb.path !== "string" || fb.path.trim() === "") {
          errors.push(`manifest.json frontendBundles[${index}] must contain a non-empty 'path'`);
        }
      });
    }
  }

  return errors;
}

const CONTRACT_RULE = "must be a contract name of the form 'name@major', e.g. 'nl.ritense.openplan@1' (lowercase reverse-DNS segments, then '@' and the major version)";
const OPERATION_KEY_RULE = "must start with a lowercase letter and contain only lowercase letters, digits and '-'";

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

/** Each entry: `"name@major"` (any operation) or `{contract, operations}` (only those). */
function validateDeclaredContracts(contracts: unknown): string[] {
  if (!Array.isArray(contracts)) {
    return ["manifest.json 'permissions.contracts' must be an array when present"];
  }
  const errors: string[] = [];
  const seen = new Set<string>();
  contracts.forEach((entry, i) => {
    const at = `manifest.json permissions.contracts[${i}]`;
    let contract: unknown;
    if (typeof entry === "string") {
      contract = entry;
      if (!isValidContract(contract)) errors.push(`${at} ${CONTRACT_RULE}`);
    } else if (isPlainObject(entry)) {
      contract = entry.contract;
      if (!isValidContract(contract)) errors.push(`${at}.contract ${CONTRACT_RULE}`);
      errors.push(...validateDeclaredOperations(entry.operations, `${at}.operations`));
    } else {
      errors.push(`${at} must be a contract name of the form 'name@major' or an object with 'contract' and 'operations'`);
      return;
    }
    if (!isValidContract(contract)) return;
    if (seen.has(contract)) {
      errors.push(`manifest.json 'permissions.contracts' must contain unique contracts; '${contract}' is duplicated`);
    }
    seen.add(contract);
  });
  return errors;
}

function validateDeclaredOperations(operations: unknown, at: string): string[] {
  if (!Array.isArray(operations) || operations.length === 0) {
    return [`${at} must be a non-empty array of operation keys`];
  }
  const errors: string[] = [];
  const seen = new Set<string>();
  operations.forEach((key, j) => {
    if (typeof key !== "string" || !CONTRACT_OPERATION_KEY_PATTERN.test(key)) {
      errors.push(`${at}[${j}] ${OPERATION_KEY_RULE}`);
      return;
    }
    if (seen.has(key)) {
      errors.push(`${at} must contain unique keys; '${key}' is duplicated`);
    }
    seen.add(key);
  });
  return errors;
}

function validateProvidedContracts(provides: unknown): string[] {
  if (!Array.isArray(provides)) {
    return ["manifest.json 'provides' must be an array when present"];
  }
  const errors: string[] = [];
  const seenContracts = new Set<string>();
  provides.forEach((entry, i) => {
    const at = `manifest.json provides[${i}]`;
    if (typeof entry !== "object" || entry === null || Array.isArray(entry)) {
      errors.push(`${at} must be an object`);
      return;
    }
    const pc = entry as Record<string, unknown>;
    if (!isValidContract(pc.contract)) {
      errors.push(`${at}.contract ${CONTRACT_RULE}`);
    } else {
      if (seenContracts.has(pc.contract)) {
        errors.push(`manifest.json 'provides' must contain unique contracts; '${pc.contract}' is duplicated`);
      }
      seenContracts.add(pc.contract);
    }
    if (pc.title !== undefined && (typeof pc.title !== "string" || pc.title.trim() === "")) {
      errors.push(`${at}.title must be a non-empty string when present`);
    }
    if (!Array.isArray(pc.operations) || pc.operations.length === 0) {
      errors.push(`${at}.operations must be a non-empty array`);
      return;
    }
    const seenKeys = new Set<string>();
    pc.operations.forEach((operation, j) => {
      errors.push(...validateContractOperation(operation, `${at}.operations[${j}]`, seenKeys));
    });
  });
  return errors;
}

function validateContractOperation(operation: unknown, at: string, seenKeys: Set<string>): string[] {
  if (typeof operation !== "object" || operation === null || Array.isArray(operation)) {
    return [`${at} must be an object`];
  }
  const errors: string[] = [];
  const op = operation as Record<string, unknown>;
  if (typeof op.key !== "string" || !CONTRACT_OPERATION_KEY_PATTERN.test(op.key)) {
    errors.push(`${at}.key ${OPERATION_KEY_RULE}`);
  } else {
    if (seenKeys.has(op.key)) {
      errors.push(`${at}.key '${op.key}' is duplicated within its contract`);
    }
    seenKeys.add(op.key);
  }
  if (typeof op.title !== "string" || op.title.trim() === "") {
    errors.push(`${at}.title must be a non-empty string`);
  }
  if (op.description !== undefined && typeof op.description !== "string") {
    errors.push(`${at}.description must be a string when present`);
  }
  const modeValid =
    op.mode === undefined ||
    (typeof op.mode === "string" && (CONTRACT_OPERATION_MODES as readonly string[]).includes(op.mode));
  if (!modeValid) {
    errors.push(`${at}.mode must be one of: ${CONTRACT_OPERATION_MODES.join(", ")}`);
  }
  if (op.timeout !== undefined) {
    if (op.mode !== "job") {
      errors.push(`${at}.timeout is only allowed with mode 'job'`);
    } else if (!isValidContractTimeout(op.timeout)) {
      errors.push(
        `${at}.timeout must be a positive ISO-8601 duration in days, hours, minutes or seconds, e.g. 'PT2H' or 'P1D'`
      );
    }
  }
  if (op.outputs !== undefined) {
    if (!Array.isArray(op.outputs)) {
      errors.push(`${at}.outputs must be an array when present`);
    } else {
      const seen = new Set<string>();
      op.outputs.forEach((output, k) => {
        if (typeof output !== "string" || output.trim() === "") {
          errors.push(`${at}.outputs[${k}] must be a non-empty string`);
          return;
        }
        if (seen.has(output)) {
          errors.push(`${at}.outputs must contain unique keys; '${output}' is duplicated`);
        }
        seen.add(output);
      });
    }
  }
  // Shape only: GZAC compiles the schema at upload and acceptance and refuses an invalid one.
  for (const field of ["input", "output"] as const) {
    if (op[field] !== undefined && !isPlainObject(op[field])) {
      errors.push(`${at}.${field} must be a JSON Schema object when present`);
    }
  }
  return errors;
}

/**
 * Checks the optional `compatibility` range. Errors rather than warnings, because GZAC silently
 * drops a bound its semver parser rejects and then reports "compatible" — so `"13"` or `"v13.1.3"`
 * would read as a guard while enforcing nothing.
 */
function validateCompatibility(compatibility: unknown): string[] {
  if (compatibility === undefined) return [];
  if (typeof compatibility !== "object" || compatibility === null || Array.isArray(compatibility)) {
    return ["manifest.json 'compatibility' must be an object when present"];
  }

  const errors: string[] = [];
  const c = compatibility as Record<string, unknown>;
  const bounds: Record<string, string> = {};
  for (const field of ["minGzacVersion", "maxGzacVersion"] as const) {
    const value = c[field];
    if (value === undefined) continue;
    if (typeof value !== "string" || !SEMVER_PATTERN.test(value)) {
      errors.push(
        `manifest.json compatibility.${field} must be a semver version string such as '13.1.3' (no 'v' prefix, all three parts required)`
      );
      continue;
    }
    bounds[field] = value;
  }

  const min = bounds.minGzacVersion;
  const max = bounds.maxGzacVersion;
  // A prerelease on either side skips the comparison: reimplementing prerelease ordering buys
  // nothing when the mistake worth catching is an inverted stable range.
  if (min && max && !min.includes("-") && !max.includes("-") && compareCores(min, max) > 0) {
    errors.push(
      `manifest.json compatibility.minGzacVersion ('${min}') must not be greater than compatibility.maxGzacVersion ('${max}')`
    );
  }

  return errors;
}

/** Compares the numeric `major.minor.patch` core of two strict-semver strings. */
function compareCores(a: string, b: string): number {
  const core = (v: string): number[] => v.split(/[-+]/)[0].split(".").map(Number);
  const [aParts, bParts] = [core(a), core(b)];
  for (let i = 0; i < 3; i++) {
    if (aParts[i] !== bParts[i]) return aParts[i] - bParts[i];
  }
  return 0;
}

/**
 * Checks the `x-external-link` markers in `configurationSchema`. The keyword tells GZAC that the
 * admin-supplied value of that property is a page the plugin's frontend bundles may open in a new
 * tab (`sdk.openExternal`), matched on origin and path prefix. Like `x-egress-target` it only makes
 * sense on a URI-shaped string property: GZAC has to parse the value into a link, and anything else
 * would allow nothing while looking like it allows a page.
 */
function validateExternalLinkProperties(configurationSchema: unknown): string[] {
  const errors: string[] = [];
  for (const [name, property] of markedProperties(configurationSchema, "x-external-link")) {
    if (property.type !== "string") {
      errors.push(
        `manifest.json configurationSchema.properties.${name} is marked 'x-external-link' but is not a string property`
      );
    }
    if (property.format !== "uri") {
      errors.push(
        `manifest.json configurationSchema.properties.${name} is marked 'x-external-link' but does not declare "format": "uri"`
      );
    }
  }
  return errors;
}

/** The top-level `configurationSchema` properties carrying `keyword: true`, by name. */
function markedProperties(configurationSchema: unknown, keyword: string): Array<[string, Record<string, unknown>]> {
  if (typeof configurationSchema !== "object" || configurationSchema === null || Array.isArray(configurationSchema)) {
    return [];
  }
  const properties = (configurationSchema as Record<string, unknown>).properties;
  if (typeof properties !== "object" || properties === null || Array.isArray(properties)) {
    return [];
  }
  return Object.entries(properties as Record<string, unknown>)
    .filter((entry): entry is [string, Record<string, unknown>] => {
      const value = entry[1];
      return typeof value === "object" && value !== null && !Array.isArray(value) && (value as Record<string, unknown>)[keyword] === true;
    });
}

/**
 * Checks the `x-egress-target` markers in `configurationSchema`. The keyword tells GZAC that the
 * admin-supplied value of that property is an `http_request` destination, so GZAC derives an egress
 * grant from it at activation — the counterpart to `permissions.egress` for targets that differ per
 * environment. It only makes sense on a URI-shaped string property: GZAC has to parse the value into
 * an origin, and a property that never holds a URL would contribute nothing while looking like it
 * grants something.
 *
 * Only top-level properties are inspected, matching how GZAC walks the schema for `x-secret`.
 */
function validateEgressTargetProperties(configurationSchema: unknown): string[] {
  const errors: string[] = [];
  if (typeof configurationSchema !== "object" || configurationSchema === null || Array.isArray(configurationSchema)) {
    return errors;
  }
  const properties = (configurationSchema as Record<string, unknown>).properties;
  if (typeof properties !== "object" || properties === null || Array.isArray(properties)) {
    return errors;
  }

  for (const [name, value] of Object.entries(properties as Record<string, unknown>)) {
    if (typeof value !== "object" || value === null || Array.isArray(value)) continue;
    const property = value as Record<string, unknown>;
    if (property["x-egress-target"] !== true) continue;
    if (property.type !== "string") {
      errors.push(
        `manifest.json configurationSchema.properties.${name} is marked 'x-egress-target' but is not a string property`
      );
    }
    if (property.format !== "uri") {
      errors.push(
        `manifest.json configurationSchema.properties.${name} is marked 'x-egress-target' but does not declare "format": "uri"`
      );
    }
  }

  return errors;
}
