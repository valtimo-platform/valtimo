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
import {HttpClient, HttpParams} from '@angular/common/http';
import {Injectable} from '@angular/core';
import {BaseApiService, ConfigService, Page} from '@valtimo/shared';
import {Observable} from 'rxjs';
import {DocumentenApiRelatedFile} from '../models';
import {DocumentenApiUploadField} from '../models/documenten-api-upload-field.model';

@Injectable({
  providedIn: 'root',
})
export class DocumentenApiDocumentService extends BaseApiService {
  constructor(
    protected readonly httpClient: HttpClient,
    protected readonly configService: ConfigService
  ) {
    super(httpClient, configService);
  }

  public getFilteredZakenApiDocuments(
    documentId: string,
    paramsMap?: any
  ): Observable<Page<DocumentenApiRelatedFile>> {
    const params = new HttpParams({fromObject: paramsMap});

    return !!paramsMap
      ? this.httpClient.get<Page<DocumentenApiRelatedFile>>(
          this.getApiUrl(`/v2/zaken-api/document/${documentId}/files`),
          {params}
        )
      : this.httpClient.get<Page<DocumentenApiRelatedFile>>(
          this.getApiUrl(`/v2/zaken-api/document/${documentId}/files`)
        );
  }

  public updateDocument(file: any, metadata: any, caseDocumentId: string): Observable<void> {
    return this.httpClient.put<void>(
      this.getApiUrl(
        `/v1/zaken-api/${file.pluginConfigurationId}/case-document/${caseDocumentId}/files/${file.fileId}`
      ),
      metadata
    );
  }

  public uploadNewVersion(
    relatedFile: DocumentenApiRelatedFile,
    newFile: File,
    caseDocumentId: string
  ): Observable<DocumentenApiRelatedFile> {
    const formData = new FormData();
    formData.append('file', newFile, newFile.name);

    return this.httpClient.post<DocumentenApiRelatedFile>(
      this.getApiUrl(
        `/v1/zaken-api/${relatedFile.pluginConfigurationId}/case-document/${caseDocumentId}/files/${relatedFile.fileId}/versions`
      ),
      formData
    );
  }

  public deleteDocument(
    file: DocumentenApiRelatedFile,
    caseDocumentId: string
  ): Observable<DocumentenApiRelatedFile[]> {
    return this.httpClient.delete<DocumentenApiRelatedFile[]>(
      this.getApiUrl(
        `/v1/zaken-api/${file.pluginConfigurationId}/case-document/${caseDocumentId}/files/${file.fileId}`
      )
    );
  }

  public getPrefilledUploadFields(documentId: string): Observable<DocumentenApiUploadField[]> {
    return this.httpClient.get<DocumentenApiUploadField[]>(
      this.getApiUrl(`/v1/document/${documentId}/zgw-document/upload-field`)
    );
  }

  public getUploadFields(caseDefinitionName: string): Observable<Array<DocumentenApiUploadField>> {
    return this.httpClient.get<Array<DocumentenApiUploadField>>(
      this.getApiUrl(
        `/management/v1/case-definition/${caseDefinitionName}/zgw-document/upload-field`
      )
    );
  }

  public updateUploadField(
    caseDefinitionName: string,
    uploadField: DocumentenApiUploadField
  ): Observable<void> {
    return this.httpClient.put<void>(
      this.getApiUrl(
        `/management/v1/case-definition/${caseDefinitionName}/zgw-document/upload-field`
      ),
      uploadField
    );
  }
}
