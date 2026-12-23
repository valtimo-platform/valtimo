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

import {SelectItem} from '@valtimo/components';

export class CaseDefinition {
  caseDefinitionKey: string;
  caseDefinitionVersionTag: string;
  name: string;
  description: string;
  createdBy: string;
  createdDate: Date;
  basedOnVersionTag: string;
  final: boolean;
  canHaveAssignee: boolean;
  autoAssignTasks: boolean;
  active: boolean;
  conflictingVersions: string;
  originalKey?: string;
  originalName?: string;
  originalVersionTag?: string;
}

export class ReleaseVersionData {
  caseDefinitionVersionTag: string;
  basedOnVersionTag: string;
}

export class ReleaseInformationData {
  createdBy: string;
  createdDate: Date;
  description: string;
}

export class DraftVersion {
  name: string;
  caseDefinitionKey: string;
  caseDefinitionVersion: string;
  description: string;
  basedOnCaseDefinitionVersion?: string;
}

export interface CaseDefinitionFinalizationCheckResult {
  finalizable: boolean;
  code: string;
}

export interface CaseDefinitionConfigurationIssue {
  id: string;
  issueType: string;
  resolved: boolean;
  createdAt: string;
  resolvedAt: string | null;
}

export type PluginConfigurationPreviewSource = 'embedded' | 'external';

export interface PluginConfigurationPreview {
  pluginConfigurationId: string;
  pluginDefinitionKey: string | null;
  pluginActionDefinitionKey: string;
  processDefinitionKey: string;
  activityId: string;
  existsInTargetEnvironment: boolean;
  source?: PluginConfigurationPreviewSource;
  pluginDefinitionVersion?: string | null;
}

export interface CaseDefinitionImportPreview {
  key: string;
  name: string;
  versionTag: string;
  isFinal: boolean;
  pluginConfigurations: PluginConfigurationPreview[];
}

export interface DanglingPluginConfiguration {
  pluginDefinitionKey: string | null;
  sourcePluginConfigurationIds: string[];
  source?: PluginConfigurationPreviewSource;
  pluginDefinitionVersion?: string | null;
}

export type PluginMappingStatus = 'available' | 'no-configurations' | 'not-installed';

export interface MappingRow {
  pluginDefinitionKey: string | null;
  pluginDefinitionTitle: string;
  sourcePluginConfigurationIds: string[];
  selectItems: SelectItem[];
  status: PluginMappingStatus;
  source?: PluginConfigurationPreviewSource;
  pluginDefinitionVersion?: string | null;
  /**
   * External configuration id -> actual definition version, populated only for options whose
   * version differs from `pluginDefinitionVersion` (D3 non-blocking warning). Empty/undefined for
   * embedded rows and exact-version-only sets.
   */
  mismatchedVersionsById?: Map<string, string>;
}

export interface ConfigurationIssueUpdatedSseEvent {
  eventType?: string;
  caseDefinitionKey: string;
  caseDefinitionVersionTag: string;
}

export interface BuildingBlockReference {
  key: string;
  versionTag: string;
}

export type BuildingBlockUsageType = 'CASE_DEFINITION' | 'BUILDING_BLOCK' | 'PROCESS_DEFINITION';

export interface BuildingBlockUsage {
  type: BuildingBlockUsageType;
  key: string;
  versionTag: string | null;
  name: string | null;
  final: boolean;
}

export type BuildingBlockFinalizationBlocker =
  | 'BUILDING_BLOCK_NOT_FOUND'
  | 'PROCESS_DEFINITION_IN_DRAFT'
  | 'NESTED_BUILDING_BLOCK_BLOCKED';

export interface BuildingBlockFinalizationItem extends BuildingBlockReference {
  name: string | null;
  nestedIn: BuildingBlockReference[];
  usedBy: BuildingBlockUsage[];
  blockers: BuildingBlockFinalizationBlocker[];
}

export interface BuildingBlockFinalizationPreview {
  finalizable: boolean;
  alreadyFinalCount: number;
  buildingBlocks: BuildingBlockFinalizationItem[];
}

export interface BuildingBlockFinalizationError {
  code: 'BUILDING_BLOCKS_NOT_FINALIZABLE' | 'BULK_FINALIZE_SELECTION_CHANGED';
  preview: BuildingBlockFinalizationPreview;
}

export interface FinalizeBuildingBlocksResult {
  finalized: BuildingBlockReference[];
}
