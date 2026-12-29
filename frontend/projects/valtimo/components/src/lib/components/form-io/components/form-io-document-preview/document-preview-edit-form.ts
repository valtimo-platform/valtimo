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

export const documentPreviewEditForm = () => ({
  components: [
    {
      key: 'type',
      type: 'hidden',
    },
    {
      key: 'label',
      type: 'textfield',
      input: true,
      label: 'Label',
    },
    {
      key: 'hideLabel',
      type: 'checkbox',
      input: true,
      label: 'Hide Label',
    },
    {
      key: 'key',
      type: 'textfield',
      input: true,
      label: 'Property Name',
      tooltip: 'Unique key of this component in the form. Its value is never stored.',
      validate: {
        required: true,
      },
    },
    {
      key: 'properties.sourceKey',
      type: 'textfield',
      input: true,
      label: 'Source key',
      placeholder: 'pv:decisionUrl or doc:path.to.file',
      tooltip:
        'Where the document comes from. pv:name reads a process variable with a download URL, ' +
        'such as the downloadUrl of the Documenten API plugin. doc:path.to.file reads an ' +
        'upload field of the case.',
      validate: {
        required: true,
        pattern: '^(pv|doc):.+$',
        customMessage: 'Start the source key with pv: or doc:',
      },
    },
    {
      key: 'customOptions.sourceKey',
      type: 'hidden',
      calculateValue: 'value = (data.properties && data.properties.sourceKey) || ""',
    },
    {
      key: 'customOptions.loadMode',
      type: 'select',
      input: true,
      label: 'Display',
      dataSrc: 'values',
      defaultValue: 'auto',
      data: {
        values: [
          {label: 'Show immediately', value: 'auto'},
          {label: 'After clicking a button', value: 'button'},
        ],
      },
    },
    {
      key: 'customOptions.buttonLabel',
      type: 'textfield',
      input: true,
      label: 'Button text',
      placeholder: 'Show document',
      conditional: {
        json: {'===': [{var: 'data.customOptions.loadMode'}, 'button']},
      },
    },
    {
      key: 'customOptions.height',
      type: 'number',
      input: true,
      label: 'Height (px)',
      defaultValue: 680,
      validate: {
        min: 200,
      },
    },
  ],
});
