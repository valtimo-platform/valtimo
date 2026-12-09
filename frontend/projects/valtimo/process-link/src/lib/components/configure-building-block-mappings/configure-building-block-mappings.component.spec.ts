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

import {ComponentFixture, fakeAsync, flush, TestBed} from '@angular/core/testing';
import {ActivatedRoute} from '@angular/router';
import {TranslateService} from '@ngx-translate/core';
import {BuildingBlockVersionDto, Page} from '@valtimo/shared';
import {of, Subject} from 'rxjs';
import {BuildingBlockField, BuildingBlockInputMapping} from '../../models';
import {
  BuildingBlockStateService,
  ProcessLinkBuildingBlockApiService,
  ProcessLinkButtonService,
  ProcessLinkService,
  ProcessLinkStateService,
  ProcessLinkStepService,
} from '../../services';
import {ConfigureBuildingBlockMappingsComponent} from './configure-building-block-mappings.component';

describe('ConfigureBuildingBlockMappingsComponent', () => {
  const ARRAY_FIELD = '/aanvraaggegevens/burgerservicenummer';
  const INDEXED_MAPPING: BuildingBlockInputMapping = {
    source: 'doc:/bsn',
    target: 'doc:/aanvraaggegevens/0/burgerservicenummer',
  };

  let fixture: ComponentFixture<ConfigureBuildingBlockMappingsComponent>;
  let component: ConfigureBuildingBlockMappingsComponent;
  let stateService: BuildingBlockStateService;
  let apiService: jasmine.SpyObj<ProcessLinkBuildingBlockApiService>;
  let buttonService: jasmine.SpyObj<ProcessLinkButtonService>;

  const setUp = (fields: BuildingBlockField[], mappings: BuildingBlockInputMapping[]): void => {
    apiService.getFieldsForBuildingBlock.and.returnValue(of(fields));
    stateService.setDefinitionKey('aanvraag');
    stateService.changeDefinitionVersionTag('1.0.0');
    stateService.setInputMappings(mappings);

    fixture = TestBed.createComponent(ConfigureBuildingBlockMappingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    flush();
  };

  let saveButtonEnabled: boolean;

  beforeEach(() => {
    apiService = jasmine.createSpyObj('ProcessLinkBuildingBlockApiService', [
      'getAllVersionsForBuildingBlock',
      'getPluginDefinitionsForBuildingBlock',
      'getFieldsForBuildingBlock',
      'getBuildingBlockDefinition',
      'getCaseDefinition',
    ]);
    apiService.getAllVersionsForBuildingBlock.and.returnValue(
      of({content: [{versionTag: '1.0.0', final: true}]} as Page<BuildingBlockVersionDto>)
    );
    apiService.getPluginDefinitionsForBuildingBlock.and.returnValue(of({plugins: []}));
    buttonService = jasmine.createSpyObj(
      'ProcessLinkButtonService',
      ['enableSaveButton', 'disableSaveButton'],
      {backButtonClick$: new Subject<void>(), saveButtonClick$: new Subject<void>()}
    );
    saveButtonEnabled = false;
    buttonService.enableSaveButton.and.callFake(() => (saveButtonEnabled = true));
    buttonService.disableSaveButton.and.callFake(() => (saveButtonEnabled = false));

    TestBed.configureTestingModule({
      imports: [ConfigureBuildingBlockMappingsComponent],
      providers: [
        BuildingBlockStateService,
        {provide: ProcessLinkBuildingBlockApiService, useValue: apiService},
        {provide: ProcessLinkButtonService, useValue: buttonService},
        {provide: ProcessLinkStepService, useValue: {}},
        {provide: ProcessLinkService, useValue: {}},
        {provide: ProcessLinkStateService, useValue: {isEditing$: of(true)}},
        {provide: TranslateService, useValue: {instant: (key: string) => key}},
        {provide: ActivatedRoute, useValue: {params: of({})}},
      ],
    }).overrideTemplate(ConfigureBuildingBlockMappingsComponent, '');

    stateService = TestBed.inject(BuildingBlockStateService);
  });

  it('treats an indexed target as mapping its required array field', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: true}], [INDEXED_MAPPING]);

    expect(component.inputs.getRawValue()).toEqual([INDEXED_MAPPING]);
    expect(saveButtonEnabled).toBeTrue();
  }));

  it('opens a target that is not in the field list in manual mode', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], [INDEXED_MAPPING]);

    const [row] = component.inputs.controls;
    expect(component.isManualTarget(row, stateService.getBuildingBlockFieldsSnapshot())).toBeTrue();
    expect(row.controls.target.value).toBe(INDEXED_MAPPING.target);
  }));

  it('saves a manually entered indexed target with the doc prefix', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], []);
    component.addInput();
    const [row] = component.inputs.controls;

    component.onTargetModeChange(row, false);
    row.setValue({source: 'doc:/bsn', target: '/aanvraaggegevens/0/burgerservicenummer'});
    flush();

    expect(component.isManualTarget(row, stateService.getBuildingBlockFieldsSnapshot())).toBeTrue();
    expect(stateService.getInputMappingsSnapshot()).toEqual([INDEXED_MAPPING]);
  }));
});
