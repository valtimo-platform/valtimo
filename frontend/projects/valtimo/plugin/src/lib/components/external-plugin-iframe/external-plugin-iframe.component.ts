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

import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  EventEmitter,
  inject,
  Injector,
  Input,
  OnDestroy,
  OnInit,
  Output,
  signal,
  ViewChild,
} from '@angular/core';
import {CommonModule} from '@angular/common';
import {DomSanitizer, SafeResourceUrl} from '@angular/platform-browser';
import {Router} from '@angular/router';
import {
  catchError,
  defer,
  forkJoin,
  map,
  Observable,
  of,
  shareReplay,
  Subscription,
  take,
} from 'rxjs';
import {TranslateService} from '@ngx-translate/core';
import {
  CdsThemeService,
  CurrentCarbonTheme,
  SidePanelOrigin,
  SidePanelService,
} from '@valtimo/components';
import {DocumentService} from '@valtimo/document';
import {ConfigService} from '@valtimo/shared';
import {ExternalPluginEndpoint, ExternalPluginPanelOffer} from '../../models';
import {isExternalPluginExternalLinkAllowed} from '../../utils/external-plugin-external-link.utils';
import {ExternalPluginSidePanelComponent} from '../external-plugin-side-panel/external-plugin-side-panel.component';

/**
 * Ceiling for an iframe height reported from inside the sandbox. High enough for any legitimate
 * form or report, low enough that a bad value cannot turn the surrounding page into an endless
 * scroll.
 */
const MAX_IFRAME_HEIGHT = 20000;

const MAX_PANEL_TEXT_LENGTH = 200;

/** Context keys that name the case; only GZAC's surface context may set them. */
const CASE_CONTEXT_KEYS = ['documentId', 'caseDefinitionKey'];

const MAX_NAVIGATE_ROUTE_LENGTH = 512;

/**
 * The only routes a plugin may navigate to: a case list, a case, or a tab of a case. The character
 * classes leave no room for a scheme, host, query, fragment, percent-encoding, dot segments,
 * backslashes or empty segments.
 */
const NAVIGATE_ROUTE_PATTERN =
  /^\/cases\/[A-Za-z0-9][A-Za-z0-9_-]{0,127}(?:\/document\/[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}(?:\/[A-Za-z0-9][A-Za-z0-9_-]{0,127})?)?$/;

/** Longest URL a plugin may ask to open in a new tab; the common browser limit. */
const MAX_EXTERNAL_URL_LENGTH = 2048;

const MAX_CORRELATION_ID_LENGTH = 128;

/** Why an `openExternal` request was refused; the SDK's `OpenExternalRefusal`. */
type OpenExternalRefusal = 'invalid_url' | 'not_allowed' | 'no_activation' | 'blocked';

@Component({
  standalone: true,
  selector: 'valtimo-external-plugin-iframe',
  templateUrl: './external-plugin-iframe.component.html',
  styleUrls: ['./external-plugin-iframe.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule],
})
export class ExternalPluginIframeComponent implements OnInit, OnDestroy {
  @ViewChild('pluginIframe') public iframeRef!: ElementRef<HTMLIFrameElement>;

  @Input() public bundleUrl!: string;
  @Input() public context: Record<string, unknown> = {};
  @Input() public prefillConfiguration: {
    title: string;
    configuration: Record<string, unknown>;
  } | null = null;
  /**
   * Downscoped user token used **parent-side only** to authorise proxied GZAC reads. It is never
   * sent into the iframe (the iframe is at an opaque origin and holds no credential).
   */
  @Input() public userToken: string | null = null;
  /** `${baseUrl}/${version}/data` — the plugin host route that backs `target: "plugin"` requests. */
  @Input() public pluginDataUrl: string | null = null;
  /** Optional client-side allowlist precheck for GZAC proxy calls (the server is authoritative). */
  @Input() public allowedEndpoints?: ExternalPluginEndpoint[];
  /** External-plugin configuration id, forwarded to the plugin host for `target: "plugin"` calls. */
  @Input() public configurationId: string | null = null;
  /**
   * The pages this configuration's screens may open in a new tab, as GZAC derived them from the
   * configuration's `x-external-link` property values (reported with the user token). An
   * `openExternal` request for a URL outside these is refused; the default allows nothing.
   */
  @Input() public externalLinks: Array<string> = [];
  /**
   * Grow the iframe to the height its content reports, instead of leaving it to CSS.
   *
   * Opt-in rather than always-on: the SDK reports height from every bundle, so switching this on for
   * a surface changes how that surface lays out. Surfaces are moved over one at a time so each can
   * be looked at, rather than all of them shifting at once.
   */
  @Input() public autoHeight = false;

  @Output() public configurationChangedEvent = new EventEmitter<{
    valid: boolean;
    title: string;
    data: Record<string, unknown>;
  }>();
  @Output() public readyEvent = new EventEmitter<void>();
  /**
   * Emitted when a task-form bundle reports it has itself completed the user task (Level 2 — through
   * the plugin, under the downscoped user token). The host reacts by closing the task and refreshing
   * the list — it does not complete the task itself.
   */
  @Output() public taskCompletedEvent = new EventEmitter<void>();
  /**
   * Emitted when a task-form bundle hands its collected data up to be submitted (Level 0/1). The
   * consumer submits it to GZAC and must reply with {@link sendSubmitResult} using the same
   * `correlationId` so the iframe's `submitTask` promise resolves.
   */
  @Output() public submitTaskEvent = new EventEmitter<{
    correlationId: string;
    data: Record<string, unknown>;
  }>();

  public readonly $trustedUrl = signal<SafeResourceUrl | null>(null);

  private readonly _onMessageBound = this._onMessage.bind(this);
  private readonly _subscriptions = new Subscription();
  /** Offers waiting for their case to resolve, by key without the case. */
  private readonly _pendingPanelOffers = new Map<string, Subscription>();
  private _theme: CurrentCarbonTheme = CurrentCarbonTheme.WHITE;
  /** Pathname prefix all proxied GZAC calls must stay under (derived from the API endpoint URI). */
  private readonly _apiBasePath: string;

  constructor(
    private readonly _sanitizer: DomSanitizer,
    private readonly _translateService: TranslateService,
    private readonly _configService: ConfigService,
    // Defaults keep subclasses that call super() with the original three arguments working.
    private readonly _sidePanelService: SidePanelService = inject(SidePanelService),
    private readonly _cdsThemeService: CdsThemeService = inject(CdsThemeService),
    private readonly _injector: Injector = inject(Injector)
  ) {
    this._apiBasePath = this._deriveApiBasePath();
  }

  public ngOnInit(): void {
    // Only http(s) bundle URLs may be trusted as an iframe src: anything else (javascript:, data:,
    // malformed, …) would defeat the sandbox and is silently ignored, leaving the iframe unrendered.
    if (this.bundleUrl && this._isSafeBundleUrl(this.bundleUrl)) {
      this.$trustedUrl.set(this._sanitizer.bypassSecurityTrustResourceUrl(this.bundleUrl));
    }

    window.addEventListener('message', this._onMessageBound);

    this._subscriptions.add(
      this._cdsThemeService.currentTheme$.subscribe(theme => {
        const changed = theme !== this._theme;
        this._theme = theme;
        if (changed) this._postToIframe('themeChanged', {theme});
      })
    );
  }

  public ngOnDestroy(): void {
    window.removeEventListener('message', this._onMessageBound);
    this._subscriptions.unsubscribe();
  }

  public triggerSave(): void {
    this._postToIframe('save', {});
  }

  /**
   * Reply to a {@link submitTaskEvent}: tell the iframe whether GZAC accepted the submission. On a
   * validation failure `errors`/`fieldErrors` let the plugin render messages without being torn down.
   */
  public sendSubmitResult(result: {
    correlationId: string;
    ok: boolean;
    errors?: string[];
    fieldErrors?: Record<string, string>;
  }): void {
    this._postToIframe('submitResult', result);
  }

  public sendPrefillConfiguration(prefill: {
    title: string;
    configuration: Record<string, unknown>;
  }): void {
    this._postToIframe('prefillConfiguration', {
      title: prefill.title,
      configuration: prefill.configuration,
    });
  }

  public onIframeLoad(): void {
    this._postToIframe('init', {
      context: this.context,
      theme: this._theme,
      locale: this._translateService.currentLang ?? this._translateService.defaultLang ?? 'en',
    });
  }

  private _postToIframe(event: string, payload: unknown): void {
    const iframe = this.iframeRef?.nativeElement;
    if (!iframe?.contentWindow) return;

    // The iframe is at an opaque origin (sandbox without allow-same-origin), which cannot be
    // addressed by a specific targetOrigin — so we post to '*'. Acceptable because nothing secret
    // (never the token) is ever sent into the iframe.
    iframe.contentWindow.postMessage({source: 'valtimo-host', event, payload}, '*');
  }

  private _onMessage(event: MessageEvent): void {
    const data = event.data;
    if (!data || typeof data !== 'object' || data.source !== 'valtimo-plugin') return;

    // An opaque-origin iframe reports `event.origin === "null"`, so origin-equality can't be used.
    // Validate the message comes from *our* iframe by comparing the source window instead.
    const iframe = this.iframeRef?.nativeElement;
    if (!iframe?.contentWindow || event.source !== iframe.contentWindow) return;

    switch (data.event) {
      case 'ready':
        this.readyEvent.emit();
        if (this.prefillConfiguration) {
          this.sendPrefillConfiguration(this.prefillConfiguration);
        }
        break;
      case 'configurationChanged':
        this.configurationChangedEvent.emit(data.payload);
        break;
      case 'taskCompleted':
        this.taskCompletedEvent.emit();
        break;
      case 'submitTask':
        this.submitTaskEvent.emit(data.payload);
        break;
      case 'resize':
        this._applyReportedHeight(data.payload);
        break;
      case 'proxyRequest':
        void this._handleProxyRequest(data.payload);
        break;
      case 'offerPanel':
        this._offerPanel(data.payload);
        break;
      case 'withdrawPanel':
        this._withdrawPanel(data.payload);
        break;
      case 'navigate':
        this._navigate(data.payload);
        break;
      case 'openExternal':
        this._openExternal(data.payload);
        break;
    }
  }

  /**
   * Opens an external page in a new tab for the plugin, which the sandbox keeps from doing so
   * itself. Only a URL within one of the configuration's {@link externalLinks} is opened — the
   * admin entering that value is what allows the page — and only during transient user activation,
   * as for {@link _navigate}. The new tab gets no `opener`, so the page cannot reach this window.
   * Every request is answered with an `openExternalResult`, so the plugin can fall back (showing
   * the link to copy, say) when the page was not opened.
   */
  private _openExternal(payload: unknown): void {
    const {correlationId, url} = (payload ?? {}) as {correlationId?: unknown; url?: unknown};
    if (
      typeof correlationId !== 'string' ||
      correlationId.length === 0 ||
      correlationId.length > MAX_CORRELATION_ID_LENGTH
    ) {
      console.warn('Ignored openExternal request from external plugin: no usable correlation id');
      return;
    }
    const refuse = (reason: OpenExternalRefusal): void => {
      console.warn(`Refused openExternal request from external plugin: ${reason}`);
      this._postToIframe('openExternalResult', {correlationId, opened: false, reason});
    };

    if (
      typeof url !== 'string' ||
      url.length > MAX_EXTERNAL_URL_LENGTH ||
      !this._isAbsoluteHttpUrl(url)
    ) {
      refuse('invalid_url');
      return;
    }
    if (!isExternalPluginExternalLinkAllowed(url, this.externalLinks ?? [])) {
      refuse('not_allowed');
      return;
    }
    const userActivation = (navigator as {userActivation?: {isActive?: boolean}}).userActivation;
    if (userActivation?.isActive !== true) {
      refuse('no_activation');
      return;
    }

    // No `noopener` feature: it makes window.open return null even on success, hiding a blocked tab.
    const tab = window.open(url, '_blank');
    if (!tab) {
      refuse('blocked');
      return;
    }
    try {
      tab.opener = null;
    } catch {
      // Already cross-origin — browser applied its own opener policy
    }
    this._postToIframe('openExternalResult', {correlationId, opened: true});
  }

  /**
   * Opens a case page the plugin asked for. Only routes matching {@link NAVIGATE_ROUTE_PATTERN} are
   * followed, and only through the router, so the target is always a page of this app.
   *
   * Requires transient user activation: a click inside the iframe also activates this window, so a
   * button in the plugin works, while a plugin cannot move the user away on its own. Browsers that
   * do not expose `navigator.userActivation` never navigate.
   */
  private _navigate(payload: unknown): void {
    const route = (payload as {route?: unknown} | null)?.route;
    if (
      typeof route !== 'string' ||
      route.length > MAX_NAVIGATE_ROUTE_LENGTH ||
      !NAVIGATE_ROUTE_PATTERN.test(route)
    ) {
      console.warn('Ignored navigate request from external plugin: route not allowed');
      return;
    }

    const userActivation = (navigator as {userActivation?: {isActive?: boolean}}).userActivation;
    if (userActivation?.isActive !== true) {
      console.warn('Ignored navigate request from external plugin: no user activation');
      return;
    }

    void this._injector.get(Router).navigateByUrl(route);
  }

  /**
   * Offers one of this configuration's own `side-panel` bundles to the app-wide side panel. The
   * bundle URL is resolved by GZAC, never taken from the iframe. This surface's context is trusted
   * and overrides same-named keys in the plugin-supplied context; the keys naming the case are
   * GZAC's alone.
   */
  private _offerPanel(payload: unknown): void {
    const offer = this._parsePanelOffer(payload);
    if (!offer || !this.configurationId) return;

    const configurationId = this.configurationId;
    const documentId = this._contextString('documentId');
    // Per case: the same key offered for another case gets a fresh iframe with that case's context.
    const key = `${this._panelKeyBase(offer.bundleKey, offer.key)}:${encodeURIComponent(documentId ?? '')}`;
    const pluginContext = Object.fromEntries(
      Object.entries(offer.context ?? {}).filter(([name]) => !CASE_CONTEXT_KEYS.includes(name))
    );

    this._cancelPendingPanelOffer(offer.bundleKey, offer.key);
    const subscription = this._caseOrigin(documentId).subscribe(origin => {
      this._pendingPanelOffers.delete(this._panelKeyBase(offer.bundleKey, offer.key));
      this._sidePanelService.offer({
        key,
        title: offer.title,
        subtitle: offer.subtitle,
        // Named by GZAC, never by the plugin, so the user can trust which case it is for.
        origin,
        pinned: offer.pinned,
        component: ExternalPluginSidePanelComponent,
        inputs: {
          bundleKey: offer.bundleKey ?? null,
          configurationId,
          context: {...pluginContext, ...this.context},
        },
      });
    });
    if (!subscription.closed) {
      this._pendingPanelOffers.set(this._panelKeyBase(offer.bundleKey, offer.key), subscription);
    }
  }

  /**
   * Withdraws the panel only when it still shows this configuration's content under that key, for
   * whichever case it was offered.
   */
  private _withdrawPanel(payload: unknown): void {
    const {bundleKey, key} = (payload ?? {}) as {bundleKey?: unknown; key?: unknown};
    if (!this.configurationId || !this._isPanelText(key)) return;
    if (bundleKey !== undefined && !this._isPanelText(bundleKey)) return;

    this._cancelPendingPanelOffer(bundleKey as string | undefined, key);
    const keyBase = `${this._panelKeyBase(bundleKey as string | undefined, key)}:`;
    this._sidePanelService.current$.pipe(take(1)).subscribe(current => {
      if (current?.key.startsWith(keyBase)) this._sidePanelService.withdraw(current.key);
    });
  }

  private _cancelPendingPanelOffer(bundleKey: string | undefined, key: string): void {
    const keyBase = this._panelKeyBase(bundleKey, key);
    this._pendingPanelOffers.get(keyBase)?.unsubscribe();
    this._pendingPanelOffers.delete(keyBase);
  }

  /** Synchronous when the surface names the case; a task form only knows its document. */
  private _caseOrigin(documentId: string | null): Observable<SidePanelOrigin | undefined> {
    if (!documentId) return of(undefined);

    const caseDefinitionKey = this._contextString('caseDefinitionKey');
    const caseDefinitionKey$: Observable<string | null> = caseDefinitionKey
      ? of(caseDefinitionKey)
      : defer(() => this._injector.get(DocumentService).getDocument(documentId)).pipe(
          map(document => document?.definitionId?.name || null),
          catchError(() => of(null))
        );

    return caseDefinitionKey$.pipe(
      map(definitionKey =>
        definitionKey
          ? {
              route: ['/cases', definitionKey, 'document', documentId],
              label: this._caseLabel(definitionKey, documentId),
            }
          : undefined
      )
    );
  }

  /** E.g. "Inwonerplan #12". Resolved only once shown. */
  private _caseLabel(caseDefinitionKey: string, documentId: string): Observable<string> {
    return defer(() => {
      const documentService = this._injector.get(DocumentService);
      return forkJoin({
        caseDefinition: documentService
          .getActiveCaseDefinition(caseDefinitionKey)
          .pipe(catchError(() => of(null))),
        documentDefinition: documentService
          .getDocumentDefinition(caseDefinitionKey)
          .pipe(catchError(() => of(null))),
        document: documentService.getDocument(documentId).pipe(catchError(() => of(null))),
      });
    }).pipe(
      map(({caseDefinition, documentDefinition, document}) => {
        const name = caseDefinition?.name || documentDefinition?.schema?.title || caseDefinitionKey;
        return document?.sequence ? `${name} #${document.sequence}` : name;
      }),
      shareReplay({bufferSize: 1, refCount: false})
    );
  }

  private _contextString(name: string): string | null {
    const value = this.context?.[name];
    return typeof value === 'string' && value ? value : null;
  }

  private _isPanelText(value: unknown): value is string {
    return typeof value === 'string' && value.length > 0 && value.length <= MAX_PANEL_TEXT_LENGTH;
  }

  private _panelKeyBase(bundleKey: string | undefined, key: string): string {
    return `external-plugin:${this.configurationId}:${encodeURIComponent(bundleKey ?? '')}:${encodeURIComponent(key)}`;
  }

  private _parsePanelOffer(payload: unknown): ExternalPluginPanelOffer | null {
    if (!payload || typeof payload !== 'object') return null;
    const {bundleKey, key, title, subtitle, pinned, context} = payload as Record<string, unknown>;

    if (!this._isPanelText(key) || !this._isPanelText(title)) return null;
    if (bundleKey !== undefined && !this._isPanelText(bundleKey)) return null;
    if (subtitle !== undefined && !this._isPanelText(subtitle)) return null;
    if (pinned !== undefined && typeof pinned !== 'boolean') return null;
    if (
      context !== undefined &&
      (!context || typeof context !== 'object' || Array.isArray(context))
    ) {
      return null;
    }

    return {
      bundleKey: bundleKey as string | undefined,
      key,
      title,
      subtitle: subtitle as string | undefined,
      pinned: pinned as boolean | undefined,
      context: context as Record<string, unknown> | undefined,
    };
  }

  /**
   * Size the iframe to the height its content reported. The iframe is at an opaque origin, so this
   * is the only way the parent can learn how tall the content is — `contentDocument` is inaccessible
   * by design (sandbox without `allow-same-origin`).
   *
   * The value comes from inside the iframe and is therefore untrusted: a buggy or hostile bundle
   * could report a height that pushes the surrounding page around. Clamped to
   * {@link MAX_IFRAME_HEIGHT} so the worst case is an over-tall panel rather than a page whose
   * layout a plugin controls.
   */
  private _applyReportedHeight(payload: unknown): void {
    if (!this.autoHeight) return;

    const reported = (payload as {height?: unknown} | null)?.height;
    if (typeof reported !== 'number' || !Number.isFinite(reported) || reported <= 0) return;

    const iframe = this.iframeRef?.nativeElement;
    if (!iframe) return;

    iframe.style.height = `${Math.min(Math.ceil(reported), MAX_IFRAME_HEIGHT)}px`;
  }

  /**
   * Performs an allow-listed call on the iframe's behalf and posts the **data only** back as a
   * `proxyResponse`. The downscoped user token is attached parent-side and never enters a
   * postMessage.
   */
  private async _handleProxyRequest(payload: {
    correlationId: string;
    target: 'gzac' | 'plugin';
    method: string;
    path: string;
    query?: Record<string, string>;
    body?: unknown;
    headers?: Record<string, string>;
  }): Promise<void> {
    const {correlationId, target, method, path, query, body, headers} = payload ?? ({} as never);

    try {
      const result =
        target === 'gzac'
          ? await this._proxyToGzac(method, path, body, headers)
          : await this._proxyToPlugin(method, path, query, body);
      this._postToIframe('proxyResponse', {correlationId, ...result});
    } catch (error) {
      this._postToIframe('proxyResponse', {
        correlationId,
        status: 0,
        error: error instanceof Error ? error.message : String(error),
      });
    }
  }

  private async _proxyToGzac(
    method: string,
    path: string,
    body: unknown,
    headers?: Record<string, string>
  ): Promise<{status: number; body: unknown}> {
    if (!this.userToken) {
      throw new Error('No user token available for proxied GZAC call');
    }

    // The iframe-supplied path is untrusted: resolve it against our own origin and hard-require the
    // result to stay same-origin. This rejects absolute URLs to other origins, protocol-relative
    // `//host/...` forms and non-http schemes like `javascript:` — a compromised bundle must never
    // be able to point the fetch (and thus the bearer token) at a foreign host.
    let url: URL;
    try {
      url = new URL(path, window.location.origin);
    } catch {
      return {status: 403, body: {error: 'Malformed proxy request path'}};
    }
    if (url.origin !== window.location.origin) {
      return {status: 403, body: {error: 'Proxied GZAC calls must be same-origin'}};
    }

    // Second hard guarantee: only paths under the GZAC API base path may be reached via the proxy.
    if (!url.pathname.startsWith(this._apiBasePath)) {
      return {
        status: 403,
        body: {error: `Proxied GZAC calls must target the API base path (${this._apiBasePath})`},
      };
    }

    // From here on only the normalized same-origin path is used — never the raw iframe input.
    const normalizedPath = url.pathname + url.search;

    if (!this._isAllowed(method, normalizedPath)) {
      return {status: 403, body: {error: 'Endpoint not allowed for this plugin surface'}};
    }

    const upperMethod = method.toUpperCase();
    const hasBody = body !== undefined && upperMethod !== 'GET' && upperMethod !== 'HEAD';

    // Raw fetch (NOT HttpClient) so the Keycloak bearer interceptor never attaches the full Keycloak
    // token alongside the downscoped one — a confused-deputy guard.
    const response = await fetch(normalizedPath, {
      method: upperMethod,
      headers: {
        ...(headers ?? {}),
        Authorization: `Bearer ${this.userToken}`,
        ...(hasBody ? {'Content-Type': 'application/json'} : {}),
      },
      ...(hasBody ? {body: JSON.stringify(body)} : {}),
    });

    return {status: response.status, body: await this._readBody(response)};
  }

  private async _proxyToPlugin(
    method: string,
    path: string,
    query: Record<string, string> | undefined,
    body: unknown
  ): Promise<{status: number; body: unknown}> {
    if (!this.pluginDataUrl) {
      throw new Error('No plugin data URL configured');
    }

    // The host requires the downscoped user token and introspects it against GZAC before any Wasm
    // runs, so a call without one can never succeed. Answer locally instead of burning a network
    // round-trip; the plugin can retry once the tab has minted its token.
    if (!this.userToken) {
      return {status: 401, body: {error: 'User token not available for plugin data call'}};
    }

    const response = await fetch(this.pluginDataUrl, {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({
        configurationId: this.configurationId ?? undefined,
        method,
        path,
        query,
        body,
        context: this.context,
        // Forward the downscoped user token: the host requires it (it introspects the token against
        // GZAC before executing Wasm), and it lets a `handle_request` handler call GZAC *as the
        // user* (gzacApi.asUser). NOTE: this hands the user token to the plugin host — a deliberate
        // relaxation of the "token never leaves the browser" guarantee, bounded by PBAC ∩ allowlist
        // and the token's short TTL. The plugin only receives data, never the token itself.
        userToken: this.userToken,
      }),
    });

    return {status: response.status, body: await this._readBody(response)};
  }

  private async _readBody(response: Response): Promise<unknown> {
    const text = await response.text();
    if (!text) return null;
    try {
      return JSON.parse(text);
    } catch {
      return text;
    }
  }

  /**
   * Client-side allowlist precheck. Semantics of `allowedEndpoints`:
   * - `undefined` — no allowlist was provided: skip this precheck. The same-origin + API-base-path
   *   hard guarantees in {@link _proxyToGzac} and the server-side allowlist remain authoritative.
   * - empty array — an allowlist WAS provided but grants nothing: deny every call. An empty
   *   allowlist must never be treated as "allow all".
   */
  private _isAllowed(method: string, path: string): boolean {
    if (this.allowedEndpoints === undefined) return true;
    const pathname = path.split('?')[0];
    return this.allowedEndpoints.some(
      endpoint =>
        endpoint.method.toUpperCase() === method.toUpperCase() &&
        this._matchesPattern(endpoint.pattern, pathname)
    );
  }

  /**
   * Computes the pathname of the configured GZAC API endpoint (`valtimoApi.endpointUri`), which may
   * be absolute (`http://localhost:8080/api/`) or relative (`/api/`). Falls back to `/api/` when
   * missing or unparseable.
   */
  private _deriveApiBasePath(): string {
    try {
      const endpointUri = this._configService.config?.valtimoApi?.endpointUri;
      if (!endpointUri) return '/api/';
      const pathname = new URL(endpointUri, window.location.origin).pathname;
      return pathname.endsWith('/') ? pathname : `${pathname}/`;
    } catch {
      return '/api/';
    }
  }

  /** Unlike {@link _isSafeBundleUrl}, a relative URL does not count: nothing resolves it here. */
  private _isAbsoluteHttpUrl(url: string): boolean {
    try {
      const parsed = new URL(url);
      return parsed.protocol === 'http:' || parsed.protocol === 'https:';
    } catch {
      return false;
    }
  }

  private _isSafeBundleUrl(bundleUrl: string): boolean {
    try {
      const url = new URL(bundleUrl, window.location.origin);
      return url.protocol === 'http:' || url.protocol === 'https:';
    } catch {
      return false;
    }
  }

  private _matchesPattern(pattern: string, pathname: string): boolean {
    // Translate an Ant-style pattern (`*` single segment, `**` any) to a RegExp. Mirrors the
    // server-side AntPathRequestMatcher closely enough for a client-side precheck.
    const regex = pattern
      .replace(/[.+?^${}()|[\]\\]/g, '\\$&')
      .replace(/\*\*/g, '§§')
      .replace(/\*/g, '[^/]*')
      .replace(/§§/g, '.*');
    return new RegExp(`^${regex}$`).test(pathname);
  }
}
