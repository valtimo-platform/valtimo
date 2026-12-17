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
      label: 'Label verbergen',
    },
    {
      key: 'key',
      type: 'textfield',
      input: true,
      label: 'Sleutel',
      tooltip:
        'Unieke sleutel van dit component in het formulier. De waarde wordt nooit opgeslagen.',
      validate: {
        required: true,
      },
    },
    {
      key: 'properties.sourceKey',
      type: 'textfield',
      input: true,
      label: 'Bron',
      placeholder: 'pv:beschikkingUrl of doc:pad.naar.bestand',
      tooltip:
        'Waar het document vandaan komt. pv:naam leest een procesvariabele met een download-URL, ' +
        'zoals de downloadUrl van de Documenten API-plugin. doc:pad.naar.bestand leest een ' +
        'uploadveld uit het dossier.',
      validate: {
        required: true,
        pattern: '^(pv|doc):.+$',
        customMessage: 'Begin de bron met pv: of doc:',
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
      label: 'Weergave',
      dataSrc: 'values',
      defaultValue: 'auto',
      data: {
        values: [
          {label: 'Direct tonen', value: 'auto'},
          {label: 'Na klik op knop', value: 'button'},
        ],
      },
    },
    {
      key: 'customOptions.buttonLabel',
      type: 'textfield',
      input: true,
      label: 'Tekst van de knop',
      placeholder: 'Geef document weer',
      conditional: {
        json: {'===': [{var: 'data.customOptions.loadMode'}, 'button']},
      },
    },
    {
      key: 'customOptions.height',
      type: 'number',
      input: true,
      label: 'Hoogte (px)',
      defaultValue: 680,
      validate: {
        min: 200,
      },
    },
  ],
});
