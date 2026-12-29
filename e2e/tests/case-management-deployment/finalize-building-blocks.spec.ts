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

import {type BrowserContext, type Page, expect, test} from '@playwright/test';
import {isApiStatus} from '../../utils/api.utils';
import {generateId} from '../../utils/dataGenerator';
import {expectNotificationMessage} from '../../utils/ui.utils';
import {CaseManagementDeploymentPage, type DefinitionRef} from './page';

test.use({storageState: undefined});

// Building blocks have no delete endpoint, so each run leaves its two (then final) fixtures behind.
// Unique keys keep runs independent; the case definitions stay draft and are deleted.
test.describe('Case management deployment - finalize building blocks', () => {
  test.describe.configure({mode: 'serial'});

  let context: BrowserContext;
  let page: Page;
  let deploymentPage: CaseManagementDeploymentPage;

  const id = generateId();
  const caseDefinition: DefinitionRef = {key: `e2e-bulk-case-${id}`, versionTag: '1.0.0'};
  const otherCaseDefinition: DefinitionRef = {key: `e2e-bulk-other-${id}`, versionTag: '1.0.0'};
  const sharedBuildingBlock: DefinitionRef = {key: `e2e-bulk-shared-${id}`, versionTag: '1.0.0'};
  const ownBuildingBlock: DefinitionRef = {key: `e2e-bulk-own-${id}`, versionTag: '1.0.0'};
  const links: Array<[DefinitionRef, DefinitionRef]> = [
    [caseDefinition, sharedBuildingBlock],
    [caseDefinition, ownBuildingBlock],
    [otherCaseDefinition, sharedBuildingBlock],
  ];

  test.beforeAll(async ({browser, baseURL}) => {
    context = await browser.newContext({baseURL});
    page = await context.newPage();
    deploymentPage = new CaseManagementDeploymentPage(page);

    await deploymentPage.createDraftCaseDefinitionViaApi(caseDefinition, `E2E bulk case ${id}`);
    await deploymentPage.createDraftCaseDefinitionViaApi(
      otherCaseDefinition,
      `E2E bulk other case ${id}`
    );
    await deploymentPage.createDraftBuildingBlockViaApi(sharedBuildingBlock, `E2E shared ${id}`);
    await deploymentPage.createDraftBuildingBlockViaApi(ownBuildingBlock, `E2E own ${id}`);
    for (const [caseDef, buildingBlock] of links) {
      await deploymentPage.linkBuildingBlockViaApi(caseDef, buildingBlock);
    }

    await page.goto('/');
    await deploymentPage.goToDeployment(caseDefinition);
  });

  test.afterAll(async () => {
    for (const [caseDef, buildingBlock] of links) {
      await deploymentPage.unlinkBuildingBlockViaApi(caseDef, buildingBlock);
    }
    await deploymentPage.deleteDraftCaseDefinitionViaApi(caseDefinition);
    await deploymentPage.deleteDraftCaseDefinitionViaApi(otherCaseDefinition);
    await context.close();
  });

  test('offers finalizing building blocks while draft building blocks block the case definition', async () => {
    await expect(deploymentPage.finalizeDraftButton).toBeDisabled();
    await expect(deploymentPage.finalizeBuildingBlocksButton).toBeVisible();
  });

  test('lists the draft building blocks and warns about the shared one', async () => {
    await deploymentPage.openFinalizeBuildingBlocksModal();

    await expect(deploymentPage.summary).toBeVisible();
    await expect(deploymentPage.rows).toHaveCount(2);
    await expect(deploymentPage.row(sharedBuildingBlock.key)).toContainText(
      otherCaseDefinition.versionTag
    );
    await expect(deploymentPage.row(sharedBuildingBlock.key)).toContainText(
      `E2E bulk other case ${id}`
    );
    await expect(deploymentPage.row(ownBuildingBlock.key)).not.toContainText(
      `E2E bulk other case ${id}`
    );
    await expect(deploymentPage.buildingBlockLink(ownBuildingBlock.key)).toHaveAttribute(
      'href',
      `/building-block-management/building-block/${ownBuildingBlock.key}/version/${ownBuildingBlock.versionTag}/general`
    );
    await expect(deploymentPage.buildingBlockLink(ownBuildingBlock.key)).toHaveAttribute(
      'target',
      '_blank'
    );
    await expect(deploymentPage.sharedWarning).toBeVisible();
    await expect(deploymentPage.blockerList).toBeHidden();

    await deploymentPage.cancel();
  });

  test('opens a building block in a new tab and keeps the modal open', async () => {
    await deploymentPage.openFinalizeBuildingBlocksModal();

    const [newTab] = await Promise.all([
      context.waitForEvent('page'),
      deploymentPage.buildingBlockLink(ownBuildingBlock.key).click(),
    ]);
    await newTab.waitForURL(
      `**/building-block-management/building-block/${ownBuildingBlock.key}/version/${ownBuildingBlock.versionTag}/general`,
      {timeout: 30_000}
    );
    await newTab.close();

    await expect(deploymentPage.confirmButton).toBeVisible();
    await deploymentPage.cancel();
  });

  test('closing the modal picks up changes made elsewhere in the meantime', async () => {
    await deploymentPage.openFinalizeBuildingBlocksModal();
    try {
      await deploymentPage.unlinkBuildingBlockViaApi(caseDefinition, sharedBuildingBlock);
      await deploymentPage.unlinkBuildingBlockViaApi(caseDefinition, ownBuildingBlock);
      await deploymentPage.cancel();

      await expect(deploymentPage.finalizeBuildingBlocksButton).toBeHidden();
      await expect(deploymentPage.finalizeDraftButton).toBeEnabled();
    } finally {
      await deploymentPage.linkBuildingBlockViaApi(caseDefinition, sharedBuildingBlock);
      await deploymentPage.linkBuildingBlockViaApi(caseDefinition, ownBuildingBlock);
      await deploymentPage.goToDeployment(caseDefinition);
    }
  });

  test.describe('Failure scenarios', () => {
    test('cancelling the confirmation finalizes nothing', async () => {
      await deploymentPage.openFinalizeBuildingBlocksModal();
      await deploymentPage.cancel();

      expect(await deploymentPage.isBuildingBlockFinalViaApi(sharedBuildingBlock)).toBe(false);
      expect(await deploymentPage.isBuildingBlockFinalViaApi(ownBuildingBlock)).toBe(false);
      await expect(deploymentPage.finalizeDraftButton).toBeDisabled();
    });

    test('a confirmation that misses a draft building block is refused and finalizes nothing', async () => {
      let error: unknown;
      try {
        await deploymentPage.finalizeBuildingBlocksViaApi(caseDefinition, [ownBuildingBlock]);
      } catch (e) {
        error = e;
      }

      expect(isApiStatus(error, 409)).toBe(true);
      expect(await deploymentPage.isBuildingBlockFinalViaApi(sharedBuildingBlock)).toBe(false);
      expect(await deploymentPage.isBuildingBlockFinalViaApi(ownBuildingBlock)).toBe(false);
    });

    test('confirming an outdated list shows the updated list instead of an error', async () => {
      await deploymentPage.openFinalizeBuildingBlocksModal();
      try {
        await deploymentPage.unlinkBuildingBlockViaApi(caseDefinition, ownBuildingBlock);
        await deploymentPage.confirmButton.click();

        await expect(deploymentPage.selectionChangedMessage).toBeVisible();
        await expect(deploymentPage.rows).toHaveCount(1);
        await expect(page.getByText('An unexpected error occurred')).toBeHidden();
        expect(await deploymentPage.isBuildingBlockFinalViaApi(sharedBuildingBlock)).toBe(false);
        await deploymentPage.cancel();
      } finally {
        await deploymentPage.linkBuildingBlockViaApi(caseDefinition, ownBuildingBlock);
      }
    });
  });

  test('finalizes all draft building blocks so the case definition can be finalized', async () => {
    await deploymentPage.openFinalizeBuildingBlocksModal();
    await deploymentPage.confirm();

    await expectNotificationMessage(page, 'Building blocks finalized');
    await expect(deploymentPage.finalizeDraftButton).toBeEnabled({timeout: 15_000});
    await expect(deploymentPage.finalizeBuildingBlocksButton).toBeHidden();
    expect(await deploymentPage.isBuildingBlockFinalViaApi(sharedBuildingBlock)).toBe(true);
    expect(await deploymentPage.isBuildingBlockFinalViaApi(ownBuildingBlock)).toBe(true);
  });
});
