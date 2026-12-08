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

import {
  ChangeDetectionStrategy,
  Component,
  computed,
  HostListener,
  Inject,
  OnDestroy,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
  ViewEncapsulation,
} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {Router} from '@angular/router';
import {TaskService} from '../../services/task.service';
import moment from 'moment';
import {
  MappedSpecifiedTask,
  SpecifiedTask,
  Task,
  TaskListOtherFilters,
  TaskListParams,
  TaskPageParams,
  TaskUpdateSseEvent,
} from '../../models';
import {TaskDetailModalComponent} from '../task-detail-modal/task-detail-modal.component';
import {
  BehaviorSubject,
  combineLatest,
  Observable,
  of,
  Subject,
  Subscription,
  switchMap,
  tap,
  timer,
} from 'rxjs';
import {
  ConfigService,
  Page,
  SearchField,
  SearchFieldValues,
  SortState,
  TaskListTab,
} from '@valtimo/shared';
import {CarbonTag, ColumnConfig, IQuickSearchService, ListHiddenColumn, QUICK_SEARCH_SERVICE, QuickSearchStateService, ViewType} from '@valtimo/components';
import {CaseTag, CaseTagsUtils, DocumentService} from '@valtimo/document';
import {TaskListQuickSearchService} from '../../services/task-list-quick-search.service';
import {TaskListQuickSearchParams} from '../../models/task-list-quick-search.model';
import {SseService} from '@valtimo/sse';
import {
  debounceTime,
  distinctUntilChanged,
  filter,
  map,
  take,
  withLatestFrom,
} from 'rxjs/operators';
import {PermissionService} from '@valtimo/access-control';
import {TeamsApiService} from '@valtimo/teams';
import {
  CAN_VIEW_CASE_PERMISSION,
  CAN_VIEW_TASK_PERMISSION,
  TASK_DETAIL_PERMISSION_RESOURCE,
} from '../../task-permissions';
import {
  TaskListColumnService,
  TaskListHiddenColumnsService,
  TaskListPaginationService,
  TaskListQueryParamService,
  TaskListRefreshService,
  TaskListSearchService,
  TaskListService,
} from '../../services';
import {isEqual} from 'lodash';
import {OverflowMenuVertical16, Renew16} from '@carbon/icons';
import {IconService, ListItem} from 'carbon-components-angular';
import {TranslateService} from '@ngx-translate/core';
import {TaskListSortService} from '../../services/task-list-sort.service';
import {CarbonListNoResultsMessage, PageHeaderService, PageTitleService} from '@valtimo/components';
import {TASK_LIST_NO_SEARCH_RESULTS_MESSAGE, TASK_LIST_TEST_IDS} from '../../constants';

moment.locale(localStorage.getItem('langKey') || '');

@Component({
  standalone: false,
  selector: 'valtimo-task-list',
  templateUrl: './task-list.component.html',
  styleUrls: ['./task-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [
    TaskListService,
    TaskListColumnService,
    TaskListHiddenColumnsService,
    TaskListPaginationService,
    TaskListRefreshService,
    TaskListSortService,
    TaskListSearchService,
    TaskListQueryParamService,
    {
      provide: QUICK_SEARCH_SERVICE,
      useClass: TaskListQuickSearchService,
    },
  ],
})
export class TaskListComponent implements OnInit, OnDestroy {
  @ViewChild('taskDetail') private readonly _taskDetail: TaskDetailModalComponent;
  @ViewChild('unreadIndicator', {static: true}) private readonly _unreadIndicator: TemplateRef<any>;

  @HostListener('window:popstate', ['$event'])
  private onPopState() {
    setTimeout(() => {
      this.setParamsFromQueryParams();
    });
  }

  public readonly ALL_CASES_ID = this.taskListService.ALL_CASES_ID;

  private readonly TASK_UPDATE_DEBOUNCE_MS = 500;

  // Keeps the refreshing state long enough to notice on fast responses
  private readonly MIN_REFRESHING_MS = 600;

  public readonly selectedTaskType$ = this.taskListService.selectedTaskType$;

  private readonly _overrideNoResultsMessage$ =
    new BehaviorSubject<CarbonListNoResultsMessage | null>(null);

  public readonly noResultsMessage$: Observable<CarbonListNoResultsMessage> = combineLatest([
    this.selectedTaskType$,
    this._overrideNoResultsMessage$,
  ]).pipe(
    map(
      ([selectedTaskType, overrideNoResultsMessage]) =>
        overrideNoResultsMessage || {
          title: 'task-list.' + selectedTaskType + '.noResultsTitle',
          description: 'task-list.' + selectedTaskType + '.noResultsDescription',
          isSearchResult: false,
        }
    )
  );

  public readonly availableFields$ = this.taskListColumnService.availableFields$;
  public readonly hiddenColumns$ = this.taskListColumnService.hiddenColumns$;

  public readonly fields$ = this.taskListColumnService.fields$.pipe(
    map((fields: ColumnConfig[]) => [
      {
        key: 'isOpened',
        label: '',
        viewType: ViewType.TEMPLATE,
        template: this._unreadIndicator,
        className: 'valtimo-task-list__unread-column',
      } as ColumnConfig,
      ...fields,
    ])
  );
  public readonly loadingTasks$ = new BehaviorSubject<boolean>(true);
  public readonly visibleTabs$ = new BehaviorSubject<Array<TaskListTab> | null>(null);

  private _enableLoadingAnimation$ = new BehaviorSubject<boolean>(true);

  public readonly cachedTasks$ = new BehaviorSubject<Task[] | MappedSpecifiedTask[] | null>(null);

  public readonly paginationForCurrentTaskTypeForList$ =
    this.taskListPaginationService.paginationForCurrentTaskTypeForList$;

  public readonly sortStateForCurrentTaskType$ =
    this.taskListSortService.sortStateForCurrentTaskType$;

  public readonly overrideSortState$ = this.taskListSortService.overrideSortState$;

  public readonly autoRefresh$ = this.taskListRefreshService.autoRefresh$;

  public readonly $lastUpdated = signal<Date | null>(null);

  // Ticks so the format still adds the date after midnight on an idle list
  private readonly _$now = toSignal(timer(0, 60_000).pipe(map(() => new Date())), {
    initialValue: new Date(),
  });

  public readonly $lastUpdatedFormat = computed<string>(() =>
    this.$lastUpdated()?.toDateString() === this._$now().toDateString() ? 'HH:mm' : 'd MMM HH:mm'
  );

  public readonly $refreshing = signal<boolean>(false);

  private _refreshStartedAt = 0;

  private _refreshEndTimeout: ReturnType<typeof setTimeout> | null = null;

  public readonly compactMode$ = this.pageHeaderService.compactMode$;

  protected readonly testIds = TASK_LIST_TEST_IDS;

  private readonly _reload$ = new BehaviorSubject<boolean>(true);

  public readonly caseDefinitionKey$ = this.taskListService.caseDefinitionKey$;

  public readonly tasks$: Observable<Task[] | MappedSpecifiedTask[]> = combineLatest([
    this.taskListService.loadingStateForCaseDefinition$,
    this.selectedTaskType$,
    this.taskListPaginationService.paginationForCurrentTaskType$,
    this.taskListSortService.sortStringForCurrentTaskType$,
    this.caseDefinitionKey$,
    this._enableLoadingAnimation$,
    this._reload$,
    this.taskListSearchService.otherFilters$,
    this.taskListSortService.overrideSortStateString$,
  ]).pipe(
    filter(([loadingStateForCaseDefinition]) => loadingStateForCaseDefinition === false),
    map(
      ([
        _,
        selectedTaskType,
        paginationForSelectedTaskType,
        sortStringForSelectedTaskType,
        caseDefinitionKey,
        enableLoadingAnimation,
        reload,
        otherFilters,
        overrideSortStateString,
      ]) =>
        this.getTaskListParams(
          paginationForSelectedTaskType,
          overrideSortStateString || sortStringForSelectedTaskType,
          selectedTaskType,
          caseDefinitionKey,
          enableLoadingAnimation,
          reload,
          otherFilters
        )
    ),
    distinctUntilChanged((previous, current) => isEqual(previous.params, current.params)),
    tap(params => {
      if (params.enableLoadingAnimation) this.loadingTasks$.next(true);
      this.taskListQueryParamService.setTaskListParams(params.params);
    }),
    switchMap(({params}) =>
      combineLatest([
        this.taskService.queryTasksPageV3(
          params.selectedTaskType,
          params.params,
          params.caseDefinitionKey,
          params.otherFilters
        ),
        of(!!params.caseDefinitionKey),
      ])
    ),
    switchMap(([tasksResult, isSpecified]) =>
      this.getTaskListPermissionsRequest(tasksResult, isSpecified)
    ),
    map(([isSpecified, taskResult, canViewTaskPermissions, canViewCasePermissions]) => {
      this.updateTaskListPaginationAfterResponse(Number(taskResult.totalElements));

      return this.mapTasksForList(
        isSpecified,
        taskResult,
        canViewTaskPermissions,
        canViewCasePermissions
      );
    }),
    tap(tasks => {
      this.cachedTasks$.next(tasks);
      this.loadingTasks$.next(false);
      this.$lastUpdated.set(new Date());
      this.endRefreshing();
      this.disableLoadingAnimation();

      this.taskListSearchService.otherFilters$.pipe(take(1)).subscribe(otherFilters => {
        this._overrideNoResultsMessage$.next(
          otherFilters?.length > 0 ? TASK_LIST_NO_SEARCH_RESULTS_MESSAGE : null
        );
      });
    }),
    tap({error: () => this.endRefreshing()})
  );

  public readonly loadingCaseListItems$ = new BehaviorSubject<boolean>(true);
  private readonly _selectedCaseDefinitionId$ = new BehaviorSubject<string>(this.ALL_CASES_ID);

  public readonly caseListItems$: Observable<ListItem[]> = combineLatest([
    this.documentService.getAllDefinitions(),
    this._selectedCaseDefinitionId$,
    this.translateService.stream('key'),
  ]).pipe(
    map(([documentDefinitionRes, selectedCaseDefinitionId]) => [
      {
        content: this.translateService.instant('task-list.allCases'),
        id: this.ALL_CASES_ID,
        selected: selectedCaseDefinitionId === this.ALL_CASES_ID,
      },
      ...documentDefinitionRes.content.map(documentDefinition => ({
        id: documentDefinition.id.name,
        content: documentDefinition?.schema?.title,
        selected: documentDefinition.id.name === selectedCaseDefinitionId,
      })),
    ]),
    tap(() => this.loadingCaseListItems$.next(false))
  );

  public readonly taskListColumnsForCase$ = this.taskListColumnService.taskListColumnsForCase$;

  public readonly loadingSearchFields$ = this.taskListSearchService.loadingSearchFields$;
  public readonly searchFields$: Observable<SearchField[]> =
    this.taskListSearchService.searchFields$;

  private readonly _DEFAULT_TASK_LIST_TABS: TaskListTab[] = [
    TaskListTab.MINE,
    TaskListTab.TEAM,
    TaskListTab.OPEN,
    TaskListTab.ALL,
  ];

  public readonly setSearchFieldValuesSubject$ = new BehaviorSubject<SearchFieldValues>({});
  public readonly clearSearchFieldValuesSubject$ = new Subject<null>();
  private readonly _subscriptions = new Subscription();

  constructor(
    private readonly configService: ConfigService,
    private readonly documentService: DocumentService,
    private readonly permissionService: PermissionService,
    private readonly router: Router,
    private readonly taskService: TaskService,
    private readonly taskListService: TaskListService,
    private readonly translateService: TranslateService,
    private readonly taskListColumnService: TaskListColumnService,
    private readonly taskListPaginationService: TaskListPaginationService,
    private readonly taskListRefreshService: TaskListRefreshService,
    private readonly taskListSortService: TaskListSortService,
    private readonly taskListSearchService: TaskListSearchService,
    private readonly taskListQueryParamService: TaskListQueryParamService,
    private readonly pageHeaderService: PageHeaderService,
    private readonly pageTitleService: PageTitleService,
    private readonly quickSearchStateService: QuickSearchStateService,
    private readonly sseService: SseService,
    private readonly teamsApiService: TeamsApiService,
    private readonly iconService: IconService,
    @Inject(QUICK_SEARCH_SERVICE)
    private readonly quickSearchService: IQuickSearchService<TaskListQuickSearchParams>
  ) {
    this.iconService.registerAll([OverflowMenuVertical16, Renew16]);
  }

  public ngOnInit(): void {
    this.taskListColumnService.resetTaskListFields();
    this.setVisibleTabs();
    this.pageTitleService.disableReset();
    this.setParamsFromQueryParams();
    this.taskListRefreshService.loadPreference();
    this.openTaskUpdateSseEventSubscription();
  }

  private openTaskUpdateSseEventSubscription(): void {
    this._subscriptions.add(
      combineLatest([
        this.sseService.getSseEventObservable<TaskUpdateSseEvent>('TASK_UPDATE'),
        this.caseDefinitionKey$,
      ])
        .pipe(
          filter(
            ([event, caseDefinitionKey]) =>
              !caseDefinitionKey ||
              caseDefinitionKey === this.ALL_CASES_ID ||
              event.caseDefinitionKey === caseDefinitionKey
          ),
          // One reload per burst; a single case start emits many events
          debounceTime(this.TASK_UPDATE_DEBOUNCE_MS),
          withLatestFrom(this.autoRefresh$)
        )
        .subscribe(([, autoRefresh]) => {
          if (autoRefresh) this.reload(true);
        })
    );
  }

  public ngOnDestroy(): void {
    this.pageTitleService.enableReset();
    this._subscriptions.unsubscribe();
    if (this._refreshEndTimeout) clearTimeout(this._refreshEndTimeout);
  }

  public paginationClicked(page: number, type: TaskListTab | string): void {
    this.taskListPaginationService.updateTaskPagination(type as TaskListTab, {page: page - 1});
  }

  public paginationSet(newSize: number): void {
    combineLatest([
      this.taskListPaginationService.paginationForCurrentTaskType$,
      this.taskListService.selectedTaskType$,
    ])
      .pipe(take(1))
      .subscribe(([pagination, selectedTaskType]) => {
        this.taskListPaginationService.updateTaskPagination(selectedTaskType, {
          size: Number(newSize),
          page: this.taskListPaginationService.getLastAvailablePage(
            pagination.page,
            Number(newSize),
            pagination.collectionSize
          ),
        });
        this.taskListPaginationService.savePageSizePreference(Number(newSize));
      });
  }

  public tabChange(tab: TaskListTab | string): void {
    this.taskListService.selectedTaskType$.pipe(take(1)).subscribe(selectedTaskType => {
      if (selectedTaskType !== tab) {
        this.enableLoadingAnimation();
        this.taskListService.setSelectedTaskType(tab as TaskListTab);
        this.taskListPaginationService.updateTaskPagination(tab as TaskListTab, {page: 0});
      }
    });
  }

  public openRelatedCase(event: MouseEvent, index: number): void {
    event.stopPropagation();

    this.cachedTasks$.pipe(take(1)).subscribe(cachedTasks => {
      const currentTask = cachedTasks && cachedTasks[index];

      if (currentTask && !currentTask.caseLocked) {
        const caseDocId = currentTask.caseDocumentId || currentTask.businessKey;
        this.documentService
          .getDocument(caseDocId)
          .pipe(take(1))
          .subscribe(document => {
            this.router.navigate([`/cases/${document.definitionId?.name}/document/${caseDocId}`]);
          });
      }
    });
  }

  public rowOpenTaskClick(task): void | boolean {
    return !task.endTime && !task.locked ? this._taskDetail.openTaskDetails(task) : false;
  }

  public sortChanged(sortState: SortState): void {
    this.taskListSortService.setOverrideSortState(sortState);
    this.taskListSortService.updateSortState(this.taskListService.selectedTaskType, sortState);
  }

  public setCaseDefinition(definition: {item: {id: string}}): void {
    if (definition.item.id && definition.item.id !== this.taskListService.caseDefinitionKey) {
      this.taskListSortService.resetOverrideSortState();
      this.loadingTasks$.next(true);
      this.taskListService.setCaseDefinitionKey(definition.item.id);
      if (definition.item.id !== this.ALL_CASES_ID) {
        this.quickSearchService.initParams(definition.item.id);
      }
      this.taskListPaginationService.loadPageSizeForCaseDefinition(definition.item.id);
    }
  }

  public reload(silent = false): void {
    if (!silent) this.enableLoadingAnimation();

    this._reload$.next(!this._reload$.getValue());
  }

  public onAutoRefreshChange(autoRefresh: boolean): void {
    this.taskListRefreshService.setAutoRefresh(autoRefresh);

    // Catch up on changes missed while off
    if (autoRefresh) this.reload(true);
  }

  public onRefreshTasksClick(event: MouseEvent): void {
    // Mouse click (detail > 0): drop focus; keyboard keeps it
    if (event.detail > 0) (event.currentTarget as HTMLElement).blur();

    if (this.$refreshing()) return;

    this._refreshStartedAt = Date.now();
    this.$refreshing.set(true);
    this.reload(true);
  }

  private endRefreshing(): void {
    if (!this.$refreshing()) return;

    const remaining = this.MIN_REFRESHING_MS - (Date.now() - this._refreshStartedAt);

    if (this._refreshEndTimeout) clearTimeout(this._refreshEndTimeout);
    this._refreshEndTimeout = setTimeout(() => {
      this._refreshEndTimeout = null;
      this.$refreshing.set(false);
    }, Math.max(0, remaining));
  }

  public search(searchFieldValues: SearchFieldValues): void {
    if (!searchFieldValues) return;

    this.taskListSearchService.setSearchFieldValues(searchFieldValues);
  }

  public onSaveSearchEvent(searchFieldValues: SearchFieldValues): void {
    combineLatest([
      this.taskListSortService.sortStringForCurrentTaskType$,
      this.selectedTaskType$,
    ])
      .pipe(take(1))
      .subscribe(([sort, selectedTaskType]) => {
        const params: {[key: string]: string} = {};
        if (searchFieldValues && Object.keys(searchFieldValues).length > 0) {
          params['search'] = btoa(JSON.stringify(searchFieldValues));
        }
        if (selectedTaskType) {
          params['selectedTaskType'] = selectedTaskType;
        }
        if (sort) {
          params['sort'] = sort;
        }
        this.quickSearchStateService.openModal(params);
      });
  }

  public onViewUpdateEvent(hiddenColumns: ListHiddenColumn[]): void {
    this.taskListColumnService.saveHiddenColumns(hiddenColumns);
  }

  public onQuickSearchEvent(queryPath: string): void {
    const queryParams = Object.fromEntries(new URLSearchParams(queryPath));

    if (queryParams['search']) {
      const searchFieldValues = JSON.parse(atob(queryParams['search'])) as SearchFieldValues;
      this.setSearchFieldValuesSubject$.next(searchFieldValues);
      this.taskListSearchService.setSearchFieldValues(searchFieldValues);
    } else {
      this.clearSearchFieldValuesSubject$.next(null);
      this.taskListSearchService.setSearchFieldValues({});
    }

    if (queryParams['selectedTaskType']) {
      this.taskListService.setSelectedTaskType(queryParams['selectedTaskType'] as TaskListTab);
    }

    if (queryParams['sort']) {
      const stateFromSortString = this.taskListSortService.getSortStateFromSortString(
        queryParams['sort']
      );
      if (stateFromSortString) this.taskListSortService.setOverrideSortState(stateFromSortString);
    }
  }

  private updateTaskListPaginationAfterResponse(newCollectionSize: number): void {
    this.taskListPaginationService.paginationForCurrentTaskType$
      .pipe(take(1))
      .subscribe(currentPagination => {
        this.taskListPaginationService.updateTaskPagination(this.taskListService.selectedTaskType, {
          collectionSize: Number(newCollectionSize),
          page: this.taskListPaginationService.getLastAvailablePage(
            currentPagination.page,
            currentPagination.size,
            newCollectionSize
          ),
        });
      });
  }

  private setVisibleTabs(): void {
    const configuredTabs =
      this.configService.config?.visibleTaskListTabs || this._DEFAULT_TASK_LIST_TABS;

    this.teamsApiService.getCurrentUserTeams().subscribe(teams => {
      const tabs =
        teams.length > 0
          ? configuredTabs
          : configuredTabs.filter(tab => tab !== TaskListTab.TEAM);

      this.visibleTabs$.next(tabs);

      const urlTab = this.taskListQueryParamService.getTaskListQueryParams()?.selectedTaskType;
      this.taskListService.setSelectedTaskType(
        urlTab && tabs.includes(urlTab) ? urlTab : tabs[0]
      );
    });
  }

  private disableLoadingAnimation(): void {
    this._enableLoadingAnimation$.next(false);
  }

  private enableLoadingAnimation(): void {
    this._enableLoadingAnimation$.next(true);
  }

  private getTaskListParams(
    paginationForSelectedTaskType: TaskPageParams,
    sortStringForSelectedTaskType: string,
    selectedTaskType: TaskListTab,
    caseDefinitionKey: string,
    enableLoadingAnimation: boolean,
    reload: boolean,
    otherFilters?: TaskListOtherFilters
  ): TaskListParams {
    const params = {
      ...paginationForSelectedTaskType,
      ...(sortStringForSelectedTaskType && {sort: sortStringForSelectedTaskType}),
    };

    delete params.collectionSize;

    return {
      params: {
        reload,
        selectedTaskType,
        params,
        ...(caseDefinitionKey &&
          caseDefinitionKey !== this.ALL_CASES_ID && {caseDefinitionKey: caseDefinitionKey}),
        ...(otherFilters && {otherFilters}),
      },
      enableLoadingAnimation,
    };
  }

  private getTaskListPermissionsRequest(
    tasksResult: Page<Task> | Page<SpecifiedTask>,
    isSpecified: boolean
  ) {
    const taskResults = tasksResult.content;
    const hasTaskResults = Array.isArray(taskResults) && taskResults.length > 0;

    return combineLatest([
      of(isSpecified),
      of(tasksResult),
      hasTaskResults
        ? combineLatest(
            taskResults.map(task =>
              this.permissionService.requestPermission(CAN_VIEW_TASK_PERMISSION, {
                resource: TASK_DETAIL_PERMISSION_RESOURCE.task,
                identifier: !isSpecified ? (task as Task).id : (task as SpecifiedTask).id,
              })
            )
          )
        : of(null),
      hasTaskResults
        ? combineLatest(
            taskResults.map(task =>
              this.permissionService.requestPermission(CAN_VIEW_CASE_PERMISSION, {
                resource: TASK_DETAIL_PERMISSION_RESOURCE.jsonSchemaDocument,
                identifier: (task as Task).caseDocumentId || task.businessKey,
              })
            )
          )
        : of(null),
    ]);
  }

  private mapTasksForList(
    isSpecified: boolean,
    tasks: Page<Task> | Page<SpecifiedTask>,
    canViewTaskPermissions: boolean[] | null,
    canViewCasePermissions: boolean[] | null
  ): Task[] | MappedSpecifiedTask[] {
    const MOMENT_FORMAT = 'DD MMM YYYY HH:mm';

    if (isSpecified) {
      const tagColumnKeys = this.taskListColumnService.getTagColumnKeys();

      return (tasks as Page<SpecifiedTask>).content.map((specifiedTask, specifiedTaskIndex) =>
        specifiedTask.items.reduce(
          (acc, curr) =>
            ({
              id: specifiedTask.id,
              businessKey: specifiedTask.businessKey,
              caseDocumentId: specifiedTask.caseDocumentId,
              processInstanceId: specifiedTask.processInstanceId,
              name: specifiedTask.name,
              isOpened: specifiedTask.isOpened,
              ...(moment(specifiedTask.created).isValid() && {
                created: moment(specifiedTask.created).format(MOMENT_FORMAT),
              }),
              ...(canViewTaskPermissions && {locked: !canViewTaskPermissions[specifiedTaskIndex]}),
              ...(canViewCasePermissions && {
                caseLocked: !canViewCasePermissions[specifiedTaskIndex],
              }),
              ...acc,
              [curr.key]: tagColumnKeys.includes(curr.key)
                ? this.mapCaseTagsToCarbonTags(curr.value)
                : curr.value,
            }) as MappedSpecifiedTask,
          {}
        )
      ) as MappedSpecifiedTask[];
    }

    return (tasks as Page<Task>)?.content?.map((task, taskIndex) => {
      const createdDate = moment(task.created);
      const dueDate = moment(task.due);
      const taskCopy = {...task};

      if (task.due && dueDate.isValid()) taskCopy.due = dueDate.format(MOMENT_FORMAT);
      if (createdDate.isValid()) taskCopy.created = createdDate.format(MOMENT_FORMAT);
      if (canViewTaskPermissions) taskCopy.locked = !canViewTaskPermissions[taskIndex];
      if (canViewCasePermissions) taskCopy.caseLocked = !canViewCasePermissions[taskIndex];

      return taskCopy;
    }) as Task[];
  }

  private mapCaseTagsToCarbonTags(value: unknown): CarbonTag[] | unknown {
    if (!Array.isArray(value)) return value;

    return value.map((tag: CaseTag) => ({
      content: tag.title,
      type: CaseTagsUtils.getTagTypeFromCaseTagColor(tag.color),
    }));
  }

  private setParamsFromQueryParams(): void {
    const decodedParams = this.taskListQueryParamService.getTaskListQueryParams();

    if (decodedParams.caseDefinitionKey) {
      this.taskListService.setCaseDefinitionKey(decodedParams.caseDefinitionKey);
      this._selectedCaseDefinitionId$.next(decodedParams.caseDefinitionKey);
      if (decodedParams.caseDefinitionKey !== this.ALL_CASES_ID) {
        this.quickSearchService.initParams(decodedParams.caseDefinitionKey);
      }
      this.taskListPaginationService.loadPageSizeForCaseDefinition(decodedParams.caseDefinitionKey);
    }

    if (decodedParams.otherFilters?.length > 0) {
      const searchFieldValues = this.taskListSearchService.mapOtherFilterToSearchValues(
        decodedParams.otherFilters
      );
      this.setSearchFieldValuesSubject$.next(searchFieldValues);
    } else {
      this.clearSearchFieldValuesSubject$.next(null);
    }

    if (decodedParams.selectedTaskType)
      this.taskListService.setSelectedTaskType(decodedParams.selectedTaskType);

    if (decodedParams.params?.sort) {
      const stateFromSortString = this.taskListSortService.getSortStateFromSortString(
        decodedParams.params.sort
      );
      if (stateFromSortString) this.taskListSortService.setOverrideSortState(stateFromSortString);
    }

    if (decodedParams.params)
      this.taskListPaginationService.updateTaskPagination(
        this.taskListService.selectedTaskType,
        decodedParams.params
      );
  }
}
