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
import {CreatedCase, FormProcessLink, UserCasesPage} from './page';
import {USER_CASES_CONFIG} from './user-cases-config';
import {expectNotificationMessage} from '../../utils/ui.utils';

test.use({storageState: 'playwright/.auth/uiState.json'});

test.describe('Feature 2 — Cases (User)', () => {
  let context;
  let page;
  let userCasesPage: UserCasesPage;
  const createdCases: CreatedCase[] = [];

  test.beforeAll(async ({browser, baseURL}) => {
    context = await browser.newContext({
      baseURL,
      storageState: 'playwright/.auth/uiState.json',
    });
    page = await context.newPage();
    userCasesPage = new UserCasesPage(page);

    createdCases.push(await userCasesPage.createCaseViaApi());
  });

  test.afterAll(async () => {
    for (const created of createdCases) {
      await userCasesPage.deleteCaseViaApi(created.documentId);
    }
    await context.close();
  });

  test.describe('2.1 — View cases overview per definition', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
    });

    test('displays the bezwaar case list populated with cases', async () => {
      test.slow();
      await userCasesPage.goToCaseList();
      await expect(userCasesPage.caseList.table).toBeVisible();
      await userCasesPage.selectCaseListTab('All cases');
      await userCasesPage.waitForCaseRows('All cases');
      void created;
    });
  });

  test.describe('2.3 — Search/filter cases', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseList();
      await userCasesPage.selectCaseListTab('All cases');
    });

    test('deselecting a status in the filter hides matching rows and re-selecting restores them', async () => {
      await userCasesPage.openSearchAccordion();
      await userCasesPage.openStatusDropdown();

      const filterStatuses = (await userCasesPage.statusSelectorOptions.allInnerTexts()).map(text =>
        text.trim()
      );
      const visibleTags = await userCasesPage.visibleStatusTagTexts();
      const statusToToggle = filterStatuses.find(status => visibleTags.includes(status));

      test.skip(
        !statusToToggle,
        'No case in the list carries a status this environment offers as a filter ' +
          '(bezwaar likely has no status column configured)'
      );

      // All statuses are selected by default, so the one we want must be present
      await expect(userCasesPage.statusOptionByName(statusToToggle!)).toBeVisible();

      // Deselect the chosen status
      await userCasesPage.toggleStatusOption(statusToToggle!);
      await userCasesPage.closeStatusDropdown();

      // Verify no visible row carries the deselected status tag anymore
      await expect
        .poll(() => userCasesPage.visibleStatusTagTexts(), {timeout: 15_000})
        .not.toContain(statusToToggle!);

      // Restore the original state
      await userCasesPage.openStatusDropdown();
      await userCasesPage.toggleStatusOption(statusToToggle!);
      await userCasesPage.closeStatusDropdown();

      await expect
        .poll(() => userCasesPage.visibleStatusTagTexts(), {timeout: 15_000})
        .toContain(statusToToggle!);
    });
  });

  test.describe('2.2 — View case details (tabs)', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseDetail(created.documentId);
    });

    test('shows the Summary, Progress, Audit and Documents tabs', async () => {
      await expect(userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.summary)).toBeVisible();
      await expect(userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.progress)).toBeVisible();
      await expect(userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.audit)).toBeVisible();
      await expect(userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.documents)).toBeVisible();
    });
  });

  test.describe('2.5 — View case progress/status', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseDetail(created.documentId);
      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.progress).click();
    });

    test('shows the process dropdown and BPMN visualisation', async () => {
      await expect(userCasesPage.progressTabContent).toBeVisible();
      await expect(userCasesPage.progressProcessComboBox).toBeVisible();
      await expect(userCasesPage.progressBpmnSvg.first()).toBeVisible({timeout: 15_000});
    });
  });

  test.describe('2.4 — View case documents', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseDetail(created.documentId);
      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.documents).click();
    });

    test('renders the documents tab container', async () => {
      await expect(userCasesPage.documentsTabContainer.first()).toBeVisible({timeout: 15_000});
    });
  });

  // Regression for gzac-issues#1022: Edit was disabled for every definitief document, and for
  // every document when the API version did not support updating definitief documents.
  test.describe('2.18 — Edit action on ZGW documents', () => {
    const {inEditingFile, definitiveFile} = USER_CASES_CONFIG.zgwDocuments;
    let created: CreatedCase;

    test.beforeAll(async () => {
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
    });

    test.afterAll(async () => {
      try {
        await userCasesPage.unstubZgwDocuments(created.documentId);
      } catch {
        // Routes already removed
      }
    });

    test.describe('API version supports updating definitief documents', () => {
      test.beforeAll(async () => {
        await userCasesPage.unstubZgwDocuments(created.documentId);
        await userCasesPage.stubZgwDocuments(created.documentId, true);
        await userCasesPage.openZgwDocumentsTab(created.documentId);
      });

      test('Edit is enabled for an in_bewerking document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(inEditingFile.titel);
        await expect(userCasesPage.zgwDocumentEditAction).toBeEnabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });

      test('Edit is enabled for a definitief document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(definitiveFile.titel);
        await expect(userCasesPage.zgwDocumentEditAction).toBeEnabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });

      test('Upload new version is enabled for a definitief document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(definitiveFile.titel);
        await expect(userCasesPage.zgwDocumentUploadNewVersionAction).toBeEnabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });
    });

    test.describe('API version does not support updating definitief documents', () => {
      test.beforeAll(async () => {
        await userCasesPage.unstubZgwDocuments(created.documentId);
        await userCasesPage.stubZgwDocuments(created.documentId, false);
        await userCasesPage.openZgwDocumentsTab(created.documentId);
      });

      test('Edit is still enabled for an in_bewerking document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(inEditingFile.titel);
        await expect(userCasesPage.zgwDocumentEditAction).toBeEnabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });

      test('Edit is disabled for a definitief document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(definitiveFile.titel);
        await expect(userCasesPage.zgwDocumentEditAction).toBeDisabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });

      test('Upload new version is enabled for an in_bewerking document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(inEditingFile.titel);
        await expect(userCasesPage.zgwDocumentUploadNewVersionAction).toBeEnabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });

      test('Upload new version is disabled for a definitief document', async () => {
        await userCasesPage.openZgwDocumentActionMenu(definitiveFile.titel);
        await expect(userCasesPage.zgwDocumentUploadNewVersionAction).toBeDisabled();
        await userCasesPage.closeZgwDocumentActionMenu();
      });
    });
  });

  // GH-603: replacing a case document creates a new version of the same Documenten API document.
  test.describe('2.19 — Upload new version of a ZGW document', () => {
    const {titel, originalFile, newFile, modalTitle, fileNameColumn, versionColumn} =
      USER_CASES_CONFIG.documentVersions;
    let created: CreatedCase;

    test.beforeAll(async () => {
      test.slow();
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.uploadZgwDocumentViaApi(created.documentId);
      await expect
        .poll(async () => (await userCasesPage.getZgwDocumentsViaApi(created.documentId)).length, {
          timeout: 30_000,
        })
        .toBe(1);
      await userCasesPage.openZgwDocumentsTabWithDocument(created.documentId, titel);
    });

    test.afterAll(async () => {
      await userCasesPage.deleteZgwDocumentsViaApi(created.documentId);
    });

    test('starts at version 1 with the original file', async () => {
      await expect(await userCasesPage.zgwDocumentCell(titel, versionColumn)).toHaveText('1');
      await expect(await userCasesPage.zgwDocumentCell(titel, fileNameColumn)).toHaveText(
        originalFile.name
      );
    });

    test.describe('Failure scenarios', () => {
      test.afterEach(async () => {
        await userCasesPage.allowNewVersionUploads();
      });

      test('a rejected upload shows the error and keeps the current version', async () => {
        await userCasesPage.rejectNewVersionUploads();
        await userCasesPage.selectNewVersionFile(titel, newFile);
        await userCasesPage.openConfirmationConfirmButton.click();

        await expectNotificationMessage(
          page,
          USER_CASES_CONFIG.documentVersions.rejectedUploadDetail
        );
        await userCasesPage.zgwDocumentsList.waitForLoaded();
        await expect(await userCasesPage.zgwDocumentCell(titel, versionColumn)).toHaveText('1');
        await expect(await userCasesPage.zgwDocumentCell(titel, fileNameColumn)).toHaveText(
          originalFile.name
        );
      });

      test('cancelling the confirmation keeps the current version', async () => {
        await userCasesPage.selectNewVersionFile(titel, newFile);
        await expect(userCasesPage.openConfirmationHeading).toHaveText(modalTitle);
        await userCasesPage.openConfirmationCancelButton.click();
        await expect(userCasesPage.openConfirmationHeading).toHaveCount(0);

        await expect(await userCasesPage.zgwDocumentCell(titel, versionColumn)).toHaveText('1');
        await expect(await userCasesPage.zgwDocumentCell(titel, fileNameColumn)).toHaveText(
          originalFile.name
        );
      });
    });

    test('uploading a new version replaces the file and raises the version', async () => {
      await userCasesPage.selectNewVersionFile(titel, newFile);
      await expect(userCasesPage.openConfirmationHeading).toHaveText(modalTitle);
      await expect(userCasesPage.openConfirmationContent).toContainText(newFile.name);
      await expect(userCasesPage.openConfirmationContent).toContainText(originalFile.name);
      await userCasesPage.openConfirmationConfirmButton.click();

      await expect(await userCasesPage.zgwDocumentCell(titel, versionColumn)).toHaveText('2', {
        timeout: 15_000,
      });
      await expect(await userCasesPage.zgwDocumentCell(titel, fileNameColumn)).toHaveText(
        newFile.name
      );
      await userCasesPage.zgwDocumentsList.assertRowCount(1);
    });

    test('downloading the document returns the new version', async () => {
      expect(await userCasesPage.downloadZgwDocument(titel)).toBe(newFile.content);
    });
  });

  test.describe('2.6 — Execute tasks within case', () => {
    let created: CreatedCase;

    test.beforeAll(async () => {
      test.slow();
      created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseDetail(created.documentId);
    });

    test('starts the Change name sub-process, assigns and completes the task', async () => {
      test.slow();

      // The bezwaar case auto-starts its root process, which immediately creates the
      // "Valideer gegevens aanvrager" user task — so the task list is populated (never
      // empty) right after creation. Just assert the panel is loaded before continuing.
      await expect(userCasesPage.taskListPanel).toBeVisible({timeout: 15_000});

      // Start the "Change name" sub-process via the header "Start" overflow.
      await userCasesPage.startSubProcess(USER_CASES_CONFIG.changeNameProcess);

      // The process-start form opens as an HTML form — submit it to start the process.
      await expect(userCasesPage.formStartButton).toBeVisible({timeout: 15_000});
      await userCasesPage.submitFormStart();

      // The new user task appears in the task list panel.
      const taskTile = userCasesPage.taskTileByName(USER_CASES_CONFIG.changeNameProcess);
      await expect(taskTile).toBeVisible({timeout: 15_000});

      // Open the task and assign it to the current user + default team.
      await taskTile.click();
      await userCasesPage.assignTaskToSelf();

      // After assignment the task form is re-rendered; submit it to complete.
      await expect(userCasesPage.taskFormStartButton).toBeVisible({timeout: 15_000});
      await userCasesPage.submitTaskForm();

      // Reload first — in place the panel only redraws on a TASK_UPDATE SSE event that can lag
      await userCasesPage.goToCaseDetail(created.documentId);
      await expect(userCasesPage.taskListPanel).toBeVisible({timeout: 15_000});
      await expect(taskTile).not.toBeVisible({timeout: 15_000});
    });
  });

  // Regression for #842: a start form opened in the side panel must stay open and
  // keep its entered data on every tab switch — including tabs that hide the task
  // panel — until the user deliberately closes it. Before the fix the panel was
  // force-closed on each tab switch (and torn down entirely on task-hiding tabs).
  test.describe('2.7 — In-panel start form persists across tab switches', () => {
    const noteSubject = 'Persistent panel note 842';
    let originalCatalogiLinks: FormProcessLink[] = [];

    test.beforeAll(async () => {
      // Seed opens this read-only start form in a modal; the panel tests need it in the panel
      originalCatalogiLinks = await userCasesPage.setStartFormDisplayTypeViaApi(
        USER_CASES_CONFIG.catalogiGetTypenProcessKey,
        'panel'
      );
      const created = await userCasesPage.createCaseViaApi();
      createdCases.push(created);
      await userCasesPage.goToCaseDetail(created.documentId);
    });

    test.afterAll(async () => {
      for (const link of originalCatalogiLinks) {
        try {
          await userCasesPage.updateFormProcessLinkViaApi(link);
        } catch {
          // Best-effort restore
        }
      }
    });

    test('keeps a start form open with entered data across task-hiding tabs and back', async () => {
      await userCasesPage.openStartFormInPanel(USER_CASES_CONFIG.createZaaknotitieProcess);
      await expect(userCasesPage.startFormPanelTitle).toHaveText(
        USER_CASES_CONFIG.createZaaknotitieProcess
      );

      const subject = userCasesPage.startFormField(/Onderwerp/);
      await subject.fill(noteSubject);

      // Progress and Documents both hide the task panel — the panel used to be torn down here
      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.progress).click();
      await expect(userCasesPage.startFormPanel).toBeVisible();
      await expect(subject).toHaveValue(noteSubject);

      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.documents).click();
      await expect(userCasesPage.startFormPanel).toBeVisible();
      await expect(subject).toHaveValue(noteSubject);

      // Back to a tab that shows the task panel — the form is still there
      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.summary).click();
      await expect(userCasesPage.startFormPanel).toBeVisible();
      await expect(subject).toHaveValue(noteSubject);
    });

    test('asks before discarding entered data via the header close button', async () => {
      await userCasesPage.discardStartFormPanel();
    });

    test('keeps a read-only start form open across a task-hiding tab', async () => {
      await userCasesPage.openStartFormInPanel(USER_CASES_CONFIG.catalogiGetTypenProcess);
      await expect(userCasesPage.startFormPanelTitle).toHaveText(
        USER_CASES_CONFIG.catalogiGetTypenProcess
      );

      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.audit).click();
      await expect(userCasesPage.startFormPanel).toBeVisible();

      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.summary).click();
      await expect(userCasesPage.startFormPanel).toBeVisible();

      await userCasesPage.closeStartFormPanel();
    });

    test('keeps an in-panel task form open across a task-hiding tab and back', async () => {
      // The first task of a fresh bezwaar case (validate-request) is configured to
      // open its form in the side panel — before the fix this was hidden and reset
      // when routing through a tab that does not show the task panel.
      await userCasesPage.openTaskInPanel(USER_CASES_CONFIG.validateRequestTask);

      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.audit).click();
      await expect(userCasesPage.taskDetailPanel).toBeVisible();

      await userCasesPage.detailTab(USER_CASES_CONFIG.detailTabs.summary).click();
      await expect(userCasesPage.taskDetailPanel).toBeVisible();
    });
  });
});
