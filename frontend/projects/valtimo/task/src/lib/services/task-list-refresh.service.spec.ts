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
import {ConfigService, UserSettings, UserSettingsService} from '@valtimo/shared';
import {BehaviorSubject, of, Subject, throwError} from 'rxjs';
import {TaskListRefreshService} from './task-list-refresh.service';

describe('TaskListRefreshService', () => {
  let service: TaskListRefreshService;
  let manualByDefault$: BehaviorSubject<boolean>;
  let userSettings$: Subject<UserSettings>;
  let userSettingsService: jasmine.SpyObj<UserSettingsService>;

  const latestAutoRefresh = (): boolean | undefined => {
    let value: boolean | undefined;
    service.autoRefresh$.subscribe(autoRefresh => (value = autoRefresh)).unsubscribe();
    return value;
  };

  beforeEach(() => {
    manualByDefault$ = new BehaviorSubject<boolean>(false);
    userSettings$ = new Subject<UserSettings>();
    userSettingsService = jasmine.createSpyObj('UserSettingsService', [
      'getUserSettings',
      'saveUserSettings',
    ]);
    userSettingsService.getUserSettings.and.returnValue(userSettings$);
    userSettingsService.saveUserSettings.and.returnValue(of(null));

    TestBed.configureTestingModule({
      providers: [
        TaskListRefreshService,
        {
          provide: ConfigService,
          useValue: {getFeatureToggleObservable: () => manualByDefault$},
        },
        {provide: UserSettingsService, useValue: userSettingsService},
      ],
    });

    service = TestBed.inject(TaskListRefreshService);
  });

  it('emits nothing until the preference has loaded', () => {
    service.loadPreference();

    expect(latestAutoRefresh()).toBeUndefined();
  });

  it('copies a manual toggle into the setting of a user without a preference', () => {
    manualByDefault$.next(true);
    service.loadPreference();
    userSettings$.next({});

    expect(latestAutoRefresh()).toBeFalse();
    expect(userSettingsService.saveUserSettings).toHaveBeenCalledOnceWith({
      taskListAutoRefresh: false,
    });
  });

  it('copies automatic refresh for a user without a preference when the toggle is off', () => {
    service.loadPreference();
    userSettings$.next({});

    expect(latestAutoRefresh()).toBeTrue();
    expect(userSettingsService.saveUserSettings).toHaveBeenCalledOnceWith({
      taskListAutoRefresh: true,
    });
  });

  it('uses the user preference over the toggle without saving it again', () => {
    manualByDefault$.next(true);
    service.loadPreference();
    userSettings$.next({taskListAutoRefresh: true});

    expect(latestAutoRefresh()).toBeTrue();
    expect(userSettingsService.saveUserSettings).not.toHaveBeenCalled();
  });

  it('keeps the copied value when the toggle changes later', () => {
    manualByDefault$.next(true);
    service.loadPreference();
    userSettings$.next({});
    manualByDefault$.next(false);

    expect(latestAutoRefresh()).toBeFalse();
  });

  it('saves only its own setting so other user settings are kept', () => {
    service.loadPreference();
    userSettings$.next({taskListAutoRefresh: true});
    service.setAutoRefresh(false);

    expect(userSettingsService.saveUserSettings).toHaveBeenCalledOnceWith({
      taskListAutoRefresh: false,
    });
    expect(latestAutoRefresh()).toBeFalse();
  });

  it('shows the stored choice again when saving a new one fails', () => {
    service.loadPreference();
    userSettings$.next({taskListAutoRefresh: true});
    userSettingsService.saveUserSettings.and.returnValue(
      throwError(() => new Error('save failed'))
    );
    service.setAutoRefresh(false);

    expect(latestAutoRefresh()).toBeTrue();
  });

  it('falls back to the toggle without saving when the settings cannot load', () => {
    manualByDefault$.next(true);
    service.loadPreference();
    userSettings$.error(new Error('load failed'));

    expect(latestAutoRefresh()).toBeFalse();
    expect(userSettingsService.saveUserSettings).not.toHaveBeenCalled();
  });
});
