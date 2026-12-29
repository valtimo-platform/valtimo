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

import {HttpErrorResponse} from '@angular/common/http';
import {of, throwError} from 'rxjs';
import {BuildingBlockFinalizationItem, BuildingBlockFinalizationPreview} from '../../models';
import {CaseManagementFinalizeBuildingBlocksModalComponent} from './case-management-finalize-building-blocks-modal.component';

describe('CaseManagementFinalizeBuildingBlocksModalComponent', () => {
  let component: CaseManagementFinalizeBuildingBlocksModalComponent;
  let caseManagementService: jasmine.SpyObj<any>;
  let notificationService: jasmine.SpyObj<any>;
  let translateService: jasmine.SpyObj<any>;

  const item = (
    key: string,
    overrides: Partial<BuildingBlockFinalizationItem> = {}
  ): BuildingBlockFinalizationItem => ({
    key,
    versionTag: '1.0.0',
    name: key,
    nestedIn: [],
    usedBy: [],
    blockers: [],
    ...overrides,
  });

  const preview = (
    buildingBlocks: BuildingBlockFinalizationItem[]
  ): BuildingBlockFinalizationPreview => ({
    finalizable: buildingBlocks.every(block => block.blockers.length === 0),
    alreadyFinalCount: 0,
    buildingBlocks,
  });

  const open = (value: BuildingBlockFinalizationPreview): void => {
    caseManagementService.getBuildingBlockFinalizationPreview.and.returnValue(of(value));
    component.caseDefinitionKey = 'case';
    component.caseDefinitionVersionTag = '1.0.0';
    component.open = true;
  };

  const latest = <T>(observable: {subscribe: (fn: (value: T) => void) => any}): T => {
    let value!: T;
    observable.subscribe(next => (value = next)).unsubscribe();
    return value;
  };

  beforeEach(() => {
    caseManagementService = jasmine.createSpyObj('CaseManagementService', [
      'getBuildingBlockFinalizationPreview',
      'finalizeBuildingBlocks',
    ]);
    notificationService = jasmine.createSpyObj('GlobalNotificationService', ['showToast']);
    translateService = jasmine.createSpyObj('TranslateService', ['instant']);
    translateService.instant.and.callFake((key: string) => key);
    component = new CaseManagementFinalizeBuildingBlocksModalComponent(
      caseManagementService,
      jasmine.createSpyObj('IconService', ['registerAll']),
      notificationService,
      translateService
    );
  });

  it('links a building block to its general tab', () => {
    expect(component.buildingBlockRoute({key: 'bb', versionTag: '1.2.0'})).toEqual([
      '/building-block-management',
      'building-block',
      'bb',
      'version',
      '1.2.0',
      'general',
    ]);
  });

  it('loads the preview when opened', () => {
    open(preview([item('a')]));

    expect(caseManagementService.getBuildingBlockFinalizationPreview).toHaveBeenCalledWith(
      'case',
      '1.0.0'
    );
    expect(component.preview$.getValue()?.buildingBlocks.length).toBe(1);
  });

  it('lists root causes before the building blocks they block', () => {
    open(
      preview([
        item('parent', {blockers: ['NESTED_BUILDING_BLOCK_BLOCKED']}),
        item('child', {blockers: ['PROCESS_DEFINITION_IN_DRAFT']}),
      ])
    );

    expect(latest(component.blockedItems$).map(blocked => blocked.key)).toEqual([
      'child',
      'parent',
    ]);
  });

  it('flags building blocks that are used elsewhere', () => {
    open(
      preview([
        item('shared', {
          usedBy: [
            {
              type: 'CASE_DEFINITION',
              key: 'other',
              versionTag: '1.0.0',
              name: 'Other',
              final: false,
            },
          ],
        }),
      ])
    );

    expect(latest(component.hasSharedBuildingBlocks$)).toBeTrue();
  });

  it('does not finalize when a building block is blocked', () => {
    open(preview([item('a', {blockers: ['PROCESS_DEFINITION_IN_DRAFT']})]));

    component.onConfirm();

    expect(caseManagementService.finalizeBuildingBlocks).not.toHaveBeenCalled();
  });

  it('sends exactly the previewed building blocks and closes as finalized', () => {
    const closed = jasmine.createSpy('closed');
    component.closeEvent.subscribe(closed);
    caseManagementService.finalizeBuildingBlocks.and.returnValue(
      of({finalized: [{key: 'a', versionTag: '1.0.0'}]})
    );
    open(preview([item('a'), item('b')]));

    component.onConfirm();

    expect(caseManagementService.finalizeBuildingBlocks).toHaveBeenCalledWith('case', '1.0.0', [
      {key: 'a', versionTag: '1.0.0'},
      {key: 'b', versionTag: '1.0.0'},
    ]);
    expect(closed).toHaveBeenCalledTimes(1);
  });

  it('shows the refreshed list and stays open when the selection changed', () => {
    const closed = jasmine.createSpy('closed');
    component.closeEvent.subscribe(closed);
    const refreshed = preview([item('a'), item('b'), item('c')]);
    caseManagementService.finalizeBuildingBlocks.and.returnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: {code: 'BULK_FINALIZE_SELECTION_CHANGED', preview: refreshed},
          })
      )
    );
    open(preview([item('a'), item('b')]));

    component.onConfirm();

    expect(component.preview$.getValue()).toEqual(refreshed);
    expect(component.selectionChanged$.getValue()).toBeTrue();
    expect(closed).not.toHaveBeenCalled();
  });

  it('shows the blockers and stays open when a building block became blocked', () => {
    const closed = jasmine.createSpy('closed');
    component.closeEvent.subscribe(closed);
    const refreshed = preview([item('a', {blockers: ['PROCESS_DEFINITION_IN_DRAFT']})]);
    caseManagementService.finalizeBuildingBlocks.and.returnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: {code: 'BUILDING_BLOCKS_NOT_FINALIZABLE', preview: refreshed},
          })
      )
    );
    open(preview([item('a')]));

    component.onConfirm();

    expect(latest(component.blockedItems$).map(blocked => blocked.key)).toEqual(['a']);
    expect(component.selectionChanged$.getValue()).toBeFalse();
    expect(notificationService.showToast).not.toHaveBeenCalled();
    expect(closed).not.toHaveBeenCalled();
  });

  it('shows one error toast and allows a retry on an unexpected error', () => {
    caseManagementService.finalizeBuildingBlocks.and.returnValue(
      throwError(() => new HttpErrorResponse({status: 500}))
    );
    open(preview([item('a')]));

    component.onConfirm();

    expect(notificationService.showToast).toHaveBeenCalledOnceWith(
      jasmine.objectContaining({type: 'error'})
    );
    expect(component.submitting$.getValue()).toBeFalse();
  });

  it('stops loading and shows an error when the preview cannot be loaded', () => {
    caseManagementService.getBuildingBlockFinalizationPreview.and.returnValue(
      throwError(() => new HttpErrorResponse({status: 500}))
    );
    component.caseDefinitionKey = 'case';
    component.caseDefinitionVersionTag = '1.0.0';
    component.open = true;

    expect(component.loading$.getValue()).toBeFalse();
    expect(component.preview$.getValue()).toBeNull();
    expect(notificationService.showToast).toHaveBeenCalledOnceWith(
      jasmine.objectContaining({type: 'error'})
    );
  });
});
