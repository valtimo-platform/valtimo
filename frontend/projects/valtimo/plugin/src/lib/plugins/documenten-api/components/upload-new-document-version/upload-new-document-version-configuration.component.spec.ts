/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

import {Subject} from 'rxjs';
import {UploadNewDocumentVersionConfig} from '../../models';
import {UploadNewDocumentVersionConfigurationComponent} from './upload-new-document-version-configuration.component';

describe('UploadNewDocumentVersionConfigurationComponent', () => {
  let component: UploadNewDocumentVersionConfigurationComponent;
  let save$: Subject<void>;
  let emitted: UploadNewDocumentVersionConfig[];
  let validity: boolean[];

  beforeEach(() => {
    save$ = new Subject<void>();
    emitted = [];
    validity = [];
    component = new UploadNewDocumentVersionConfigurationComponent();
    component.save$ = save$;
    component.configuration.subscribe(config => emitted.push(config));
    component.valid.subscribe(valid => validity.push(valid));
    component.ngOnInit();
  });

  afterEach(() => component.ngOnDestroy());

  it('is valid without any input', () => {
    expect(validity).toEqual([true]);
  });

  it('saves resourceId as the default process variable', () => {
    save$.next();

    expect(emitted).toEqual([{localDocumentLocation: 'resourceId'}]);
  });

  it('saves resourceId when the field is cleared', () => {
    component.formValueChange({localDocumentLocation: ''});
    save$.next();

    expect(emitted).toEqual([{localDocumentLocation: 'resourceId'}]);
  });

  it('saves the entered process variable', () => {
    component.formValueChange({localDocumentLocation: 'newVersionResourceId'});
    save$.next();

    expect(emitted).toEqual([{localDocumentLocation: 'newVersionResourceId'}]);
  });

  it('stops saving after it is destroyed', () => {
    component.ngOnDestroy();
    save$.next();

    expect(emitted).toEqual([]);
  });
});
