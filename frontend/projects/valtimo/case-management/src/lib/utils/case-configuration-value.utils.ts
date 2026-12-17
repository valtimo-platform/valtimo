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

import {AbstractControl, ValidationErrors, ValidatorFn} from '@angular/forms';
import {CaseConfigurationItem, CaseConfigurationValueType} from '../models';

type CaseConfigurationValueSource = 'environment' | 'default';

interface CaseConfigurationValueInUse {
  value: string | null;
  source: CaseConfigurationValueSource | null;
}

const CASE_CONFIGURATION_VALUE_TYPES: CaseConfigurationValueType[] = [
  'text',
  'number',
  'boolean',
  'json',
];

// Same rules as the backend: a number, boolean or JSON value must be valid JSON of that kind
const isValidCaseConfigurationValue = (
  type: CaseConfigurationValueType,
  value: string | null | undefined
): boolean => {
  if (type === 'text' || value == null || value.trim() === '') return true;

  try {
    const parsed = JSON.parse(value);
    if (type === 'number') return typeof parsed === 'number' && Number.isFinite(parsed);
    if (type === 'boolean') return typeof parsed === 'boolean';
    return true;
  } catch {
    return false;
  }
};

const caseConfigurationValueValidator =
  (type: CaseConfigurationValueType): ValidatorFn =>
  (control: AbstractControl): ValidationErrors | null =>
    isValidCaseConfigurationValue(type, control.value) ? null : {caseConfigurationValue: true};

// Blank means "no value"
const toCaseConfigurationRequestValue = (
  type: CaseConfigurationValueType,
  value: string | null | undefined
): string | null => {
  if (value == null || value.trim() === '') return null;
  return type === 'text' ? value : value.trim();
};

const formatCaseConfigurationValue = (
  type: CaseConfigurationValueType,
  value: string | null
): string | null => {
  if (type !== 'json' || value == null) return value;

  try {
    return JSON.stringify(JSON.parse(value));
  } catch {
    return value;
  }
};

// Same rule as the config: resolver: the environment value wins over the default
const getCaseConfigurationValueInUse = (
  item: CaseConfigurationItem
): CaseConfigurationValueInUse => {
  if (item.environmentValue != null) {
    return {
      value: formatCaseConfigurationValue(item.type, item.environmentValue),
      source: 'environment',
    };
  }
  if (item.defaultValue != null) {
    return {value: formatCaseConfigurationValue(item.type, item.defaultValue), source: 'default'};
  }
  return {value: null, source: null};
};

export {
  CASE_CONFIGURATION_VALUE_TYPES,
  CaseConfigurationValueInUse,
  CaseConfigurationValueSource,
  getCaseConfigurationValueInUse,
  caseConfigurationValueValidator,
  formatCaseConfigurationValue,
  isValidCaseConfigurationValue,
  toCaseConfigurationRequestValue,
};
