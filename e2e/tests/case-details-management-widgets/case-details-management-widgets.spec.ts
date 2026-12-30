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

import {expect, test} from '@playwright/test';
import {
  CASE_IDENTIFIER,
  createWidgetTestData,
  createConditionWidgetTestData,
  createDividerTestData,
  createJsonEditorDividerData,
  createInteractiveTableTestData,
  createReorderTestData,
} from './case-details-management-widgets';
import {CaseDetailsManagementWidgetsPage} from './page';
import {CarbonList} from '../../shared/carbon-list/carbon-list.utils';

test.use({storageState: undefined});

// Tests share a single context/page created in beforeAll and depend on each other
// (create → assert properties → reorder → delete). Serial mode keeps them in one
// group (so beforeAll/afterAll run exactly once despite fullyParallel) and skips the
// remaining tests when one fails, instead of cascading "context closed" errors.
test.describe.configure({mode: 'serial'});

test.describe('Case details management — Widgets', () => {
  let context;
  let page;
  let widgetsPage: CaseDetailsManagementWidgetsPage;
  let draftVersion: string;
  let widgetTabKey: string;

  const testData = createWidgetTestData();
  const dividerData = createDividerTestData();
  const jsonDividerData = createJsonEditorDividerData();
  const reorderData = createReorderTestData();
  const conditionData = createConditionWidgetTestData();
  const interactiveTableData = createInteractiveTableTestData();

  test.beforeAll(async ({browser, baseURL}) => {
    test.setTimeout(120_000);
    context = await browser.newContext({baseURL: baseURL ?? 'http://localhost:4200'});
    page = await context.newPage();

    widgetsPage = new CaseDetailsManagementWidgetsPage(page, context.request);

    // Navigate to the case management page
    await widgetsPage.goToCaseManagement(CASE_IDENTIFIER);
    draftVersion = await widgetsPage.ensureDraftVersionSelected();

    // Navigate to Case details > click existing Widgets tab row
    await widgetsPage.goToWidgetTab();
    widgetTabKey = widgetsPage.getWidgetTabKeyFromUrl();

    // Clean up stale test widgets/dividers from previous runs
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e Test Widget');
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e Test Divider');
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e JSON Divider');
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e Reorder Widget');
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e Condition Widget');
    await widgetsPage.removeTestWidgetsViaApi(CASE_IDENTIFIER, draftVersion, widgetTabKey, 'E2e Interactive Table');
  });

  test.afterAll(async () => {
    // Safety-net: remove any test widgets/dividers that were not cleaned up by the UI delete tests
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e Test Widget'
    );
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e Test Divider'
    );
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e JSON Divider'
    );
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e Reorder Widget'
    );
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e Condition Widget'
    );
    await widgetsPage.removeTestWidgetsViaApi(
      CASE_IDENTIFIER,
      draftVersion,
      widgetTabKey,
      'E2e Interactive Table'
    );

    if (context) await context.close();
  });

  // ─── 6.88 Add widget ─────────────────────────────────────────────

  test.describe('6.88 — Add widget', () => {
    test('Add a Fields widget via the wizard', async () => {
      await widgetsPage.addFieldsWidget({
        title: testData.widgetTitle,
        fieldTitle: testData.fieldTitle,
        valuePath: testData.valuePath,
      });

      // Verify the widget was added to the list
      await widgetsPage.assertWidgetVisible(testData.widgetTitle);
    });
  });

  // ─── 6.87 View widgets list ───────────────────────────────────────

  test.describe('6.87 — View widgets list', () => {
    test('Widget list is visible and has items', async () => {
      const list = new CarbonList(page);
      await list.waitForLoaded();
      const rowCount = await list.rows.count();
      expect(rowCount).toBeGreaterThan(0);
    });

    test('Widget displays the correct title', async () => {
      await widgetsPage.assertWidgetVisible(testData.widgetTitle);
    });

    test('Widget displays the correct type tag', async () => {
      await widgetsPage.assertWidgetTypeTag(testData.widgetTitle, 'Fields');
    });

    test('Widget displays the correct key', async () => {
      // Column 3: key (auto-generated from title, lowercased and hyphenated)
      await widgetsPage.assertWidgetCellByIndex(testData.widgetTitle, 3, 'e2e-test-widget');
    });

    test('Widget displays the correct width', async () => {
      // Column 4: width
      await widgetsPage.assertWidgetCellByIndex(testData.widgetTitle, 4, 'Medium');
    });

    test('Widget displays the correct color', async () => {
      // Column 5: color
      await widgetsPage.assertWidgetCellByIndex(testData.widgetTitle, 5, 'Default');
    });

    test('Widget displays the correct density', async () => {
      // Column 6: density
      await widgetsPage.assertWidgetCellByIndex(testData.widgetTitle, 6, 'Default');
    });
  });

  // ─── Delete widget ────────────────────────────────────────────────

  test.describe('Delete widget', () => {
    test('Delete the widget via overflow menu', async () => {
      await widgetsPage.deleteWidgetViaOverflowMenu(testData.widgetTitle);

      // Verify the widget is no longer in the list
      await widgetsPage.assertWidgetNotVisible(testData.widgetTitle);
    });
  });

  // ─── 6.89a Interactive table widget ───────────────────────────────

  test.describe('6.89a — Interactive table widget', () => {
    test('Add an interactive table via the wizard', async () => {
      test.setTimeout(60_000);
      await widgetsPage.addInteractiveTableWidget(interactiveTableData);

      await widgetsPage.assertWidgetVisible(interactiveTableData.widgetTitle);
      await widgetsPage.assertWidgetTypeTag(interactiveTableData.widgetTitle, 'Interactive table');
    });

    test('Configuration is prefilled when the widget is reopened', async () => {
      test.setTimeout(60_000);
      await widgetsPage.openWidgetEditWizard(interactiveTableData.widgetTitle);
      await widgetsPage.goToContentStep();

      await expect(widgetsPage.tableTitleInput).toHaveValue(interactiveTableData.widgetTitle);
      await expect(widgetsPage.tablePageSizeInput).toHaveValue(
        interactiveTableData.defaultPageSize
      );
      await expect(widgetsPage.tableRowLinkInput).toHaveValue(interactiveTableData.rowLink);
      await expect(widgetsPage.columnTitleInput).toHaveValue(interactiveTableData.columnTitle);
      await expect(await widgetsPage.collectionPathInput()).toHaveValue(
        interactiveTableData.collection
      );

      await widgetsPage.wizardCancelButton.click();
      await widgetsPage.waitForWizardClosed();
    });

    test('Delete the interactive table via overflow menu', async () => {
      await widgetsPage.deleteWidgetViaOverflowMenu(interactiveTableData.widgetTitle);
      await widgetsPage.assertWidgetNotVisible(interactiveTableData.widgetTitle);
    });

    test('Next is disabled while the content is incomplete', async () => {
      await widgetsPage.startInteractiveTableWidget();
      await widgetsPage.tableTitleInput.fill(`${interactiveTableData.widgetTitle} Invalid`);

      await expect(widgetsPage.wizardNextButton).toBeDisabled();

      await widgetsPage.wizardCancelButton.click();
      await widgetsPage.waitForWizardClosed();
      await widgetsPage.assertWidgetNotVisible(`${interactiveTableData.widgetTitle} Invalid`);
    });
  });

  // ─── 6.97 Use widget JSON editor ───────────────────────────────────

  test.describe('6.97 — Use widget JSON editor', () => {
    test('Add a divider via the JSON editor', async () => {
      const dividerWidget = {
        type: 'divider',
        key: jsonDividerData.dividerKey,
        title: jsonDividerData.dividerTitle,
        icon: null,
        color: 'WHITE',
        width: 4,
        highContrast: false,
        isCompact: null,
        displayConditions: [],
        actions: [],
      };

      await widgetsPage.addWidgetViaJsonEditor(
        CASE_IDENTIFIER,
        draftVersion,
        widgetTabKey,
        dividerWidget
      );

      // Verify the divider appears in the visual editor list
      await widgetsPage.assertWidgetVisible(jsonDividerData.dividerTitle);
      await widgetsPage.assertWidgetTypeTag(jsonDividerData.dividerTitle, 'Divider');
    });

    test('Remove the divider via the JSON editor', async () => {
      await widgetsPage.removeWidgetViaJsonEditor(
        CASE_IDENTIFIER,
        draftVersion,
        widgetTabKey,
        jsonDividerData.dividerKey
      );

      // Verify the divider is gone from the visual editor list
      await widgetsPage.assertWidgetNotVisible(jsonDividerData.dividerTitle);
    });
  });

  // ─── 6.95 Add widget separator (divider) ──────────────────────────

  test.describe('6.95 — Add widget separator', () => {
    test('Add a divider via the modal', async () => {
      // Ensure we're on the visual editor tab (previous JSON editor tests may leave us on the wrong tab)
      await widgetsPage.switchToVisualEditor();
      await widgetsPage.addDivider(dividerData.dividerTitle);

      // Verify the divider was added to the list
      await widgetsPage.assertWidgetVisible(dividerData.dividerTitle);
    });

    test('Divider displays the correct type tag', async () => {
      await widgetsPage.assertWidgetTypeTag(dividerData.dividerTitle, 'Divider');
    });

    test('Divider displays the correct key', async () => {
      // Column 3: key (auto-generated from title, lowercased and hyphenated)
      await widgetsPage.assertWidgetCellByIndex(dividerData.dividerTitle, 3, 'e2e-test-divider');
    });

    test('Delete the divider via overflow menu', async () => {
      await widgetsPage.deleteWidgetViaOverflowMenu(dividerData.dividerTitle);

      // Verify the divider is no longer in the list
      await widgetsPage.assertWidgetNotVisible(dividerData.dividerTitle);
    });
  });

  // ─── 6.95 Failure scenarios ───────────────────────────────────────

  test.describe('6.95 — Failure scenarios', () => {
    test('Create button is disabled when key is empty', async () => {
      await widgetsPage.addDividerButton.click();
      // Form starts with empty key — Create button should be disabled
      await expect(widgetsPage.dividerCreateButton).toBeDisabled();
      await widgetsPage.dividerCancelButton.click();
    });
  });

  // ─── 6.96 Rearrange widgets ───────────────────────────────────────

  // ─── 6.94 Set widget conditions ───────────────────────────────────

  test.describe('6.94 — Set widget conditions', () => {
    test('Add a widget with a display condition', async () => {
      // Act — the wizard's last step configures when the widget is shown
      await widgetsPage.addFieldsWidget({
        title: conditionData.widgetTitle,
        fieldTitle: conditionData.fieldTitle,
        valuePath: conditionData.valuePath,
        condition: {
          path: conditionData.conditionPath,
          operatorLabel: conditionData.operatorLabel,
          value: conditionData.conditionValue,
        },
      });

      // Assert — the widget exists and the condition is persisted with the operator symbol
      await widgetsPage.assertWidgetVisible(conditionData.widgetTitle);
      await widgetsPage.assertWidgetDisplayConditions(
        CASE_IDENTIFIER,
        draftVersion,
        widgetTabKey,
        conditionData.widgetTitle,
        [
          {
            path: conditionData.conditionPath,
            operator: conditionData.operator,
            value: conditionData.conditionValue,
          },
        ]
      );
    });

    test('Condition is prefilled when the widget is reopened', async () => {
      test.setTimeout(60_000);
      // Act — reopen the edit wizard and jump to the conditions step
      await widgetsPage.openWidgetEditWizard(conditionData.widgetTitle);
      await widgetsPage.goToDisplayConditionsStep();

      // Assert — the saved condition round-trips into the form
      await expect(widgetsPage.conditionRow(0)).toBeVisible();
      await expect(widgetsPage.conditionValueInput).toHaveValue(conditionData.conditionValue);
      await expect(widgetsPage.conditionOperatorDropdown).toContainText(
        conditionData.operatorLabel
      );

      await widgetsPage.wizardCancelButton.click();
      await widgetsPage.waitForWizardClosed();
    });

    test('Delete the condition widget', async () => {
      await widgetsPage.deleteWidgetViaOverflowMenu(conditionData.widgetTitle);
      await widgetsPage.assertWidgetNotVisible(conditionData.widgetTitle);
    });
  });

  test.describe('6.94 — Failure scenarios', () => {
    test('Save is disabled while a condition row is incomplete', async () => {
      // Get to the conditions step of a fresh widget
      await widgetsPage.addWidgetButton.click();
      await widgetsPage.selectWidgetType('tileFields');
      await widgetsPage.wizardNextButton.click();
      await widgetsPage.selectWidgetWidth('tileMedium');
      await widgetsPage.wizardNextButton.click();
      await widgetsPage.selectWidgetDensity('tileDefault');
      await widgetsPage.wizardNextButton.click();
      await widgetsPage.selectWidgetColor('tileWhite');
      await widgetsPage.wizardNextButton.click();
      await widgetsPage.fillWidgetTitle(`${conditionData.widgetTitle} Invalid`);
      await widgetsPage.fillFieldTitle(conditionData.fieldTitle);
      await widgetsPage.selectDisplayType('Text');
      await widgetsPage.selectValuePath(conditionData.valuePath);
      await widgetsPage.wizardNextButton.click();

      // Sanity check — with no conditions at all the widget is always shown, so save is allowed
      await expect(widgetsPage.wizardSaveButton).toBeEnabled();

      // Act — add an empty condition row
      await widgetsPage.conditionsAddButton.click();
      await expect(widgetsPage.conditionRow(0)).toBeVisible();

      // Assert — an incomplete condition blocks the save
      await expect(widgetsPage.wizardSaveButton).toBeDisabled();

      // Removing the row makes it valid again
      await widgetsPage.conditionDeleteButton(0).click();
      await expect(widgetsPage.wizardSaveButton).toBeEnabled();

      // Discard — nothing should be persisted
      await widgetsPage.wizardCancelButton.click();
      await widgetsPage.waitForWizardClosed();
      await widgetsPage.assertWidgetNotVisible(`${conditionData.widgetTitle} Invalid`);
    });
  });

  test.describe('6.96 — Rearrange widgets', () => {
    test('Add two dividers for reordering', async () => {
      await widgetsPage.addDivider(reorderData.titleA);
      await widgetsPage.assertWidgetVisible(reorderData.titleA);

      await widgetsPage.addDivider(reorderData.titleB);
      await widgetsPage.assertWidgetVisible(reorderData.titleB);
    });

    test('Reorder widgets via drag and drop', async ({}, testInfo) => {
      testInfo.setTimeout(60_000);
      // Get initial positions
      const initialOrder = await widgetsPage.getWidgetTitlesInOrder();
      const indexA = initialOrder.indexOf(reorderData.titleA);
      const indexB = initialOrder.indexOf(reorderData.titleB);
      expect(indexA).not.toBe(-1);
      expect(indexB).not.toBe(-1);

      // Drag the lower one above the higher one
      if (indexA < indexB) {
        await widgetsPage.dragWidgetToPosition(reorderData.titleB, reorderData.titleA);
      } else {
        await widgetsPage.dragWidgetToPosition(reorderData.titleA, reorderData.titleB);
      }

      // Assert — relative order should be reversed
      const newOrder = await widgetsPage.getWidgetTitlesInOrder();
      const newIndexA = newOrder.indexOf(reorderData.titleA);
      const newIndexB = newOrder.indexOf(reorderData.titleB);
      if (indexA < indexB) {
        expect(newIndexB).toBeLessThan(newIndexA);
      } else {
        expect(newIndexA).toBeLessThan(newIndexB);
      }
    });

    test('Clean up reorder widgets', async () => {
      await widgetsPage.deleteWidgetViaOverflowMenu(reorderData.titleA);
      await widgetsPage.assertWidgetNotVisible(reorderData.titleA);

      await widgetsPage.deleteWidgetViaOverflowMenu(reorderData.titleB);
      await widgetsPage.assertWidgetNotVisible(reorderData.titleB);
    });
  });
});
