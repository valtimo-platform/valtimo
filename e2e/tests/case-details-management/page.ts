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

import {APIRequestContext, expect, Page, Response} from '@playwright/test';
import {CarbonToggle} from '../../shared/carbon-toggle/carbon-toggle.utils';
import {ColorPanel} from '../../shared/color-panel/color-panel.utils';
import {PluginFieldMap, pluginTestConfiguration} from '../plugins/plugin-config';
import {
  caseConfiguration,
  caseExternalFormConfiguration,
  CaseManagementFieldMap,
} from './case-config';
import path from 'path';
import {
  CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS,
  CASE_MANAGEMENT_CASE_HANDLER_TEST_IDS,
  CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS,
  ZGW_LINK_UPLOAD_PROCESS_TEST_IDS,
} from '../../constants';
import {apiGet, apiPatch} from '../../utils/api.utils';
import {ensureDraftVersionSelected} from '../../utils/version.utils';
import {openAndSelectOption} from '../../utils/ui.utils';

const DEFAULT_CASE_ARCHIVE = 'test-case-import-success_1.0.0.case.zip';
const UPLOAD_PROCESS_READY_TIMEOUT = 30_000;
const UPLOAD_PROCESS_SAVE_TIMEOUT = 15_000;

const CASE_DEFINITION_URL = /\/case-management\/case\/([^/]+)\/version\/([^/]+)\//;

function escapeForRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

export interface CaseHandlerSettings {
  canHaveAssignee: boolean;
  autoAssignTasks: boolean;
}

export interface UploadCaseOptions {
  archiveName?: string;
}

export class CaseDetailsManagementPage {
  constructor(
    private readonly page: Page,
    private readonly request: APIRequestContext
  ) {}

  // UI Elements
  get versionSelectDropdown() {
    return this.page.getByTestId(CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS.versionSelectDropdown);
  }

  get versionManagementButton() {
    return this.page.getByTestId(CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS.versionManagementButton);
  }

  get moreButton() {
    return this.page.getByTestId(CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS.moreButton);
  }

  get exportButton() {
    return this.page.getByTestId(CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS.exportButton);
  }

  get setActiveVersionButton() {
    return this.page.getByTestId(CASE_MANAGEMENT_DETAIL_ACTIONS_TEST_IDS.setActiveVersionButton);
  }

  get seeAllVersionsButton() {
    return this.page.getByTestId('caseSeeAllVersionsButton');
  }

  get caseHandlerCanHaveHandler() {
    return this.page.getByTestId(CASE_MANAGEMENT_CASE_HANDLER_TEST_IDS.canHaveHandler);
  }

  get caseHandlerCanHaveHandlerToggle(): CarbonToggle {
    return new CarbonToggle(this.caseHandlerCanHaveHandler);
  }

  get caseHandlerAutomaticallyAssign() {
    return this.page.getByTestId(CASE_MANAGEMENT_CASE_HANDLER_TEST_IDS.automaticallyAssign);
  }

  get caseHandlerAutomaticallyAssignToggle(): CarbonToggle {
    return new CarbonToggle(this.caseHandlerAutomaticallyAssign);
  }

  get hasExternalForm() {
    return this.page
      .getByTestId(CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS.hasExternalForm)
      .getByRole('switch');
  }

  get hasExternalFormToggle() {
    return this.page
      .getByTestId(CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS.hasExternalForm)
      .locator('.cds--toggle__switch');
  }

  async setExternalStartForm(enabled: boolean): Promise<void> {
    const expected = String(enabled);

    await expect(async () => {
      if ((await this.hasExternalForm.getAttribute('aria-checked')) === expected) return;

      await this.hasExternalFormToggle.click({timeout: 5_000});
      await expect(this.hasExternalForm).toHaveAttribute('aria-checked', expected, {
        timeout: 5_000,
      });
    }).toPass({timeout: 20_000});
  }

  get externalFormUrl() {
    return this.page.getByTestId(CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS.externalFormUrl);
  }

  get externalFormDescription() {
    return this.page.getByTestId(
      CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS.externalFormDescription
    );
  }

  get externalFormSave() {
    return this.page.getByTestId(CASE_MANAGEMENT_EXTERNAL_START_FORM_TEST_IDS.externalFormSave);
  }

  // Link upload process
  get linkUploadProcessComboBox() {
    return this.page.getByTestId(ZGW_LINK_UPLOAD_PROCESS_TEST_IDS.comboBox);
  }

  get linkUploadProcessInput() {
    return this.linkUploadProcessComboBox.getByRole('combobox');
  }

  get linkUploadProcessClearButton() {
    return this.linkUploadProcessComboBox.getByRole('button', {name: 'Clear Selection'});
  }

  get linkUploadProcessMenuButton() {
    return this.linkUploadProcessComboBox.getByRole('button', {name: /menu/i});
  }

  get linkUploadProcessListbox() {
    return this.linkUploadProcessComboBox.getByRole('listbox');
  }

  get confirmationModalContinueButton() {
    return this.page.getByRole('button', {name: 'Continue'});
  }

  get confirmationModalSetActiveButton() {
    return this.page.getByRole('button', {name: 'Set as active version'});
  }

  // Case color
  get colorPanel(): ColorPanel {
    return new ColorPanel(this.page);
  }

  async getCaseColorViaApi(): Promise<string | null> {
    const {key, versionTag} = this.caseDefinitionFromUrl();
    const settings = await apiGet<{color?: string | null}>(
      `/api/management/v1/case-definition/${key}/version/${versionTag}/settings`
    );
    return settings.color ?? null;
  }

  /** Pass the version explicitly when the page may have moved to another (e.g. final) version. */
  async setCaseColorViaApi(color: string, version?: {key: string; versionTag: string}): Promise<void> {
    const {key, versionTag} = version ?? this.caseDefinitionFromUrl();
    await apiPatch(`/api/management/v1/case-definition/${key}/version/${versionTag}/settings`, {
      color,
    });
  }

  async clearCaseColorViaApi(version?: {key: string; versionTag: string}): Promise<void> {
    const {key, versionTag} = version ?? this.caseDefinitionFromUrl();
    await apiPatch(`/api/management/v1/case-definition/${key}/version/${versionTag}/settings`, {
      color: null,
    });
  }

  /** Clicks "Remove color" and returns the body of the settings PATCH it triggers. */
  async clearCaseColor(): Promise<Record<string, unknown>> {
    const [response] = await Promise.all([
      this.page.waitForResponse(
        res =>
          res.request().method() === 'PATCH' &&
          /\/case-definition\/[^/]+\/version\/[^/]+\/settings$/.test(new URL(res.url()).pathname)
      ),
      this.colorPanel.clearButton.click(),
    ]);
    expect(response.ok()).toBeTruthy();
    return response.request().postDataJSON();
  }

  /** Clicks a swatch and returns the body of the settings PATCH it triggers. */
  async pickCaseColor(hex: string): Promise<Record<string, unknown>> {
    const [response] = await Promise.all([
      this.page.waitForResponse(
        res => res.request().method() === 'PATCH' && /\/case-definition\/[^/]+\/version\/[^/]+\/settings$/.test(new URL(res.url()).pathname)
      ),
      this.colorPanel.swatch(hex).click(),
    ]);
    expect(response.ok()).toBeTruthy();
    return response.request().postDataJSON();
  }

  // Navigation
  // Navigate directly to the case-management list, then open the case.
  // Avoids the Admin menu + chart-heavy dashboard load, which can hang the
  // beforeAll hook or crash the Chromium renderer ("Target crashed").
  async goToCaseDetailsManagement(caseIdentifier: string) {
    console.log('Navigate to Case Details Management...');
    await this.page.goto('/case-management');
    await this.page.waitForSelector('valtimo-carbon-list');
    await this.page
      .getByRole('row')
      .filter({has: this.page.getByRole('cell', {name: caseIdentifier, exact: true})})
      .click();
    await this.page.waitForURL(/\/case-management\/case\//);
  }

  async switchCaseVersionViaDropdown(caseVersion: string) {
    await openAndSelectOption(
      this.versionSelectDropdown,
      this.page.getByRole('listbox').getByTestId(`caseVersion${caseVersion}`)
    );
  }

  async switchCaseVersionViaList() {
    await this.versionSelectDropdown.click();
    await this.seeAllVersionsButton.click();
    const firstRow = this.page.getByRole('row').nth(1);
    await firstRow.waitFor({state: 'visible'});
    await firstRow.click();
  }

  async exportCaseDefinition() {
    await this.moreButton.click();
    const [download] = await Promise.all([
      this.page.waitForEvent('download'),
      this.exportButton.click(),
    ]);

    return download;
  }

  async makeVersionGlobal(caseVersion: string): Promise<boolean> {
    await this.switchCaseVersionViaDropdown(caseVersion);

    await this.moreButton.click();

    const item = this.setActiveVersionButton;
    await expect(item).toBeVisible();

    // Check disabled state via the button
    const isDisabled = await item.evaluate(el => {
      const btn = el.querySelector('button') || el.querySelector('[role="menuitem"]');
      return btn ? (btn as HTMLButtonElement).disabled : el.hasAttribute('disabled');
    });
    if (isDisabled) {
      await this.page.keyboard.press('Escape');
      return false;
    }

    await item.click();
    await this.confirmationModalContinueButton.click();
    await this.confirmationModalSetActiveButton.click();
    return true;
  }

  async fillInExternalForm() {
    await this.externalFormUrl.fill(caseExternalFormConfiguration.url);
    await this.externalFormDescription.fill(caseExternalFormConfiguration.description);
    await this.externalFormSave.click();
  }

  /**
   * The combo box stays disabled while the version is final, while the process definitions
   * load (slow on a well-filled environment) and while a link save is in flight.
   */
  async waitForUploadProcessReady(): Promise<void> {
    const {key, versionTag} = this.caseDefinitionFromUrl();
    const version = await apiGet<{final: boolean}>(
      `/api/management/v1/case-definition/${key}/version/${versionTag}`
    );
    expect(version.final, `upload process link needs a draft, ${key} ${versionTag} is final`).toBe(
      false
    );
    await expect(
      this.linkUploadProcessInput,
      'upload process combo box should enable once the process definitions have loaded'
    ).toBeEnabled({timeout: UPLOAD_PROCESS_READY_TIMEOUT});
  }

  private isUploadProcessLinkSave(response: Response, method: 'PUT' | 'DELETE'): boolean {
    return (
      response.request().method() === method &&
      /\/case-definition\/[^/]+\/version\/[^/]+\/feature-process(\/DOCUMENT_UPLOAD)?$/.test(
        new URL(response.url()).pathname
      )
    );
  }

  async selectUploadProcess(processName: string) {
    await this.waitForUploadProcessReady();
    // Re-picking the linked process saves nothing, so no PUT would follow.
    if ((await this.linkUploadProcessInput.inputValue()) === processName) return;

    const [response] = await Promise.all([
      this.page.waitForResponse(response => this.isUploadProcessLinkSave(response, 'PUT'), {
        timeout: UPLOAD_PROCESS_SAVE_TIMEOUT,
      }),
      // Use exact matching: "Bezwaar" is a prefix of "Bezwaar ad-hoc FVM" etc.,
      // so a non-exact name match resolves to multiple options.
      openAndSelectOption(
        this.linkUploadProcessMenuButton,
        this.linkUploadProcessListbox.getByRole('option', {name: processName, exact: true})
      ),
    ]);
    expect(response.ok(), 'upload process link PUT should succeed').toBeTruthy();
    await this.waitForUploadProcessReady();
  }

  async clearUploadProcess() {
    await this.waitForUploadProcessReady();
    const [response] = await Promise.all([
      this.page.waitForResponse(response => this.isUploadProcessLinkSave(response, 'DELETE'), {
        timeout: UPLOAD_PROCESS_SAVE_TIMEOUT,
      }),
      this.linkUploadProcessClearButton.click(),
    ]);
    expect(response.ok(), 'upload process link DELETE should succeed').toBeTruthy();
    await this.waitForUploadProcessReady();
  }

  // ─── Case handler settings ───────────────────────────────────────
  //
  // `valtimo-case-management-case-handler` binds `[checked]` one-way to the case
  // settings it fetches, and only `[disabled]` to its own in-flight state. So the
  // toggles render *enabled and unchecked* in the window between paint and the
  // settings GET resolving, and then snap to the persisted value. Reading the
  // toggle in that window reports a state that was never real, which is why these
  // assertions have to be anchored on the settings request rather than on
  // "the switch is enabled".

  private isCaseSettingsRequest(response: Response, method: 'GET' | 'PATCH'): boolean {
    return (
      /\/api\/management\/v1\/case-definition\/[^/]+\/version\/[^/]+\/settings$/.test(
        response.url()
      ) && response.request().method() === method
    );
  }

  async openDraftVersionWithSettings(): Promise<string> {
    await this.page.reload();
    await this.page.waitForURL(CASE_DEFINITION_URL, {timeout: 30_000});

    const versionTag = await ensureDraftVersionSelected(this.page);
    await this.waitForCaseSettingsApplied();
    return versionTag;
  }

  async waitForCaseSettingsApplied(): Promise<void> {
    const settings = await this.getCaseHandlerSettingsViaApi();

    await this.caseHandlerCanHaveHandlerToggle.assertEnabled();
    await this.caseHandlerCanHaveHandlerToggle.assertChecked(!!settings.canHaveAssignee);
    await this.caseHandlerAutomaticallyAssignToggle.assertChecked(!!settings.autoAssignTasks);
  }

  async getCaseHandlerSettingsViaApi(): Promise<CaseHandlerSettings> {
    const {key, versionTag} = this.caseDefinitionFromUrl();
    return apiGet<CaseHandlerSettings>(
      `/api/management/v1/case-definition/${key}/version/${versionTag}/settings`
    );
  }

  caseDefinitionFromUrl(): {key: string; versionTag: string} {
    const match = CASE_DEFINITION_URL.exec(this.page.url());
    if (!match) {
      throw new Error(`[case-details] Not on a case definition page: ${this.page.url()}`);
    }
    return {key: match[1], versionTag: match[2]};
  }

  async setCaseHandlerSettingsViaApi(settings: CaseHandlerSettings): Promise<void> {
    const {key, versionTag} = this.caseDefinitionFromUrl();
    await apiPatch(
      `/api/management/v1/case-definition/${key}/version/${versionTag}/settings`,
      settings
    );

    await this.page.goto(`/case-management/case/${key}/version/${versionTag}/general`);
    await this.page.waitForURL(
      new RegExp(`/case/${escapeForRegExp(key)}/version/${escapeForRegExp(versionTag)}/`),
      {timeout: 30_000}
    );
    await this.waitForCaseSettingsApplied();
  }

  /**
   * Flip a case-handler toggle and wait for the PATCH *and* the refresh GET that
   * re-feeds `[checked]`. Without waiting for both, the assertion races the
   * server: Carbon flips optimistically, then the refresh overwrites it.
   */
  private async toggleCaseHandlerSetting(
    toggle: CarbonToggle,
    field: keyof CaseHandlerSettings,
    checked: boolean
  ): Promise<void> {
    let attempt = 0;

    await expect(async () => {
      if ((await this.getCaseHandlerSettingsViaApi())[field] === checked) return;

      const patched = this.page
        .waitForResponse(response => this.isCaseSettingsRequest(response, 'PATCH'), {
          timeout: 15_000,
        })
        .catch(() => undefined);
      const refreshed = this.page
        .waitForResponse(response => this.isCaseSettingsRequest(response, 'GET'), {timeout: 15_000})
        .catch(() => undefined);

      await toggle.clickOnce(attempt++);

      const patchResponse = await patched;
      if (patchResponse) {
        expect(patchResponse.ok(), 'case settings PATCH should succeed').toBeTruthy();
        await refreshed;
      }

      expect((await this.getCaseHandlerSettingsViaApi())[field]).toBe(checked);
    }).toPass({timeout: 45_000});

    await toggle.assertChecked(checked);
  }

  async setCanHaveHandler(checked: boolean): Promise<void> {
    await this.toggleCaseHandlerSetting(
      this.caseHandlerCanHaveHandlerToggle,
      'canHaveAssignee',
      checked
    );
  }

  async setAutomaticallyAssign(checked: boolean): Promise<void> {
    await this.toggleCaseHandlerSetting(
      this.caseHandlerAutomaticallyAssignToggle,
      'autoAssignTasks',
      checked
    );
  }
}
