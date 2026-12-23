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

import {Components, Formio} from '@formio/js';
import {createCustomFormioComponent} from './create-custom-component';
import {FormioCustomComponentInfo} from './elements.common';

const TYPE = 'testprefill';
const SELECTOR = 'test-prefill-element';
const DEFAULT_VALUE = 'NL91ABNA0417164300';
const FORM_OPTIONS = {sanitizeConfig: {addTags: [SELECTOR]}};

// Stand-in for the Angular element; only needs a value property.
class TestPrefillElement extends HTMLElement {
  public value: any = null;
}

describe('createCustomFormioComponent', () => {
  let container: HTMLElement;
  let form: any;

  beforeAll(() => {
    if (!customElements.get(SELECTOR)) {
      customElements.define(SELECTOR, TestPrefillElement);
    }
    Components.setComponent(
      TYPE,
      createCustomFormioComponent({
        type: TYPE,
        selector: SELECTOR,
        title: 'Test prefill',
        group: 'basic',
        icon: 'text',
        schema: {},
      } as FormioCustomComponentInfo)
    );
  });

  beforeEach(() => {
    container = document.createElement('div');
    document.body.appendChild(container);
  });

  afterEach(() => {
    form?.destroy();
    container.remove();
  });

  const customField = (key: string, extra: object = {}) => ({
    type: TYPE,
    key,
    label: key,
    input: true,
    validate: {required: true},
    customDefaultValue: `value = '${DEFAULT_VALUE}';`,
    ...extra,
  });

  it('should store the default in the form data when shown by a conditional', async () => {
    form = await Formio.createForm(
      container,
      {
        components: [
          {type: 'textfield', key: 'toonVelden', label: 'toonVelden', input: true},
          customField('iban', {conditional: {show: true, when: 'toonVelden', eq: 'JA'}}),
        ],
      },
      FORM_OPTIONS
    );
    const iban = form.getComponent('iban');
    expect(iban.visible).toBeFalse();

    // User edit, not form.setPristine(false): Form.io 5 only adds defaults to pristine fields
    form.getComponent('toonVelden').setValue('JA', {modified: true});
    form.checkConditions(form.data);

    expect(iban.visible).toBeTrue();
    expect(form.data.iban).toBe(DEFAULT_VALUE);
    expect(iban._customAngularElement.value).toBe(DEFAULT_VALUE);
    expect(iban.checkValidity(form.data, true)).toBeTrue();
  });

  it('should keep the default in the form data after a hidden parent object field resets its path', async () => {
    form = await Formio.createForm(
      container,
      {
        components: [
          {type: 'hidden', key: 'beoordeling', label: 'beoordeling', defaultValue: {}, input: true},
          customField('beoordeling.iban'),
        ],
      },
      FORM_OPTIONS
    );

    await form.setSubmission({});

    const iban = form.components.find((component: any) => component.key === 'beoordeling.iban');
    expect(form.data.beoordeling.iban).toBe(DEFAULT_VALUE);
    expect(iban._customAngularElement.value).toBe(DEFAULT_VALUE);
    expect(iban.checkValidity(form.data, true)).toBeTrue();
  });

  it('should push the stored value to the custom element', async () => {
    form = await Formio.createForm(container, {components: [customField('iban')]}, FORM_OPTIONS);

    const iban = form.getComponent('iban');
    iban.setValue('NL20INGB0001234567');

    expect(form.data.iban).toBe('NL20INGB0001234567');
    expect(iban._customAngularElement.value).toBe('NL20INGB0001234567');
  });

  it('should clear the form data and the custom element on a null value', async () => {
    form = await Formio.createForm(container, {components: [customField('iban')]}, FORM_OPTIONS);
    const iban = form.getComponent('iban');
    expect(form.data.iban).toBe(DEFAULT_VALUE);

    const changed = iban.setValue(null);

    // Form.io unsets the key on null
    expect(changed).toBeTrue();
    expect(form.data.iban).toBeUndefined();
    expect(iban.dataValue).toBeNull();
    expect(iban._customAngularElement.value).toBeNull();
  });

  it('should not pass resetValue on to the change event on a null value', async () => {
    form = await Formio.createForm(container, {components: [customField('iban')]}, FORM_OPTIONS);
    const iban = form.getComponent('iban');
    const triggerChange = spyOn(iban, 'triggerChange').and.callThrough();

    iban.setValue(null);

    expect(triggerChange).toHaveBeenCalledTimes(1);
    expect((triggerChange.calls.mostRecent().args[0] as any)?.resetValue).toBeUndefined();
  });

  it('should keep a value the element filled in itself when a submission resets it', async () => {
    const profile = {username: 'admin', email: 'admin@example.com'};
    form = await Formio.createForm(
      container,
      {components: [{type: TYPE, key: 'currentUser', label: 'currentUser', input: true}]},
      FORM_OPTIONS
    );
    const currentUser = form.getComponent('currentUser');
    currentUser._customAngularElement.value = profile;
    currentUser.updateValue(null, {modified: true});

    await form.setSubmission({});

    expect(form.data.currentUser).toEqual(profile);
    expect(currentUser._customAngularElement.value).toEqual(profile);
  });
});
