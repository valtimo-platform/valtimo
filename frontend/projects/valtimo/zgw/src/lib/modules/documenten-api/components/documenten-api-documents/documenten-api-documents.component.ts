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
import {HttpErrorResponse} from '@angular/common/http';
import {
  Component,
  ElementRef,
  Inject,
  OnDestroy,
  OnInit,
  Optional,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {Filter16, TagGroup16, Upload16} from '@carbon/icons';
import {TranslateModule, TranslateService} from '@ngx-translate/core';
import {PermissionRequest, PermissionService} from '@valtimo/access-control';
import {
  ActionItem,
  CarbonListModule,
  ColumnConfig,
  ConfirmationModalModule,
  DEFAULT_PAGINATION,
  DEFAULT_PAGINATOR_CONFIG,
  DocumentenApiMetadata,
  OverflowMenuComponent,
  Pagination,
  SortState,
  ViewType,
} from '@valtimo/components';
import {CaseSettings, DocumentService} from '@valtimo/document';
import {
  CAN_CREATE_RESOURCE_PERMISSION,
  DownloadService,
  RESOURCE_PERMISSION_RESOURCE,
  UploadProviderService,
} from '@valtimo/resource';
import {UserProviderService} from '@valtimo/security';
import {ConfigService, Direction, GlobalNotificationService} from '@valtimo/shared';
import {ButtonModule, IconModule, IconService} from 'carbon-components-angular';
import {
  BehaviorSubject,
  combineLatest,
  Observable,
  of,
  ReplaySubject,
  Subject,
  Subscription,
  throwError,
} from 'rxjs';
import {catchError, filter, map, retry, shareReplay, switchMap, take, tap} from 'rxjs/operators';
import {
  COLUMN_VIEW_TYPES,
  ConfiguredColumn,
  DOCUMENT_ACTION_ITEM_TOKEN,
  DOCUMENTEN_COLUMN_KEYS,
  DocumentenApiFilePermissions,
  DocumentenApiFilterModel,
  DocumentenApiRelatedFile,
  SupportedDocumentenApiFeatures,
} from '../../models';
import {
  DocumentenApiUploadFieldDefaultValues,
  DocumentenApiUploadFields,
} from '../../models/documenten-api-upload-field.model';
import {
  DocumentenApiColumnService,
  DocumentenApiDocumentService,
  DocumentenApiPreviewService,
  DocumentenApiVersionService,
} from '../../services';
import {DocumentenApiFilterComponent} from '../documenten-api-filter/documenten-api-filter.component';
import {ZGW_DOCUMENTS_TEST_IDS} from '../../../../constants/zgw.test-ids';
import {DocumentenApiMetadataModalComponent} from '../documenten-api-metadata-modal/documenten-api-metadata-modal.component';
import {DocumentenApiPreviewModalComponent} from '../documenten-api-preview-modal/documenten-api-preview-modal.component';

// A confirmed "unsupported" response (no preview plugin configured for this Documenten API) is
// kept distinct from a failed check (network error, backend down, ...) - see previewSupportStatus$.
type PreviewSupportStatus = 'supported' | 'unsupported' | 'error';

const PREVIEW_CHECK_RETRY_COUNT = 3;
const PREVIEW_CHECK_RETRY_DELAY_MS = 2000;

@Component({
  selector: 'valtimo-case-detail-tab-documenten-api-documents',
  templateUrl: './documenten-api-documents.component.html',
  styleUrls: ['./documenten-api-documents.component.scss'],
  standalone: true,
  imports: [
    CommonModule,
    CarbonListModule,
    DocumentenApiMetadataModalComponent,
    ButtonModule,
    IconModule,
    TranslateModule,
    DocumentenApiFilterComponent,
    OverflowMenuComponent,
    ConfirmationModalModule,
    DocumentenApiPreviewModalComponent,
  ],
})
export class CaseDetailTabDocumentenApiDocumentsComponent implements OnInit, OnDestroy {
  @ViewChild('fileInput') fileInput: ElementRef;
  @ViewChild('newVersionInput') newVersionInput: ElementRef;
  @ViewChild('translationTemplate') translationTemplate: TemplateRef<any>;

  private readonly _caseDefinitionKey$ = this.route.params.pipe(
    map(params => params?.caseDefinitionKey ?? ''),
    filter((caseDefinitionKey: string) => !!caseDefinitionKey)
  );
  private readonly _caseSettings$ = this._caseDefinitionKey$.pipe(
    switchMap((caseDefinitionKey: string) =>
      this.documentService.getCaseSettings(caseDefinitionKey)
    )
  );

  public readonly supportedDocumentenApiFeatures$ =
    new BehaviorSubject<SupportedDocumentenApiFeatures | null>(null);

  private readonly _supportedDocumentenApiFeatures$: Observable<SupportedDocumentenApiFeatures> =
    this._caseDefinitionKey$.pipe(
      switchMap(caseDefinitionName =>
        this.documentenApiVersionService.getSupportedApiFeatures(caseDefinitionName)
      ),
      tap(supportedDocumentenApiFeatures =>
        this.supportedDocumentenApiFeatures$.next(supportedDocumentenApiFeatures)
      )
    );

  public readonly fields$: Observable<ColumnConfig[]> = this._caseDefinitionKey$.pipe(
    tap(() => this.fieldsLoading$.next(true)),
    switchMap(caseDefinitionKey =>
      combineLatest([
        this.documentenApiColumnService.getConfiguredColumns(caseDefinitionKey),
        this._supportedDocumentenApiFeatures$,
        this._sort$,
      ])
    ),
    map(([columns, supportedDocumentenApiFeatures, sort]) => {
      const defaultSortColumn: ConfiguredColumn | undefined = columns.find(
        (column: ConfiguredColumn) => !!column.defaultSort
      );
      if (
        !!defaultSortColumn &&
        !sort?.sort &&
        supportedDocumentenApiFeatures.supportsSortableColumns
      ) {
        this._sort$.next({sort: `${defaultSortColumn.key},${defaultSortColumn.defaultSort}`});
      }

      return columns.map((column: ConfiguredColumn) => ({
        key: column.key === DOCUMENTEN_COLUMN_KEYS.BESTANDSOMVANG ? 'size' : column.key,
        label: `zgw.documentColumns.${column.key}`,
        viewType: !COLUMN_VIEW_TYPES[column.key] ? ViewType.TEXT : COLUMN_VIEW_TYPES[column.key],
        ...(COLUMN_VIEW_TYPES[column.key] === ViewType.TEMPLATE && {
          template: this.translationTemplate,
          templateData: {key: column.key},
        }),
        ...(column.key === DOCUMENTEN_COLUMN_KEYS.CREATIEDATUM && {format: 'DD-MM-YYYY'}),
        sortable: column.sortable && supportedDocumentenApiFeatures.supportsSortableColumns,
      }));
    }),
    tap(() => this.fieldsLoading$.next(false))
  );
  public document: DocumentenApiRelatedFile;
  public actionItems: ActionItem[] = [
    {
      label: 'document.preview',
      callback: this.onPreviewActionClick.bind(this),
      disabled$: this.previewDisabled.bind(this),
      hidden$: this.previewHidden.bind(this),
      type: 'normal',
    },
    {
      label: 'document.download',
      callback: this.onDownloadActionClick.bind(this),
      disabled$: this.downloadDisabled.bind(this),
      type: 'normal',
    },
    {
      label: 'document.edit',
      callback: this.onEditMetadata.bind(this),
      disabled$: this.editDisabled.bind(this),
      type: 'normal',
    },
    {
      label: 'document.uploadNewVersion',
      callback: this.onUploadNewVersionActionClick.bind(this),
      disabled$: this.editDisabled.bind(this),
      type: 'normal',
    },
    {
      label: 'document.delete',
      callback: this.onDeleteActionClick.bind(this),
      disabled$: this.deleteDisabled.bind(this),
      type: 'danger',
    },
  ];

  public readonly documentId$: Observable<string> = this.route.params.pipe(
    map(params => params?.documentId),
    filter(documentId => !!documentId)
  );

  public isAdmin: boolean;
  public showZaakLinkWarning: boolean;
  public uploadProcessLinkedSet = false;
  public uploadProcessLinked!: boolean;

  public isEditMode$ = new BehaviorSubject<boolean>(false);

  public readonly acceptedFiles: string | null =
    this.configService?.config?.caseFileUploadAcceptedFiles || null;
  public readonly maxFileSize: number = this.configService?.config?.caseFileSizeUploadLimitMB || 5;

  public readonly fileToBeUploaded$ = new BehaviorSubject<File | null>(null);
  public readonly documentToPreview$ = new BehaviorSubject<DocumentenApiRelatedFile | null>(null);
  public readonly modalDisabled$ = new BehaviorSubject<boolean>(false);
  public readonly showModal$ = new Subject<null>();
  public readonly showPreviewModal$ = new BehaviorSubject<boolean>(false);
  public readonly showUploadModal$ = new BehaviorSubject<boolean>(false);
  public readonly uploadError = signal<string | null>(null);
  public readonly showDeleteConfirmationModal$ = new BehaviorSubject<boolean>(false);
  public readonly showNewVersionModal$ = new BehaviorSubject<boolean>(false);
  public readonly newVersionModalContent = signal<string>('');

  protected readonly testIds = ZGW_DOCUMENTS_TEST_IDS;

  private _documentToReplace: DocumentenApiRelatedFile | null = null;
  private _newVersionFile: File | null = null;

  public readonly uploading$ = new BehaviorSubject<boolean>(false);
  private readonly _itemsLoading$ = new BehaviorSubject<boolean>(true);
  public readonly fieldsLoading$ = new BehaviorSubject<boolean>(true);
  public readonly loading$ = combineLatest([this._itemsLoading$, this.fieldsLoading$]).pipe(
    map(([itemsLoading, fieldsLoading]) => itemsLoading || fieldsLoading)
  );

  public readonly filter$ = new ReplaySubject<DocumentenApiFilterModel | null>();
  public readonly pagination$ = new BehaviorSubject<Pagination>(DEFAULT_PAGINATION);
  private readonly _refetch$ = new BehaviorSubject<null>(null);
  private readonly _sort$ = new ReplaySubject<{sort: string} | null>();
  private readonly valtimoEndpointUri!: string;

  public readonly paginatorConfig = {
    ...DEFAULT_PAGINATOR_CONFIG,
    itemsPerPageOptions: [5, 10, 20, 50, 100],
  };

  public sortState$: Observable<SortState | null> = this._sort$.pipe(
    filter(sortValue => !!sortValue?.sort),
    map(sortValue => this.getSortStateFromSortString(sortValue?.sort))
  );

  public uploadFields$: Observable<DocumentenApiUploadFields> = this.documentId$.pipe(
    switchMap(documentId => this.documentenApiDocumentService.getPrefilledUploadFields(documentId)),
    map(uploadFields =>
      uploadFields.reduce(
        (acc, curr) => ({
          ...acc,
          [curr.key]: {
            key: curr.key,
            defaultValue: curr.defaultValue,
            visible: curr.visible,
            readonly: curr.readonly,
          },
        }),
        {}
      )
    )
  );

  public defaultValues$: Observable<DocumentenApiUploadFieldDefaultValues> =
    this.uploadFields$.pipe(
      map(formFields => ({
        auteur: formFields?.auteur?.defaultValue,
        vertrouwelijkheidaanduiding: formFields?.vertrouwelijkheidaanduiding?.defaultValue,
        beschrijving: formFields?.beschrijving?.defaultValue,
        titel: formFields?.titel?.defaultValue,
        informatieobjecttype: formFields?.informatieobjecttype?.defaultValue,
        bestandsnaam: formFields?.bestandsnaam?.defaultValue,
        taal: formFields?.taal?.defaultValue,
        status: formFields?.status?.defaultValue,
        trefwoorden: formFields?.trefwoorden?.defaultValue
          ?.split(',')
          ?.map(tag => tag.trim())
          ?.filter(tag => !!tag),
      }))
    );

  public hideFields$: Observable<Array<string>> = this.uploadFields$.pipe(
    map(formFields => {
      if (formFields) {
        return Object.keys(formFields).filter(field => !formFields[field]?.visible);
      }
      return [];
    })
  );

  public relatedFiles$: Observable<Array<DocumentenApiRelatedFile>> = combineLatest([
    this.documentId$,
    this.route.queryParamMap,
    this._refetch$,
  ]).pipe(
    tap(() => this._itemsLoading$.next(true)),
    switchMap(([documentId, queryParams]) =>
      combineLatest([
        this.documentenApiDocumentService.getFilteredZakenApiDocuments(
          documentId,
          queryParams['params']
        ),
        this.translateService.stream('key'),
      ])
    ),
    map(([relatedFiles]) => {
      this.pagination$.next({
        ...this.pagination$.getValue(),
        collectionSize: relatedFiles.totalElements,
      });
      const translatedFiles = relatedFiles?.content?.map(file => ({
        ...file,
        createdBy: file.createdBy || this.translateService.instant('list.automaticallyGenerated'),
        size: this.bytesToMegabytes(file.bestandsomvang),
        tags: file.trefwoorden?.map((trefwoord: string) => ({
          content: trefwoord,
        })),
      }));
      return translatedFiles || [];
    }),
    tap(() => {
      this._itemsLoading$.next(false);
    }),
    catchError(() => {
      this.showZaakLinkWarning = true;
      this._itemsLoading$.next(false);
      return of([]);
    }),
    shareReplay({bufferSize: 1, refCount: true})
  );

  public readonly enablePbacDocumentenApiDocuments$: Observable<boolean> =
    this.configService.getFeatureToggleObservable('enablePbacDocumentenApiDocuments');

  public filePermissions$ = new BehaviorSubject<DocumentenApiFilePermissions>({});

  public get filePermissions(): DocumentenApiFilePermissions {
    return this.filePermissions$.getValue();
  }

  public readonly canCreateResource$: Observable<boolean> = this.documentId$.pipe(
    switchMap(documentId =>
      this.getPermission(CAN_CREATE_RESOURCE_PERMISSION, {
        resource: RESOURCE_PERMISSION_RESOURCE.jsonSchemaDocument,
        identifier: documentId,
      })
    )
  );

  private readonly _subscriptions = new Subscription();

  constructor(
    private readonly configService: ConfigService,
    private readonly documentenApiColumnService: DocumentenApiColumnService,
    private readonly documentenApiDocumentService: DocumentenApiDocumentService,
    private readonly documentenApiPreviewService: DocumentenApiPreviewService,
    private readonly documentenApiVersionService: DocumentenApiVersionService,
    private readonly documentService: DocumentService,
    private readonly downloadService: DownloadService,
    private readonly globalNotificationService: GlobalNotificationService,
    private readonly iconService: IconService,
    private readonly permissionService: PermissionService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly translateService: TranslateService,
    private readonly uploadProviderService: UploadProviderService,
    private readonly userProviderService: UserProviderService,
    @Optional()
    @Inject(DOCUMENT_ACTION_ITEM_TOKEN)
    private readonly pluginDocumentActionItems: ActionItem[] | null
  ) {
    this.iconService.register(Filter16);
    this.valtimoEndpointUri = configService.config.valtimoApi.endpointUri;
    // Plugins (e.g. a document-editing plugin) contribute their own row action through the
    // DOCUMENT_ACTION_ITEM_TOKEN multi-provider token instead of this component knowing about them.
    if (this.pluginDocumentActionItems) {
      this.actionItems = [...this.actionItems, ...this.pluginDocumentActionItems];
    }
  }

  public ngOnInit(): void {
    this.setInitialParams();
    this.setUploadProcessLinked();
    this.isUserAdmin();
    this.iconService.registerAll([Filter16, TagGroup16, Upload16]);
    this.registerPermissionSubscriptions();
  }

  public registerPermissionSubscriptions(): void {
    this._subscriptions.add(
      combineLatest([this.relatedFiles$, this.enablePbacDocumentenApiDocuments$]).subscribe(
        ([files, pbacEnabled]) => {
          const permissions: DocumentenApiFilePermissions = {};
          files.forEach(file => {
            permissions[file.fileId] = {
              canView: pbacEnabled ? file.canView !== false : true,
              canModify: pbacEnabled ? file.canModify !== false : true,
              canDelete: pbacEnabled ? file.canDelete !== false : true,
            };
          });
          this.filePermissions$.next(permissions);
        }
      )
    );
  }

  public ngOnDestroy(): void {
    this._subscriptions.unsubscribe();
  }

  public onDeleteActionClick(item: DocumentenApiRelatedFile): void {
    this.document = item;
    this.showDeleteConfirmationModal$.next(true);
  }

  public deleteDocument(): void {
    this.documentId$.pipe(take(1)).subscribe(documentId => {
      this._itemsLoading$.next(true);
      this.documentenApiDocumentService.deleteDocument(this.document, documentId).subscribe({
        next: () => {
          this.refetchDocuments();
        },
        error: () => {
          this._itemsLoading$.next(false);
        },
      });
    });
  }

  public onUploadNewVersionActionClick(item: DocumentenApiRelatedFile): void {
    this._documentToReplace = item;
    this.newVersionInput.nativeElement.click();
  }

  public onNewVersionFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    input.value = '';
    if (!file || !this._documentToReplace) return;

    if (file.size > this.maxFileSize * 1024 * 1024) {
      this.globalNotificationService.showToast({
        title: this.translateService.instant('dropzone.error.tooBig'),
        caption: `${this.translateService.instant('dropzone.maxFileSize')}${this.maxFileSize} MB`,
        type: 'error',
      });
      this.clearNewVersionSelection();
      return;
    }

    this._newVersionFile = file;
    this.newVersionModalContent.set(
      this.translateService.instant('case.documenten.newVersionModal.content', {
        newFileName: file.name,
        currentFileName: this._documentToReplace.bestandsnaam ?? this._documentToReplace.fileName,
      })
    );
    this.showNewVersionModal$.next(true);
  }

  public onNewVersionConfirm(): void {
    const documentToReplace = this._documentToReplace;
    const newVersionFile = this._newVersionFile;
    this.clearNewVersionSelection();
    if (!documentToReplace || !newVersionFile) return;

    this.documentId$.pipe(take(1)).subscribe(documentId => {
      this._itemsLoading$.next(true);
      this.documentenApiDocumentService
        .uploadNewVersion(documentToReplace, newVersionFile, documentId)
        .subscribe({
          next: () => this.refetchDocuments(),
          error: () => this._itemsLoading$.next(false),
        });
    });
  }

  public onNewVersionCancel(): void {
    this.clearNewVersionSelection();
  }

  public bytesToMegabytes(bytes: number | undefined): string {
    if (!bytes) return '';

    const megabytes = bytes / (1024 * 1024);
    if (megabytes < 1) {
      return `${Math.ceil(megabytes * 1000)} KB`;
    } else if (megabytes < 1000) {
      return megabytes.toFixed(2) + ' MB';
    }

    return (megabytes / 1000).toFixed(2) + ' GB';
  }

  public getUploadButtonTooltip(): string {
    if (this.uploadProcessLinkedSet && this.uploadProcessLinked) {
      return 'Upload';
    } else if (this.isAdmin) {
      return 'case.documenten.noProcessLinked.adminRole';
    }

    return 'case.documenten.noProcessLinked.regularUser';
  }

  public isUserAdmin() {
    this.userProviderService
      .getUserSubject()
      .pipe(take(1))
      .subscribe(
        userIdentity => {
          this.isAdmin = userIdentity.roles.includes('ROLE_ADMIN');
        },
        () => {
          this.isAdmin = false;
        }
      );
  }

  public metadataSet(metadata: DocumentenApiMetadata): void {
    this.uploadError.set(null);
    this.uploading$.next(true);

    combineLatest([this.fileToBeUploaded$, this.documentId$])
      .pipe(take(1))
      .pipe(
        tap(([file, documentId]) => {
          if (!file) return;
          if (this.isEditMode$.getValue()) {
            this.documentenApiDocumentService.updateDocument(file, metadata, documentId).subscribe({
              next: () => {
                this.showUploadModal$.next(false);
                this.refetchDocuments();
                this.uploading$.next(false);
                this.fileToBeUploaded$.next(null);
              },
              error: (error: HttpErrorResponse) => {
                this.uploading$.next(false);
                if (error.status === 403) {
                  this.uploadError.set(
                    this.translateService.instant('document.uploadPermissionDenied')
                  );
                } else {
                  this.showUploadModal$.next(false);
                }
              },
            });
          } else {
            this.uploadProviderService
              .uploadFileWithMetadata(file, documentId, metadata)
              .subscribe({
                next: () => {
                  this.showUploadModal$.next(false);
                  this.refetchDocuments();
                  this.filter$.next(null);
                  this.pagination$.next(DEFAULT_PAGINATION);
                  this.uploading$.next(false);
                  this.fileToBeUploaded$.next(null);
                },
                error: (error: HttpErrorResponse) => {
                  this.uploading$.next(false);
                  if (error.status === 403) {
                    this.uploadError.set(
                      this.translateService.instant('document.uploadPermissionDenied')
                    );
                  } else {
                    this.showUploadModal$.next(false);
                  }
                },
              });
          }
        })
      )
      .subscribe();
  }

  public onPreviewActionClick(item: DocumentenApiRelatedFile): void {
    this.previewDocument(item, false);
  }

  public onDownloadActionClick(file: DocumentenApiRelatedFile): void {
    this.downloadDocument(file, true);
  }

  public onEditMetadata(file: File): void {
    this.isEditMode$.next(true);
    this.fileToBeUploaded$.next(file);
    this.showUploadModal$.next(true);
  }

  public closeMetadataModal(): void {
    this.uploadError.set(null);
    this.showUploadModal$.next(false);
  }

  public closePreviewModal(): void {
    this.showPreviewModal$.next(false);
  }

  public onFileSelected(event: any): void {
    this.isEditMode$.next(false);
    this.fileToBeUploaded$.next(event.target.files[0]);
    this.showUploadModal$.next(true);
    this.resetFileInput();
  }

  public onNavigateToCaseAdminClick(): void {
    this._caseSettings$.pipe(take(1)).subscribe((caseSettings: CaseSettings) => {
      this.router.navigate([
        `/case-management/case/${caseSettings.caseDefinitionKey}/version/${caseSettings.caseDefinitionVersionTag}/zgw`,
      ]);
    });
  }

  public onRowClick(event: any): void {
    this.previewDisabled(event)
      .pipe(take(1))
      .subscribe((previewDisabled: boolean) => {
        if (!previewDisabled) {
          this.previewDocument(event, false);
        } else if (this.filePermissions[event.fileId]?.canView) {
          this.downloadDocument(event, false);
        }
      });
  }

  public onPaginationClicked(page: number): void {
    this.pagination$.next({...this.pagination$.getValue(), page});
  }

  public onPaginationSet(size: number): void {
    const {collectionSize, page} = this.pagination$.getValue();
    const resetPage: boolean = Math.ceil(+collectionSize / size) <= +page && +collectionSize > 0;
    this.pagination$.next({...this.pagination$.getValue(), size, ...(resetPage && {page: 1})});
  }

  public onUploadButtonClick(): void {
    this.fileInput.nativeElement.click();
  }

  public onFilterEvent(filter: DocumentenApiFilterModel | null): void {
    this.filter$.next(filter);
    this.pagination$.next({...this.pagination$.getValue(), ...DEFAULT_PAGINATION});
  }

  public onSortChanged(sortState: SortState): void {
    this._sort$.next(
      sortState.isSorting
        ? {
            sort: `${sortState.state.name === 'size' ? DOCUMENTEN_COLUMN_KEYS.BESTANDSOMVANG : sortState.state.name},${sortState.state.direction}`,
          }
        : null
    );
  }

  public refetchDocuments(): void {
    this._refetch$.next(null);
  }

  // The document list of a case (zaak) can contain documents from different Documenten APIs, so
  // checking if the preview feature is supported needs to be done per each file's
  // pluginConfigurationId - this cache just makes sure that, for a given configId, the
  // "is preview supported" HTTP check fires once and is shared by every row (and by both the
  // disabled$ and hidden$ callbacks) instead of once per row per callback.
  //
  // A confirmed "unsupported" response (no preview plugin configured for this Documenten API) is
  // kept distinct from a failed check (network error, backend down, ...): collapsing both into one
  // boolean would silently hide "Preview" on a transient failure, with no way for an
  // already-rendered row to recover other than an unrelated table refetch.
  private readonly canGeneratePreviewCache = new Map<string, Observable<PreviewSupportStatus>>();

  private previewSupportStatus$(pluginConfigurationId: string): Observable<PreviewSupportStatus> {
    if (!this.canGeneratePreviewCache.has(pluginConfigurationId)) {
      this.canGeneratePreviewCache.set(
        pluginConfigurationId,
        this.documentenApiPreviewService
          .canGeneratePreview(pluginConfigurationId)
          .pipe(
            map((supported): PreviewSupportStatus => (supported ? 'supported' : 'unsupported')),
            // A 404 means the documenten-api-preview module isn't deployed on this Valtimo
            // instance at all, which is itself a confirmed "no preview available" - not a
            // transient failure, so it shouldn't go through the retry path below.
            catchError((error: HttpErrorResponse) =>
              error.status === 404
                ? of<PreviewSupportStatus>('unsupported')
                : throwError(() => error)
            ),
            // Retry transient failures a few times before giving up, so a brief blip resolves
            // silently for rows that are already subscribed instead of immediately reading as
            // "unsupported".
            retry({count: PREVIEW_CHECK_RETRY_COUNT, delay: PREVIEW_CHECK_RETRY_DELAY_MS}),
            catchError(() => {
              // Don't cache a failure as "unsupported" - evict so a later row render (e.g. once
              // the backend recovers) checks again instead of permanently treating this
              // Documenten API as having no preview plugin configured.
              this.canGeneratePreviewCache.delete(pluginConfigurationId);
              return of<PreviewSupportStatus>('error');
            }),
            shareReplay(1)
          )
      );
    }

    return this.canGeneratePreviewCache.get(pluginConfigurationId);
  }

  // Only hidden on a confirmed "unsupported" response. On 'error' the action stays visible (and,
  // if the user is otherwise allowed to view the document, enabled) so the user has a way to
  // retry: clicking it attempts the real preview, which is its own, immediate signal of whether it
  // actually works.
  private previewHidden(file: DocumentenApiRelatedFile): Observable<boolean> {
    return this.previewSupportStatus$(file?.pluginConfigurationId).pipe(
      map(status => status === 'unsupported')
    );
  }

  private previewDisabled(file: DocumentenApiRelatedFile): Observable<boolean> {
    return combineLatest([
      this.previewSupportStatus$(file?.pluginConfigurationId),
      this.filePermissions$,
    ]).pipe(
      map(
        ([status, permissions]) =>
          status === 'unsupported' || !permissions[file.fileId]?.canView
      )
    );
  }

  private downloadDisabled(file: DocumentenApiRelatedFile): Observable<boolean> {
    return this.filePermissions$.pipe(map(permissions => !permissions[file.fileId]?.canView));
  }

  private editDisabled(file: DocumentenApiRelatedFile): Observable<boolean> {
    return combineLatest([this.filePermissions$, this.supportedDocumentenApiFeatures$]).pipe(
      map(
        ([permissions, supportedFeatures]) =>
          (file.status === 'definitief' &&
            !supportedFeatures?.supportsUpdatingDefinitiveDocument) ||
          !permissions[file.fileId]?.canModify
      )
    );
  }

  private deleteDisabled(file: DocumentenApiRelatedFile): Observable<boolean> {
    return this.filePermissions$.pipe(map(permissions => !permissions[file.fileId]?.canDelete));
  }

  private downloadDocument(relatedFile: DocumentenApiRelatedFile, forceDownload: boolean): void {
    this.documentId$.pipe(take(1)).subscribe(documentId => {
      this.downloadService.downloadFile(
        `${this.valtimoEndpointUri}v1/zaken-api/${relatedFile.pluginConfigurationId}/case-document/${documentId}/files/${relatedFile.fileId}/download`,
        relatedFile.bestandsnaam ?? '',
        forceDownload
      );
    });
  }

  private previewDocument(item: DocumentenApiRelatedFile, forceDownload: boolean): void {
    // Display preview model.
    this.documentToPreview$.next(item);
    this.showPreviewModal$.next(true);
  }

  private openQueryParamsSubscription(): void {
    this._subscriptions.add(
      combineLatest([
        this._caseDefinitionKey$,
        this.documentId$,
        this.filter$,
        this._sort$,
        this.pagination$,
      ]).subscribe(([definitionName, documentId, filter, sort, pagination]) => {
        const {size, page} = pagination;
        this.router.navigate([`/cases/${definitionName}/document/${documentId}/documents`], {
          queryParams: {...filter, ...sort, size, page: page - 1},
        });
      })
    );
  }

  private clearNewVersionSelection(): void {
    this._documentToReplace = null;
    this._newVersionFile = null;
  }

  private resetFileInput(): void {
    this.fileInput.nativeElement.value = '';
  }

  private setUploadProcessLinked(): void {
    this._caseDefinitionKey$
      .pipe(
        switchMap(caseDefinitionKey =>
          this.uploadProviderService.checkUploadProcessLink(caseDefinitionKey)
        ),
        take(1),
        tap(() => {
          this.uploadProcessLinkedSet = true;
        })
      )
      .subscribe((linked: boolean) => {
        this.uploadProcessLinked = linked;
      });
  }

  private setInitialParams(): void {
    this.route.queryParamMap
      .pipe(
        take(1),
        map(queryParams => {
          const {sort, size, page, ...filter} = queryParams['params'];
          return {sort, filter, size, page};
        })
      )
      .subscribe(({filter, sort, size, page}) => {
        this._sort$.next({sort});
        this.filter$.next(filter);
        this.pagination$.next({
          ...this.pagination$.getValue(),
          size: +size,
          page: +(page ?? 0) + 1,
        });
        this.openQueryParamsSubscription();
      });
  }

  private getSortStateFromSortString(sortString?: string): SortState | null {
    const splitString = sortString && sortString.split(',');
    if (splitString && splitString?.length > 1) {
      return {
        isSorting: true,
        state: {
          name: splitString[0],
          direction: splitString[1] as Direction,
        },
      };
    }

    return null;
  }

  private getPermission(permissionRequest: PermissionRequest, context?: any): Observable<boolean> {
    return this.enablePbacDocumentenApiDocuments$.pipe(
      switchMap(enabled => {
        if (!enabled) {
          return of(true);
        }
        return this.permissionService.requestPermission(permissionRequest, context);
      })
    );
  }
}
