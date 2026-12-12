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

import {Injectable, Injector} from '@angular/core';
import {Observable, of} from 'rxjs';
import {map} from 'rxjs/operators';
import {HttpClient} from '@angular/common/http';
import {ConfigService} from '@valtimo/shared';
import {DocumentenApiManagementAllVersions, DocumentenApiVersionDetails} from '../models';

const OBJECT_INFORMATIE_OBJECT_ACTIONS = [
  'link-document-to-object',
  'link-document-to-case-object',
  'delete-document-link',
];
const TREFWOORDEN_ACTIONS = ['add-document-trefwoord'];

export function documentenApiActionFilterFunction(
  pluginConfigurationProperties: {[key: string]: any},
  functionKey: string,
  injector: Injector
): Observable<boolean> {
  const requiredVersionFlag = OBJECT_INFORMATIE_OBJECT_ACTIONS.includes(functionKey)
    ? 'supportsObjectInformatieObjecten'
    : TREFWOORDEN_ACTIONS.includes(functionKey)
      ? 'supportsTrefwoorden'
      : null;
  if (!requiredVersionFlag) {
    return of(true);
  }
  const apiVersion = pluginConfigurationProperties['apiVersion'] as string | undefined;
  if (!apiVersion) {
    return of(false);
  }
  const documentenApiService = injector.get(DocumentenApiService);
  return documentenApiService
    .getVersionDetails(apiVersion)
    .pipe(map(details => details?.[requiredVersionFlag] === true));
}

@Injectable({
  providedIn: 'root',
})
export class DocumentenApiService {
  private valtimoEndpointUri: string;

  constructor(
    private http: HttpClient,
    configService: ConfigService
  ) {
    this.valtimoEndpointUri = configService.config.valtimoApi.endpointUri;
  }

  public getManagementApiAllVersions(): Observable<DocumentenApiManagementAllVersions> {
    return this.http.get<DocumentenApiManagementAllVersions>(
      `${this.valtimoEndpointUri}management/v1/documenten-api/versions`
    );
  }

  public getVersionDetails(versionTag: string): Observable<DocumentenApiVersionDetails | undefined> {
    return this.getManagementApiAllVersions().pipe(
      map(response => response.versionDetails?.find(v => v.version === versionTag))
    );
  }

  public getValueResolverPrefixes(): Observable<string[]> {
    return this.http.get<string[]>(`${this.valtimoEndpointUri}management/v1/value-resolver`);
  }
}
