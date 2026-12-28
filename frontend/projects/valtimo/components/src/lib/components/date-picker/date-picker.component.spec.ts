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

import {Component} from '@angular/core';
import {ComponentFixture, TestBed, waitForAsync} from '@angular/core/testing';
import {TranslateModule} from '@ngx-translate/core';
import flatpickr from 'flatpickr';
import {DatePickerModule} from './date-picker.module';

@Component({
  template: `<v-date-picker
    [enableTime]="enableTime"
    [defaultDate]="defaultDate"
    (valueChange)="emitted.push($event)"
  ></v-date-picker>`,
  standalone: false,
})
class DatePickerHostComponent {
  public enableTime = false;
  public defaultDate = '';
  public readonly emitted: string[] = [];
}

describe('DatePickerComponent', () => {
  let host: DatePickerHostComponent;
  let fixture: ComponentFixture<DatePickerHostComponent>;

  const inputValue = (): string =>
    (fixture.nativeElement.querySelector('input') as HTMLInputElement).value;

  const rebind = async (defaultDate: string): Promise<void> => {
    host.defaultDate = defaultDate;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };

  beforeEach(waitForAsync(() => {
    TestBed.configureTestingModule({
      declarations: [DatePickerHostComponent],
      imports: [DatePickerModule, TranslateModule.forRoot()],
    }).compileComponents();
  }));

  const create = async (enableTime: boolean): Promise<void> => {
    fixture = TestBed.createComponent(DatePickerHostComponent);
    host = fixture.componentInstance;
    host.enableTime = enableTime;
    fixture.detectChanges();
    await fixture.whenStable();
  };

  it('shows a datetime set after initialisation in the picker format, not as ISO', async () => {
    await create(true);
    const isoValue = '2026-12-17T09:30:00.000Z';

    await rebind(isoValue);

    expect(inputValue()).toBe(flatpickr.formatDate(new Date(isoValue), 'Y-m-d H:i'));
    expect(inputValue()).not.toContain('Z');
  });

  it('emits a value that resolves to the same moment as the rebound datetime', async () => {
    await create(true);
    const isoValue = '2026-12-17T09:30:00.000Z';

    await rebind(isoValue);

    const lastEmitted = host.emitted[host.emitted.length - 1];
    expect(new Date(lastEmitted).toISOString()).toBe(isoValue);
  });

  it('keeps a date-only default date in Y-m-d format', async () => {
    await create(false);

    await rebind('2026-12-17');

    expect(inputValue()).toBe('2026-12-17');
  });

  it('clears the input when the default date is emptied', async () => {
    await create(true);
    await rebind('2026-12-17T09:30:00.000Z');

    await rebind('');

    expect(inputValue()).toBe('');
  });
});
