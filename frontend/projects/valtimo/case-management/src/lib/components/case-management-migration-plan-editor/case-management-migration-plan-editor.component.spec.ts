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
import {BreadcrumbService, PageHeaderService, PageTitleService} from '@valtimo/components';
import {of, throwError} from 'rxjs';
import {
  CaseManagementService,
  CaseMigrationApiService,
  StartableItemApiService,
} from '../../services';
import {CaseManagementMigrationPlanEditorComponent} from './case-management-migration-plan-editor.component';

describe('CaseManagementMigrationPlanEditorComponent', () => {
  const TARGET = {key: 'bezwaar', versionTag: '2.0.0'};
  const SOURCE = {key: 'bezwaar', versionTag: '1.0.0'};

  let component: CaseManagementMigrationPlanEditorComponent;
  let migrationApiService: jasmine.SpyObj<any>;
  let linkedBySourceVersion: Record<string, Record<string, string>>;

  const linksOf = (defs: Record<string, string>) =>
    Object.entries(defs).map(([key, id]) => ({processDefinition: {key, id}}));

  beforeEach(() => {
    linkedBySourceVersion = {
      [TARGET.versionTag]: {main: 'main:3'},
      [SOURCE.versionTag]: {main: 'main:2'},
    };

    migrationApiService = jasmine.createSpyObj('CaseMigrationApiService', [
      'getPlans',
      'getPlanSuggestion',
      'getRunningProcessDefinitions',
      'forParams',
    ]);
    migrationApiService.getPlans.and.returnValue(of([]));
    migrationApiService.getPlanSuggestion.and.returnValue(of({}));
    migrationApiService.getRunningProcessDefinitions.and.returnValue(of({}));
    migrationApiService.forParams.and.returnValue({});

    const startableItemApiService = jasmine.createSpyObj('StartableItemApiService', [
      'getLinkedProcessDefinitions',
    ]);
    startableItemApiService.getLinkedProcessDefinitions.and.callFake(
      (params: {caseDefinitionVersionTag: string}) =>
        of(linksOf(linkedBySourceVersion[params.caseDefinitionVersionTag] ?? {}))
    );

    const caseManagementService = jasmine.createSpyObj('CaseManagementService', [
      'getCaseDefinitions',
      'getCaseDefinitionVersions',
    ]);
    caseManagementService.getCaseDefinitions.and.returnValue(of({content: []}));
    caseManagementService.getCaseDefinitionVersions.and.returnValue(of([]));

    TestBed.configureTestingModule({
      imports: [CaseManagementMigrationPlanEditorComponent, TranslateModule.forRoot()],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              params: {
                caseDefinitionKey: TARGET.key,
                caseDefinitionVersionTag: TARGET.versionTag,
              },
            },
          },
        },
        {provide: PageHeaderService, useValue: {compactMode$: of(false)}},
        {
          provide: PageTitleService,
          useValue: jasmine.createSpyObj('PageTitleService', [
            'disableReset',
            'enableReset',
            'setCustomPageTitle',
          ]),
        },
        {
          provide: BreadcrumbService,
          useValue: jasmine.createSpyObj('BreadcrumbService', [
            'setThirdBreadcrumb',
            'setFourthBreadcrumb',
            'clearThirdBreadcrumb',
            'clearFourthBreadcrumb',
          ]),
        },
        {provide: Router, useValue: jasmine.createSpyObj('Router', ['navigateByUrl'])},
        {provide: CaseManagementService, useValue: caseManagementService},
        {provide: StartableItemApiService, useValue: startableItemApiService},
        {provide: CaseMigrationApiService, useValue: migrationApiService},
      ],
    });
    TestBed.overrideComponent(CaseManagementMigrationPlanEditorComponent, {
      set: {template: '', imports: []},
    });

    const fixture = TestBed.createComponent(CaseManagementMigrationPlanEditorComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  const selectSource = (): void =>
    component.onValueChange(JSON.stringify({source: SOURCE}, null, 2));

  it('offers the processes cases of the source still run as source processes', () => {
    migrationApiService.getRunningProcessDefinitions.and.returnValue(of({legacy: 'legacy:1'}));

    selectSource();

    expect(component.$sourceProcessDefs()).toEqual({main: 'main:2', legacy: 'legacy:1'});
  });

  it("lets the source version's own process win over a running one with the same key", () => {
    migrationApiService.getRunningProcessDefinitions.and.returnValue(
      of({main: 'main:1', legacy: 'legacy:1'})
    );

    selectSource();

    expect(component.$sourceProcessDefs()).toEqual({main: 'main:2', legacy: 'legacy:1'});
  });

  it('keeps the linked source processes when the running lookup fails', () => {
    migrationApiService.getRunningProcessDefinitions.and.returnValue(
      throwError(() => new Error('boom'))
    );

    selectSource();

    expect(component.$sourceProcessDefs()).toEqual({main: 'main:2'});
  });

  it('never offers a running process as a target', () => {
    migrationApiService.getRunningProcessDefinitions.and.returnValue(of({legacy: 'legacy:1'}));

    selectSource();

    expect(component.$targetProcessDefs()).toEqual({main: 'main:3'});
  });
});
