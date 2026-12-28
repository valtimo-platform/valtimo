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
import {CommonModule} from '@angular/common';
import {HttpErrorResponse} from '@angular/common/http';
import {ChangeDetectionStrategy, Component, EventEmitter, Input, Output} from '@angular/core';
import {RouterLink} from '@angular/router';
import {Launch16} from '@carbon/icons';
import {TranslateModule, TranslateService} from '@ngx-translate/core';
import {ValtimoCdsModalDirective} from '@valtimo/components';
import {GlobalNotificationService} from '@valtimo/shared';
import {
  ButtonModule,
  IconModule,
  IconService,
  LayerModule,
  LinkModule,
  LoadingModule,
  ModalModule,
  NotificationModule,
  TagModule,
} from 'carbon-components-angular';
import {
  BehaviorSubject,
  catchError,
  combineLatest,
  filter,
  map,
  Observable,
  of,
  switchMap,
} from 'rxjs';
import {finalize, take, tap} from 'rxjs/operators';
import {CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS} from '../../constants';
import {
  BuildingBlockFinalizationError,
  BuildingBlockFinalizationItem,
  BuildingBlockFinalizationPreview,
  BuildingBlockReference,
} from '../../models';
import {CaseManagementService} from '../../services';

@Component({
  standalone: true,
  selector: 'valtimo-case-management-finalize-building-blocks-modal',
  templateUrl: './case-management-finalize-building-blocks-modal.component.html',
  styleUrl: './case-management-finalize-building-blocks-modal.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    CommonModule,
    IconModule,
    LayerModule,
    LinkModule,
    LoadingModule,
    ModalModule,
    NotificationModule,
    RouterLink,
    TagModule,
    TranslateModule,
    ValtimoCdsModalDirective,
  ],
})
export class CaseManagementFinalizeBuildingBlocksModalComponent {
  @Input() public set caseDefinitionKey(value: string) {
    this._caseDefinitionKey$.next(value);
  }
  @Input() public set caseDefinitionVersionTag(value: string) {
    this._caseDefinitionVersionTag$.next(value);
  }
  @Input() public set open(value: boolean) {
    this.open$.next(!!value);
    if (value) this.loadPreview();
  }

  @Output() public readonly closeEvent = new EventEmitter<boolean>();

  public readonly TEST_IDS = CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS;

  public readonly loading$ = new BehaviorSubject<boolean>(false);
  public readonly open$ = new BehaviorSubject<boolean>(false);
  public readonly preview$ = new BehaviorSubject<BuildingBlockFinalizationPreview | null>(null);
  public readonly selectionChanged$ = new BehaviorSubject<boolean>(false);
  public readonly submitting$ = new BehaviorSubject<boolean>(false);

  public readonly blockedItems$: Observable<BuildingBlockFinalizationItem[]> = this.preview$.pipe(
    map(preview =>
      (preview?.buildingBlocks ?? [])
        .filter(item => item.blockers.length > 0)
        .sort((a, b) => Number(this.isRootCause(b)) - Number(this.isRootCause(a)))
    )
  );

  public readonly hasSharedBuildingBlocks$: Observable<boolean> = this.preview$.pipe(
    map(preview => (preview?.buildingBlocks ?? []).some(item => item.usedBy.length > 0))
  );

  private readonly _caseDefinitionKey$ = new BehaviorSubject<string>('');
  private readonly _caseDefinitionVersionTag$ = new BehaviorSubject<string>('');

  constructor(
    private readonly caseManagementService: CaseManagementService,
    private readonly iconService: IconService,
    private readonly notificationService: GlobalNotificationService,
    private readonly translateService: TranslateService
  ) {
    this.iconService.registerAll([Launch16]);
  }

  public onClose(finalized = false): void {
    this.selectionChanged$.next(false);
    this.closeEvent.emit(finalized);
  }

  public onConfirm(): void {
    const preview = this.preview$.getValue();
    if (!preview?.finalizable || this.submitting$.getValue()) return;

    const confirmed: BuildingBlockReference[] = preview.buildingBlocks.map(({key, versionTag}) => ({
      key,
      versionTag,
    }));

    this.submitting$.next(true);
    this.selectionChanged$.next(false);
    this.withParams()
      .pipe(
        switchMap(([key, versionTag]) =>
          this.caseManagementService.finalizeBuildingBlocks(key, versionTag, confirmed)
        ),
        finalize(() => this.submitting$.next(false))
      )
      .subscribe({
        next: () => {
          this.notificationService.showToast({
            type: 'success',
            title: this.translateService.instant(
              'caseManagement.deployment.finalizeBuildingBlocks.successMessage'
            ),
          });
          this.onClose(true);
        },
        error: (error: HttpErrorResponse) => this.handleFinalizeError(error),
      });
  }

  public isDraftUsage(item: BuildingBlockFinalizationItem): boolean {
    return item.usedBy.some(usage => !usage.final);
  }

  public buildingBlockRoute(buildingBlock: BuildingBlockReference): string[] {
    return [
      '/building-block-management',
      'building-block',
      buildingBlock.key,
      'version',
      buildingBlock.versionTag,
      'general',
    ];
  }

  public trackByItem(_: number, item: BuildingBlockReference): string {
    return `${item.key}:${item.versionTag}`;
  }

  private handleFinalizeError(error: HttpErrorResponse): void {
    const body = error.error as BuildingBlockFinalizationError | undefined;

    if (body?.preview) {
      this.preview$.next(body.preview);
      this.selectionChanged$.next(body.code === 'BULK_FINALIZE_SELECTION_CHANGED');
      return;
    }

    this.notificationService.showToast({
      type: 'error',
      title: this.translateService.instant(
        'caseManagement.deployment.finalizeBuildingBlocks.errorMessage'
      ),
    });
  }

  private isRootCause(item: BuildingBlockFinalizationItem): boolean {
    return item.blockers.some(blocker => blocker !== 'NESTED_BUILDING_BLOCK_BLOCKED');
  }

  private loadPreview(): void {
    this.loading$.next(true);
    this.preview$.next(null);
    this.withParams()
      .pipe(
        switchMap(([key, versionTag]) =>
          this.caseManagementService.getBuildingBlockFinalizationPreview(key, versionTag)
        ),
        catchError(() => {
          this.notificationService.showToast({
            type: 'error',
            title: this.translateService.instant(
              'caseManagement.deployment.finalizeBuildingBlocks.loadErrorMessage'
            ),
          });
          return of(null);
        }),
        tap(preview => this.preview$.next(preview)),
        finalize(() => this.loading$.next(false))
      )
      .subscribe();
  }

  private withParams(): Observable<[string, string]> {
    return combineLatest([this._caseDefinitionKey$, this._caseDefinitionVersionTag$]).pipe(
      filter(([key, versionTag]) => !!key && !!versionTag),
      take(1)
    );
  }
}
