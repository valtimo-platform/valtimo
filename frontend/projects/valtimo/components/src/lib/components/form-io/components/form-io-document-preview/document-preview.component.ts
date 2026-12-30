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

import {
  ChangeDetectorRef,
  Component,
  EventEmitter,
  Input,
  OnDestroy,
  OnInit,
  Output,
} from '@angular/core';
import {CommonModule} from '@angular/common';
import {HttpClient, HttpErrorResponse, HttpResponse} from '@angular/common/http';
import {DomSanitizer} from '@angular/platform-browser';
import {TranslateModule} from '@ngx-translate/core';
import {ButtonModule, LoadingModule} from 'carbon-components-angular';
import {ConfigService} from '@valtimo/shared';
import {DownloadService} from '@valtimo/resource';
import {Observable, Subscription, catchError, map, of, switchMap, throwError} from 'rxjs';
import {FormioCustomComponent} from '../../../../modules';
import {
  DocumentPreviewError,
  DocumentPreviewItem,
  DocumentPreviewKind,
  DocumentPreviewLoadMode,
  DocumentPreviewSource,
} from './document-preview.models';

const DEFAULT_HEIGHT = 680;
const MIN_HEIGHT = 200;
const IMAGE_EXTENSIONS = ['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp', 'bmp'];

/**
 * Shows a preview of a document whose location is prefilled into the component value: either a
 * download URL (for example the `downloadUrl` process variable that the Documenten API plugin sets)
 * or the value of an upload field (file objects with a temporary `resourceId`). Display only: the
 * backend drops the value on submit, see `FormIoFormDefinition.DISPLAY_ONLY_COMPONENT_TYPES`.
 *
 * Files are only fetched from the Valtimo backend, through `HttpClient`, so the user's access token
 * is never sent to another host and the backend checks access to the case.
 */
@Component({
  selector: 'valtimo-document-preview',
  standalone: true,
  imports: [CommonModule, TranslateModule, ButtonModule, LoadingModule],
  templateUrl: './document-preview.component.html',
  styleUrls: ['./document-preview.component.scss'],
})
export class FormIoDocumentPreviewComponent
  implements FormioCustomComponent<unknown>, OnInit, OnDestroy
{
  @Input() public disabled = false;
  @Input() public sourceKey = '';
  @Input() public buttonLabel = '';
  @Output() public readonly valueChange = new EventEmitter<unknown>();

  @Input() public set loadMode(mode: DocumentPreviewLoadMode | string | null | undefined) {
    this._loadMode = mode === 'button' ? 'button' : 'auto';
  }

  public get loadMode(): DocumentPreviewLoadMode {
    return this._loadMode;
  }

  @Input() public set height(height: number | string | null | undefined) {
    const parsed = Number(height);
    this._height = Number.isFinite(parsed) && parsed > 0 ? Math.max(parsed, MIN_HEIGHT) : DEFAULT_HEIGHT;
  }

  public get height(): number {
    return this._height;
  }

  @Input() public set value(value: unknown) {
    const signature = this.signatureOf(value);
    if (signature === this.valueSignature) {
      return;
    }
    this.valueSignature = signature;
    this._value = value;
    if (this.initialized) {
      this.reset();
    }
  }

  public get value(): unknown {
    return this._value;
  }

  public items: DocumentPreviewItem[] = [];
  public loadRequested = false;

  private _loadMode: DocumentPreviewLoadMode = 'auto';
  private _height = DEFAULT_HEIGHT;
  private _value: unknown = null;
  private valueSignature = this.signatureOf(null);
  private initialized = false;
  private subscriptions = new Subscription();

  constructor(
    private readonly http: HttpClient,
    private readonly sanitizer: DomSanitizer,
    private readonly configService: ConfigService,
    private readonly downloadService: DownloadService,
    private readonly cdr: ChangeDetectorRef
  ) {}

  public ngOnInit(): void {
    this.initialized = true;
    this.reset();
  }

  public ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
    this.revokeObjectUrls();
  }

  public get showLoadButton(): boolean {
    return this.loadMode === 'button' && this.items.length > 0;
  }

  public onLoadClick(): void {
    this.loadRequested = true;
    this.loadAll();
  }

  public onOpen(item: DocumentPreviewItem): void {
    if (item.downloadUrl) {
      this.downloadService.downloadFile(item.downloadUrl, this.fileNameOf(item)).subscribe();
    }
  }

  public displayName(item: DocumentPreviewItem): string {
    return item.source.name ?? '';
  }

  public errorKey(item: DocumentPreviewItem): string {
    return `documentPreview.error.${item.error ?? 'generic'}`;
  }

  /** Turns the prefilled value into the files to preview. Exposed for tests. */
  public static toSources(value: unknown): DocumentPreviewSource[] {
    if (value === null || value === undefined || value === '') {
      return [];
    }
    if (typeof value === 'string') {
      return [{name: null, url: value, resourceId: null, fallbackUrl: null}];
    }
    const entries = Array.isArray(value) ? value : [value];
    return entries
      .filter(entry => entry !== null && entry !== undefined && entry !== '')
      .map(entry => FormIoDocumentPreviewComponent.toSource(entry));
  }

  private static toSource(entry: unknown): DocumentPreviewSource {
    if (typeof entry === 'string') {
      return {name: null, url: entry, resourceId: null, fallbackUrl: null};
    }
    const file = (entry ?? {}) as Record<string, any>;
    const data = (file['data'] ?? {}) as Record<string, any>;
    const name = file['originalName'] ?? data['name'] ?? file['name'] ?? null;
    const resourceId = data['resourceId'] ?? file['id'] ?? null;
    return {
      name: typeof name === 'string' ? name : null,
      url: null,
      resourceId: resourceId !== null ? String(resourceId) : null,
      fallbackUrl: typeof file['url'] === 'string' ? file['url'] : null,
    };
  }

  private reset(): void {
    this.subscriptions.unsubscribe();
    this.subscriptions = new Subscription();
    this.revokeObjectUrls();
    this.loadRequested = false;
    this.items = FormIoDocumentPreviewComponent.toSources(this._value).map(source => ({
      source,
      state: 'idle',
    }));
    if (this.loadMode === 'auto') {
      this.loadRequested = true;
      this.loadAll();
    }
    this.cdr.markForCheck();
  }

  private loadAll(): void {
    this.items.forEach(item => this.load(item));
  }

  private load(item: DocumentPreviewItem): void {
    if (item.state === 'loading' || item.state === 'ready') {
      return;
    }
    item.state = 'loading';
    item.error = undefined;

    this.subscriptions.add(
      this.resolveDownloadUrl(item.source)
        .pipe(
          switchMap(downloadUrl => {
            item.downloadUrl = downloadUrl;
            return this.http.get(downloadUrl, {responseType: 'blob', observe: 'response'});
          })
        )
        .subscribe({
          next: response => this.show(item, response),
          error: error => this.fail(item, this.toError(error)),
        })
    );
  }

  private resolveDownloadUrl(source: DocumentPreviewSource): Observable<string> {
    if (source.url) {
      const url = this.toBackendUrl(source.url);
      return url ? of(url) : throwError(() => 'unsupportedUrl' as DocumentPreviewError);
    }
    if (!source.resourceId) {
      return throwError(() => 'notAvailable' as DocumentPreviewError);
    }
    return this.http
      .get<{value?: string}>(
        `${this.endpointUri}v1/resource-storage/${encodeURIComponent(source.resourceId)}/metadata/downloadUrl`
      )
      .pipe(
        map(response => response?.value || ''),
        catchError(() => of('')),
        switchMap(storedUrl => {
          const url = this.toBackendUrl(storedUrl) ?? this.toBackendUrl(source.fallbackUrl);
          return url ? of(url) : throwError(() => 'notAvailable' as DocumentPreviewError);
        })
      );
  }

  /** Returns an absolute URL on the Valtimo backend, or null for any other URL. */
  private toBackendUrl(url: string | null | undefined): string | null {
    if (!url) {
      return null;
    }
    const endpointUri = this.endpointUri;
    if (url.startsWith('/api/')) {
      return `${endpointUri}${url.substring('/api/'.length)}`;
    }
    if (url.startsWith(endpointUri)) {
      return url;
    }
    return null;
  }

  private get endpointUri(): string {
    const endpointUri: string = this.configService.config?.valtimoApi?.endpointUri ?? '/api/';
    return endpointUri.endsWith('/') ? endpointUri : `${endpointUri}/`;
  }

  private show(item: DocumentPreviewItem, response: HttpResponse<Blob>): void {
    const blob = response.body;
    if (!blob) {
      this.fail(item, 'notFound');
      return;
    }
    if (!item.source.name) {
      item.source = {...item.source, name: this.fileNameFromHeader(response)};
    }
    const kind = this.kindOf(blob.type, item.source.name);
    const typed =
      kind === 'pdf' && blob.type !== 'application/pdf'
        ? new Blob([blob], {type: 'application/pdf'})
        : blob;

    item.kind = kind;
    if (kind !== 'other') {
      item.objectUrl = URL.createObjectURL(typed);
      item.safeUrl = this.sanitizer.bypassSecurityTrustResourceUrl(item.objectUrl);
    }
    item.state = 'ready';
    this.cdr.markForCheck();
  }

  private fail(item: DocumentPreviewItem, error: DocumentPreviewError): void {
    item.state = 'error';
    item.error = error;
    this.cdr.markForCheck();
  }

  private toError(error: unknown): DocumentPreviewError {
    if (typeof error === 'string') {
      return error as DocumentPreviewError;
    }
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401 || error.status === 403) {
        return 'noAccess';
      }
      if (error.status === 404) {
        return 'notFound';
      }
    }
    return 'generic';
  }

  private kindOf(contentType: string, name: string | null): DocumentPreviewKind {
    const type = (contentType || '').toLowerCase();
    const extension = (name ?? '').split('.').pop()?.toLowerCase() ?? '';
    if (type === 'application/pdf' || extension === 'pdf') {
      return 'pdf';
    }
    if (type.startsWith('image/') || IMAGE_EXTENSIONS.includes(extension)) {
      return 'image';
    }
    return 'other';
  }

  private fileNameFromHeader(response: HttpResponse<Blob>): string | null {
    const disposition = response.headers?.get('Content-Disposition') ?? '';
    const match = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(disposition);
    if (!match) {
      return null;
    }
    try {
      return decodeURIComponent(match[1]);
    } catch {
      return match[1];
    }
  }

  private fileNameOf(item: DocumentPreviewItem): string {
    if (item.source.name) {
      return item.source.name;
    }
    return item.kind === 'pdf' ? 'document.pdf' : 'document';
  }

  private revokeObjectUrls(): void {
    this.items.forEach(item => {
      if (item.objectUrl) {
        URL.revokeObjectURL(item.objectUrl);
      }
    });
  }

  private signatureOf(value: unknown): string {
    try {
      return JSON.stringify(value ?? null);
    } catch {
      return String(value);
    }
  }
}
