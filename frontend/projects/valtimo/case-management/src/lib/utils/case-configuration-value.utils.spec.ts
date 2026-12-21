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

import {FormControl} from '@angular/forms';
import {
  caseConfigurationValueValidator,
  formatCaseConfigurationValue,
  getCaseConfigurationValueInUse,
  isValidCaseConfigurationValue,
  toCaseConfigurationRequestValue,
} from './case-configuration-value.utils';

describe('case configuration value utils', () => {
  it('should accept any text', () => {
    ['', 'abc', '[', 'true'].forEach(value =>
      expect(isValidCaseConfigurationValue('text', value)).toBeTrue()
    );
  });

  it('should accept a blank value for every type', () => {
    (['number', 'boolean', 'json'] as const).forEach(type => {
      expect(isValidCaseConfigurationValue(type, '')).toBeTrue();
      expect(isValidCaseConfigurationValue(type, null)).toBeTrue();
    });
  });

  it('should only accept a JSON number as number', () => {
    ['3', '-2.5', '1e3'].forEach(value =>
      expect(isValidCaseConfigurationValue('number', value)).toBeTrue()
    );
    ['abc', '1,5', '007', '"3"', 'true', '1e400'].forEach(value =>
      expect(isValidCaseConfigurationValue('number', value)).toBeFalse()
    );
  });

  it('should only accept true or false as boolean', () => {
    expect(isValidCaseConfigurationValue('boolean', 'true')).toBeTrue();
    expect(isValidCaseConfigurationValue('boolean', 'false')).toBeTrue();
    ['ja', 'TRUE', '1', '"true"'].forEach(value =>
      expect(isValidCaseConfigurationValue('boolean', value)).toBeFalse()
    );
  });

  it('should accept valid JSON and refuse invalid JSON', () => {
    expect(isValidCaseConfigurationValue('json', '[{"na": "x", "wachten": true}]')).toBeTrue();
    expect(isValidCaseConfigurationValue('json', '[{"na": }]')).toBeFalse();
  });

  it('should mark a control invalid when its value does not match the type', () => {
    const control = new FormControl('drie', caseConfigurationValueValidator('number'));

    expect(control.hasError('caseConfigurationValue')).toBeTrue();
    control.setValue('3');
    expect(control.valid).toBeTrue();
  });

  it('should send no value for a blank value and keep text as is', () => {
    expect(toCaseConfigurationRequestValue('number', ' ')).toBeNull();
    expect(toCaseConfigurationRequestValue('text', '')).toBeNull();
    expect(toCaseConfigurationRequestValue('json', ' [] ')).toBe('[]');
    expect(toCaseConfigurationRequestValue('text', ' a ')).toBe(' a ');
  });

  it('should use the environment value before the default value', () => {
    const item = {key: 'a', type: 'text' as const, defaultValue: 'smtp', environmentValue: 'api'};

    expect(getCaseConfigurationValueInUse(item)).toEqual({value: 'api', source: 'environment'});
    expect(getCaseConfigurationValueInUse({...item, environmentValue: null})).toEqual({
      value: 'smtp',
      source: 'default',
    });
    expect(
      getCaseConfigurationValueInUse({...item, defaultValue: null, environmentValue: null})
    ).toEqual({value: null, source: null});
  });

  it('should keep an empty default value as a value in use', () => {
    const item = {key: 'a', type: 'text' as const, defaultValue: '', environmentValue: null};

    expect(getCaseConfigurationValueInUse(item)).toEqual({value: '', source: 'default'});
  });

  it('should show JSON on one line', () => {
    expect(formatCaseConfigurationValue('json', '[\n  {"a": 1}\n]')).toBe('[{"a":1}]');
    expect(formatCaseConfigurationValue('text', 'a  b')).toBe('a  b');
  });
});
