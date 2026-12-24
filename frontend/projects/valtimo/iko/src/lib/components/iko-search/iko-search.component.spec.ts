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

import {TestBed} from '@angular/core/testing';
import {ActivatedRoute, Router} from '@angular/router';
import {TranslateModule} from '@ngx-translate/core';
import {PageTitleService} from '@valtimo/components';
import {IconService} from 'carbon-components-angular';
import {of} from 'rxjs';
import {IkoSearchParams} from '../../models';
import {IkoApiService} from '../../services';
import {IkoSearchComponent} from './iko-search.component';

describe('IkoSearchComponent', () => {
  const requiredNumberField = [{key: 'age', required: true, dataType: 'number'}];
  let component: IkoSearchComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [IkoSearchComponent, TranslateModule.forRoot()],
      providers: [
        {provide: ActivatedRoute, useValue: {params: of({key: 'view'})}},
        {provide: Router, useValue: {navigate: jasmine.createSpy('navigate')}},
        {
          provide: IkoApiService,
          useValue: {cachedMenuItems$: of([]), getIkoSearchActions: () => of([])},
        },
        {
          provide: PageTitleService,
          useValue: {setCustomPageTitle: () => {}, enableReset: () => {}},
        },
        {provide: IconService, useValue: {register: () => {}}},
      ],
    }).overrideComponent(IkoSearchComponent, {set: {template: '', imports: []}});

    const fixture = TestBed.createComponent(IkoSearchComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('enables search once a required number field has a value', () => {
    component.singleValueChange('age', 42, 'number');

    expect(component.searchDisabled(requiredNumberField)).toBeFalse();
  });

  it('keeps search disabled while a required number field is empty', () => {
    component.singleValueChange('age', null, 'number');

    expect(component.searchDisabled(requiredNumberField)).toBeTrue();
  });

  it('includes 0 for a number field in the search filters', () => {
    let submitted: IkoSearchParams | undefined;
    component.searchSubmitEvent.subscribe(params => (submitted = params));

    component.singleValueChange('age', 0, 'number');
    component.searchGroup('action', requiredNumberField);

    expect(submitted?.filters).toEqual({age: 0});
  });
});
