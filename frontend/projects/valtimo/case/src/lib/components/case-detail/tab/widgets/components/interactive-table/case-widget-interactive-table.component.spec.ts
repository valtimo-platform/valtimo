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

import {HttpParams} from '@angular/common/http';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {InteractiveTableWidget, WidgetActionService, WidgetLayoutService} from '@valtimo/layout';
import {of, Subject, throwError} from 'rxjs';

import {CaseListService, CaseTabService, CaseWidgetsApiService} from '../../../../../../services';
import {WidgetsService} from '../../widgets.service';
import {CaseWidgetInteractiveTableComponent} from './case-widget-interactive-table.component';

describe('CaseWidgetInteractiveTableComponent', () => {
  const widget = {
    key: 'widget',
    properties: {
      defaultPageSize: 10,
      rowClickAction: {name: '', navigateTo: '/iko/demo/${$.id}'},
    },
  } as InteractiveTableWidget;
  const data = {table: {content: []}, resolved: {}};

  let fixture: ComponentFixture<CaseWidgetInteractiveTableComponent>;
  let component: CaseWidgetInteractiveTableComponent;
  let apiSpy: jasmine.SpyObj<CaseWidgetsApiService>;
  let layoutSpy: jasmine.SpyObj<WidgetLayoutService>;
  let actionSpy: jasmine.SpyObj<WidgetActionService>;
  let reload$: Subject<string>;
  let refresh$: Subject<null>;
  let emissions: any[];

  beforeEach(() => {
    reload$ = new Subject();
    refresh$ = new Subject();
    emissions = [];
    apiSpy = jasmine.createSpyObj('CaseWidgetsApiService', ['getWidgetData']);
    apiSpy.getWidgetData.and.returnValue(of(data as any));
    layoutSpy = jasmine.createSpyObj(
      'WidgetLayoutService',
      ['setWidgetDataLoaded', 'setWidgetDataError', 'clearWidgetDataError'],
      {widgetDataReload$: reload$}
    );
    actionSpy = jasmine.createSpyObj('WidgetActionService', ['handleAction']);

    TestBed.configureTestingModule({
      imports: [CaseWidgetInteractiveTableComponent],
      providers: [
        {provide: CaseListService, useValue: {}},
        {provide: CaseTabService, useValue: {activeTabKey$: of('tab')}},
        {provide: CaseWidgetsApiService, useValue: apiSpy},
        {provide: WidgetActionService, useValue: actionSpy},
        {provide: WidgetLayoutService, useValue: layoutSpy},
        {provide: WidgetsService, useValue: {refreshWidgets$: refresh$}},
      ],
    }).overrideComponent(CaseWidgetInteractiveTableComponent, {
      set: {template: '', imports: [], providers: []},
    });

    fixture = TestBed.createComponent(CaseWidgetInteractiveTableComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('documentId', 'document');
    fixture.componentRef.setInput('widgetConfiguration', widget);
    fixture.componentRef.setInput('widgetUuid', 'uuid');
  });

  const subscribe = () => component.widgetData$.subscribe(value => emissions.push(value));

  it('requests sort and filter params with the default page size', () => {
    component.onQueryParamsEvent(
      new HttpParams({fromObject: {sort: 'data.name,ASC', status: 'open'}}),
      widget
    );
    subscribe();

    expect(apiSpy.getWidgetData).toHaveBeenCalledOnceWith(
      'document',
      'tab',
      'widget',
      'sort=data.name,ASC&status=open&size=10'
    );
    expect(emissions).toEqual([data]);
  });

  it('keeps a page size chosen by the user', () => {
    component.onQueryParamsEvent(new HttpParams({fromObject: {size: 20}}), widget);
    subscribe();

    expect(apiSpy.getWidgetData.calls.mostRecent().args[3]).toBe('size=20');
  });

  it('shows an error state and recovers on retry', () => {
    apiSpy.getWidgetData.and.returnValue(throwError(() => new Error()));
    subscribe();

    expect(layoutSpy.setWidgetDataError).toHaveBeenCalledOnceWith('uuid');

    apiSpy.getWidgetData.and.returnValue(of(data as any));
    reload$.next('another-widget');
    expect(emissions).toEqual([null]);

    reload$.next('uuid');
    expect(emissions).toEqual([null, data]);
    expect(layoutSpy.clearWidgetDataError).toHaveBeenCalledWith('uuid');
  });

  it('reloads when the case is updated', () => {
    subscribe();
    refresh$.next(null);

    expect(apiSpy.getWidgetData).toHaveBeenCalledTimes(2);
  });

  it('handles a row click with the resolved data of that row', () => {
    const row = {data: {}, resolved: {'/iko/demo/${$.id}': '/iko/demo/1'}};
    component.onRowClickEvent(row, widget);

    expect(actionSpy.handleAction).toHaveBeenCalledOnceWith(widget.properties.rowClickAction, row);
  });
});
