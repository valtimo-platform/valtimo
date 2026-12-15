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

import {
  ensureDocPrefix,
  isValidBuildingBlockTarget,
  matchesBuildingBlockField,
  withoutArrayIndices,
} from './doc-prefix.utils';

describe('doc-prefix utils', () => {
  describe('ensureDocPrefix', () => {
    it('normalizes paths to one doc:/ prefix', () => {
      expect(ensureDocPrefix('/a/0/b')).toBe('doc:/a/0/b');
      expect(ensureDocPrefix('a/0/b')).toBe('doc:/a/0/b');
      expect(ensureDocPrefix('doc:a')).toBe('doc:/a');
      expect(ensureDocPrefix('a.0.b')).toBe('doc:/a/0/b');
      expect(ensureDocPrefix('//a')).toBe('doc:/a');
      expect(ensureDocPrefix('.a')).toBe('doc:/a');
    });

    it('leaves other prefixes and empty values alone', () => {
      expect(ensureDocPrefix('pv:bsn')).toBe('pv:bsn');
      expect(ensureDocPrefix('case:assignee')).toBe('case:assignee');
      expect(ensureDocPrefix('')).toBe('');
    });

    it('is idempotent, so a persisted target equals its form value', () => {
      ['/a/0/b', '//a', '.a', 'doc://a', 'doc:', 'a.b', 'pv:x', ' doc:/a'].forEach(value => {
        const once = ensureDocPrefix(value);
        expect(ensureDocPrefix(once)).withContext(value).toBe(once);
      });
    });
  });

  describe('withoutArrayIndices', () => {
    it('drops whole numeric segments only', () => {
      expect(withoutArrayIndices('doc:/a/0/b')).toBe('doc:/a/b');
      expect(withoutArrayIndices('doc:/a/10/b/2')).toBe('doc:/a/b');
      expect(withoutArrayIndices('doc:/a0/b')).toBe('doc:/a0/b');
      expect(withoutArrayIndices('doc:/a/0b')).toBe('doc:/a/0b');
    });

    it('strips the append segment like an index', () => {
      expect(withoutArrayIndices('doc:/a/-/b')).toBe('doc:/a/b');
      expect(withoutArrayIndices('doc:/a/-')).toBe('doc:/a');
      expect(withoutArrayIndices('doc:/a-b/c-')).toBe('doc:/a-b/c-');
    });
  });

  describe('matchesBuildingBlockField', () => {
    it('matches exact and indexed paths of a listed field', () => {
      expect(matchesBuildingBlockField('doc:/a/b', 'doc:/a/b')).toBeTrue();
      expect(matchesBuildingBlockField('doc:/a/0/b', 'doc:/a/b')).toBeTrue();
      expect(matchesBuildingBlockField('doc:/a/0/c/1/b', 'doc:/a/c/b')).toBeTrue();
      expect(matchesBuildingBlockField('doc:/a/0', 'doc:/a')).toBeTrue();
    });

    it('does not match a different or partial path', () => {
      expect(matchesBuildingBlockField('doc:/a/0/c', 'doc:/a/b')).toBeFalse();
      expect(matchesBuildingBlockField('doc:/a/0/b/c', 'doc:/a/b')).toBeFalse();
      expect(matchesBuildingBlockField('doc:/a', 'doc:/a/b')).toBeFalse();
    });

    it('treats a numeric object key like an index (known limitation)', () => {
      expect(matchesBuildingBlockField('doc:/jaren/2024', 'doc:/jaren')).toBeTrue();
    });
  });

  describe('isValidBuildingBlockTarget', () => {
    it('accepts document paths, with or without prefix', () => {
      ['/a/0/b', 'doc:/a/0/b', 'a.0.b', 'doc:/aanvrager naam/0', '//a'].forEach(value =>
        expect(isValidBuildingBlockTarget(value)).withContext(value).toBeTrue()
      );
    });

    it('rejects other prefixes, empty paths, empty segments and surrounding spaces', () => {
      ['', 'doc:', 'doc:/', 'doc:/a/', 'doc:/a//b', 'pv:x', 'case:x', ' doc:/a', 'doc:/a '].forEach(
        value => expect(isValidBuildingBlockTarget(value)).withContext(value).toBeFalse()
      );
    });
  });
});
