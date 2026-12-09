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

import {expect, Locator, Page} from '@playwright/test';
import {
  CASE_DETAIL_PANEL_TEST_IDS,
  CONFIRMATION_MODAL_TEST_IDS,
  ZGW_DOCUMENTS_TEST_IDS,
} from '../../constants';
import {CarbonList} from '../../shared/carbon-list/carbon-list.utils';
import {apiDelete, apiGet, apiPost, apiPostMultipart, apiPut} from '../../utils/api.utils';
import {USER_CASES_CONFIG} from './user-cases-config';
import {openAndSelectOption} from '../../utils/ui.utils';

export type FormDisplayType = 'modal' | 'panel';

export interface FormProcessLink {
  id: string;
  activityType: string;
  processLinkType: string;
  formDefinitionId: string;
  viewModelEnabled: boolean;
  formDisplayType: FormDisplayType;
  formSize: string;
  subtitles?: string[] | null;
}

export interface CreatedCase {
  documentId: string;
  processInstanceId: string;
  sequence: number;
}

export class UserCasesPage {
  constructor(private readonly page: Page) {}

  // ─── API helpers ─────────────────────────────────────────────────

  async createCaseViaApi(): Promise<CreatedCase> {
    const response = await apiPost<{
      document: {id: string; sequence: number};
      processInstanceId: string;
    }>(USER_CASES_CONFIG.processDocumentEndpoint, {
      processDefinitionKey: USER_CASES_CONFIG.processDefinitionKey,
      request: {
        definition: USER_CASES_CONFIG.caseDefinitionKey,
        caseDefinitionKey: USER_CASES_CONFIG.caseDefinitionKey,
        caseDefinitionVersionTag: USER_CASES_CONFIG.caseDefinitionVersionTag,
        content: {},
      },
    });
    return {
      documentId: response.document.id,
      processInstanceId: response.processInstanceId,
      sequence: response.document.sequence,
    };
  }

  async deleteCaseViaApi(documentId: string) {
    try {
      await apiDelete(`${USER_CASES_CONFIG.documentEndpoint}/${documentId}`);
    } catch {
      // Already deleted or permission denied
    }
  }

  // ─── Navigation ──────────────────────────────────────────────────

  async goToCaseList() {
    await this.page.goto(`/cases/${USER_CASES_CONFIG.caseDefinitionKey}`);

    await this.page.waitForURL(new RegExp(`/cases/${USER_CASES_CONFIG.caseDefinitionKey}(\\?|$)`), {
      timeout: 30_000,
    });
    await this.caseList.waitForLoaded();
  }

  async waitForCaseRows(tabName: 'All cases' | 'My cases' | 'Unassigned cases' | 'Team cases') {
    await expect(async () => {
      if ((await this.caseList.rows.count()) === 0) {
        await this.goToCaseList();
        await this.selectCaseListTab(tabName);
      }
      await expect(this.caseList.rows).not.toHaveCount(0, {timeout: 8_000});
    }).toPass({timeout: 60_000});
  }

  async selectCaseListTab(tabName: 'All cases' | 'My cases' | 'Unassigned cases' | 'Team cases') {
    const tab = this.page.getByRole('tab', {name: tabName, exact: true});

    await expect(async () => {
      await tab.click({timeout: 5_000});
      await expect(tab).toHaveAttribute('aria-selected', 'true', {timeout: 3_000});
    }).toPass({timeout: 25_000});

    await this.caseList.waitForLoaded();
  }

  // ─── Search / filter locators ────────────────────────────────────

  get searchAccordionItem(): Locator {
    return this.page.locator('valtimo-search-fields cds-accordion-item');
  }

  get searchAccordionButton(): Locator {
    return this.searchAccordionItem.locator('button').first();
  }

  get statusSelectorDropdown(): Locator {
    return this.page.locator('valtimo-status-selector cds-dropdown');
  }

  get statusSelectorTrigger(): Locator {
    return this.statusSelectorDropdown.locator('.cds--list-box__field').first();
  }

  get statusSelectorOptions(): Locator {
    return this.page.getByRole('listbox').getByRole('option');
  }

  async visibleStatusTagTexts(): Promise<string[]> {
    const rows = this.caseList.rows;
    const rowCount = await rows.count();
    if (rowCount === 0) return [];
    const tags = rows.locator('cds-tag');
    const texts = await tags.allInnerTexts();
    return Array.from(new Set(texts.map(t => t.trim()).filter(Boolean)));
  }

  // ─── Search / filter actions ─────────────────────────────────────

  async openSearchAccordion() {
    const item = this.searchAccordionItem;
    const isExpanded = (await item.getAttribute('ng-reflect-expanded')) === 'true';
    if (!isExpanded) {
      await this.searchAccordionButton.click();
    }
    await expect(this.statusSelectorDropdown).toBeVisible();
  }

  async isStatusDropdownOpen(): Promise<boolean> {
    return (await this.statusSelectorOptions.first().isVisible()) === true;
  }

  async openStatusDropdown() {
    if (!(await this.isStatusDropdownOpen())) {
      await this.statusSelectorTrigger.click();
    }
    await expect(this.statusSelectorOptions.first()).toBeVisible();
  }

  async closeStatusDropdown() {
    if (await this.isStatusDropdownOpen()) {
      await this.page.keyboard.press('Escape');
      await expect(this.statusSelectorOptions.first()).not.toBeVisible();
    }
  }

  statusOptionByName(name: string): Locator {
    return this.statusSelectorOptions.filter({hasText: name}).first();
  }

  async toggleStatusOption(name: string) {
    await this.statusOptionByName(name).click();
  }

  async goToCaseDetail(documentId: string) {
    await this.page.goto(
      `/cases/${USER_CASES_CONFIG.caseDefinitionKey}/document/${documentId}/summary`
    );
    await expect(this.detailTabList).toBeVisible({timeout: 15_000});
  }

  // ─── Case list locators ──────────────────────────────────────────

  get caseList(): CarbonList {
    return new CarbonList(this.page);
  }

  // ─── Case detail locators ────────────────────────────────────────

  get detailTabList(): Locator {
    return this.page.locator('cds-tabs.case-detail-tabs');
  }

  detailTab(name: string): Locator {
    return this.detailTabList.getByRole('tab', {name, exact: true});
  }

  get tabContentContainer(): Locator {
    return this.page.locator('.tab-content-container');
  }

  get progressTabContent(): Locator {
    return this.page.locator('valtimo-case-detail-tab-progress');
  }

  // The process selector on the progress tab is a Carbon `cds-combo-box` (it used
  // to be a `cds-dropdown`), so it exposes an input with role="combobox" labelled
  // by "Process". Matching on the role instead of the Carbon tag keeps this
  // assertion tied to what the user sees rather than to the widget Carbon happens
  // to render.
  get progressProcessComboBox(): Locator {
    return this.progressTabContent.getByRole('combobox', {name: 'Process'});
  }

  // bpmn-js renders its <svg> inside `.diagram-container`. Scoping to that element
  // avoids matching the combo-box chevron/clear icons, which are also <svg>.
  get progressBpmnSvg(): Locator {
    return this.progressTabContent.locator('valtimo-process-diagram .diagram-container svg');
  }

  get documentsTabContainer(): Locator {
    return this.page.locator(
      'valtimo-case-detail-tab-documents, valtimo-case-detail-tab-s3-documents, valtimo-case-detail-tab-documenten-api-documents'
    );
  }

  // ─── Task list (side panel) ──────────────────────────────────────

  get taskPanel(): Locator {
    return this.page.getByTestId(CASE_DETAIL_PANEL_TEST_IDS.taskPanel);
  }

  get taskListPanel(): Locator {
    return this.taskPanel.locator('valtimo-case-detail-task-list');
  }

  taskTileByName(taskName: string): Locator {
    return this.taskListPanel
      .locator('cds-clickable-tile')
      .filter({has: this.page.locator(`span.task__title:has-text("${taskName}")`)})
      .first();
  }

  // ─── "Start" overflow button in the page header ──────────────────

  get startCaseProcessButton(): Locator {
    return this.page.locator('.case-actions button', {hasText: 'Start'}).first();
  }

  startableMenuItem(displayName: string): Locator {
    return this.page.getByRole('menuitem', {name: displayName});
  }

  // ─── Task detail modal ───────────────────────────────────────────

  get taskDetailDialog(): Locator {
    return this.page.getByRole('dialog');
  }

  get formStartButton(): Locator {
    return this.taskDetailDialog.getByRole('button', {name: 'Start', exact: true});
  }

  // The task-detail form opened from the case-management case detail renders
  // inline (openFromCaseManagement) inside <valtimo-task-detail-content> instead
  // of a role="dialog" / #taskDetailModal overlay, so its Form.io submit button
  // must be scoped to that component — getByRole('dialog') (used for the
  // process-start form) and the #taskDetailModal id both miss it, and an unscoped
  // "Start" would collide with the case header's Start button.
  get taskFormStartButton(): Locator {
    return this.page
      .locator('valtimo-task-detail-content')
      .getByRole('button', {name: 'Start', exact: true});
  }

  // ─── Actions ─────────────────────────────────────────────────────

  async openStartProcessMenu() {
    await expect(this.startCaseProcessButton).toBeEnabled({timeout: 30_000});
    await this.startCaseProcessButton.click();
  }

  async startSubProcess(displayName: string) {
    const item = this.startableMenuItem(displayName);

    await expect(async () => {
      if (!(await item.isVisible())) await this.openStartProcessMenu();
      await expect(item).toBeVisible({timeout: 5_000});
    }).toPass({timeout: 30_000});

    await item.click();
  }

  // ─── Start-form side panel ───────────────────────────────────────

  get startFormPanel(): Locator {
    return this.page.getByTestId(CASE_DETAIL_PANEL_TEST_IDS.startFormPanel);
  }

  get startFormPanelTitle(): Locator {
    return this.page.getByTestId(CASE_DETAIL_PANEL_TEST_IDS.startFormPanelTitle);
  }

  get startFormPanelCloseButton(): Locator {
    return this.page.getByTestId(CASE_DETAIL_PANEL_TEST_IDS.startFormPanelCloseButton);
  }

  // Start-form fields are rendered by the Form.io renderer, so they carry no
  // Valtimo data-test-id — scope by accessible label inside the panel instead.
  startFormField(label: string | RegExp): Locator {
    return this.startFormPanel.getByRole('textbox', {name: label});
  }

  async openStartFormInPanel(displayName: string) {
    await this.startSubProcess(displayName);
    await expect(this.startFormPanel).toBeVisible({timeout: 15_000});
  }

  /** Sets the display type of a process's start-form link on every deployed version; returns the originals for restoring. */
  async setStartFormDisplayTypeViaApi(
    processKey: string,
    formDisplayType: FormDisplayType
  ): Promise<FormProcessLink[]> {
    const versions = await apiGet<Array<{id: string}>>(
      `/api/v1/process/definition/${processKey}/versions`
    );
    const originals: FormProcessLink[] = [];
    for (const {id} of versions) {
      const links = await apiGet<FormProcessLink[]>(
        `/api/v1/process-link?processDefinitionId=${encodeURIComponent(id)}`
      );
      for (const link of links) {
        if (link.processLinkType !== 'form' || !link.activityType.startsWith('bpmn:StartEvent')) {
          continue;
        }
        originals.push(link);
        await this.updateFormProcessLinkViaApi({...link, formDisplayType});
      }
    }
    return originals;
  }

  async updateFormProcessLinkViaApi(link: FormProcessLink): Promise<void> {
    await apiPut('/api/v1/process-link', {
      id: link.id,
      processLinkType: 'form',
      formDefinitionId: link.formDefinitionId,
      viewModelEnabled: link.viewModelEnabled,
      formDisplayType: link.formDisplayType,
      formSize: link.formSize,
      subtitles: link.subtitles,
    });
  }

  get pendingChangesConfirmButton(): Locator {
    return this.page
      .getByTestId(CASE_DETAIL_PANEL_TEST_IDS.pendingChangesModal)
      .getByTestId(CONFIRMATION_MODAL_TEST_IDS.confirmButton);
  }

  async closeStartFormPanel() {
    await this.startFormPanelCloseButton.click();
    await expect(this.startFormPanel).toHaveCount(0);
  }

  /** Closes a start form with entered data, confirming the pending changes prompt. */
  async discardStartFormPanel() {
    await this.startFormPanelCloseButton.click();
    await expect(this.pendingChangesConfirmButton).toBeVisible();
    await this.pendingChangesConfirmButton.click();
    await expect(this.startFormPanel).toHaveCount(0);
  }

  // ─── Task detail opened in the side panel ────────────────────────

  get taskDetailPanel(): Locator {
    return this.taskPanel.locator('valtimo-case-detail-task-detail');
  }

  async openTaskInPanel(taskName: string) {
    await this.taskTileByName(taskName).click();
    await expect(this.taskDetailPanel).toBeVisible({timeout: 15_000});
  }

  async assignTaskToSelf() {
    await expect(this.page.getByText('Assign this task')).toBeVisible({timeout: 15_000});
    await this.page.getByText('Assign this task').click();
    await openAndSelectOption(
      this.page.getByRole('combobox', {name: 'Select user'}),
      this.page.getByRole('listbox').getByText('(me)').first()
    );
    await openAndSelectOption(
      this.page.getByRole('combobox', {name: 'Select team'}),
      this.page.getByRole('listbox').getByRole('option').first()
    );

    // Confirm the assignment and wait for the backend call to succeed rather than
    // for the "Task assigned" pop-up: that pop-up is a transient toast
    // (globalNotificationService.showToast), not a persistent heading, so it
    // auto-dismisses and can never be matched reliably. The assign response is
    // the deterministic signal that the task was assigned.
    const assignResponse = this.page.waitForResponse(
      res => /\/api\/v1\/task\/[^/]+\/assign$/.test(res.url()) && res.request().method() === 'POST'
    );
    await this.page.getByRole('button', {name: 'Confirm', exact: true}).click();
    const response = await assignResponse;
    expect(response.ok()).toBeTruthy();
  }

  async submitFormStart() {
    await this.formStartButton.click();
  }

  async submitTaskForm() {
    await this.taskFormStartButton.click();
  }

  // ─── ZGW documents (stubbed Documenten API) ──────────────────────

  private _supportsUpdatingDefinitiveDocument = false;

  async stubZgwDocuments(documentId: string, supportsUpdatingDefinitiveDocument: boolean) {
    this._supportsUpdatingDefinitiveDocument = supportsUpdatingDefinitiveDocument;
    const {zgwDocuments} = USER_CASES_CONFIG;

    await this.page.route(zgwDocuments.versionEndpoint, route =>
      route.fulfill({
        json: {
          selectedVersion: this._supportsUpdatingDefinitiveDocument ? '1.4.3' : '1.0.0',
          supportsFilterableColumns: false,
          supportsSortableColumns: false,
          supportsTrefwoorden: false,
          supportsUpdatingDefinitiveDocument: this._supportsUpdatingDefinitiveDocument,
          supportsObjectInformatieObjecten: false,
        },
      })
    );

    const files = [zgwDocuments.inEditingFile, zgwDocuments.definitiveFile].map(file => ({
      ...file,
      pluginConfigurationId: zgwDocuments.pluginConfigurationId,
      creatiedatum: '2026-01-01',
      createdOn: '2026-01-01T00:00:00Z',
      createdBy: 'e2e',
      versie: 1,
      bestandsomvang: 1024,
      canView: true,
      canModify: true,
      canDelete: true,
    }));

    await this.page.route(zgwDocuments.filesEndpoint(documentId), route =>
      route.fulfill({
        json: {
          content: files,
          totalElements: files.length,
          totalPages: 1,
          number: 0,
          size: files.length,
        },
      })
    );
  }

  async unstubZgwDocuments(documentId: string) {
    const {zgwDocuments} = USER_CASES_CONFIG;
    await this.page.unroute(zgwDocuments.versionEndpoint);
    await this.page.unroute(zgwDocuments.filesEndpoint(documentId));
  }

  async openZgwDocumentsTab(documentId: string) {
    await this.goToCaseDetail(documentId);
    await this.detailTab(USER_CASES_CONFIG.detailTabs.documents).click();
    await this.zgwDocumentRow(USER_CASES_CONFIG.zgwDocuments.inEditingFile.titel).assertVisible(
      15_000
    );
  }

  get zgwDocumentsList(): CarbonList {
    return new CarbonList(
      this.page,
      this.page.locator('valtimo-case-detail-tab-documenten-api-documents')
    );
  }

  zgwDocumentRow(titel: string) {
    return this.zgwDocumentsList.row(titel);
  }

  async openZgwDocumentActionMenu(titel: string) {
    await this.zgwDocumentRow(titel).openActionMenu();
  }

  // Exact match — plugins may contribute other row actions containing "Edit".
  get zgwDocumentEditAction(): Locator {
    return this.page
      .getByRole('menu')
      .getByRole('menuitem', {name: USER_CASES_CONFIG.zgwDocuments.editAction, exact: true});
  }

  async closeZgwDocumentActionMenu() {
    await this.page.keyboard.press('Escape');
    await expect(this.page.getByRole('menu')).not.toBeVisible();
  }

  get zgwDocumentUploadNewVersionAction(): Locator {
    return this.page.getByRole('menu').getByRole('menuitem', {
      name: USER_CASES_CONFIG.documentVersions.uploadNewVersionAction,
      exact: true,
    });
  }

  // ─── ZGW document versions (real Documenten API) ─────────────────

  async uploadZgwDocumentViaApi(documentId: string) {
    const {documentVersions} = USER_CASES_CONFIG;
    const uploadFields = await apiGet<Array<{key: string; defaultValue: string}>>(
      documentVersions.uploadFieldsEndpoint(documentId)
    );
    const defaults = Object.fromEntries(
      uploadFields.filter(field => !!field.defaultValue).map(f => [f.key, f.defaultValue])
    );
    const resource = await apiPostMultipart<{id: string}>(documentVersions.tempResourceEndpoint, {
      ...defaults,
      titel: documentVersions.titel,
      auteur: documentVersions.auteur,
      file: {
        name: documentVersions.originalFile.name,
        mimeType: 'text/plain',
        buffer: Buffer.from(documentVersions.originalFile.content),
      },
    });
    await apiPost(documentVersions.uploadProcessEndpoint(documentId, resource.id), null);
  }

  async getZgwDocumentsViaApi(documentId: string) {
    const page = await apiGet<{
      content: Array<{fileId: string; pluginConfigurationId: string; versie?: number}>;
    }>(USER_CASES_CONFIG.documentVersions.filesEndpoint(documentId));
    return page.content;
  }

  async deleteZgwDocumentsViaApi(documentId: string) {
    try {
      for (const file of await this.getZgwDocumentsViaApi(documentId)) {
        await apiDelete(
          USER_CASES_CONFIG.documentVersions.deleteFileEndpoint(
            file.pluginConfigurationId,
            documentId,
            file.fileId
          )
        );
      }
    } catch {
      // Case or documents already removed
    }
  }

  async openZgwDocumentsTabWithDocument(documentId: string, titel: string) {
    await this.goToCaseDetail(documentId);
    await this.detailTab(USER_CASES_CONFIG.detailTabs.documents).click();
    await this.zgwDocumentRow(titel).assertVisible(30_000);
  }

  async selectNewVersionFile(titel: string, file: {name: string; content: string}) {
    await this.zgwDocumentRow(titel).openActionMenu();
    await this.zgwDocumentUploadNewVersionAction.click();
    await this.page.getByTestId(ZGW_DOCUMENTS_TEST_IDS.newVersionFileInput).setInputFiles({
      name: file.name,
      mimeType: 'text/plain',
      buffer: Buffer.from(file.content),
    });
  }

  async rejectNewVersionUploads() {
    const {versionsEndpoint, rejectedUploadDetail} = USER_CASES_CONFIG.documentVersions;
    await this.page.route(versionsEndpoint, route =>
      route.fulfill({
        status: 409,
        contentType: 'application/problem+json',
        json: {title: 'Conflict', status: 409, detail: rejectedUploadDetail},
      })
    );
  }

  async allowNewVersionUploads() {
    await this.page.unroute(USER_CASES_CONFIG.documentVersions.versionsEndpoint);
  }

  // Delete and new-version confirmation modals share test IDs; only one is open at a time.
  get openConfirmationHeading(): Locator {
    return this.page.getByTestId(CONFIRMATION_MODAL_TEST_IDS.heading).filter({visible: true});
  }

  get openConfirmationContent(): Locator {
    return this.page.getByTestId(CONFIRMATION_MODAL_TEST_IDS.content).filter({visible: true});
  }

  get openConfirmationConfirmButton(): Locator {
    return this.page.getByTestId(CONFIRMATION_MODAL_TEST_IDS.confirmButton).filter({visible: true});
  }

  get openConfirmationCancelButton(): Locator {
    return this.page.getByTestId(CONFIRMATION_MODAL_TEST_IDS.closeButton).filter({visible: true});
  }

  async zgwDocumentCell(titel: string, columnHeader: string): Promise<Locator> {
    const headers = this.zgwDocumentsList.table.getByRole('columnheader');
    let index = -1;
    // Headers render empty while the list reloads
    await expect
      .poll(
        async () => {
          index = (await headers.allInnerTexts()).findIndex(h => h.trim() === columnHeader);
          return index;
        },
        {message: `column "${columnHeader}"`, timeout: 15_000}
      )
      .toBeGreaterThan(-1);
    return this.zgwDocumentRow(titel).cellByIndex(index);
  }

  async downloadZgwDocument(titel: string): Promise<string> {
    await this.zgwDocumentRow(titel).openActionMenu();
    const downloadPromise = this.page.waitForEvent('download');
    await this.zgwDocumentRow(titel)
      .actionMenuItem(USER_CASES_CONFIG.documentVersions.downloadAction)
      .click();
    const download = await downloadPromise;
    const stream = await download.createReadStream();
    const chunks: Buffer[] = [];
    for await (const chunk of stream) chunks.push(chunk as Buffer);
    return Buffer.concat(chunks).toString('utf-8');
  }
}
