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

import {ComponentFixture, TestBed} from '@angular/core/testing';
import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TranslateModule} from '@ngx-translate/core';
import {ConfigService} from '@valtimo/shared';
import {DownloadService} from '@valtimo/resource';
import {of} from 'rxjs';
import {FormIoDocumentPreviewComponent} from './document-preview.component';

const API = 'http://localhost:8080/api/';
const DOWNLOAD_URL = '/api/v1/documenten-api/plugin-1/files/doc-1/download';
const UPLOADED_FILE = {
  originalName: 'aanvraag.pdf',
  storage: 'openZaak',
  url: '/api/v1/resource/temp-1/download',
  data: {resourceId: 'temp-1', name: 'aanvraag.pdf'},
};

describe('FormIoDocumentPreviewComponent', () => {
  let fixture: ComponentFixture<FormIoDocumentPreviewComponent>;
  let component: FormIoDocumentPreviewComponent;
  let http: HttpTestingController;
  let downloadService: jasmine.SpyObj<DownloadService>;

  const pdf = () => new Blob(['%PDF-1.4'], {type: 'application/pdf'});
  const host = () => fixture.nativeElement as HTMLElement;

  beforeEach(async () => {
    downloadService = jasmine.createSpyObj<DownloadService>('DownloadService', ['downloadFile']);
    downloadService.downloadFile.and.returnValue(of(null));

    await TestBed.configureTestingModule({
      imports: [FormIoDocumentPreviewComponent, TranslateModule.forRoot()],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {provide: ConfigService, useValue: {config: {valtimoApi: {endpointUri: API}}}},
        {provide: DownloadService, useValue: downloadService},
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(FormIoDocumentPreviewComponent);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  describe('toSources', () => {
    it('reads a download URL from a string', () => {
      expect(FormIoDocumentPreviewComponent.toSources(DOWNLOAD_URL)).toEqual([
        {name: null, url: DOWNLOAD_URL, resourceId: null, fallbackUrl: null},
      ]);
    });

    it('reads the resource id, name and own URL of uploaded files', () => {
      expect(FormIoDocumentPreviewComponent.toSources([UPLOADED_FILE])).toEqual([
        {
          name: 'aanvraag.pdf',
          url: null,
          resourceId: 'temp-1',
          fallbackUrl: '/api/v1/resource/temp-1/download',
        },
      ]);
    });

    it('accepts a single file object', () => {
      expect(FormIoDocumentPreviewComponent.toSources(UPLOADED_FILE).length).toBe(1);
    });

    it('returns nothing for empty values', () => {
      expect(FormIoDocumentPreviewComponent.toSources(null)).toEqual([]);
      expect(FormIoDocumentPreviewComponent.toSources('')).toEqual([]);
      expect(FormIoDocumentPreviewComponent.toSources([])).toEqual([]);
    });
  });

  it('shows a placeholder without a value', () => {
    fixture.detectChanges();

    expect(host().querySelector('.document-preview__placeholder')).not.toBeNull();
    expect(host().querySelector('object')).toBeNull();
  });

  it('loads a download URL from a process variable right away', () => {
    component.value = DOWNLOAD_URL;
    fixture.detectChanges();

    const request = http.expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`);
    expect(request.request.responseType).toBe('blob');
    request.flush(pdf());
    fixture.detectChanges();

    expect(host().querySelector('object.document-preview__frame')).not.toBeNull();
  });

  it('looks up the stored download URL of an uploaded file', () => {
    component.value = [UPLOADED_FILE];
    fixture.detectChanges();

    http
      .expectOne(`${API}v1/resource-storage/temp-1/metadata/downloadUrl`)
      .flush({value: DOWNLOAD_URL});
    http.expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`).flush(pdf());
    fixture.detectChanges();

    expect(host().querySelector('object.document-preview__frame')).not.toBeNull();
    expect(host().querySelector('.document-preview__name')?.textContent).toContain('aanvraag.pdf');
  });

  it("falls back to the file's own URL when no download URL is stored", () => {
    component.value = [UPLOADED_FILE];
    fixture.detectChanges();

    http.expectOne(`${API}v1/resource-storage/temp-1/metadata/downloadUrl`).flush({value: ''});
    http.expectOne(`${API}v1/resource/temp-1/download`).flush(pdf());
    fixture.detectChanges();

    expect(host().querySelector('object.document-preview__frame')).not.toBeNull();
  });

  it('never fetches a URL outside the Valtimo backend', () => {
    component.value = 'https://openzaak.example.com/documenten/api/v1/enkelvoudiginformatieobjecten/1';
    fixture.detectChanges();

    http.expectNone(() => true);
    expect(component.items[0].error).toBe('unsupportedUrl');
    expect(host().querySelector('.document-preview__error')).not.toBeNull();
  });

  it('reports a missing access right', () => {
    component.value = DOWNLOAD_URL;
    fixture.detectChanges();

    http
      .expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`)
      .flush(new Blob(), {status: 403, statusText: 'Forbidden'});
    fixture.detectChanges();

    expect(component.items[0].error).toBe('noAccess');
  });

  it('waits for a click in button mode', () => {
    component.loadMode = 'button';
    component.buttonLabel = 'Geef beschikking weer';
    component.value = DOWNLOAD_URL;
    fixture.detectChanges();

    http.expectNone(`${API}v1/documenten-api/plugin-1/files/doc-1/download`);
    const button = host().querySelector('.document-preview__actions button') as HTMLButtonElement;
    expect(button.textContent).toContain('Geef beschikking weer');

    button.click();
    fixture.detectChanges();

    http.expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`).flush(pdf());
    fixture.detectChanges();

    expect(button.disabled).toBeTrue();
    expect(host().querySelector('object.document-preview__frame')).not.toBeNull();
  });

  it('does not reload when the same value is set again', () => {
    component.value = DOWNLOAD_URL;
    fixture.detectChanges();
    http.expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`).flush(pdf());

    component.value = DOWNLOAD_URL;
    fixture.detectChanges();

    http.expectNone(`${API}v1/documenten-api/plugin-1/files/doc-1/download`);
  });

  it('opens the document through the download service', () => {
    component.value = DOWNLOAD_URL;
    fixture.detectChanges();
    http.expectOne(`${API}v1/documenten-api/plugin-1/files/doc-1/download`).flush(pdf());
    fixture.detectChanges();

    (host().querySelector('.document-preview__item-header button') as HTMLButtonElement).click();

    expect(downloadService.downloadFile).toHaveBeenCalledWith(
      `${API}v1/documenten-api/plugin-1/files/doc-1/download`,
      'document.pdf'
    );
  });
});
