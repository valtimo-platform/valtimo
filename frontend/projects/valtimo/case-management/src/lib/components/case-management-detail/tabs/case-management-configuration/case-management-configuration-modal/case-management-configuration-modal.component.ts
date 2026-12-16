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
  DestroyRef,
  EventEmitter,
  Input,
  OnChanges,
  Output,
  signal,
  SimpleChanges,
} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {TranslateModule, TranslateService} from '@ngx-translate/core';
import {ValtimoCdsModalDirective} from '@valtimo/components';
import {CaseManagementParams} from '@valtimo/shared';
import {
  ButtonModule,
  DropdownModule,
  InputModule,
  LayerModule,
  ListItem,
  ModalModule,
} from 'carbon-components-angular';
import {map, Observable} from 'rxjs';
import {CASE_MANAGEMENT_CONFIGURATION_MODAL_TEST_IDS} from '../../../../../constants';
import {
  CaseConfigurationItem,
  CaseConfigurationValueType,
  StatusModalCloseEvent,
} from '../../../../../models';
import {CaseConfigurationApiService} from '../../../../../services';
import {
  CASE_CONFIGURATION_VALUE_TYPES,
  caseConfigurationValueValidator,
  isValidCaseConfigurationValue,
  toCaseConfigurationRequestValue,
} from '../../../../../utils';
import {CaseManagementConfigurationValueFieldComponent} from '../case-management-configuration-value-field/case-management-configuration-value-field.component';

// Dots only would be read as a path segment like '..'
const KEY_PATTERN = /^(?!\.+$)[A-Za-z0-9_.-]+$/;

@Component({
  standalone: true,
  selector: 'valtimo-case-management-configuration-modal',
  templateUrl: './case-management-configuration-modal.component.html',
  styleUrls: ['./case-management-configuration-modal.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    TranslateModule,
    ReactiveFormsModule,
    ModalModule,
    ValtimoCdsModalDirective,
    InputModule,
    DropdownModule,
    ButtonModule,
    LayerModule,
    CaseManagementConfigurationValueFieldComponent,
  ],
})
export class CaseManagementConfigurationModalComponent implements OnChanges {
  @Input() public item: CaseConfigurationItem | null = null;
  @Input() public open = false;
  @Input() public params: CaseManagementParams | null = null;
  @Input() public usedKeys: string[] = [];

  @Output() public closeEvent = new EventEmitter<StatusModalCloseEvent>();

  public readonly $disabled = signal<boolean>(false);
  public readonly $isEdit = signal<boolean>(false);
  public readonly $type = signal<CaseConfigurationValueType>('text');

  protected readonly testIds = CASE_MANAGEMENT_CONFIGURATION_MODAL_TEST_IDS;

  public readonly formGroup = this.fb.group({
    key: this.fb.control('', [
      Validators.required,
      Validators.pattern(KEY_PATTERN),
      this.uniqueKeyValidator.bind(this),
    ]),
    type: this.fb.nonNullable.control<CaseConfigurationValueType>('text'),
    defaultValue: this.fb.control(''),
  });

  public readonly typeItems$: Observable<ListItem[]> = this.translateService
    .stream(
      CASE_CONFIGURATION_VALUE_TYPES.map(type => `caseManagement.configuration.types.${type}`)
    )
    .pipe(
      map(translations =>
        CASE_CONFIGURATION_VALUE_TYPES.map(type => ({
          content: translations[`caseManagement.configuration.types.${type}`],
          value: type,
          selected: false,
        }))
      )
    );

  public get key(): AbstractControl<string | null> {
    return this.formGroup.controls.key;
  }

  constructor(
    private readonly caseConfigurationApiService: CaseConfigurationApiService,
    private readonly fb: FormBuilder,
    private readonly translateService: TranslateService,
    private readonly destroyRef: DestroyRef
  ) {
    this.formGroup.controls.type.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(type => this.onTypeChange(type));
  }

  public ngOnChanges(changes: SimpleChanges): void {
    if (changes['open'] && this.open) this.prefillForm();
  }

  public close(): void {
    this.closeEvent.emit('close');
  }

  public save(): void {
    if (!this.params || this.formGroup.invalid) return;

    const {key, type, defaultValue} = this.formGroup.getRawValue();
    const requestValue = toCaseConfigurationRequestValue(type, defaultValue);
    const request$: Observable<CaseConfigurationItem> = this.$isEdit()
      ? this.caseConfigurationApiService.updateConfiguration(this.params, key ?? '', {
          type,
          defaultValue: requestValue,
        })
      : this.caseConfigurationApiService.createConfiguration(this.params, {
          key: key ?? '',
          type,
          defaultValue: requestValue,
        });

    this.disable();
    request$.subscribe({
      next: () => {
        this.enable();
        this.closeEvent.emit('closeAndRefresh');
      },
      error: () => this.enable(),
    });
  }

  private prefillForm(): void {
    const isEdit = !!this.item;
    this.$isEdit.set(isEdit);
    this.enable();
    this.formGroup.reset({
      key: this.item?.key ?? '',
      type: this.item?.type ?? 'text',
      defaultValue: this.item?.defaultValue ?? '',
    });
    if (isEdit) this.key.disable();
  }

  private onTypeChange(type: CaseConfigurationValueType): void {
    const defaultValue = this.formGroup.controls.defaultValue;
    this.$type.set(type);
    defaultValue.setValidators(caseConfigurationValueValidator(type));
    if (!isValidCaseConfigurationValue(type, defaultValue.value)) defaultValue.setValue('');
    defaultValue.updateValueAndValidity();
  }

  private uniqueKeyValidator(control: AbstractControl): ValidationErrors | null {
    if (this.$isEdit?.() || !control.value) return null;
    return (this.usedKeys ?? []).includes(control.value) ? {uniqueKey: true} : null;
  }

  private disable(): void {
    this.$disabled.set(true);
    this.formGroup.disable();
  }

  private enable(): void {
    this.$disabled.set(false);
    this.formGroup.enable();
    if (this.$isEdit()) this.key.disable();
  }
}
