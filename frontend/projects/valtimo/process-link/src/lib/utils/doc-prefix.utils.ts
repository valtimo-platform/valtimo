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

const DOC_PREFIX = 'doc:/';

export function ensureDocPrefix(value: string): string {
  if (!value) return value;
  const colonIndex = value.indexOf(':');
  if (colonIndex > -1 && !value.startsWith('doc:')) return value;
  let path = value;
  if (path.startsWith('doc:/')) path = path.substring(5);
  else if (path.startsWith('doc:')) path = path.substring(4);
  return `${DOC_PREFIX}${path.replace(/\./g, '/').replace(/^\/+/, '')}`;
}

/** Drops array segments: numeric indexes and `-` (append). */
export function withoutArrayIndices(path: string): string {
  return path.replace(/\/(\d+|-)(?=\/|$)/g, '');
}

/** Fields list array item paths without index, e.g. `/list/field` for `/list/0/field`. */
export function matchesBuildingBlockField(path: string, fieldName: string): boolean {
  return path === fieldName || withoutArrayIndices(path) === fieldName;
}

/** A document path: no other prefix, no surrounding spaces, no empty segments. */
export function isValidBuildingBlockTarget(value: string): boolean {
  if (value !== value.trim()) return false;
  const path = ensureDocPrefix(value);
  return (
    path.startsWith(DOC_PREFIX) &&
    path
      .substring(DOC_PREFIX.length)
      .split('/')
      .every(segment => segment.length > 0)
  );
}
