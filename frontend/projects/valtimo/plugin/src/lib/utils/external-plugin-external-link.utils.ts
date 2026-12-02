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

const HTTP_PROTOCOLS: ReadonlySet<string> = new Set(['http:', 'https:']);

/**
 * Canonical `scheme://host[:port]/path` of an `x-external-link` value — the page a plugin's screens
 * may open in a new tab — or null when GZAC would refuse it: not http(s), no host, or carrying
 * credentials. Query, fragment and a trailing slash never take part in the match and are dropped.
 * Mirrors `PluginExternalLinks.normalize` server-side.
 */
function normalizeExternalPluginExternalLink(value: string): string | null {
  const trimmed = value.trim();
  if (trimmed === '') return null;

  let url: URL;
  try {
    url = new URL(trimmed);
  } catch {
    return null;
  }

  if (!HTTP_PROTOCOLS.has(url.protocol) || url.hostname === '' || url.username || url.password) {
    return null;
  }
  const path = url.pathname.replace(/\/+$/, '');
  return `${url.origin}${path || '/'}`;
}

/**
 * Whether `candidate` lies within one of the configuration's external links: an absolute http(s)
 * URL without credentials, on the same origin as a link, with the link's path or a path below it.
 * The candidate's query string and fragment are free, so a link `https://forms.example.nl/aanvragen`
 * allows `https://forms.example.nl/aanvragen/aanvraag/?ref=1` but not `https://forms.example.nl/other`.
 * An empty list allows nothing.
 */
function isExternalPluginExternalLinkAllowed(
  candidate: string,
  externalLinks: ReadonlyArray<string>
): boolean {
  let url: URL;
  try {
    url = new URL(candidate);
  } catch {
    return false;
  }
  if (!HTTP_PROTOCOLS.has(url.protocol) || url.username || url.password) return false;

  return externalLinks.some(link => {
    let target: URL;
    try {
      target = new URL(link);
    } catch {
      return false;
    }
    if (target.origin !== url.origin) return false;
    const base = target.pathname.replace(/\/+$/, '');
    return url.pathname === base || url.pathname.startsWith(`${base}/`);
  });
}

/**
 * Preview of the pages GZAC will let a configuration's screens open, derived from its own values:
 * the properties the plugin marked `x-external-link: true` in its `configurationSchema`. Display
 * only — GZAC recomputes the list server-side (`PluginExternalLinks`) and hands it to the iframe
 * host with the user token; this exists so the permissions step can show the admin what the value
 * they just entered allows. Only top-level properties are inspected, like the server-side walkers.
 */
function deriveExternalPluginExternalLinks(
  configurationSchema: unknown,
  properties: Record<string, unknown> | null | undefined
): Array<string> {
  const links = new Set<string>();
  for (const field of externalLinkFieldNames(configurationSchema)) {
    const value = properties?.[field];
    if (typeof value !== 'string') continue;
    const link = normalizeExternalPluginExternalLink(value);
    if (link !== null) links.add(link);
  }
  return [...links];
}

function externalLinkFieldNames(configurationSchema: unknown): Array<string> {
  if (typeof configurationSchema !== 'object' || configurationSchema === null) return [];
  const schemaProperties = (configurationSchema as Record<string, unknown>)['properties'];
  if (typeof schemaProperties !== 'object' || schemaProperties === null) return [];
  return Object.entries(schemaProperties as Record<string, unknown>)
    .filter(
      ([, fieldSchema]) =>
        typeof fieldSchema === 'object' &&
        fieldSchema !== null &&
        (fieldSchema as Record<string, unknown>)['x-external-link'] === true
    )
    .map(([field]) => field);
}

export {
  normalizeExternalPluginExternalLink,
  isExternalPluginExternalLinkAllowed,
  deriveExternalPluginExternalLinks,
};
