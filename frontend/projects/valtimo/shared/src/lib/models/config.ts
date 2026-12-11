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

import {InjectionToken, Injector} from '@angular/core';
import {Auth} from './security.config';
import {MenuConfig} from './menu.config';
import {CSPHeaderParams} from 'csp-header';

const VALTIMO_CONFIG = new InjectionToken<ValtimoConfig>('valtimoConfig');

// eslint-disable-next-line
const INITIALIZERS = new InjectionToken<(() => Function)[]>('initializers');

declare type Direction = 'ASC' | 'DESC';

interface DefinitionColumn {
  propertyName: string;
  translationKey: string;
  sortable?: boolean;
  viewType?: string;
  default?: boolean | string;
  enum?: Array<string> | {[key: string]: string};
  title?: string;
  format?: string;
  key?: string;
  tagAmount?: number;
}

interface CustomTaskList {
  fields: Array<DefinitionColumn>;
  defaultSortedColumn?: SortState;
}

interface CustomLeftSidebar {
  defaultMenuWidth?: number;
  maxMenuWidth?: number;
  minMenuWidth?: number;
}

interface Sort {
  name: string;
  direction: Direction;
}

interface SortState {
  state: Sort;
  isSorting: boolean;
}

interface FormioOptions {
  [key: string]: any;
}

interface OverrideFormioOptions extends FormioOptions {
  [key: string]: any;
}

interface ValtimoConfigFeatureToggles {
  applicationTitleAsSuffix?: boolean;
  showUserNameInTopBar?: boolean;
  showPlantATreeButton?: boolean;
  disableCaseCount?: boolean;
  caseListColumn?: boolean;
  enableObjectManagement?: boolean;
  largeLogoMargin?: boolean;
  sortFilesByDate?: boolean;
  returnToLastUrlAfterTokenExpiration?: boolean;
  enableTabManagement?: boolean;
  hideValtimoVersionsForNonAdmins?: boolean;
  useStartEventNameAsStartFormTitle?: boolean;
  allowUserThemeSwitching?: boolean;
  enableCompactModeToggle?: boolean;
  compactModeOnByDefault?: boolean;
  enableUserNameInTopBarToggle?: boolean;
  enableFormViewModel?: boolean;
  enableIntermediateSave?: boolean;
  enableTaskPanel?: boolean;
  enableFormFlowBreadcrumbs?: boolean;
  enablePbacDocumentenApiDocuments?: boolean;
  enableSuppressDocumentError?: boolean;
  enableIkoType?: boolean;
  showAllCaseDefinitionsInMenu?: boolean;
  /**
   * @deprecated Each user now turns automatic task list refresh on or off in the task list. Only
   * read to give users without their own setting a first value. Will be removed in Valtimo 14.
   */
  enableManualTaskListRefresh?: boolean;
  menuCollapsedByDefault?: boolean;
  enableOpenSearch?: boolean;
  /**
   * @deprecated DMN decision table editing is always enabled and is no longer gated by a
   * feature toggle. This option is ignored and will be removed in a future major release.
   */
  experimentalDmnEditing?: boolean;
  enableZgwFeatures?: boolean;
  /**
   * When enabled, the form.io token is kept in memory only and is no longer persisted to
   * localStorage. Enable this when your forms rely solely on the Keycloak token (attached
   * via the HTTP interceptor) and do not depend on form.io's own token-authenticated requests.
   */
  disableFormioTokenInLocalStorage?: boolean;
}

interface ValtimoConfig {
  // eslint-disable-next-line
  logoSvgBase64?: string;
  darkModeLogoSvgBase64?: string;
  logoPngBase64?: string;
  darkModeLogoPngBase64?: string;
  applicationTitle?: string;
  /**@deprecated Initializers will be removed in the future. */
  initializers?: ((injector: Injector) => () => void)[];
  menu: MenuConfig;
  authentication: Auth;
  production: boolean;
  whitelistedDomains: string[];
  langKey?: Language;
  valtimoApi: {
    endpointUri: string;
  };
  changePasswordUrl?: {
    endpointUri: string;
  };
  swagger: {
    endpointUri: string;
  };
  mockApi: {
    endpointUri: string;
  };
  logger: any;
  definitions: any;
  openZaak: {
    catalogus: string;
  };
  uploadProvider: UploadProvider;
  caseFileSizeUploadLimitMB?: number;
  caseFileUploadAcceptedFiles?: string;
  supportedDocumentFileTypesToViewInBrowser?: string[];
  defaultDefinitionTable: Array<DefinitionColumn>;
  translationResources?: Array<string>;
  featureToggles?: ValtimoConfigFeatureToggles;
  visibleTaskListTabs?: Array<TaskListTab>;
  visibleCaseListTabs?: Array<CaseListTab>;
  customTaskList?: CustomTaskList;
  customLeftSidebar?: CustomLeftSidebar;
  caseObjectTypes?: {
    [definitionNameId: string]: Array<string>;
  };
  overrideFeedbackMenuItemToMailTo?: FeedbackMailTo;
  csp?: CSPHeaderParams;
  formioOptions?: OverrideFormioOptions;
}

interface FeedbackMailTo {
  email?: string;
  subjectTranslationKey: string;
  bodyTranslationKey: string;
}

enum UploadProvider {
  S3,
  /**@deprecated This upload provider will be removed in the future. */
  OPEN_ZAAK,
  DOCUMENTEN_API,
}

enum TaskListTab {
  MINE = 'mine',
  OPEN = 'open',
  ALL = 'all',
  TEAM = 'team',
}

enum CaseListTab {
  MINE = 'MINE',
  OPEN = 'OPEN',
  ALL = 'ALL',
  TEAM = 'TEAM',
}

enum Language {
  NL = 'nl',
  EN = 'en',
}

export {
  VALTIMO_CONFIG,
  INITIALIZERS,
  Direction,
  DefinitionColumn,
  CustomTaskList,
  CustomLeftSidebar,
  Sort,
  SortState,
  OverrideFormioOptions,
  ValtimoConfigFeatureToggles,
  ValtimoConfig,
  FeedbackMailTo,
  UploadProvider,
  TaskListTab,
  CaseListTab,
  Language,
};
