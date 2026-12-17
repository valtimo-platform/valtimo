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
import {
  ChangeDetectionStrategy,
  Component,
  Input,
  OnChanges,
  OnDestroy,
  signal,
  SimpleChanges,
} from '@angular/core';
import {FormControl, ReactiveFormsModule} from '@angular/forms';
import {TranslateModule, TranslateService} from '@ngx-translate/core';
import {EditorModel, EditorModule} from '@valtimo/components';
import {DropdownModule, InputModule, ListItem} from 'carbon-components-angular';
import {map, Observable, startWith, Subscription} from 'rxjs';
import {CaseConfigurationValueType} from '../../../../../models';

@Component({
  standalone: true,
  selector: 'valtimo-case-management-configuration-value-field',
  templateUrl: './case-management-configuration-value-field.component.html',
  styleUrls: ['./case-management-configuration-value-field.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    TranslateModule,
    ReactiveFormsModule,
    InputModule,
    DropdownModule,
    EditorModule,
  ],
})
export class CaseManagementConfigurationValueFieldComponent implements OnChanges, OnDestroy {
  @Input({required: true}) public control!: FormControl<string | null>;
  @Input() public disabled = false;
  @Input() public helperText = '';
  @Input() public label = '';
  @Input() public primaryFocus = false;
  @Input() public testId = '';
  @Input() public type: CaseConfigurationValueType = 'text';

  public readonly $editorModel = signal<EditorModel>({value: '', language: 'json'});

  public readonly booleanItems$: Observable<ListItem[]> = this.translateService
    .stream('caseManagement.configuration.noValue')
    .pipe(
      map((noValue: string) => [
        {content: noValue, value: '', selected: false},
        {content: 'true', value: 'true', selected: false},
        {content: 'false', value: 'false', selected: false},
      ])
    );

  private readonly _editorUri = `inmemory://case-configuration/${Math.random().toString(36).slice(2)}.json`;
  private _controlSubscription: Subscription | null = null;
  private _lastEmitted: string | null = null;

  constructor(private readonly translateService: TranslateService) {}

  public ngOnChanges(changes: SimpleChanges): void {
    if (changes['control'] || changes['type']) this.syncEditorWithControl();
  }

  public ngOnDestroy(): void {
    this._controlSubscription?.unsubscribe();
  }

  public onEditorValueChange(value: string): void {
    this._lastEmitted = value;
    if (value === this.control.value) return;

    // Formatting on load changes the text but not the value, so it should not count as an edit
    const edited = !this.isSameJson(value, this.control.value);
    this.control.setValue(value);
    if (edited) this.control.markAsDirty();
  }

  private syncEditorWithControl(): void {
    this._controlSubscription?.unsubscribe();
    this._lastEmitted = null;
    if (this.type !== 'json' || !this.control) return;

    // Only outside changes reset the editor; echoing its own edits back would move the cursor
    this._controlSubscription = this.control.valueChanges
      .pipe(startWith(this.control.value))
      .subscribe(value => {
        if (value === this._lastEmitted) return;
        this.$editorModel.set({value: value ?? '', language: 'json', uri: this._editorUri});
      });
  }

  private isSameJson(a: string | null, b: string | null): boolean {
    try {
      return JSON.stringify(JSON.parse(a ?? '')) === JSON.stringify(JSON.parse(b ?? ''));
    } catch {
      return false;
    }
  }
}
