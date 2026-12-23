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

import {Component, EventEmitter, Input, OnDestroy, OnInit, Output, signal} from '@angular/core';
import {CARBON_THEME, CdsThemeService, CurrentCarbonTheme, RadioValue} from '@valtimo/components';
import {BehaviorSubject, combineLatest, Observable, Subscription, take} from 'rxjs';
import {map} from 'rxjs/operators';
import {FunctionConfigurationComponent} from '../../../../models';
import {PluginTranslatePipe} from '../../../../pipes';
import {SetZaakSubstatusConfig} from '../../models';
import {DOELGROEP_VALUES} from '../../models/doelgroep-values';

type TijdstipState = 'ok' | 'past' | 'future';
type TijdstipInputType = 'text' | 'datetime';

@Component({
  standalone: false,
  selector: 'valtimo-set-zaak-substatus-configuration',
  templateUrl: './set-zaak-substatus-configuration.component.html',
  styleUrls: ['./set-zaak-substatus-configuration.component.scss'],
  providers: [PluginTranslatePipe],
})
export class SetZaakSubstatusConfigurationComponent
  implements FunctionConfigurationComponent, OnInit, OnDestroy
{
  @Input() save$: Observable<void>;
  @Input() disabled$: Observable<boolean>;
  @Input() pluginId: string;
  @Input() prefillConfiguration$: Observable<SetZaakSubstatusConfig>;
  @Output() valid: EventEmitter<boolean> = new EventEmitter<boolean>();
  @Output() configuration: EventEmitter<SetZaakSubstatusConfig> =
    new EventEmitter<SetZaakSubstatusConfig>();

  public readonly doelgroepOptions: string[] = DOELGROEP_VALUES;
  public readonly $tijdstipState = signal<TijdstipState>('ok');
  public readonly $tijdstipInputType = signal<TijdstipInputType>('text');

  public readonly tijdstipInputTypeOptions$ = new BehaviorSubject<RadioValue[]>([]);
  public readonly theme$: Observable<CARBON_THEME> = this._cdsThemeService.currentTheme$.pipe(
    map((theme: CurrentCarbonTheme) =>
      theme === CurrentCarbonTheme.G10 ? CARBON_THEME.WHITE : CARBON_THEME.G100
    )
  );

  public selectedTijdstipDate: string | null = null;
  public selectedTijdstipTime: string | null = null;

  private readonly _formValue$ = new BehaviorSubject<SetZaakSubstatusConfig | null>(null);
  private _saveSubscription!: Subscription;
  private _prefillSubscription!: Subscription;

  constructor(
    private readonly _pluginTranslatePipe: PluginTranslatePipe,
    private readonly _cdsThemeService: CdsThemeService,
  ) {}

  public ngOnInit(): void {
    this.openSaveSubscription();
    this.openTijdstipInputTypeOptionsSubscription();
    this.openPrefillSubscription();
  }

  public ngOnDestroy(): void {
    this._saveSubscription?.unsubscribe();
    this._prefillSubscription?.unsubscribe();
  }

  public formValueChange(formValue: SetZaakSubstatusConfig): void {
    this._formValue$.next(formValue);

    if (formValue.tijdstipInputType) {
      this.$tijdstipInputType.set(formValue.tijdstipInputType);
    }

    if (formValue.tijdstipInputType === 'text') {
      this.selectedTijdstipDate = null;
      this.selectedTijdstipTime = null;
    }

    this.$tijdstipState.set(this.getTijdstipState(formValue.tijdstip));
    this.handleValid(formValue);
  }

  public onTijdstipDateSelected(event: Date[]): void {
    const date = Array.isArray(event) && event[0];

    if (!date) {
      return;
    }

    this.selectedTijdstipDate = date.toISOString();
    this.updateTijdstipFromPicker();
  }

  public onTijdstipTimeSelected(event: string): void {
    this.selectedTijdstipTime = event;
    this.updateTijdstipFromPicker();
  }

  private updateTijdstipFromPicker(): void {
    if (!this.selectedTijdstipDate) {
      return;
    }

    let hoursStr: string;
    let minutesStr: string;
    let secondsStr: string;
    try {
      [hoursStr, minutesStr = '00', secondsStr = '00'] = (this.selectedTijdstipTime ?? '').split(
        ':'
      );
    } catch (error) {
      [hoursStr, minutesStr, secondsStr] = ['00', '00', '00'];
    }

    const date = new Date(this.selectedTijdstipDate);
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const hh = (hoursStr || '00').padStart(2, '0');
    const mm = (minutesStr || '00').padStart(2, '0');
    const ss = (secondsStr || '00').padStart(2, '0');

    const isoWithoutMs = `${year}-${month}-${day}T${hh}:${mm}:${ss}Z`;
    const currentFormValue = this._formValue$.value ?? ({} as SetZaakSubstatusConfig);

    this.formValueChange({
      ...currentFormValue,
      tijdstip: isoWithoutMs,
    });
  }

  private handleValid(formValue: SetZaakSubstatusConfig): void {
    const valid = !!formValue.omschrijving && this.$tijdstipState() !== 'future';

    this.valid.emit(valid);
  }

  // Unparseable values (empty, pv:/doc: placeholders) resolve at runtime - nothing to check
  private getTijdstipState(tijdstip?: string): TijdstipState {
    const parsed = Date.parse(tijdstip ?? '');

    if (Number.isNaN(parsed)) {
      return 'ok';
    }

    return parsed < Date.now() ? 'past' : 'future';
  }

  private openTijdstipInputTypeOptionsSubscription(): void {
    combineLatest([
      this._pluginTranslatePipe.transform('text', this.pluginId),
      this._pluginTranslatePipe.transform('datetime', this.pluginId),
    ]).subscribe(([textTranslation, datetimeTranslation]) => {
      this.tijdstipInputTypeOptions$.next([
        {value: 'text', title: textTranslation},
        {value: 'datetime', title: datetimeTranslation},
      ]);
    });
  }

  private openPrefillSubscription(): void {
    this._prefillSubscription = this.prefillConfiguration$?.subscribe(config => {
      const tijdstip = config?.tijdstip;

      // A value that actually parses as a date was set via the picker - a pv:/doc:
      // expression or blank value never parses, so those stay in text mode.
      if (tijdstip && this.getTijdstipState(tijdstip) !== 'ok') {
        this.$tijdstipInputType.set('datetime');
        this.selectedTijdstipDate = tijdstip;
        this.selectedTijdstipTime = this.extractTijdstipTime(tijdstip);
      } else {
        this.$tijdstipInputType.set('text');
      }
    });
  }

  private extractTijdstipTime(value: string): string | null {
    const match = /T(\d{2}):(\d{2}):(\d{2})/.exec(value);

    return match ? `${match[1]}:${match[2]}:${match[3]}` : null;
  }

  private openSaveSubscription(): void {
    this._saveSubscription = this.save$?.subscribe(() => {
      this._formValue$.pipe(take(1)).subscribe(formValue => {
        // Recompute from the latest value instead of trusting cached validity state,
        // so a future tijdstip can never slip through to the saved configuration.
        const valid =
          !!formValue?.omschrijving && this.getTijdstipState(formValue?.tijdstip) !== 'future';

        if (valid) {
          this.configuration.emit({
            omschrijving: formValue.omschrijving,
            doelgroep: formValue.doelgroep,
            tijdstip: formValue.tijdstip,
            statusUrl: formValue.statusUrl,
            resultProcessVariable: formValue.resultProcessVariable,
          });
        }
      });
    });
  }
}
