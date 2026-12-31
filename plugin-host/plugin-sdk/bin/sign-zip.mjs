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

/**
 * Signs a packed plugin ZIP for the GZAC Exchange. Shared by `valtimo-plugin-sign` and
 * `valtimo-plugin-pack --key`, so both produce the same `signature.json`.
 *
 * Signs the ZIP entries rather than the source tree: `valtimo-plugin-pack` rewrites manifest.json
 * while zipping, so hashes of the source files would not match what the Exchange receives.
 */

import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { SIGNATURE_FILE, loadSigningKey, signPluginFiles } from "@valtimo/plugin-sdk/signing";

const require = createRequire(import.meta.url);
const AdmZip = require("adm-zip");

/**
 * Adds (or replaces) `signature.json` in the ZIP at `zipPath` and writes the result to
 * `outputPath` (in place by default).
 *
 * @returns the signature, so callers can report the file count and key fingerprint.
 * @throws when the key is unreadable or not Ed25519, the ZIP has no manifest.json, or it has a
 *   duplicate entry.
 */
export function signZipFile(zipPath, keyPath, outputPath = zipPath) {
  const privateKey = loadSigningKey(readFileSync(keyPath));
  const zip = new AdmZip(zipPath);
  const entries = zip
    .getEntries()
    .filter(entry => !entry.isDirectory)
    .map(entry => [entry.entryName, entry.getData()]);

  if (!entries.some(([path]) => path === "manifest.json")) {
    throw new Error(`${zipPath} is not a plugin package: it has no manifest.json at its root`);
  }

  const signature = signPluginFiles(entries, privateKey);
  if (zip.getEntry(SIGNATURE_FILE)) {
    zip.deleteFile(SIGNATURE_FILE);
  }
  zip.addFile(SIGNATURE_FILE, Buffer.from(JSON.stringify(signature, null, 2) + "\n", "utf-8"));
  zip.writeZip(outputPath);
  return signature;
}
