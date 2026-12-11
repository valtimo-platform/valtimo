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
  deriveExternalPluginExternalLinks,
  isExternalPluginExternalLinkAllowed,
  normalizeExternalPluginExternalLink,
} from './external-plugin-external-link.utils';

describe('external plugin external links', () => {
  describe('normalizeExternalPluginExternalLink', () => {
    it('keeps origin and path and drops what never takes part in the match', () => {
      expect(
        normalizeExternalPluginExternalLink(' https://Forms.Example.nl:443/aanvragen/?taal=nl#top ')
      ).toBe('https://forms.example.nl/aanvragen');
      expect(normalizeExternalPluginExternalLink('http://localhost:7505')).toBe(
        'http://localhost:7505/'
      );
      expect(normalizeExternalPluginExternalLink('http://localhost:7505/')).toBe(
        'http://localhost:7505/'
      );
      expect(normalizeExternalPluginExternalLink('http://legacy.internal:80/forms//')).toBe(
        'http://legacy.internal/forms'
      );
    });

    it('refuses anything that is not an absolute http(s) URL without credentials', () => {
      for (const value of [
        '',
        '   ',
        'forms.example.nl',
        'ftp://forms.example.nl/x',
        'javascript:alert(1)',
        'https://user:pass@forms.example.nl/aanvragen',
        '/aanvragen/aanvraag',
        'mailto:a@b.nl',
      ]) {
        expect(normalizeExternalPluginExternalLink(value)).withContext(value).toBeNull();
      }
    });
  });

  describe('isExternalPluginExternalLinkAllowed', () => {
    const links = ['https://forms.example.nl/aanvragen', 'http://localhost:7505/'];

    it('allows the link itself and pages below it, whatever their query and fragment', () => {
      for (const url of [
        'https://forms.example.nl/aanvragen',
        'https://forms.example.nl/aanvragen/',
        'https://forms.example.nl/aanvragen/aanvraag/?initial_data_reference=abc#stap-1',
        'https://FORMS.example.nl:443/aanvragen/aanvraag',
        'http://localhost:7505/instrument-aanvraag/?ref=1',
        'http://localhost:7505',
      ]) {
        expect(isExternalPluginExternalLinkAllowed(url, links)).withContext(url).toBeTrue();
      }
    });

    it('refuses other origins, sibling paths and anything that is not a plain http(s) URL', () => {
      for (const url of [
        'https://forms.example.nl/other',
        'https://forms.example.nl/aanvragenx',
        'https://forms.example.nl/',
        'http://forms.example.nl/aanvragen',
        'https://forms.example.nl:8443/aanvragen',
        'https://evil.example/aanvragen',
        'http://localhost:7506/instrument-aanvraag/',
        'https://user:pass@forms.example.nl/aanvragen',
        'javascript:alert(1)',
        'ftp://forms.example.nl/aanvragen',
        '/aanvragen/aanvraag',
        'not a url',
      ]) {
        expect(isExternalPluginExternalLinkAllowed(url, links)).withContext(url).toBeFalse();
      }
    });

    it('allows nothing without links, and skips a link that is itself not a URL', () => {
      expect(
        isExternalPluginExternalLinkAllowed('https://forms.example.nl/aanvragen', [])
      ).toBeFalse();
      expect(
        isExternalPluginExternalLinkAllowed('https://forms.example.nl/aanvragen', ['garbage'])
      ).toBeFalse();
    });
  });

  describe('deriveExternalPluginExternalLinks', () => {
    const schema = {
      type: 'object',
      properties: {
        formsUrl: {type: 'string', format: 'uri', 'x-external-link': true},
        apiUrl: {type: 'string', format: 'uri', 'x-egress-target': true},
        apiKey: {type: 'string', 'x-secret': true},
      },
    };

    it('derives the links of the marked properties only, in canonical form', () => {
      expect(
        deriveExternalPluginExternalLinks(schema, {
          formsUrl: 'https://forms.example.nl/aanvragen/',
          apiUrl: 'https://api.example.nl',
          apiKey: 's3cr3t',
        })
      ).toEqual(['https://forms.example.nl/aanvragen']);
    });

    it('leaves out an absent, blank or unusable value and tolerates a schema without properties', () => {
      expect(deriveExternalPluginExternalLinks(schema, {apiKey: 'x'})).toEqual([]);
      expect(deriveExternalPluginExternalLinks(schema, {formsUrl: '  '})).toEqual([]);
      expect(deriveExternalPluginExternalLinks(schema, {formsUrl: 'forms.example.nl'})).toEqual([]);
      expect(
        deriveExternalPluginExternalLinks({type: 'object'}, {formsUrl: 'https://x.nl'})
      ).toEqual([]);
      expect(deriveExternalPluginExternalLinks(null, null)).toEqual([]);
    });
  });
});
