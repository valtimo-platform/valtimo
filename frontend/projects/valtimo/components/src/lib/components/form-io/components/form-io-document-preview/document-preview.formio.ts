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

import {Injector} from '@angular/core';
import {FormioCustomComponentInfo, registerCustomFormioComponent} from '../../../../modules';
import {documentPreviewEditForm} from './document-preview-edit-form';
import {FormIoDocumentPreviewComponent} from './document-preview.component';

const COMPONENT_OPTIONS: FormioCustomComponentInfo = {
  type: 'valtimo-document-preview',
  selector: 'valtimo-document-preview',
  title: 'Document preview',
  group: 'advanced',
  icon: 'file-pdf-o',
  editForm: documentPreviewEditForm,
  // The value is either a download URL or the files of an upload field. An array empty value tells
  // Form.io's "multiple" validation that an array is allowed, while a single URL stays valid too.
  emptyValue: [],
  schema: {
    label: 'Document preview',
    key: 'documentPreview',
    hideLabel: false,
    tableView: false,
    customOptions: {
      loadMode: 'auto',
      height: 680,
    },
  },
};

export function registerFormioDocumentPreviewComponent(injector: Injector): void {
  if (!customElements.get(COMPONENT_OPTIONS.selector)) {
    registerCustomFormioComponent(COMPONENT_OPTIONS, FormIoDocumentPreviewComponent, injector);
  }
}
