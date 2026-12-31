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

import {createPublicKey, generateKeyPairSync, verify} from "node:crypto";
import {mkdtempSync, readFileSync, rmSync, writeFileSync} from "node:fs";
import {createRequire} from "node:module";
import {tmpdir} from "node:os";
import {join} from "node:path";
import {afterEach, describe, expect, it} from "vitest";
import {
  SIGNATURE_FILE,
  canonicalize,
  hashFile,
  keyFingerprint,
  loadSigningKey,
  signPluginFiles,
} from "./signing";
// @ts-ignore -- plain .mjs CLI helper without type declarations
import {signZipFile} from "../bin/sign-zip.mjs";

const AdmZip = createRequire(import.meta.url)("adm-zip");

/**
 * Shared with the GZAC Exchange, which verifies signatures against the same vector. If one of
 * these fails, the SDK produces signatures the Exchange will reject.
 */
const vector = JSON.parse(
  readFileSync(new URL("../../test-fixtures/signing-vector.json", import.meta.url), "utf-8")
) as {
  contents: Record<string, string>;
  files: Record<string, string>;
  canonical: string;
  privateKeyPem: string;
  publicKeyPem: string;
  keyFingerprint: string;
  signature: string;
  signatureJson: Record<string, unknown>;
};

const privateKey = loadSigningKey(vector.privateKeyPem);

function entries(contents: Record<string, string>): [string, Uint8Array][] {
  return Object.entries(contents).map(([path, text]) => [path, Buffer.from(text, "utf-8")]);
}

describe("signing (shared Exchange vector)", () => {
  it("hashes each file to the expected sha256", () => {
    for (const [path, text] of Object.entries(vector.contents)) {
      expect(hashFile(Buffer.from(text, "utf-8")), path).toBe(vector.files[path]);
    }
  });

  it("canonicalizes files to the expected JCS string", () => {
    expect(canonicalize(vector.files)).toBe(vector.canonical);
  });

  it("computes the expected key fingerprint from the private and the public key", () => {
    expect(keyFingerprint(privateKey)).toBe(vector.keyFingerprint);
    expect(keyFingerprint(createPublicKey(vector.publicKeyPem))).toBe(vector.keyFingerprint);
  });

  it("produces the expected signature.json", () => {
    expect(signPluginFiles(entries(vector.contents), privateKey)).toEqual(vector.signatureJson);
  });

  it("produces a signature that verifies over the canonical bytes", () => {
    const {signature} = signPluginFiles(entries(vector.contents), privateKey);
    const valid = verify(
      null,
      Buffer.from(vector.canonical, "utf-8"),
      createPublicKey(vector.publicKeyPem),
      Buffer.from(signature, "base64")
    );
    expect(valid).toBe(true);
  });
});

describe("signPluginFiles", () => {
  it("ignores an existing signature.json, so re-signing replaces it", () => {
    const withOld = [...entries(vector.contents), [SIGNATURE_FILE, Buffer.from("{}")]] as [
      string,
      Uint8Array,
    ][];
    expect(signPluginFiles(withOld, privateKey)).toEqual(vector.signatureJson);
  });

  it("returns files in sorted order whatever the input order", () => {
    const reversed = entries(vector.contents).reverse();
    const {files} = signPluginFiles(reversed, privateKey);
    expect(Object.keys(files)).toEqual(Object.keys(vector.files));
    expect(JSON.stringify(files)).toBe(vector.canonical);
  });

  it("throws on a duplicate path", () => {
    const duplicated = [...entries(vector.contents), ["plugin.wasm", Buffer.from("other")]] as [
      string,
      Uint8Array,
    ][];
    expect(() => signPluginFiles(duplicated, privateKey)).toThrow(
      "Duplicate entry in plugin package: plugin.wasm"
    );
  });
});

describe("loadSigningKey", () => {
  it.each([
    ["RSA", generateKeyPairSync("rsa", {modulusLength: 2048})],
    ["EC", generateKeyPairSync("ec", {namedCurve: "P-256"})],
  ])("rejects an %s key", (_name, pair) => {
    const pem = pair.privateKey.export({type: "pkcs8", format: "pem"});
    expect(() => loadSigningKey(pem)).toThrow("must be an Ed25519 private key");
  });

  it("rejects a public key", () => {
    expect(() => loadSigningKey(vector.publicKeyPem)).toThrow("Could not read the signing key");
  });

  it("rejects text that is not a key", () => {
    expect(() => loadSigningKey("not a key")).toThrow("Could not read the signing key");
  });
});

describe("signZipFile (bin/sign-zip.mjs)", () => {
  let dir: string | undefined;

  afterEach(() => {
    if (dir) rmSync(dir, {recursive: true, force: true});
    dir = undefined;
  });

  function writeVectorZip(): {zipPath: string; keyPath: string} {
    dir = mkdtempSync(join(tmpdir(), "plugin-sign-"));
    const zip = new AdmZip();
    for (const [path, content] of entries(vector.contents)) {
      zip.addFile(path, Buffer.from(content));
    }
    const zipPath = join(dir, "plugin.zip");
    zip.writeZip(zipPath);
    const keyPath = join(dir, "key.pem");
    writeFileSync(keyPath, vector.privateKeyPem);
    return {zipPath, keyPath};
  }

  function readZip(path: string): Record<string, string> {
    const result: Record<string, string> = {};
    for (const entry of new AdmZip(path).getEntries()) {
      if (!entry.isDirectory) result[entry.entryName] = entry.getData().toString("utf-8");
    }
    return result;
  }

  it("adds signature.json in place and leaves the other entries unchanged", () => {
    const {zipPath, keyPath} = writeVectorZip();

    const signature = signZipFile(zipPath, keyPath);

    expect(signature).toEqual(vector.signatureJson);
    const {[SIGNATURE_FILE]: written, ...rest} = readZip(zipPath);
    expect(rest).toEqual(vector.contents);
    expect(JSON.parse(written)).toEqual(vector.signatureJson);
  });

  it("replaces an existing signature.json when re-signing, and can write elsewhere", () => {
    const {zipPath, keyPath} = writeVectorZip();
    signZipFile(zipPath, keyPath);
    const outputPath = join(dir!, "signed.zip");

    signZipFile(zipPath, keyPath, outputPath);

    const signed = readZip(outputPath);
    expect(Object.keys(signed).filter(path => path === SIGNATURE_FILE)).toHaveLength(1);
    expect(JSON.parse(signed[SIGNATURE_FILE])).toEqual(vector.signatureJson);
  });

  it("rejects a ZIP without manifest.json", () => {
    const {zipPath, keyPath} = writeVectorZip();
    const zip = new AdmZip(zipPath);
    zip.deleteFile("manifest.json");
    zip.writeZip(zipPath);

    expect(() => signZipFile(zipPath, keyPath)).toThrow("no manifest.json");
  });
});
