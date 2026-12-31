#!/usr/bin/env node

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
 * valtimo-plugin-sign
 *
 * Signs a plugin .zip package built by valtimo-plugin-pack, so the GZAC Exchange accepts it. Adds
 * signature.json at the ZIP root, replacing an existing one. The key is the Ed25519 PKCS#8 PEM
 * downloaded from the Exchange (Profile > Signing keys), approved by an Exchange admin.
 *
 * Sign after packing: pack rewrites manifest.json while zipping.
 *
 * Usage: valtimo-plugin-sign <plugin.zip> --key <private-key.pem> [--output signed.zip]
 */

import { existsSync } from "node:fs";
import { resolve } from "node:path";
import { signZipFile } from "./sign-zip.mjs";

const USAGE = "Usage: valtimo-plugin-sign <plugin.zip> --key <private-key.pem> [--output signed.zip]";

const args = process.argv.slice(2);

function getArg(name) {
  const idx = args.indexOf(`--${name}`);
  return idx >= 0 ? args[idx + 1] : undefined;
}

function fail(message) {
  console.error(`[valtimo-plugin-sign] ${message}`);
  process.exit(1);
}

const valueFlags = new Set(["--key", "--output"]);
const positional = args.filter((arg, i) => !arg.startsWith("--") && !valueFlags.has(args[i - 1]));

const zipArg = positional[0];
const keyArg = getArg("key");
if (!zipArg || !keyArg) {
  fail(`Missing ${!zipArg ? "plugin ZIP" : "--key"}. ${USAGE}`);
}

const cwd = process.cwd();
const zipPath = resolve(cwd, zipArg);
const keyPath = resolve(cwd, keyArg);
const outputPath = resolve(cwd, getArg("output") || zipArg);

if (!existsSync(zipPath)) fail(`Plugin ZIP not found: ${zipPath}`);
if (!existsSync(keyPath)) fail(`Signing key not found: ${keyPath}`);

try {
  const signature = signZipFile(zipPath, keyPath, outputPath);
  console.log(
    `[valtimo-plugin-sign] Signed ${Object.keys(signature.files).length} files with ${signature.keyFingerprint}`
  );
  if (outputPath !== zipPath) {
    console.log(`[valtimo-plugin-sign] Wrote: ${outputPath}`);
  }
} catch (err) {
  fail(err.message);
}
