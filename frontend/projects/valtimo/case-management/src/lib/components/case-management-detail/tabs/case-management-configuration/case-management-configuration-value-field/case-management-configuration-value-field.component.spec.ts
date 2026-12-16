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

import {SimpleChange} from '@angular/core';
import {FormControl} from '@angular/forms';
import {of} from 'rxjs';
import {CaseManagementConfigurationValueFieldComponent} from './case-management-configuration-value-field.component';

describe('CaseManagementConfigurationValueFieldComponent', () => {
  let component: CaseManagementConfigurationValueFieldComponent;
  let control: FormControl<string | null>;

  const showJson = (value: string): void => {
    control = new FormControl<string | null>(value);
    component.control = control;
    component.type = 'json';
    component.ngOnChanges({
      control: new SimpleChange(null, control, true),
      type: new SimpleChange(null, 'json', true),
    });
  };

  beforeEach(() => {
    component = new CaseManagementConfigurationValueFieldComponent({
      stream: () => of('No value'),
    } as any);
  });

  afterEach(() => component.ngOnDestroy());

  it('loads the control value into the editor', () => {
    showJson('[1]');

    expect(component.$editorModel().value).toBe('[1]');
    expect(component.$editorModel().language).toBe('json');
  });

  it('does not count formatting by the editor as an edit', () => {
    showJson('[{"a":1}]');

    component.onEditorValueChange('[\n  {\n    "a": 1\n  }\n]');

    expect(control.value).toBe('[\n  {\n    "a": 1\n  }\n]');
    expect(control.dirty).toBeFalse();
  });

  it('marks a real edit as dirty without resetting the editor', () => {
    showJson('[1]');
    const model = component.$editorModel();

    component.onEditorValueChange('[1, 2]');

    expect(control.value).toBe('[1, 2]');
    expect(control.dirty).toBeTrue();
    expect(component.$editorModel()).toBe(model);
  });

  it('loads a value set from outside into the editor', () => {
    showJson('[1]');

    control.setValue('{"b": true}');

    expect(component.$editorModel().value).toBe('{"b": true}');
  });

  it('marks invalid JSON typed in the editor as an edit', () => {
    showJson('[1]');

    component.onEditorValueChange('[1,');

    expect(control.dirty).toBeTrue();
  });
});
