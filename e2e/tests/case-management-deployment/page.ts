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

import {type Locator, type Page, expect} from '@playwright/test';
import {
  CASE_MANAGEMENT_DEPLOYMENT_TEST_IDS,
  CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS,
} from '../../constants';
import {apiDelete, apiGet, apiPost} from '../../utils/api.utils';

const BUILDING_BLOCK_API_URL = '/api/management/v1/building-block';
const CASE_DEFINITION_API_URL = '/api/management/v1/case-definition';

export interface DefinitionRef {
  key: string;
  versionTag: string;
}

export class CaseManagementDeploymentPage {
  constructor(private readonly page: Page) {}

  get finalizeDraftButton(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_DEPLOYMENT_TEST_IDS.finalizeDraftButton);
  }

  get finalizeBuildingBlocksButton(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.openButton);
  }

  get summary(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.summary);
  }

  get rows(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.row);
  }

  get selectionChangedMessage(): Locator {
    return this.page.getByText('The building blocks were changed in the meantime');
  }

  get sharedWarning(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.sharedWarning);
  }

  get blockerList(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.blockerList);
  }

  get cancelButton(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.cancelButton);
  }

  get confirmButton(): Locator {
    return this.page.getByTestId(CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.confirmButton);
  }

  row(buildingBlockKey: string): Locator {
    return this.rows.filter({hasText: buildingBlockKey});
  }

  buildingBlockLink(buildingBlockKey: string): Locator {
    return this.row(buildingBlockKey).getByTestId(
      CASE_MANAGEMENT_FINALIZE_BUILDING_BLOCKS_TEST_IDS.buildingBlockLink
    );
  }

  async goToDeployment(caseDefinition: DefinitionRef): Promise<void> {
    await this.page.goto(
      `/case-management/case/${caseDefinition.key}/version/${caseDefinition.versionTag}/deployment`
    );
    await expect(this.finalizeDraftButton).toBeVisible({timeout: 30_000});
  }

  // The modal host test id is always "hidden" to Playwright, so the footer button marks it as open
  async openFinalizeBuildingBlocksModal(): Promise<void> {
    await this.finalizeBuildingBlocksButton.click();
    await expect(this.confirmButton).toBeVisible();
    await expect(this.summary).toBeVisible();
  }

  async cancel(): Promise<void> {
    await this.cancelButton.click();
    await expect(this.confirmButton).toBeHidden();
  }

  async confirm(): Promise<void> {
    await expect(this.confirmButton).toBeEnabled();
    await this.confirmButton.click();
    await expect(this.confirmButton).toBeHidden({timeout: 30_000});
  }

  async createDraftCaseDefinitionViaApi(
    caseDefinition: DefinitionRef,
    name: string
  ): Promise<void> {
    await apiPost(`${CASE_DEFINITION_API_URL}/draft`, {
      caseDefinitionKey: caseDefinition.key,
      caseDefinitionVersion: caseDefinition.versionTag,
      name,
      description: 'E2E fixture for finalizing building blocks in bulk',
    });
  }

  async createDraftBuildingBlockViaApi(buildingBlock: DefinitionRef, name: string): Promise<void> {
    await apiPost(BUILDING_BLOCK_API_URL, {
      key: buildingBlock.key,
      versionTag: buildingBlock.versionTag,
      name,
      description: 'E2E fixture for finalizing building blocks in bulk',
    });
  }

  async linkBuildingBlockViaApi(
    caseDefinition: DefinitionRef,
    buildingBlock: DefinitionRef
  ): Promise<void> {
    await apiPost(this.startableItemUrl(caseDefinition), {
      type: 'BUILDING_BLOCK',
      properties: {
        buildingBlockDefinitionKey: buildingBlock.key,
        buildingBlockDefinitionVersionTag: buildingBlock.versionTag,
      },
    });
  }

  async finalizeBuildingBlocksViaApi(
    caseDefinition: DefinitionRef,
    buildingBlocks: DefinitionRef[]
  ): Promise<void> {
    await apiPost(
      `${CASE_DEFINITION_API_URL}/${caseDefinition.key}/version/${caseDefinition.versionTag}/building-block/finalize`,
      {buildingBlocks}
    );
  }

  async isBuildingBlockFinalViaApi(buildingBlock: DefinitionRef): Promise<boolean> {
    const definition = await apiGet<{final: boolean}>(
      `${BUILDING_BLOCK_API_URL}/${buildingBlock.key}/version/${buildingBlock.versionTag}`
    );
    return definition.final;
  }

  async unlinkBuildingBlockViaApi(
    caseDefinition: DefinitionRef,
    buildingBlock: DefinitionRef
  ): Promise<void> {
    try {
      await apiDelete(
        `${this.startableItemUrl(caseDefinition)}/${buildingBlock.key}/version/${buildingBlock.versionTag}`
      );
    } catch {
      // Link may already be gone with its case definition
    }
  }

  async deleteDraftCaseDefinitionViaApi(caseDefinition: DefinitionRef): Promise<void> {
    try {
      await apiDelete(
        `${CASE_DEFINITION_API_URL}/${caseDefinition.key}/version/${caseDefinition.versionTag}`
      );
    } catch {
      // Case definition may not have been created
    }
  }

  private startableItemUrl(caseDefinition: DefinitionRef): string {
    return `${CASE_DEFINITION_API_URL}/${caseDefinition.key}/version/${caseDefinition.versionTag}/startable-item`;
  }
}
