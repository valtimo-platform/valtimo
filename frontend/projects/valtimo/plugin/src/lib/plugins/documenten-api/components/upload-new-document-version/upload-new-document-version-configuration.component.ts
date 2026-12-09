/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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
import {Component, EventEmitter, Input, OnDestroy, OnInit, Output} from '@angular/core';
import {FormModule, InputModule, ParagraphModule} from '@valtimo/components';
import {BehaviorSubject, Observable, Subscription, take} from 'rxjs';
import {FunctionConfigurationComponent} from '../../../../models';
import {PluginTranslatePipeModule} from '../../../../pipes';
import {UploadNewDocumentVersionConfig} from '../../models';

@Component({
  selector: 'valtimo-upload-new-document-version-configuration',
  templateUrl: './upload-new-document-version-configuration.component.html',
  standalone: true,
  imports: [CommonModule, FormModule, InputModule, ParagraphModule, PluginTranslatePipeModule],
})
export class UploadNewDocumentVersionConfigurationComponent
  implements FunctionConfigurationComponent, OnInit, OnDestroy
{
  @Input() public save$: Observable<void>;
  @Input() public disabled$: Observable<boolean>;
  @Input() public pluginId: string;
  @Input() public prefillConfiguration$: Observable<UploadNewDocumentVersionConfig>;
  @Output() public valid: EventEmitter<boolean> = new EventEmitter<boolean>();
  @Output() public configuration: EventEmitter<UploadNewDocumentVersionConfig> =
    new EventEmitter<UploadNewDocumentVersionConfig>();

  public readonly DEFAULT_LOCAL_DOCUMENT_LOCATION = 'resourceId';

  private _saveSubscription!: Subscription;
  private readonly _formValue$ = new BehaviorSubject<UploadNewDocumentVersionConfig | null>(null);

  public ngOnInit(): void {
    this.openSaveSubscription();
    this.valid.emit(true);
  }

  public ngOnDestroy(): void {
    this._saveSubscription?.unsubscribe();
  }

  public formValueChange(formValue: UploadNewDocumentVersionConfig): void {
    this._formValue$.next(formValue);
  }

  private openSaveSubscription(): void {
    this._saveSubscription = this.save$?.subscribe(() => {
      this._formValue$.pipe(take(1)).subscribe(formValue => {
        const localDocumentLocation =
          formValue?.localDocumentLocation || this.DEFAULT_LOCAL_DOCUMENT_LOCATION;
        this.configuration.emit({localDocumentLocation});
      });
    });
  }
}
