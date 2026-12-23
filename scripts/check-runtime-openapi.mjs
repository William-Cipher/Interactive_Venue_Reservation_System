#!/usr/bin/env node
// Compares the running Springdoc /api/v1/api-docs with the bundled OpenAPI paths (all 48 operations).
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const require = createRequire(new URL("../web/package.json", import.meta.url));
const YAML = require("yaml");

const specUrl = process.env.RUNTIME_SPEC_URL || "http://localhost:8080/api/v1/api-docs";
const bundlePath = new URL("../contracts/dist/openapi.yaml", import.meta.url);
const expectedDoc = YAML.parse(readFileSync(bundlePath, "utf-8"));
const httpMethods = new Set(["get", "post", "put", "patch", "delete"]);

function opSet(doc, stripPrefix) {
  const out = new Set();
  for (const [p, item] of Object.entries(doc.paths || {})) {
    let norm = p;
    if (stripPrefix && norm.startsWith(stripPrefix)) norm = norm.slice(stripPrefix.length) || "/";
    for (const m of Object.keys(item)) if (httpMethods.has(m)) out.add(m.toUpperCase() + " " + norm);
  }
  return out;
}

const res = await fetch(specUrl);
if (!res.ok) throw new Error(`Cannot fetch runtime OpenAPI at ${specUrl}: HTTP ${res.status}`);
const runtimeDoc = await res.json();
const expected = opSet(expectedDoc, null);
const actual = opSet(runtimeDoc, "/api/v1");

const missing = [...expected].filter((x) => !actual.has(x));
const extra = [...actual].filter((x) => !expected.has(x));
if (missing.length || extra.length || expected.size !== 48) {
  console.error("OpenAPI mismatch", { missing, extra, expectedCount: expected.size, actualCount: actual.size });
  process.exit(1);
}
console.log(`Runtime Springdoc and bundled OpenAPI match on all ${expected.size} operations ✅`);
