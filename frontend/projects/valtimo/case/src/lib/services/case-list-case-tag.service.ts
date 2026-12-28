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
import {CaseTag, CaseTagService} from '@valtimo/document';
import {
  BehaviorSubject,
  catchError,
  combineLatest,
  filter,
  map,
  Observable,
  of,
  switchMap,
  take,
  tap,
} from 'rxjs';
import {CaseListService} from './case-list.service';
import {CaseParameterService} from './case-parameter.service';
import {CaseListContext} from '../models';

@Injectable()
export class CaseListCaseTagService {
  private readonly _selectedCaseTagKeys$ = new BehaviorSubject<string[]>([]);

  private readonly _showCaseTagsSelector$ = new BehaviorSubject<boolean>(false);

  private readonly _caseTags$: Observable<CaseTag[]> = this.caseListService.context$.pipe(
    filter((ctx): ctx is CaseListContext => !!ctx),
    switchMap(context =>
      context.type === 'group'
        ? of<[CaseTag[], null]>([[], null])
        : combineLatest([
            this.caseTagsService
              .getCaseTags(context.key)
              .pipe(catchError(() => of([] as CaseTag[]))),
            this.caseParameterService.queryCaseTagsParams$,
          ]).pipe(take(1))
    ),
    tap(([caseTags, queryCaseTags]) => {
      let selectedCaseTags;
      if (queryCaseTags) {
        selectedCaseTags = caseTags.filter(caseTag => queryCaseTags.includes(caseTag.key));
        this.setSelectedCaseTags(selectedCaseTags.map(selectedCaseTags => selectedCaseTags.key));
      }
    }),
    map(([caseTags]) => caseTags),
    tap(caseTags => this._showCaseTagsSelector$.next((caseTags || []).length > 1))
  );

  public get caseTags$(): Observable<CaseTag[]> {
    return this._caseTags$;
  }

  public get showCaseTagsSelector$(): Observable<boolean> {
    return this._showCaseTagsSelector$.asObservable();
  }

  public get selectedCaseTagKeys$(): Observable<string[]> {
    return this._selectedCaseTagKeys$;
  }

  constructor(
    private readonly caseListService: CaseListService,
    private readonly caseTagsService: CaseTagService,
    private readonly caseParameterService: CaseParameterService
  ) {}

  public setSelectedCaseTags(caseTagKeys: string[]): void {
    this._selectedCaseTagKeys$.next(caseTagKeys);
    this.caseParameterService.setCaseTagParameter(caseTagKeys);
  }
}
