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
import {HttpClient, HttpHeaders, HttpParams, HttpResponse} from '@angular/common/http';
import {Injectable} from '@angular/core';
import {
  BaseApiService,
  ConfigService,
  InterceptorSkip,
  InterceptorSkipHeader,
} from '@valtimo/shared';
import {Page} from '@valtimo/document';
import {map, Observable} from 'rxjs';
import {CaseListItem} from '../models';
import {CaseVersionListItem} from '../models/case-version-list.model';
import {
  CaseDefinition,
  CaseDefinitionConfigurationIssue,
  BuildingBlockFinalizationPreview,
  BuildingBlockReference,
  CaseDefinitionFinalizationCheckResult,
  FinalizeBuildingBlocksResult,
  CaseDefinitionImportPreview,
  DanglingPluginConfiguration,
  DraftVersion,
} from '../models/case-deployment.model';

@Injectable({
  providedIn: 'root',
})
export class CaseManagementService extends BaseApiService {
  constructor(
    protected readonly httpClient: HttpClient,
    protected readonly configService: ConfigService
  ) {
    super(httpClient, configService);
  }

  public getCaseDefinitions(params: any): Observable<Page<CaseListItem>> {
    return this.httpClient.get<Page<CaseListItem>>(
      this.getApiUrl('management/v1/case-definition'),
      {params}
    );
  }

  public getCaseDefinitionVersions(caseDefinitionKey: string): Observable<any[]> {
    return this.httpClient.get<any[]>(
      this.getApiUrl(`management/v1/case-definition/${caseDefinitionKey}/version`),
      {
        params: {size: 100},
      }
    );
  }

  public createDraftVersion(payload: DraftVersion): Observable<any[]> {
    return this.httpClient.post<any[]>(
      this.getApiUrl(`management/v1/case-definition/draft`),
      payload
    );
  }

  public isDraftVersion(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<boolean> {
    return this.httpClient
      .get<CaseDefinition>(
        this.getApiUrl(
          `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}`
        ),
        {
          headers: new HttpHeaders().set(InterceptorSkip, '403'),
        }
      )
      .pipe(map(caseDefinition => !caseDefinition.final));
  }

  public getGlobalActiveCase(caseDefinitionKey: string): Observable<any> {
    return this.httpClient.get<any[]>(
      this.getApiUrl(`management/v1/case-definition/${caseDefinitionKey}`),
      {headers: new HttpHeaders().set(InterceptorSkip, '404')}
    );
  }

  public setGlobalActiveCaseVersion(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<any[]> {
    return this.httpClient.post<any[]>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/active`
      ),
      {}
    );
  }

  public getAllCaseVersions(params: any): Observable<Page<CaseVersionListItem>> {
    return this.httpClient.get<Page<CaseVersionListItem>>(
      this.getApiUrl(`management/v1/case-definition`),
      // Without an explicit sort the endpoint orders on name first, which scatters the versions
      // of a key whenever one of them was renamed.
      {params: {sort: 'id.versionTag,desc', ...params, allVersions: true}}
    );
  }

  public finalizeDraftCaseVersion(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<any[]> {
    return this.httpClient.post<any[]>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/finalize`
      ),
      {}
    );
  }

  public deleteDraftCaseVersion(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<null> {
    return this.httpClient.delete<null>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}`
      )
    );
  }

  public getCaseDefinition(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<CaseDefinition> {
    return this.httpClient.get<CaseDefinition>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}`
      ),
      {
        headers: new HttpHeaders().set(InterceptorSkip, '403'),
      }
    );
  }

  public previewImport(file: FormData): Observable<CaseDefinitionImportPreview> {
    return this.httpClient.post<CaseDefinitionImportPreview>(
      this.getApiUrl('management/v1/case/import/preview'),
      file,
      {headers: new HttpHeaders().set(InterceptorSkip, '400')}
    );
  }

  public importDocumentDefinitionZip(
    file: FormData,
    key?: string,
    name?: string,
    pluginConfigurationMappings?: Record<string, string | null>
  ): Observable<HttpResponse<Blob>> {
    let params = new HttpParams();
    if (key) params = params.set('key', key);
    if (name) params = params.set('name', name);
    if (pluginConfigurationMappings) {
      file.set(
        'pluginConfigurationMappings',
        new Blob([JSON.stringify(pluginConfigurationMappings)], {type: 'application/json'})
      );
    }
    return this.httpClient.post<HttpResponse<Blob>>(
      this.getApiUrl('management/v1/case/import'),
      file,
      {params}
    );
  }

  public exportDocumentDefinition(
    caseDefinitionKey: string,
    caseDefinitionVersionTag = '0'
  ): Observable<HttpResponse<Blob>> {
    return this.httpClient.get<Blob>(
      this.getApiUrl(
        `management/v1/case/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/export`
      ),
      {observe: 'response', responseType: 'blob' as 'json', headers: InterceptorSkipHeader}
    );
  }

  public getConfigurationIssues(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<CaseDefinitionConfigurationIssue[]> {
    return this.httpClient.get<CaseDefinitionConfigurationIssue[]>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/configuration-issues`
      )
    );
  }

  public getDanglingPluginConfigurations(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<DanglingPluginConfiguration[]> {
    return this.httpClient.get<DanglingPluginConfiguration[]>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/dangling-plugin-configurations`
      )
    );
  }

  public resolvePluginConfigurationMappings(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string,
    mappings: Record<string, string>
  ): Observable<void> {
    return this.httpClient.put<void>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/plugin-configuration-mappings`
      ),
      mappings
    );
  }

  public getBuildingBlockFinalizationPreview(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<BuildingBlockFinalizationPreview> {
    return this.httpClient.get<BuildingBlockFinalizationPreview>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/building-block/finalization-preview`
      ),
      {headers: InterceptorSkipHeader}
    );
  }

  public finalizeBuildingBlocks(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string,
    buildingBlocks: BuildingBlockReference[]
  ): Observable<FinalizeBuildingBlocksResult> {
    return this.httpClient.post<FinalizeBuildingBlocksResult>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/building-block/finalize`
      ),
      {buildingBlocks},
      {headers: InterceptorSkipHeader}
    );
  }

  public getCaseDefinitionFinalizationCheck(
    caseDefinitionKey: string,
    caseDefinitionVersionTag: string
  ): Observable<CaseDefinitionFinalizationCheckResult> {
    return this.httpClient.get<CaseDefinitionFinalizationCheckResult>(
      this.getApiUrl(
        `management/v1/case-definition/${caseDefinitionKey}/version/${caseDefinitionVersionTag}/finalizable`
      )
    );
  }
}
