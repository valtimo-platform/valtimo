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
import {DocumentService} from '@valtimo/document';
import {IconService} from 'carbon-components-angular';
import {of} from 'rxjs';
import {WidgetInteractiveTableComponent} from './widget-interactive-table.component';

describe('WidgetInteractiveTableComponent', () => {
  it('only emits row clicks for rows with data', () => {
    TestBed.configureTestingModule({
      imports: [WidgetInteractiveTableComponent],
      providers: [
        IconService,
        {provide: DocumentService, useValue: {getCaseDefinitions: () => of([])}},
      ],
    }).overrideComponent(WidgetInteractiveTableComponent, {set: {template: '', imports: []}});

    const component = TestBed.createComponent(WidgetInteractiveTableComponent).componentInstance;
    const emitSpy = spyOn(component.rowClickEvent, 'emit');

    component.widgetData = {
      table: {content: [{data: {type: 'A'}}], size: 2, totalElements: 1, totalPages: 1, number: 0},
      resolved: {},
    };
    const [row, fillerRow] = component.widgetData$.getValue() ?? [];

    component.rowClick(fillerRow);
    expect(emitSpy).not.toHaveBeenCalled();

    component.rowClick(row);
    expect(emitSpy).toHaveBeenCalledOnceWith(row);
  });
});
