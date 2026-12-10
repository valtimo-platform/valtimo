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
import {FormBuilder} from '@angular/forms';
import {BehaviorSubject, of, throwError} from 'rxjs';
import {BuildingBlockManagementDetailActionsComponent} from './building-block-management-detail-actions.component';

describe('BuildingBlockManagementDetailActionsComponent', () => {
  let component: BuildingBlockManagementDetailActionsComponent;
  let deleteDefinition: jasmine.Spy;
  let showNotification: jasmine.Spy;
  let navigate: jasmine.Spy;

  beforeEach(() => {
    deleteDefinition = jasmine.createSpy('deleteBuildingBlockDefinition');
    showNotification = jasmine.createSpy('showNotification');
    navigate = jasmine.createSpy('navigate');

    component = new BuildingBlockManagementDetailActionsComponent(
      {deleteBuildingBlockDefinition: deleteDefinition} as any,
      {
        buildingBlockDefinition$: new BehaviorSubject({key: 'case-review', versionTag: '1.0.0'}),
        isFinal$: new BehaviorSubject(false),
        buildingBlockDefinitionKey: 'case-review',
        buildingBlockDefinitionVersionTag: '1.0.0',
      } as any,
      new FormBuilder(),
      {showNotification} as any,
      {instant: (key: string) => key} as any,
      {navigate} as any,
      document
    );
  });

  it('shows a success toast and navigates to the list after deleting', () => {
    deleteDefinition.and.returnValue(of(undefined));

    component.onDeleteConfirm();

    expect(deleteDefinition).toHaveBeenCalledWith('case-review', '1.0.0');
    expect(showNotification).toHaveBeenCalledTimes(1);
    expect(showNotification.calls.mostRecent().args[0].title).toBe(
      'buildingBlockManagement.delete.success'
    );
    expect(navigate).toHaveBeenCalledWith(['/building-block-management']);
    expect(component.actionInProgress$.value).toBeFalse();
  });

  it('shows the blocking references on a 409', () => {
    const references = [
      {type: 'INSTANCE', count: 2},
      {type: 'CASE_LINK', caseDefinitionKey: 'bb-case', versionTag: '1.0.0'},
    ];
    deleteDefinition.and.returnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: {buildingBlockDefinitionId: 'case-review:1.0.0', references},
          })
      )
    );

    component.onDeleteConfirm();

    expect(component.$blockedReferences()).toEqual(references as any);
    expect(component.$blockedReferenceLines().map(line => line.type)).toEqual([
      'CASE_LINK',
      'INSTANCE',
    ]);
    expect(showNotification).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
    expect(component.actionInProgress$.value).toBeFalse();
  });

  it('describes a process link by its owner and falls back to the process id', () => {
    component.$blockedReferences.set([
      {
        type: 'PROCESS_LINK',
        processDefinitionId: '1aad0fee',
        processDefinitionKey: 'verhuizing-inspectie-process',
        processDefinitionName: 'Verhuizing inspectie proces',
        ownerType: 'BUILDING_BLOCK',
        ownerKey: 'verhuizing-inspectie',
        ownerVersionTag: '1.0.4',
        activityId: 'CallInspectieFotosActivity',
      },
      {type: 'PROCESS_LINK', processDefinitionId: 'caller:1:abc', activityId: 'callActivity'},
    ]);

    const [owned, unowned] = component.$blockedReferenceLines();

    expect(owned.translationKey).toBe(
      'buildingBlockManagement.delete.blocked.PROCESS_LINK_BUILDING_BLOCK'
    );
    expect(owned.params).toEqual(
      jasmine.objectContaining({processName: 'Verhuizing inspectie proces'})
    );
    expect(unowned.translationKey).toBe('buildingBlockManagement.delete.blocked.PROCESS_LINK');
    expect(unowned.params).toEqual(jasmine.objectContaining({processName: 'caller:1:abc'}));
  });

  it('neither navigates nor shows references on other errors', () => {
    deleteDefinition.and.returnValue(throwError(() => new HttpErrorResponse({status: 500})));

    component.onDeleteConfirm();

    expect(component.$blockedReferences()).toBeNull();
    expect(showNotification).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });
});
