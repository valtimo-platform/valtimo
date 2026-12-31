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
 * Signs a plugin package for the GZAC Exchange, which refuses an external plugin unless its ZIP
 * carries a valid `signature.json` made with an approved key of the uploader's organisation.
 *
 * `signature.json` sits at the ZIP root and lists every other entry with its SHA-256. The signed
 * bytes are the RFC 8785 (JCS) canonical JSON of that list, signed with Ed25519. The Exchange
 * checks all of it byte for byte, so the format here must not drift; the shared test vector in
 * `test-fixtures/signing-vector.json` pins it.
 *
 * Node-only, and deliberately kept out of the SDK's main entry: that entry is bundled into
 * plugin.wasm, where node:crypto does not exist. Only the packaging CLIs import this.
 */

import {createHash, createPrivateKey, createPublicKey, sign, type KeyObject} from "node:crypto";

/** Name of the signature file at the ZIP root. It is the one entry the signature does not cover. */
export const SIGNATURE_FILE = "signature.json";

/** Contents of `signature.json`. */
export interface PluginSignature {
  algorithm: "Ed25519";
  /** `SHA256:` + base64 of the SHA-256 of the public key's X.509 SPKI DER. */
  keyFingerprint: string;
  /** Every ZIP entry except `signature.json`, by `/`-separated path, sorted: `sha256:<hex>`. */
  files: Record<string, string>;
  /** Base64 Ed25519 signature over the UTF-8 bytes of {@link canonicalize}(files). */
  signature: string;
}

/** `sha256:` + the lowercase hex SHA-256 of the given bytes. */
export function hashFile(content: Uint8Array): string {
  return "sha256:" + createHash("sha256").update(content).digest("hex");
}

/**
 * RFC 8785 (JCS) canonical JSON of a flat string map. With string values only, JCS comes down to
 * keys sorted by UTF-16 code units (JavaScript's default sort) and JSON.stringify string escaping
 * without whitespace.
 */
export function canonicalize(files: Record<string, string>): string {
  const members = Object.keys(files)
    .sort()
    .map(path => `${JSON.stringify(path)}:${JSON.stringify(files[path])}`);
  return `{${members.join(",")}}`;
}

/** `SHA256:` + base64 of the SHA-256 of the key's X.509 SPKI DER. Accepts a private or public key. */
export function keyFingerprint(key: KeyObject): string {
  const publicKey = key.type === "private" ? createPublicKey(key) : key;
  const spki = publicKey.export({type: "spki", format: "der"});
  return "SHA256:" + createHash("sha256").update(spki).digest("base64");
}

/**
 * Reads the PKCS#8 PEM private key (`-----BEGIN PRIVATE KEY-----`) that the Exchange's
 * "Request key" dialog downloads. Throws a readable error for anything else.
 */
export function loadSigningKey(pem: string | Buffer): KeyObject {
  let key: KeyObject;
  try {
    key = createPrivateKey(pem);
  } catch (err) {
    throw new Error(
      "Could not read the signing key: expected a PEM private key (-----BEGIN PRIVATE KEY-----) " +
        `as downloaded from the GZAC Exchange (${(err as Error).message})`
    );
  }
  assertEd25519(key);
  return key;
}

/**
 * Builds `signature.json` for the given ZIP entries (`[path, bytes]`, `/`-separated paths, no
 * directory entries). An existing `signature.json` entry is skipped, so re-signing replaces it.
 * Throws on a duplicate path, which the Exchange would reject anyway.
 */
export function signPluginFiles(
  entries: Iterable<[string, Uint8Array]>,
  privateKey: KeyObject
): PluginSignature {
  assertEd25519(privateKey);

  const hashes = new Map<string, string>();
  for (const [path, content] of entries) {
    if (path === SIGNATURE_FILE) continue;
    if (hashes.has(path)) {
      throw new Error(`Duplicate entry in plugin package: ${path}`);
    }
    hashes.set(path, hashFile(content));
  }

  const files: Record<string, string> = {};
  for (const path of [...hashes.keys()].sort()) {
    files[path] = hashes.get(path)!;
  }

  const signature = sign(null, Buffer.from(canonicalize(files), "utf-8"), privateKey);
  return {
    algorithm: "Ed25519",
    keyFingerprint: keyFingerprint(privateKey),
    files,
    signature: signature.toString("base64"),
  };
}

function assertEd25519(key: KeyObject): void {
  if (key.type !== "private") {
    throw new Error(`The signing key must be an Ed25519 private key, but got a ${key.type} key`);
  }
  if (key.asymmetricKeyType !== "ed25519") {
    throw new Error(
      `The signing key must be an Ed25519 private key, but got a ${key.asymmetricKeyType} key`
    );
  }
}
