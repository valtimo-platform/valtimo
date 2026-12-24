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

import {SafeResourceUrl} from '@angular/platform-browser';

export type DocumentPreviewLoadMode = 'auto' | 'button';

export type DocumentPreviewKind = 'pdf' | 'image' | 'other';

export type DocumentPreviewError =
  | 'noAccess'
  | 'notFound'
  | 'notAvailable'
  | 'unsupportedUrl'
  | 'generic';

/** One file to preview, as found in the component value. */
export interface DocumentPreviewSource {
  name: string | null;
  /** Download URL, when the value contains one directly (for example a process variable). */
  url: string | null;
  /** Temporary resource id of an uploaded file. Its Documenten API download URL is looked up. */
  resourceId: string | null;
  /** The file's own URL, used when no download URL is stored for the resource. */
  fallbackUrl: string | null;
}

export interface DocumentPreviewItem {
  source: DocumentPreviewSource;
  state: 'idle' | 'loading' | 'ready' | 'error';
  kind?: DocumentPreviewKind;
  downloadUrl?: string;
  objectUrl?: string;
  safeUrl?: SafeResourceUrl;
  error?: DocumentPreviewError;
}
