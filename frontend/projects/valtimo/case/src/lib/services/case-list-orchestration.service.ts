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

import {HttpErrorResponse} from '@angular/common/http';
import {DestroyRef, Inject, Injectable} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {TranslateService} from '@ngx-translate/core';
import {PermissionService} from '@valtimo/access-control';
import {
  CarbonListNoResultsMessage,
  CASES_WITHOUT_STATUS_KEY,
  IQuickSearchService,
  ListField,
  ListHiddenColumn,
  PageTitleService,
  Pagination,
  QUICK_SEARCH_SERVICE,
  ViewType,
} from '@valtimo/components';
import {
  AdvancedDocumentSearchRequest,
  AdvancedDocumentSearchRequestImpl,
  CaseDefinitionGroupMember,
  CaseTag,
  Documents,
  DocumentService,
  InternalCaseStatus,
  InternalCaseStatusUtils,
  SpecifiedDocuments,
} from '@valtimo/document';
import {
  AssigneeFilter,
  CaseListTab,
  DefinitionColumn,
  GlobalNotificationService,
  SearchField,
  SearchFieldValues,
} from '@valtimo/shared';
import {isEqual} from 'lodash';
import {
  BehaviorSubject,
  catchError,
  combineLatest,
  debounceTime,
  defaultIfEmpty,
  distinctUntilChanged,
  filter,
  forkJoin,
  map,
  merge,
  Observable,
  of,
  shareReplay,
  switchMap,
  take,
  tap,
  throwError,
} from 'rxjs';
import {CASE_LIST_NO_RESULTS_MESSAGE} from '../constants';
import {CaseListContext, CaseListQuickSearchParams} from '../models';
import {
  CAN_CREATE_CASE_PERMISSION,
  CAN_EXPORT_CASE_PERMISSION,
  CAN_VIEW_CASE_PERMISSION,
  CASE_DETAIL_PERMISSION_RESOURCE,
} from '../permissions';
import {isGroupUnavailable, mapCaseTagColumnValue} from '../utils';
import {CaseColumnService} from './case-column.service';
import {CaseListAssigneeService} from './case-list-assignee.service';
import {CaseListCaseTagService} from './case-list-case-tag.service';
import {CaseListHiddenColumnsService} from './case-list-hidden-columns.service';
import {CaseListPaginationService} from './case-list-pagination.service';
import {CaseListSearchService} from './case-list-search.service';
import {CaseListService} from './case-list.service';
import {CaseListStatusService} from './case-list-status.service';
import {CaseParameterService} from './case-parameter.service';
import {PinnedItemsService} from './pinned-items.service';

@Injectable()
export class CaseListOrchestrationService {
  private readonly INTERNAL_STATUS_COLUMN = 'internalStatus';
  private readonly EMPTY_DOCUMENTS: SpecifiedDocuments = {
    content: [],
    empty: true,
    first: true,
    last: true,
    number: 0,
    numberOfElements: 0,
    size: 0,
    sort: false,
    totalElements: 0,
    totalPages: 0,
  };
  private readonly CASE_TAGS_COLUMN = 'caseTags';

  private readonly _statusField: ListField = {
    label: 'document.status',
    key: this.INTERNAL_STATUS_COLUMN,
    viewType: ViewType.TAGS,
    sortable: true,
  };

  private readonly _internalStatusKeys$ = new BehaviorSubject<string[]>([
    this.INTERNAL_STATUS_COLUMN,
  ]);
  private readonly _caseTagsKeys$ = new BehaviorSubject<string[]>([this.CASE_TAGS_COLUMN]);
  private readonly _refreshHiddenColumns$ = new BehaviorSubject<null>(null);
  private _groupTitle: string | null = null;
  private _columnLoadErrorShownForList: string | null = null;

  public readonly noResultsMessage$ = new BehaviorSubject<CarbonListNoResultsMessage>(
    CASE_LIST_NO_RESULTS_MESSAGE
  );
  public readonly hasApiColumnConfig$ = new BehaviorSubject<boolean>(false);
  public readonly disableExportButton$ = new BehaviorSubject<boolean>(false);

  public readonly context$: Observable<CaseListContext> = this.listService.context$;

  public readonly caseDefinitionKey$: Observable<string> = this.listService.caseDefinitionKey$.pipe(
    tap((caseDefinitionKey: string) =>
      this.caseListQuickSearchService.initParams({caseDefinitionKey})
    )
  );

  public readonly groupKey$: Observable<string> = this.listService.groupKey$.pipe(
    tap((groupKey: string) => this.caseListQuickSearchService.initParams({groupKey}))
  );

  public readonly searchFields$: Observable<Array<SearchField> | null> =
    this.searchService.documentSearchFields$;

  public readonly globalSearchFilter$: Observable<string> = this.searchService.globalSearchFilter$;

  public readonly invalidSearchFields$: Observable<string[]> =
    this.documentService.invalidSearchFields$;

  public readonly statuses$: Observable<Array<InternalCaseStatus>> =
    this.statusService.caseStatuses$;

  public readonly caseTags$: Observable<CaseTag[]> = this.caseListCaseTagService.caseTags$;

  public readonly selectedStatusKeys$ = this.statusService.selectedCaseStatuses$;
  public readonly selectedCaseTagKeys$ = this.caseListCaseTagService.selectedCaseTagKeys$;
  public readonly searchFieldValues$ = this.parameterService.searchFieldValues$;
  public readonly assigneeFilter$: Observable<AssigneeFilter> =
    this.assigneeService.assigneeFilter$;
  public readonly showStatusSelector$ = this.statusService.showStatusSelector$;
  public readonly showCaseTagsSelector$ = this.caseListCaseTagService.showCaseTagsSelector$;

  public readonly groupNotFound$: Observable<boolean> = this.listService.groupNotFound$;

  public readonly hiddenColumns$: Observable<ListField[]> = this._refreshHiddenColumns$.pipe(
    switchMap(() => this.listService.context$),
    switchMap((context: CaseListContext | null) =>
      context
        ? this.caseListHiddenColumnsService
            .getHiddenColumns(context)
            .pipe(
              catchError(error =>
                context.type === 'group' ? of([] as ListField[]) : throwError(() => error)
              )
            )
        : of([] as ListField[])
    )
  );

  public readonly schema$ = this.listService.requestedContext$.pipe(
    filter((context): context is CaseListContext => !!context),
    switchMap((context: CaseListContext) => {
      if (context.type === 'group') {
        return merge(
          this.listService.group$.pipe(
            tap(group => {
              this._groupTitle = group.title;
              if (group.title) {
                this.pageTitleService.setCustomPageTitle(group.title, true);
              }
            }),
            map(() => null)
          ),
          this.listService.groupNotFound$.pipe(
            filter(notFound => notFound),
            switchMap(() =>
              this.translateService.get('case.noResults.groupNotFound.title').pipe(take(1))
            ),
            tap((title: string) => {
              this.pageTitleService.setCustomPageTitle(title, true);
              this.pinnedItemsService.refresh();
            }),
            map(() => null)
          )
        );
      }
      return forkJoin({
        documentDefinition: this.documentService.getDocumentDefinition(context.key),
        activeCaseDefinition: this.documentService.getActiveCaseDefinition(context.key),
      }).pipe(
        tap(({documentDefinition, activeCaseDefinition}) => {
          const pageTitle = activeCaseDefinition?.name || documentDefinition?.schema?.title;
          if (pageTitle) {
            this.pageTitleService.setCustomPageTitle(pageTitle, true);
          }
        }),
        map(({documentDefinition}) => documentDefinition?.schema)
      );
    })
  );

  public readonly startableGroupMembers$: Observable<CaseDefinitionGroupMember[] | null> =
    this.listService.context$.pipe(
      switchMap(context =>
        context?.type === 'group' ? this.getStartableGroupMembers(context.key) : of(null)
      ),
      shareReplay({bufferSize: 1, refCount: true})
    );

  public readonly canCreateCase$: Observable<boolean> = merge(
    this.caseDefinitionKey$.pipe(
      switchMap(caseDefinitionKey =>
        this.permissionService.requestPermission(CAN_CREATE_CASE_PERMISSION, {
          resource: CASE_DETAIL_PERMISSION_RESOURCE.jsonSchemaDocumentDefinition,
          identifier: caseDefinitionKey,
        })
      )
    ),
    this.startableGroupMembers$.pipe(
      filter(members => members !== null),
      map(members => members.length > 0)
    )
  );

  public readonly canExportCase$: Observable<boolean> = this.caseDefinitionKey$.pipe(
    switchMap(caseDefinitionKey =>
      combineLatest([
        this.permissionService.requestPermission(CAN_EXPORT_CASE_PERMISSION, {
          resource: CASE_DETAIL_PERMISSION_RESOURCE.jsonSchemaDocumentDefinition,
          identifier: caseDefinitionKey,
        }),
        this.documentService.getCaseList(caseDefinitionKey),
      ])
    ),
    switchMap(([canExportPermission, caseList]) => {
      const isExportableColumns = caseList.some(caseListitem => caseListitem.exportable);
      return of(canExportPermission && isExportableColumns);
    })
  );

  public readonly disableSaveSearch$: Observable<boolean> = combineLatest([
    this.statusService.selectedCaseStatuses$,
    this.caseListCaseTagService.selectedCaseTagKeys$,
  ]).pipe(
    map(([selectedStatuses, selectedTags]) => !selectedStatuses.length && !selectedTags.length)
  );

  private readonly _canHaveAssignee$: Observable<boolean> = this.assigneeService.canHaveAssignee$;

  private readonly _columns$: Observable<Array<DefinitionColumn>> = this.listService.context$.pipe(
    filter((context): context is CaseListContext => !!context),
    switchMap(context =>
      this.columnService
        .getColumnsForContext(context)
        .pipe(
          catchError((error: HttpErrorResponse) =>
            context.type === 'group' && isGroupUnavailable(error)
              ? of({columns: [] as Array<DefinitionColumn>, hasApiConfig: true})
              : throwError(() => error)
          )
        )
    ),
    map(res => {
      this.hasApiColumnConfig$.next(res.hasApiConfig);
      return res.columns;
    }),
    tap(columns => {
      this.listService.context$.pipe(take(1)).subscribe(context => {
        if (context) {
          this.paginationService.setPagination(columns, context.key);
        }
      });
    })
  );

  // --- Loading state ---

  private readonly _loadingFields$ = new BehaviorSubject<boolean>(true);
  private readonly _loadingPagination$ = new BehaviorSubject<boolean>(true);
  private readonly _loadingSearchFields$ = new BehaviorSubject<boolean>(true);
  private readonly _loadingAssigneeFilter$ = new BehaviorSubject<boolean>(true);
  private readonly _loadingDocumentItems$ = new BehaviorSubject<boolean>(true);

  public readonly pagination$: Observable<Pagination> = this.paginationService.pagination$.pipe(
    tap(() => this._loadingPagination$.next(false))
  );

  public readonly loaded$: Observable<boolean> = combineLatest([
    this._loadingFields$,
    this._loadingPagination$,
    this._loadingSearchFields$,
    this._loadingAssigneeFilter$,
    this._loadingDocumentItems$,
  ]).pipe(map(flags => flags.every(loading => !loading)));

  // --- Column & field observables ---

  public readonly availableFields$: Observable<ListField[]> = combineLatest([
    this._canHaveAssignee$,
    this._columns$,
    this.hasApiColumnConfig$,
    this.statuses$,
    this.listService.context$,
    this.translateService.stream('key'),
  ]).pipe(
    map(([canHaveAssignee, columns, hasApiConfig, statuses, context]) => {
      // Rebuilt from the current columns, so keys of a previously opened list do not linger.
      this._internalStatusKeys$.next([
        this.INTERNAL_STATUS_COLUMN,
        ...columns
          .filter(column => column.propertyName === this.INTERNAL_STATUS_COLUMN)
          .map(column => column.translationKey),
      ]);
      // Group columns are keyed by their own key rather than their path, so a tags column is
      // recognised by its view type as well.
      this._caseTagsKeys$.next([
        this.CASE_TAGS_COLUMN,
        ...columns
          .filter(
            column =>
              column.propertyName === this.CASE_TAGS_COLUMN ||
              (column.viewType === ViewType.TAGS &&
                column.propertyName !== this.INTERNAL_STATUS_COLUMN)
          )
          .map(column => column.translationKey),
      ]);
      const filteredAssigneeColumns = this.assigneeService.filterAssigneeColumns(
        columns,
        canHaveAssignee
      );
      const listFields = this.columnService.mapDefinitionColumnsToListFields(
        filteredAssigneeColumns,
        hasApiConfig
      );
      const fieldsToReturn = this.assigneeService.addAssigneeListField(
        columns,
        listFields,
        canHaveAssignee && context?.type !== 'group'
      );

      return statuses.some(
        (status: InternalCaseStatus) => status.key !== CASES_WITHOUT_STATUS_KEY
      ) && !hasApiConfig
        ? [...fieldsToReturn, this._statusField]
        : fieldsToReturn;
    })
  );

  public readonly fields$: Observable<ListField[]> = combineLatest([
    this.availableFields$,
    this.hiddenColumns$,
  ]).pipe(
    map(([fields, hiddenColumns]) =>
      fields.filter(
        (field: ListField) =>
          !hiddenColumns.find((hiddenColumn: ListField) => hiddenColumn.key === field.key)
      )
    ),
    tap(listFields => {
      const defaultListField = listFields.find(field => field.default);
      this.parameterService.queryPaginationParams$
        .pipe(take(1))
        .subscribe(queryPaginationParams => {
          if (defaultListField && !queryPaginationParams?.sort?.isSorting) {
            const sortDirection =
              typeof defaultListField.default === 'string' ? defaultListField.default : 'DESC';
            this.paginationService.sortChanged({
              isSorting: true,
              state: {name: defaultListField.key, direction: sortDirection as any},
            });
          }
        });
    }),
    tap(() => this._loadingFields$.next(false))
  );

  public readonly noGroupListColumns$: Observable<boolean> = combineLatest([
    this.listService.context$,
    this.availableFields$,
    this.groupNotFound$,
  ]).pipe(
    map(
      ([context, fields, groupNotFound]) =>
        context?.type === 'group' && fields.length === 0 && !groupNotFound
    )
  );

  // --- Document items (the main data pipeline) ---

  private readonly _documentItems$ = new BehaviorSubject<any[] | null>(null);
  public readonly documentItems$: Observable<any[] | null> = this._documentItems$.asObservable();

  private readonly _documentSearchRequest$: Observable<{
    request: AdvancedDocumentSearchRequest;
    context: CaseListContext;
  }> = combineLatest([this.pagination$, this.listService.context$]).pipe(
    filter((args): args is [Pagination, CaseListContext] => !!args[0] && !!args[1]),
    map(([pagination, context]) => {
      const page = pagination.page - 1;
      return {
        request: new AdvancedDocumentSearchRequestImpl(
          context.key,
          page >= 0 ? page : 0,
          pagination.size,
          pagination.sort
        ),
        context,
      };
    })
  );

  private readonly _documentItemsPipeline$ = this.listService.checkRefresh$.pipe(
    switchMap(() =>
      combineLatest([
        this._documentSearchRequest$,
        this.assigneeFilter$,
        this.searchFieldValues$,
        this.statusService.selectedCaseStatuses$,
        this.caseListCaseTagService.selectedCaseTagKeys$,
        this.listService.forceRefresh$,
        this.hasApiColumnConfig$,
        this.statusService.caseStatuses$,
        this.caseListCaseTagService.caseTags$,
        this.globalSearchFilter$,
      ]).pipe(debounceTime(50))
    ),
    distinctUntilChanged(this.areDocumentRequestsEqual),
    switchMap(
      ([
        searchRequestWithContext,
        assigneeFilter,
        searchValues,
        selectedStatuses,
        selectedCaseTagKeys,
        _,
        hasApiColumnConfig,
        allStatuses,
        __,
        globalSearchFilter,
      ]) =>
        this.fetchDocuments(
          searchRequestWithContext.request,
          searchRequestWithContext.context,
          assigneeFilter,
          searchValues,
          selectedStatuses,
          selectedCaseTagKeys,
          hasApiColumnConfig,
          allStatuses,
          globalSearchFilter
        ).pipe(
          switchMap(res => this.checkDocumentPermissions(res)),
          map(res => this.mapDocumentsToItems(res)),
          map(res => this.mapStatusAndTagColumns(res)),
          tap(items =>
            this.showColumnLoadErrorToastOncePerList(items, searchRequestWithContext.context)
          ),
          catchError(() => {
            this.showSearchErrorToast();
            return of([]);
          })
        )
    ),
    tap(items => {
      this._documentItems$.next(items);
      this._loadingAssigneeFilter$.next(false);
      this._loadingDocumentItems$.next(false);
    })
  );

  public get groupTitle(): string | null {
    return this._groupTitle;
  }

  constructor(
    private readonly assigneeService: CaseListAssigneeService,
    private readonly caseListCaseTagService: CaseListCaseTagService,
    private readonly caseListHiddenColumnsService: CaseListHiddenColumnsService,
    private readonly columnService: CaseColumnService,
    private readonly destroyRef: DestroyRef,
    private readonly documentService: DocumentService,
    private readonly globalNotificationService: GlobalNotificationService,
    private readonly listService: CaseListService,
    private readonly pageTitleService: PageTitleService,
    private readonly paginationService: CaseListPaginationService,
    private readonly parameterService: CaseParameterService,
    private readonly permissionService: PermissionService,
    private readonly pinnedItemsService: PinnedItemsService,
    private readonly searchService: CaseListSearchService,
    private readonly statusService: CaseListStatusService,
    private readonly translateService: TranslateService,
    @Inject(QUICK_SEARCH_SERVICE)
    private readonly caseListQuickSearchService: IQuickSearchService<CaseListQuickSearchParams>
  ) {
    // A failed group lookup is reported through schema$, so these background pipelines stay quiet.
    this._documentItemsPipeline$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({error: () => {}});
    this.groupKey$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({error: () => {}});
  }

  public setLoading(): void {
    this._loadingFields$.next(true);
    this._loadingPagination$.next(true);
    this._loadingSearchFields$.next(true);
    this._loadingAssigneeFilter$.next(true);
    this._loadingDocumentItems$.next(true);
    this._documentItems$.next(null);
  }

  public setLoadingAssigneeFilter(loading: boolean): void {
    this._loadingAssigneeFilter$.next(loading);
  }

  public setLoadingSearchFields(loading: boolean): void {
    this._loadingSearchFields$.next(loading);
  }

  public updateNoResultsMessage(isSearchResult: boolean, activeTab: CaseListTab | null): void {
    this.noResultsMessage$.next(
      isSearchResult
        ? {
            description: 'case.noResults.search.description',
            isSearchResult,
            title: 'case.noResults.search.title',
          }
        : {
            description: `case.noResults.${activeTab ?? 'ALL'}.description`,
            isSearchResult,
            title: `case.noResults.${activeTab ?? 'ALL'}.title`,
          }
    );
  }

  public saveHiddenColumns(hiddenColumns: ListHiddenColumn[]): void {
    this.listService.context$
      .pipe(
        filter((context): context is CaseListContext => !!context),
        take(1),
        switchMap((context: CaseListContext) =>
          this.caseListHiddenColumnsService.saveHiddenColumns(context, hiddenColumns)
        )
      )
      .subscribe(() => this._refreshHiddenColumns$.next(null));
  }

  // --- Private helpers for the document items pipeline ---

  private areDocumentRequestsEqual(
    [
      prevSearchRequest,
      prevAssigneeFilter,
      prevSearchFieldValues,
      prevSelectedStatuses,
      prevCaseTagKeys,
      prevForceRefresh,
      _prevHasApiColumnConfig,
      _prevStatuses,
      _prevCaseTags,
      prevGlobalSearchFilter,
    ]: any[],
    [
      currSearchRequest,
      currAssigneeFilter,
      currSearchFieldValues,
      currSelectedStatuses,
      currCaseTagKeys,
      currForceRefresh,
      _currHasApiColumnConfig,
      _currStatuses,
      _currCaseTags,
      currGlobalSearchFilter,
    ]: any[]
  ): boolean {
    return isEqual(
      {
        ...prevSearchRequest,
        assignee: prevAssigneeFilter,
        ...prevSearchFieldValues,
        ...prevSelectedStatuses,
        ...prevCaseTagKeys,
        forceRefresh: prevForceRefresh,
        globalSearchFilter: prevGlobalSearchFilter,
      },
      {
        ...currSearchRequest,
        assignee: currAssigneeFilter,
        ...currSearchFieldValues,
        ...currSelectedStatuses,
        ...currCaseTagKeys,
        forceRefresh: currForceRefresh,
        globalSearchFilter: currGlobalSearchFilter,
      }
    );
  }

  private fetchDocuments(
    documentSearchRequest: AdvancedDocumentSearchRequest,
    context: CaseListContext,
    assigneeFilter: AssigneeFilter,
    searchValues: SearchFieldValues,
    selectedStatuses: string[],
    selectedCaseTagKeys: string[],
    hasApiColumnConfig: boolean,
    allStatuses: InternalCaseStatus[],
    globalSearchFilter?: string
  ): Observable<{
    documents: Documents | SpecifiedDocuments;
    hasApiColumnConfig: boolean;
    isSearchResult: boolean;
    allStatuses: InternalCaseStatus[];
    assigneeFilter: AssigneeFilter;
    context: CaseListContext;
  }> {
    const statusKeys: (string | null)[] =
      allStatuses.length === 1
        ? []
        : selectedStatuses.map((statusKey: string) =>
            statusKey === CASES_WITHOUT_STATUS_KEY ? null : statusKey
          );

    const searchFilters =
      (Object.keys(searchValues) || []).length > 0
        ? this.searchService.mapSearchValuesToFilters(searchValues)
        : undefined;

    const globalFilter = globalSearchFilter?.trim() || undefined;

    let documentsObs: Observable<Documents | SpecifiedDocuments>;

    if (context.type === 'group') {
      documentsObs = this.documentService
        .searchGroupCases(
          context.key,
          {
            ...(assigneeFilter && {assigneeFilter}),
            otherFilters: searchFilters ?? [],
            statusFilter: statusKeys,
            caseTagsFilter: selectedCaseTagKeys,
            ...(globalFilter && {globalSearchFilter: globalFilter}),
          },
          {
            page: documentSearchRequest.page,
            size: documentSearchRequest.size,
            ...(documentSearchRequest.sort?.isSorting &&
              documentSearchRequest.sort.state?.name && {
                sort: `${documentSearchRequest.sort.state.name},${documentSearchRequest.sort.state.direction}`,
              }),
          }
        )
        .pipe(
          map(page => ({
            content: page.content.map(row => ({
              id: row.id,
              caseDefinitionKey: row.caseDefinitionKey,
              items: row.items,
            })),
            empty: page.content.length === 0,
            first: page.first,
            last: page.last,
            number: page.number,
            numberOfElements: page.numberOfElements,
            size: page.size,
            sort: page.sort,
            totalElements: page.totalElements,
            totalPages: page.totalPages,
          }))
        ) as Observable<SpecifiedDocuments>;
    } else if (!hasApiColumnConfig) {
      documentsObs = this.documentService.getDocumentsSearch(
        documentSearchRequest,
        'AND',
        assigneeFilter,
        searchFilters,
        statusKeys,
        selectedCaseTagKeys,
        globalFilter
      );
    } else {
      documentsObs = this.documentService.getSpecifiedDocumentsSearch(
        documentSearchRequest,
        'AND',
        assigneeFilter,
        searchFilters,
        statusKeys,
        selectedCaseTagKeys,
        globalFilter
      );
    }

    return forkJoin({
      documents: documentsObs.pipe(
        // Keep the list pipeline alive: an error here would stop every later search
        catchError((error: HttpErrorResponse) => {
          // Only statuses the search request skips in the error interceptor, so one toast is shown
          const silentStatuses = context.type === 'group' ? [400, 500] : [500];
          if (silentStatuses.includes(error?.status)) this.showSearchErrorToast();
          return of(this.EMPTY_DOCUMENTS);
        })
      ),
      hasApiColumnConfig: of(hasApiColumnConfig),
      isSearchResult: of(!!searchFilters || !!globalFilter),
      allStatuses: of(allStatuses),
      assigneeFilter: of(assigneeFilter),
      context: of(context),
    });
  }

  private showSearchErrorToast(): void {
    this.globalNotificationService.showToast({
      title: this.translateService.instant('case.searchError.title'),
      caption: this.translateService.instant('case.searchError.description'),
      type: 'error',
    });
  }

  private showColumnLoadErrorToastOncePerList(items: any[], context: CaseListContext): void {
    const listKey = `${context.type}:${context.key}`;
    if (
      this._columnLoadErrorShownForList === listKey ||
      !items?.some(item => item?.__failedColumns?.length)
    ) {
      return;
    }
    this._columnLoadErrorShownForList = listKey;
    this.globalNotificationService.showToast({
      title: this.translateService.instant('case.columnLoadError.title'),
      caption: this.translateService.instant('case.columnLoadError.description'),
      type: 'error',
    });
  }

  private checkDocumentPermissions(res: {
    documents: Documents | SpecifiedDocuments;
    hasApiColumnConfig: boolean;
    isSearchResult: boolean;
    allStatuses: InternalCaseStatus[];
    assigneeFilter: AssigneeFilter;
    context: CaseListContext;
  }): Observable<[typeof res, boolean[], string[], string[]]> {
    return combineLatest([
      of(res),
      forkJoin(
        (res.documents?.content ?? []).map(document =>
          this.permissionService
            .requestPermission(CAN_VIEW_CASE_PERMISSION, {
              resource: CASE_DETAIL_PERMISSION_RESOURCE.jsonSchemaDocument,
              identifier: document.id,
            })
            .pipe(
              take(1),
              catchError(() => of(false))
            )
        )
      ).pipe(defaultIfEmpty([] as boolean[])),
      this._internalStatusKeys$,
      this._caseTagsKeys$,
    ]);
  }

  private mapDocumentsToItems([res, documentsAuthorization, statusColumnKeys, caseTagsKeys]: [
    {
      documents: Documents | SpecifiedDocuments;
      hasApiColumnConfig: boolean;
      isSearchResult: boolean;
      allStatuses: InternalCaseStatus[];
      assigneeFilter: AssigneeFilter;
      context: CaseListContext;
    },
    boolean[],
    string[],
    string[],
  ]): {
    data: any[];
    statuses: InternalCaseStatus[];
    statusColumnKeys: string[];
    caseTagsKeys: string[];
    isSearchResult: boolean;
    assigneeFilter: AssigneeFilter;
    context: CaseListContext;
  } {
    const documentsWithLock = {
      ...res.documents,
      content: (res.documents?.content ?? []).map((document, index) => ({
        ...(document ?? {}),
        locked: !documentsAuthorization[index],
      })),
    };

    this.paginationService.setCollectionSize(documentsWithLock);
    this.paginationService.checkPage(documentsWithLock);

    return {
      data: this.listService.mapDocuments(documentsWithLock, res.hasApiColumnConfig, res.context),
      statuses: res.allStatuses,
      statusColumnKeys,
      caseTagsKeys,
      isSearchResult: res.isSearchResult,
      assigneeFilter: res.assigneeFilter,
      context: res.context,
    };
  }

  private mapStatusAndTagColumns(res: {
    data: any[];
    statuses: InternalCaseStatus[];
    statusColumnKeys: string[];
    caseTagsKeys: string[];
    isSearchResult: boolean;
    assigneeFilter: AssigneeFilter;
    context: CaseListContext;
  }): any[] {
    if (!Array.isArray(res.data)) return res.data;

    this.updateNoResultsMessage(res.isSearchResult, res.assigneeFilter as CaseListTab);
    this.disableExportButton$.next(res.data.length === 0);

    return res.data.map(item => {
      if (!item) return item;
      const mappedInternalStatusColumns = res.statusColumnKeys.reduce((acc, curr) => {
        const status = res.statuses.find(
          (s: InternalCaseStatus) => s.key === item[curr] || s.key === item.status
        );
        return !status
          ? acc
          : {
              ...acc,
              [curr]: {
                content: status.title,
                type: InternalCaseStatusUtils.getTagTypeFromInternalCaseStatusColor(status.color),
              },
            };
      }, {});

      const mappedTagColumns = res.caseTagsKeys.reduce(
        (acc, curr) =>
          Array.isArray(item[curr]) ? {...acc, [curr]: mapCaseTagColumnValue(item[curr])} : acc,
        {}
      );

      return {
        ...item,
        ...mappedInternalStatusColumns,
        ...mappedTagColumns,
      };
    });
  }

  private getStartableGroupMembers(groupKey: string): Observable<CaseDefinitionGroupMember[]> {
    return this.documentService.getCaseDefinitionGroupMembers(groupKey).pipe(
      switchMap(members =>
        forkJoin(members.map(member => this.isStartableMember(member.caseDefinitionKey))).pipe(
          defaultIfEmpty([] as boolean[]),
          map(startable => members.filter((_, index) => startable[index]))
        )
      ),
      catchError(() => of([]))
    );
  }

  private isStartableMember(caseDefinitionKey: string): Observable<boolean> {
    return forkJoin({
      canCreate: this.permissionService
        .requestPermission(CAN_CREATE_CASE_PERMISSION, {
          resource: CASE_DETAIL_PERMISSION_RESOURCE.jsonSchemaDocumentDefinition,
          identifier: caseDefinitionKey,
        })
        .pipe(take(1)),
      caseSettings: this.documentService.getCaseSettings(caseDefinitionKey),
      processDefinitions:
        this.documentService.findProcessDefinitionCaseDefinitionsByCanInitializeDocument(
          caseDefinitionKey,
          true
        ),
    }).pipe(
      map(
        ({canCreate, caseSettings, processDefinitions}) =>
          canCreate && (processDefinitions.length > 0 || !!caseSettings?.hasExternalStartForm)
      ),
      catchError(() => of(false))
    );
  }
}
