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
import {SelectItem} from '@valtimo/components';
import {BuildingBlockVersionDto, Page} from '@valtimo/shared';
import {isObservable, Observable, of, Subject} from 'rxjs';
import {
  BuildingBlockField,
  BuildingBlockInputMapping,
  BuildingBlockOutputMapping,
} from '../../models';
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

  const setUp = (
    fields: BuildingBlockField[] | Observable<BuildingBlockField[]>,
    mappings: BuildingBlockInputMapping[],
    outputs: BuildingBlockOutputMapping[] = []
  ): void => {
    apiService.getFieldsForBuildingBlock.and.returnValue(
      isObservable(fields) ? fields : of(fields)
    );
    stateService.setDefinitionKey('aanvraag');
    stateService.changeDefinitionVersionTag('1.0.0');
    stateService.setInputMappings(mappings);
    stateService.setOutputMappings(outputs);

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
    expect(component.isManualTarget(row)).toBeTrue();
    expect(row.controls.target.value).toBe(INDEXED_MAPPING.target);
  }));

  it('saves a manually entered indexed target with the doc prefix', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], []);
    component.addInput();
    const [row] = component.inputs.controls;

    component.onTargetModeChange(row, false);
    row.setValue({source: 'doc:/bsn', target: '/aanvraaggegevens/0/burgerservicenummer'});
    flush();

    expect(component.isManualTarget(row)).toBeTrue();
    expect(stateService.getInputMappingsSnapshot()).toEqual([INDEXED_MAPPING]);
    expect(saveButtonEnabled).toBeTrue();
  }));

  it('keeps the row being edited while its target briefly stops matching a required field', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: true}], [INDEXED_MAPPING]);
    const [row] = component.inputs.controls;

    row.controls.target.setValue('/aanvraaggegevens/1/burger');
    flush();

    expect(component.inputs.length).toBe(1);
    expect(component.inputs.at(0)).toBe(row);
    expect(row.controls.target.value).toBe('/aanvraaggegevens/1/burger');
  }));

  it('restores the required row when the row covering it is deleted', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: true}], [INDEXED_MAPPING]);

    component.deleteInput(0);
    flush();

    expect(component.inputs.getRawValue()).toEqual([{source: '', target: `doc:${ARRAY_FIELD}`}]);
    expect(
      component.isRequiredTarget(
        stateService.getBuildingBlockFieldsSnapshot(),
        `doc:${ARRAY_FIELD}`
      )
    ).toBeTrue();
    expect(saveButtonEnabled).toBeFalse();
  }));

  it('flags the same target with and without doc prefix as a duplicate', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], [INDEXED_MAPPING]);
    component.addInput();
    const [, newRow] = component.inputs.controls;

    component.onTargetModeChange(newRow, false);
    newRow.setValue({source: 'doc:/bsn', target: '/aanvraaggegevens/0/burgerservicenummer'});
    flush();

    expect(newRow.controls.target.hasError('duplicateTarget')).toBeTrue();
    expect(saveButtonEnabled).toBeFalse();
  }));

  it('blocks saving a manual target with a prefix other than doc', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], []);
    component.addInput();
    const [row] = component.inputs.controls;

    component.onTargetModeChange(row, false);
    row.setValue({source: 'doc:/bsn', target: 'pv:bsn'});
    flush();

    expect(row.controls.target.hasError('invalidTarget')).toBeTrue();
    expect(saveButtonEnabled).toBeFalse();
  }));

  it('explains why a manual target is invalid', fakeAsync(() => {
    setUp([{name: ARRAY_FIELD, required: false}], [INDEXED_MAPPING]);
    component.addInput();
    const [, row] = component.inputs.controls;
    component.onTargetModeChange(row, false);

    row.setValue({source: 'doc:/bsn', target: 'pv:bsn'});
    flush();
    expect(component.getTargetErrorKey(row)).toBe(
      'processLinkConfiguration.buildingBlock.invalidTargetPath'
    );

    row.setValue({source: 'doc:/bsn', target: INDEXED_MAPPING.target});
    flush();
    expect(component.getTargetErrorKey(row)).toBe(
      'processLinkConfiguration.buildingBlock.duplicateTarget'
    );

    row.setValue({source: 'doc:/bsn', target: 'doc:/aanvraaggegevens/1/burgerservicenummer'});
    flush();
    expect(component.getTargetErrorKey(row)).toBeNull();
  }));

  describe('risks', () => {
    const REQUIRED = [{name: ARRAY_FIELD, required: true}];
    const OPTIONAL = [{name: ARRAY_FIELD, required: false}];

    it('accepts a manual target without doc prefix as mapping its required field', fakeAsync(() => {
      setUp(REQUIRED, [INDEXED_MAPPING]);
      const [row] = component.inputs.controls;

      row.controls.target.setValue('/aanvraaggegevens/0/burgerservicenummer');
      flush();

      expect(saveButtonEnabled).toBeTrue();
    }));

    it('does not add a second required row when deleting another row', fakeAsync(() => {
      setUp(REQUIRED, [INDEXED_MAPPING, {source: 'doc:/x', target: 'doc:/x'}]);
      component.inputs.at(0).controls.target.setValue('/aanvraaggegevens/0/burgerservicenummer');
      flush();

      component.deleteInput(1);
      flush();

      expect(component.inputs.getRawValue()).toEqual([
        {source: 'doc:/bsn', target: '/aanvraaggegevens/0/burgerservicenummer'},
      ]);
    }));

    it('keeps a listed field valid even when its name has a space', fakeAsync(() => {
      setUp(
        [{name: '/aanvrager naam', required: false}],
        [{source: 'doc:/naam', target: 'doc:/aanvrager naam'}]
      );

      expect(component.inputs.at(0).controls.target.errors).toBeNull();
      expect(saveButtonEnabled).toBeTrue();
    }));

    it('keeps the row while typing a target that starts with two slashes', fakeAsync(() => {
      setUp(REQUIRED, [INDEXED_MAPPING]);
      const [row] = component.inputs.controls;

      row.controls.target.setValue('//aanvraaggegevens/1');
      flush();

      expect(component.inputs.length).toBe(1);
      expect(component.inputs.at(0)).toBe(row);
    }));

    it('blocks saving a manual target with an empty path segment', fakeAsync(() => {
      setUp(OPTIONAL, [INDEXED_MAPPING]);
      const [row] = component.inputs.controls;

      row.controls.target.setValue('doc:/aanvraaggegevens//burgerservicenummer');
      flush();

      expect(row.controls.target.hasError('invalidTarget')).toBeTrue();
      expect(saveButtonEnabled).toBeFalse();
    }));

    it('applies mappings that load after the form was built', fakeAsync(() => {
      setUp(OPTIONAL, []);

      stateService.setInputMappings([INDEXED_MAPPING]);
      flush();

      expect(component.inputs.getRawValue()).toEqual([INDEXED_MAPPING]);
      expect(component.isManualTarget(component.inputs.at(0))).toBeTrue();
    }));

    it('switches an unlisted target to manual once the fields have loaded', fakeAsync(() => {
      const fields$ = new Subject<BuildingBlockField[]>();
      setUp(fields$, [INDEXED_MAPPING]);
      const [row] = component.inputs.controls;
      expect(component.isManualTarget(row)).toBeFalse();

      fields$.next(OPTIONAL);
      flush();

      expect(component.inputs.at(0)).toBe(row);
      expect(component.isManualTarget(row)).toBeTrue();
      expect(row.controls.target.value).toBe(INDEXED_MAPPING.target);
    }));

    it('clears an unlisted target when switching back to dropdown', fakeAsync(() => {
      setUp(OPTIONAL, [INDEXED_MAPPING]);
      const [row] = component.inputs.controls;

      component.onTargetModeChange(row, true);
      flush();

      expect(component.isManualTarget(row)).toBeFalse();
      expect(row.controls.target.value).toBe('');
      expect(saveButtonEnabled).toBeFalse();
    }));

    it('keeps a listed target when switching to manual and back', fakeAsync(() => {
      const listed = {source: 'doc:/bsn', target: `doc:${ARRAY_FIELD}`};
      setUp(OPTIONAL, [listed]);
      const [row] = component.inputs.controls;

      component.onTargetModeChange(row, false);
      component.onTargetModeChange(row, true);
      flush();

      expect(row.controls.target.value).toBe(listed.target);
      expect(saveButtonEnabled).toBeTrue();
    }));

    it('keeps a listed target in the row items after switching from manual to dropdown and changing another row', fakeAsync(() => {
      const listedTarget = `doc:${ARRAY_FIELD}`;
      setUp(OPTIONAL, []);
      component.addInput();
      const [row] = component.inputs.controls;
      const rowItems$ = component.getBuildingBlockFieldItemsForRow$(row);
      rowItems$.subscribe().unsubscribe();

      component.onTargetModeChange(row, false);
      row.setValue({source: 'doc:/bsn', target: ARRAY_FIELD.substring(1)});
      component.onTargetModeChange(row, true);
      let items: Array<SelectItem> = [];
      const subscription = rowItems$.subscribe(latest => (items = latest));
      component.addInput();
      flush();

      expect(row.controls.target.value).toBe(listedTarget);
      expect(items.map(item => item.id)).toContain(listedTarget);
      subscription.unsubscribe();
    }));

    it('leaves sync mappings untouched', fakeAsync(() => {
      const output: BuildingBlockOutputMapping = {
        source: 'doc:/aanvraaggegevens/0/status',
        target: 'doc:/status',
        syncTiming: 'END',
      };
      setUp(OPTIONAL, [INDEXED_MAPPING], [output]);

      component.inputs
        .at(0)
        .controls.target.setValue('doc:/aanvraaggegevens/1/burgerservicenummer');
      flush();

      expect(stateService.getOutputMappingsSnapshot()).toEqual([output]);
    }));
  });
});
