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

import {Component, Input, Type} from '@angular/core';
import {NG_VALUE_ACCESSOR} from '@angular/forms';
import {ComponentFixture, fakeAsync, TestBed, tick} from '@angular/core/testing';
import {By} from '@angular/platform-browser';
import {provideRouter} from '@angular/router';
import {TranslateModule} from '@ngx-translate/core';
import {ValuePathSelectorComponent} from '@valtimo/components';
import {PluginManagementService} from '@valtimo/plugin';
import {
  BuildingBlockReferenceUpdateChainDto,
  BuildingBlockReferenceUpdatePreviewDto,
  BuildingBlockReferenceUpdatePreviewRequestDto,
} from '@valtimo/shared';
import {BehaviorSubject, NEVER, of, Subject, throwError} from 'rxjs';
import {
  BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS,
  REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS,
  REFERENCE_UPDATE_STEP,
  REFERENCE_UPDATE_STEPS,
} from '../../constants';
import {
  BuildingBlockManagementApiService,
  BuildingBlockManagementService,
  BuildingBlockReferenceUpdateApiService,
} from '../../services';
import {BuildingBlockManagementReferenceUpdateModalComponent} from './building-block-management-reference-update-modal.component';
import {BuildingBlockReferenceUpdateWizardService} from './building-block-reference-update-wizard.service';
import {BuildingBlockReferenceUpdateDifferencesStepComponent} from './reference-update-differences-step/reference-update-differences-step.component';
import {BuildingBlockReferenceUpdateSourceStepComponent} from './reference-update-source-step/reference-update-source-step.component';
import {BuildingBlockReferenceUpdateTargetStepComponent} from './reference-update-target-step/reference-update-target-step.component';

@Component({
  standalone: true,
  selector: 'valtimo-value-path-selector',
  template: '',
  providers: [
    {provide: NG_VALUE_ACCESSOR, useExisting: ValuePathSelectorStubComponent, multi: true},
  ],
})
class ValuePathSelectorStubComponent {
  @Input() public buildingBlockDefinitionKey: string | null = null;
  @Input() public buildingBlockDefinitionVersionTag: string | null = null;
  @Input() public caseDefinitionKey: string | null = null;
  @Input() public caseDefinitionVersionTag: string | null = null;
  @Input() public label = '';
  @Input() public notation = '';
  @Input() public prefixes: string[] = [];

  public writeValue(): void {}
  public registerOnChange(): void {}
  public registerOnTouched(): void {}
}

describe('BuildingBlockManagementReferenceUpdateModalComponent', () => {
  let fixture: ComponentFixture<BuildingBlockManagementReferenceUpdateModalComponent>;
  let component: BuildingBlockManagementReferenceUpdateModalComponent;
  let wizard: BuildingBlockReferenceUpdateWizardService;
  let referenceUpdateApi: jasmine.SpyObj<BuildingBlockReferenceUpdateApiService>;
  let listService: {
    showReferenceUpdateModal$: BehaviorSubject<boolean>;
    hideReferenceUpdateModal: jasmine.Spy;
    reload: jasmine.Spy;
  };
  let chainOverrides: Record<string, Partial<BuildingBlockReferenceUpdateChainDto>>;
  let draftsAllowed: boolean;

  const chain = (
    id: string,
    overrides: Partial<BuildingBlockReferenceUpdateChainDto>
  ): BuildingBlockReferenceUpdateChainDto => {
    const container = {type: 'CASE' as const, key: `case-${id}`, versionTag: '1.0.0', final: false};
    const link = {
      container,
      kind: 'PROCESS_LINK' as const,
      processDefinitionKey: 'main',
      processDefinitionId: 'main:1:abc',
      activityId: `call-${id}`,
      buildingBlockKey: 'send-email',
      buildingBlockVersionTag: '1.0.0',
    };
    return {
      id,
      containers: [container],
      references: [link],
      link,
      selected: false,
      selectedByDefault: false,
      requiresDrafts: false,
      modifiesExistingDraft: false,
      existingDrafts: [],
      updatable: true,
      notUpdatableReasons: [],
      differences: {
        existingInputMappings: [],
        existingOutputMappings: [],
        missingRequiredInputs: [],
        droppedInputMappings: [],
        droppedOutputMappings: [],
        missingPluginDefinitionKeys: [],
        pluginConfigurationLink: null,
        unresolvedRequiredInputs: [],
        unresolvedPluginDefinitionKeys: [],
        configured: true,
      },
      ...overrides,
    };
  };

  const previewFor = (
    request: BuildingBlockReferenceUpdatePreviewRequestDto
  ): BuildingBlockReferenceUpdatePreviewDto => {
    const ids = ['draft-chain', 'final-chain', 'blocked-chain'];
    const defaults = ['draft-chain', 'blocked-chain'];
    const selected = request.selectedChainIds ?? defaults;
    return {
      key: request.key,
      sourceVersionTag: request.sourceVersionTag,
      targetKey: request.targetKey ?? request.key,
      targetVersionTag: request.targetVersionTag,
      draftsAllowed,
      chains: ids.map(id =>
        chain(id, {
          selected: selected.includes(id),
          selectedByDefault: defaults.includes(id),
          requiresDrafts: id === 'final-chain',
          updatable: draftsAllowed && id !== 'blocked-chain',
          notUpdatableReasons:
            id === 'blocked-chain'
              ? [
                  {
                    code: 'DRAFT_MISSING_REFERENCE',
                    parameters: {
                      draft: 'moving 1.4.0',
                      location: 'main#call',
                      buildingBlockKey: 'x',
                    },
                    message: 'The open draft no longer holds it.',
                  },
                ]
              : [],
          ...chainOverrides[id],
          ...resolvedDifferences(id, request),
        })
      ),
      changeset: {
        draftsToCreate: [],
        draftsToModify: [],
        linksToRepoint: [],
        skippedChainIds: ids.filter(id => !selected.includes(id)),
        coveredChainIds: [],
      },
      fingerprint: `fingerprint-${[...selected].sort().join(',')}`,
    };
  };

  const resolvedDifferences = (
    id: string,
    request: BuildingBlockReferenceUpdatePreviewRequestDto
  ): Partial<BuildingBlockReferenceUpdateChainDto> => {
    const differences = chainOverrides[id]?.differences;
    if (!differences) return {};
    const resolution = request.resolutions.find(candidate => candidate.chainId === id);
    const unresolvedRequiredInputs = differences.missingRequiredInputs.filter(
      field => !resolution?.inputMappings.some(mapping => mapping.target === field)
    );
    const unresolvedPluginDefinitionKeys = differences.missingPluginDefinitionKeys.filter(
      key => !resolution?.pluginConfigurations[key]
    );
    return {
      differences: {
        ...differences,
        unresolvedRequiredInputs,
        unresolvedPluginDefinitionKeys,
        configured:
          unresolvedRequiredInputs.length === 0 && unresolvedPluginDefinitionKeys.length === 0,
      },
    };
  };

  const item = (id: string): {id: string; content: string; selected: boolean} => ({
    id,
    content: id,
    selected: true,
  });

  const step = <T>(type: Type<T>): T => {
    fixture.detectChanges();
    return fixture.debugElement.query(By.directive(type)).componentInstance;
  };

  const sourceStep = (): BuildingBlockReferenceUpdateSourceStepComponent =>
    step(BuildingBlockReferenceUpdateSourceStepComponent);

  const targetStep = (): BuildingBlockReferenceUpdateTargetStepComponent =>
    step(BuildingBlockReferenceUpdateTargetStepComponent);

  const testId = (id: string): HTMLElement | null =>
    fixture.nativeElement.querySelector(`[data-test-id="${id}"]`);

  const goToTarget = (): void => {
    wizard.selectSourceKey(item('send-email'));
    wizard.next();
  };

  const goToChains = (): void => {
    goToTarget();
    wizard.selectTarget(item('1.0.1'));
    wizard.next();
  };

  beforeEach(() => {
    chainOverrides = {};
    draftsAllowed = true;
    listService = {
      showReferenceUpdateModal$: new BehaviorSubject<boolean>(false),
      hideReferenceUpdateModal: jasmine.createSpy('hideReferenceUpdateModal'),
      reload: jasmine.createSpy('reload'),
    };
    referenceUpdateApi = jasmine.createSpyObj<BuildingBlockReferenceUpdateApiService>(
      'BuildingBlockReferenceUpdateApiService',
      ['getInUseVersions', 'preview', 'execute']
    );
    referenceUpdateApi.getInUseVersions.and.returnValue(
      of([
        {key: 'notify', versionTag: '1.1.0', name: 'Notify', final: true, referenceCount: 1},
        {key: 'notify', versionTag: '1.0.0', name: 'Notify', final: true, referenceCount: 2},
        {
          key: 'send-email',
          versionTag: '1.0.0',
          name: 'Send email',
          final: true,
          referenceCount: 3,
        },
      ])
    );
    referenceUpdateApi.preview.and.callFake(request => of(previewFor(request)));
    referenceUpdateApi.execute.and.returnValue(
      of({
        key: 'send-email',
        sourceVersionTag: '1.0.0',
        targetKey: 'send-email',
        targetVersionTag: '1.0.1',
        chainsUpdatedDirectly: ['draft-chain'],
        linksRepointed: [],
        draftsCreated: [
          {type: 'BUILDING_BLOCK', key: 'notify', versionTag: '1.2.0', basedOnVersionTag: '1.1.0'},
        ],
        draftsModified: [],
        skippedChainIds: [],
        remainingReferences: [],
      })
    );

    TestBed.overrideComponent(BuildingBlockReferenceUpdateDifferencesStepComponent, {
      remove: {imports: [ValuePathSelectorComponent]},
      add: {imports: [ValuePathSelectorStubComponent]},
    });
    TestBed.configureTestingModule({
      imports: [BuildingBlockManagementReferenceUpdateModalComponent, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        {provide: BuildingBlockManagementService, useValue: listService},
        {provide: BuildingBlockReferenceUpdateApiService, useValue: referenceUpdateApi},
        {
          provide: BuildingBlockManagementApiService,
          useValue: {
            getBuildingBlockDefinitions: () =>
              of([
                {key: 'send-letter', name: 'Send letter'},
                {key: 'send-email', name: 'Send email'},
              ]),
            getVersionsForBuildingBlock: (key: string) =>
              of({
                content:
                  key === 'send-letter'
                    ? [{versionTag: '1.0.0', final: true}]
                    : [
                        {versionTag: '1.0.1', final: true},
                        {versionTag: '1.0.0', final: true},
                        {versionTag: '0.9.0', final: true},
                      ],
              }),
          },
        },
        {
          provide: PluginManagementService,
          useValue: {
            getPluginConfigurationsByPluginDefinitionKey: () =>
              of([{id: 'smtp-config-id', title: 'SMTP', properties: {}}]),
          },
        },
      ],
    });
    fixture = TestBed.createComponent(BuildingBlockManagementReferenceUpdateModalComponent);
    component = fixture.componentInstance;
    wizard = fixture.debugElement.injector.get(BuildingBlockReferenceUpdateWizardService);
    fixture.detectChanges();
    listService.showReferenceUpdateModal$.next(true);
    fixture.detectChanges();
  });

  describe('step gating', () => {
    it('starts on the source step and offers only building blocks with referenced versions', () => {
      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.SOURCE);
      expect(wizard.$currentStepIndex()).toBe(0);
      expect(wizard.$canProceed()).toBeFalse();
      expect(
        sourceStep()
          .$sourceKeyItems()
          .map(item => item.id)
      ).toEqual(['notify', 'send-email']);
    });

    it('selects the only referenced version of a building block and defaults the target to it', () => {
      wizard.selectSourceKey(item('send-email'));

      expect(wizard.$source()).toEqual({key: 'send-email', versionTag: '1.0.0'});
      expect(wizard.$targetKey()).toBe('send-email');
      expect(wizard.$canProceed()).toBeTrue();

      wizard.next();

      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.TARGET);
    });

    it('asks for the version when a building block has several referenced versions', () => {
      wizard.selectSourceKey(item('notify'));

      expect(wizard.$source()).toBeNull();
      expect(
        sourceStep()
          .$sourceItems()
          .map(item => item.content)
      ).toEqual(['1.1.0', '1.0.0']);

      wizard.selectSource(item('notify:1.0.0'));

      expect(wizard.$source()).toEqual({key: 'notify', versionTag: '1.0.0'});
      expect(wizard.$canProceed()).toBeTrue();
    });

    it('says so when no building block version is referenced', () => {
      referenceUpdateApi.getInUseVersions.and.returnValue(of([]));
      wizard.start();
      fixture.detectChanges();

      expect(
        testId(BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.noSourceVersions)
      ).not.toBeNull();
      expect(wizard.$canProceed()).toBeFalse();
    });

    it('does not proceed from the target step without a target and never offers the source as target', () => {
      goToTarget();
      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.TARGET);
      expect(wizard.$canProceed()).toBeFalse();
      expect(
        targetStep()
          .$targetItems()
          .map(item => item.id)
      ).toEqual(['1.0.1', '0.9.0']);

      wizard.selectTarget(item('0.9.0'));

      expect(wizard.$canProceed()).toBeTrue();
    });

    it('offers another building block as target, with all its versions, and previews against it', () => {
      goToTarget();
      expect(wizard.$targetKey()).toBe('send-email');
      expect(
        targetStep()
          .$targetKeyItems()
          .map(item => item.id)
      ).toEqual(['send-email', 'send-letter']);

      wizard.selectTargetKey(item('send-letter'));

      expect(wizard.$target()).toBeNull();
      expect(
        targetStep()
          .$targetItems()
          .map(item => item.id)
      ).toEqual(['1.0.0']);

      wizard.selectTarget(item('1.0.0'));
      expect(wizard.$canProceed()).toBeTrue();
      wizard.next();

      expect(referenceUpdateApi.preview).toHaveBeenCalledWith(
        jasmine.objectContaining({
          key: 'send-email',
          targetKey: 'send-letter',
          targetVersionTag: '1.0.0',
        })
      );
      expect(wizard.$preview()?.targetKey).toBe('send-letter');
    });

    it('does not proceed from the chains step without at least one selected chain', () => {
      goToChains();
      expect(wizard.$canProceed()).toBeTrue();

      wizard.setChainSelected('draft-chain', false);

      expect(wizard.$selectedChainIds()).toEqual([]);
      expect(wizard.$canProceed()).toBeFalse();
      wizard.next();
      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.CHAINS);
    });

    it('marks each reason a chain cannot be updated with its reason code', () => {
      goToChains();
      fixture.detectChanges();

      const reasons = testId(
        BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.chainNotUpdatable
      )!.querySelectorAll('[data-reason-code]');
      expect(Array.from(reasons).map(reason => reason.getAttribute('data-reason-code'))).toEqual([
        'DRAFT_MISSING_REFERENCE',
      ]);
    });

    it('does not proceed while drafts are not allowed and says so', () => {
      draftsAllowed = false;
      goToChains();
      fixture.detectChanges();

      expect(wizard.$canProceed()).toBeFalse();
      expect(
        testId(BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.draftsNotAllowed)
      ).not.toBeNull();
    });

    it('does not proceed from the differences step while a selected chain is not configured', fakeAsync(() => {
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          missingRequiredInputs: ['/recipient'],
          missingPluginDefinitionKeys: ['smtp'],
        },
      };
      goToChains();
      wizard.next();
      fixture.detectChanges();

      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.DIFFERENCES);
      expect(wizard.$canProceed()).toBeFalse();

      wizard.resolutionForm.get(['draft-chain', 'inputs', '/recipient'])!.setValue('doc:/email');
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);
      expect(wizard.$canProceed()).toBeFalse();

      wizard.resolutionForm.get(['draft-chain', 'plugins', 'smtp'])!.setValue('smtp-config-id');
      expect(wizard.$canProceed()).toBeFalse();
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);

      expect(wizard.$canProceed()).toBeTrue();
    }));

    it('shows every input and sync mapping of a reference with its status after the update', () => {
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          existingInputMappings: [
            {source: 'doc:/email', target: '/recipient'},
            {source: 'doc:/old', target: '/legacy'},
          ],
          existingOutputMappings: [
            {source: '/sent', target: 'doc:/sent', syncTiming: 'END'},
            {source: '/legacy', target: 'doc:/legacy', syncTiming: 'CONTINUOUS'},
          ],
          missingRequiredInputs: ['/subject'],
          droppedInputMappings: [{source: 'doc:/old', target: '/legacy'}],
          droppedOutputMappings: [
            {source: '/legacy', target: 'doc:/legacy', syncTiming: 'CONTINUOUS'},
          ],
        },
      };
      goToChains();
      wizard.next();
      fixture.detectChanges();

      const rows = (selector: string): string[] =>
        Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll(selector)).map(
          row => `${row.dataset['status']}:${row.textContent!.replace(/\s+/g, '')}`
        );
      const ids = BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS;

      expect(rows(`[data-test-id="${ids.inputMappingRow}"], [data-test-id="${ids.inputMapping}"]`))
        .withContext('input rows')
        .toEqual([
          jasmine.stringMatching(/^kept:doc:\/email→\/recipient/),
          jasmine.stringMatching(/^dropped:doc:\/old→\/legacy/),
          jasmine.stringMatching(/^added:.*→\/subject\*/),
        ]);
      expect(rows(`[data-test-id="${ids.outputMappingRow}"]`))
        .withContext('sync rows')
        .toEqual([
          jasmine.stringMatching(/^kept:\/sent→doc:\/sent/),
          jasmine.stringMatching(/^dropped:\/legacy→doc:\/legacy/),
        ]);
    });

    it('rejects input paths without a doc: or case: prefix and keeps them out of the preview', fakeAsync(() => {
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          missingRequiredInputs: ['/recipient'],
        },
      };
      goToChains();
      wizard.next();
      const recipient = wizard.resolutionForm.get(['draft-chain', 'inputs', '/recipient'])!;
      const invalidMessage = (): HTMLElement | null => {
        fixture.detectChanges();
        return testId(BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.inputPathInvalid);
      };

      expect(invalidMessage()).toBeNull();

      for (const source of ['subject', 'doc:', 'case:/', 'pv:subject']) {
        recipient.setValue(source);
        tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);

        expect(wizard.$invalidInputs()['draft-chain']).withContext(source).toEqual(['/recipient']);
        expect(invalidMessage()).withContext(source).not.toBeNull();
        expect(wizard.$canProceed()).withContext(source).toBeFalse();
        expect(referenceUpdateApi.preview.calls.mostRecent().args[0].resolutions)
          .withContext(source)
          .toEqual([]);
      }

      wizard.next();
      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.DIFFERENCES);

      recipient.setValue('case:/subject');
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);

      expect(wizard.$invalidInputs()['draft-chain']).toEqual([]);
      expect(invalidMessage()).toBeNull();
      expect(wizard.$canProceed()).toBeTrue();
    }));

    it('ignores a preview that arrives while a later edit is still debouncing', fakeAsync(() => {
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          missingRequiredInputs: ['/recipient'],
        },
      };
      goToChains();
      wizard.next();
      fixture.detectChanges();
      const recipient = wizard.resolutionForm.get(['draft-chain', 'inputs', '/recipient'])!;
      const pending = new Subject<BuildingBlockReferenceUpdatePreviewDto>();
      referenceUpdateApi.preview.and.returnValue(pending);

      recipient.setValue('doc:/email');
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);
      const configuredRequest = referenceUpdateApi.preview.calls.mostRecent().args[0];
      recipient.setValue('');
      pending.next(previewFor(configuredRequest));

      expect(wizard.$canProceed()).toBeFalse();
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);
    }));

    it('reloads the preview and asks for confirmation again when execute fails', () => {
      goToChains();
      wizard.next();
      wizard.next();
      wizard.$confirmed.set(true);
      referenceUpdateApi.execute.and.returnValue(throwError(() => new Error('stale preview')));
      const previewCalls = referenceUpdateApi.preview.calls.count();

      wizard.execute();

      expect(wizard.$executing()).toBeFalse();
      expect(wizard.$confirmed()).toBeFalse();
      expect(wizard.$result()).toBeNull();
      expect(referenceUpdateApi.preview.calls.count()).toBe(previewCalls + 1);
    });

    it('drops selected chains that a refreshed preview no longer contains', () => {
      goToChains();
      wizard.next();
      wizard.next();
      wizard.$confirmed.set(true);
      referenceUpdateApi.execute.and.returnValue(throwError(() => new Error('stale preview')));
      referenceUpdateApi.preview.and.callFake(request =>
        of({
          ...previewFor(request),
          chains: previewFor(request).chains.filter(chain => chain.id !== 'draft-chain'),
        })
      );

      wizard.execute();

      expect(wizard.$selectedChainIds()).not.toContain('draft-chain');
      expect(referenceUpdateApi.preview.calls.mostRecent().args[0].selectedChainIds).toEqual(
        wizard.$selectedChainIds()
      );
    });

    it('adds a control for a field that a refreshed preview newly reports as missing', () => {
      goToChains();
      wizard.next();
      wizard.next();
      wizard.$confirmed.set(true);
      referenceUpdateApi.execute.and.returnValue(throwError(() => new Error('stale preview')));
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          missingRequiredInputs: ['/subject'],
          missingPluginDefinitionKeys: ['smtp'],
        },
      };

      wizard.execute();
      wizard.back();
      fixture.detectChanges();

      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.DIFFERENCES);
      expect(wizard.resolutionForm.get(['draft-chain', 'inputs', '/subject'])).not.toBeNull();
      expect(wizard.resolutionForm.get(['draft-chain', 'plugins', 'smtp'])).not.toBeNull();
      expect(wizard.$pluginConfigurations()['smtp']).toEqual([
        jasmine.objectContaining({id: 'smtp-config-id'}),
      ]);
    });

    it('drops a control for a field that a refreshed preview no longer reports as missing', () => {
      chainOverrides['draft-chain'] = {
        differences: {
          ...chain('draft-chain', {}).differences,
          missingRequiredInputs: ['/recipient'],
          missingPluginDefinitionKeys: ['smtp'],
        },
      };
      goToChains();
      wizard.next();
      wizard.resolutionForm.get(['draft-chain', 'inputs', '/recipient'])!.setValue('subject');
      wizard.resolutionForm.get(['draft-chain', 'plugins', 'smtp'])!.setValue('smtp-config-id');
      wizard.next();
      chainOverrides['draft-chain'] = {};

      wizard.requestPreview();

      expect(wizard.resolutionForm.get(['draft-chain', 'inputs', '/recipient'])).toBeNull();
      expect(wizard.resolutionForm.get(['draft-chain', 'plugins', 'smtp'])).toBeNull();
      expect(wizard.$invalidInputs()['draft-chain']).toEqual([]);
    });

    it('does not execute without an explicit confirmation', () => {
      goToChains();
      wizard.next();
      wizard.next();

      expect(wizard.$step()).toBe(REFERENCE_UPDATE_STEP.REVIEW);
      wizard.execute();
      expect(referenceUpdateApi.execute).not.toHaveBeenCalled();

      wizard.$confirmed.set(true);
      wizard.execute();

      expect(referenceUpdateApi.execute).toHaveBeenCalledTimes(1);
      expect(wizard.$result()?.draftsCreated.length).toBe(1);
      expect(listService.reload).toHaveBeenCalled();
      expect(component.$progressSteps().every(step => step.complete)).toBeTrue();
      expect(component.$progressCurrentIndex()).toBe(REFERENCE_UPDATE_STEPS.length);
    });
  });

  describe('failures', () => {
    it('shows a retry when the preview fails and recovers on retry', () => {
      referenceUpdateApi.preview.and.returnValue(throwError(() => new Error('preview failed')));
      goToChains();
      fixture.detectChanges();

      expect(wizard.$previewFailed()).toBeTrue();
      expect(
        testId(BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.previewFailed)
      ).not.toBeNull();

      referenceUpdateApi.preview.and.callFake(request => of(previewFor(request)));
      wizard.requestPreview();
      fixture.detectChanges();

      expect(wizard.$previewFailed()).toBeFalse();
      expect(wizard.$preview()?.chains.length).toBe(3);
    });

    it('shows a retry when a later preview fails on the chains step', () => {
      goToChains();
      referenceUpdateApi.preview.and.returnValue(throwError(() => new Error('preview failed')));

      wizard.setChainSelected('final-chain', true);
      fixture.detectChanges();

      expect(wizard.$preview()).not.toBeNull();
      expect(
        testId(BUILDING_BLOCK_MANAGEMENT_REFERENCE_UPDATE_TEST_IDS.previewFailed)
      ).not.toBeNull();
    });

    it('does not close while the reference update is executing', () => {
      referenceUpdateApi.execute.and.returnValue(NEVER);
      goToChains();
      wizard.next();
      wizard.next();
      wizard.$confirmed.set(true);
      wizard.execute();

      wizard.close();

      expect(listService.hideReferenceUpdateModal).not.toHaveBeenCalled();
    });
  });

  describe('default selection', () => {
    it('selects the chains that are selected by default and updatable, and leaves finalized chains opt-in', () => {
      goToChains();

      expect(wizard.$selectedChainIds()).toEqual(['draft-chain']);
      expect(referenceUpdateApi.preview.calls.first().args[0].selectedChainIds).toBeNull();
      expect(referenceUpdateApi.preview.calls.mostRecent().args[0].selectedChainIds).toEqual([
        'draft-chain',
      ]);

      wizard.setChainSelected('final-chain', true);

      expect(wizard.$selectedChainIds()).toEqual(['draft-chain', 'final-chain']);
      expect(wizard.$canProceed()).toBeTrue();
    });
  });

  describe('execute request', () => {
    it('sends the selected chains and their resolutions', fakeAsync(() => {
      chainOverrides['final-chain'] = {
        differences: {
          ...chain('final-chain', {}).differences,
          missingRequiredInputs: ['/recipient', '/subject'],
          missingPluginDefinitionKeys: ['smtp'],
        },
      };
      goToChains();
      wizard.setChainSelected('final-chain', true);
      wizard.next();
      wizard.resolutionForm.get(['final-chain', 'inputs'])!.patchValue({
        '/recipient': ' doc:/email ',
        '/subject': 'case:/subject',
      });
      wizard.resolutionForm.get(['final-chain', 'plugins', 'smtp'])!.setValue('smtp-config-id');
      tick(REFERENCE_UPDATE_PREVIEW_DEBOUNCE_MS);
      wizard.next();
      wizard.$confirmed.set(true);

      wizard.execute();

      expect(referenceUpdateApi.execute).toHaveBeenCalledOnceWith({
        key: 'send-email',
        sourceVersionTag: '1.0.0',
        targetKey: 'send-email',
        targetVersionTag: '1.0.1',
        selectedChainIds: ['draft-chain', 'final-chain'],
        resolutions: [
          {
            chainId: 'final-chain',
            inputMappings: [
              {source: 'doc:/email', target: '/recipient'},
              {source: 'case:/subject', target: '/subject'},
            ],
            pluginConfigurations: {smtp: 'smtp-config-id'},
          },
        ],
        expectedFingerprint: 'fingerprint-draft-chain,final-chain',
      });
    }));
  });
});
