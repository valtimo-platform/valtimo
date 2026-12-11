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

import {Injectable} from '@angular/core';
import {ConfigService, UserSettingsService} from '@valtimo/shared';
import {BehaviorSubject, combineLatest, Observable, of} from 'rxjs';
import {catchError, distinctUntilChanged, filter, take} from 'rxjs/operators';

@Injectable()
export class TaskListRefreshService {
  private readonly _userAutoRefresh$ = new BehaviorSubject<boolean | null>(null);

  private readonly _manualByDefault$ = this.configService.getFeatureToggleObservable(
    'enableManualTaskListRefresh'
  );

  // Silent until the preference is known, so the list never briefly uses the wrong mode
  public readonly autoRefresh$: Observable<boolean> = this._userAutoRefresh$.pipe(
    filter((autoRefresh): autoRefresh is boolean => autoRefresh !== null),
    distinctUntilChanged()
  );

  constructor(
    private readonly configService: ConfigService,
    private readonly userSettingsService: UserSettingsService
  ) {}

  public loadPreference(): void {
    combineLatest([
      this.userSettingsService.getUserSettings().pipe(catchError(() => of(null))),
      this._manualByDefault$.pipe(take(1)),
    ]).subscribe(([settings, manualByDefault]) => {
      if (typeof settings?.taskListAutoRefresh === 'boolean') {
        this._userAutoRefresh$.next(settings.taskListAutoRefresh);
        return;
      }

      this._userAutoRefresh$.next(!manualByDefault);

      // Copy deprecated toggle into own setting; removing it in 14 then changes nothing.
      // Settings failed to load: save nothing, try again next time.
      if (settings) this.saveAutoRefresh(!manualByDefault).subscribe();
    });
  }

  public setAutoRefresh(autoRefresh: boolean): void {
    const previous = this._userAutoRefresh$.getValue();

    this._userAutoRefresh$.next(autoRefresh);
    // Error toast comes from the HTTP interceptor; show the stored value again
    this.saveAutoRefresh(autoRefresh).subscribe({
      error: () => this._userAutoRefresh$.next(previous),
    });
  }

  private saveAutoRefresh(autoRefresh: boolean): Observable<unknown> {
    return this.userSettingsService.saveUserSettings({taskListAutoRefresh: autoRefresh});
  }
}
