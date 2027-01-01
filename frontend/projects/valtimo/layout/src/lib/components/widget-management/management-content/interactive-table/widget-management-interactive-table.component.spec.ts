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

import {signal} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {WidgetAction, WidgetContentProperties} from '../../../../models';
import {WidgetWizardService} from '../../../../services';
import {WidgetManagementInteractiveTableComponent} from './widget-management-interactive-table.component';

describe('WidgetManagementInteractiveTableComponent', () => {
  const wizardService = {
    $widgetContent: signal<WidgetContentProperties | null>(null),
    $widgetActions: signal<WidgetAction[] | null>(null),
    $widgetContentValid: signal(false),
    $disableActionButton: signal(false),
    $editMode: signal(false),
  };
  let fixture: ComponentFixture<WidgetManagementInteractiveTableComponent>;

  beforeEach(() => {
    wizardService.$widgetContent.set(null);

    TestBed.configureTestingModule({
      imports: [WidgetManagementInteractiveTableComponent],
      providers: [{provide: WidgetWizardService, useValue: wizardService}],
    }).overrideComponent(WidgetManagementInteractiveTableComponent, {
      set: {template: '', imports: []},
    });

    fixture = TestBed.createComponent(WidgetManagementInteractiveTableComponent);
    fixture.detectChanges();
  });

  it('keeps a row link that is filled in before any other field', () => {
    fixture.componentInstance.formGroup.patchValue({rowClickAction: '/iko/demo/1'});
    fixture.destroy();

    expect(wizardService.$widgetContent()).toEqual(
      jasmine.objectContaining({rowClickAction: {name: '', navigateTo: '/iko/demo/1'}})
    );
  });

  it('keeps the other content when the row link changes', () => {
    wizardService.$widgetContent.set({collection: 'iko:/zaken'} as WidgetContentProperties);

    fixture.componentInstance.formGroup.patchValue({rowClickAction: '/iko/demo/1'});

    expect(wizardService.$widgetContent()).toEqual(
      jasmine.objectContaining({collection: 'iko:/zaken'})
    );
  });
});
