#!/usr/bin/env node
/**
 * extract-catalog.mjs — bundles the offline train/station catalog.
 *
 * Source: Yash121l/railway (Railly) src/data/ — the erail lookup indexes:
 *   - ir-trains.json : 4022 strings  "12372 - BKN HWH SF EXP"
 *   - stations.json  : array of { c: code, n: name }
 *
 * Transform to app/src/main/assets/:
 *   trains.json    : [{ num, name, fromCode, fromName, toCode, toName, runDays }]
 *   stations.json  : [{ code, name, zone }]
 *
 * Data honesty notes (recorded in task-3-report.md):
 *   - The upstream index has NO per-train origin/destination/days fields.
 *     from/to codes are derived ONLY when the name's leading tokens are a
 *     known station code or an exact unique station name; otherwise "".
 *   - runDays is not published for the bulk index -> emitted as [] (unknown),
 *     NOT defaulted to daily.
 *   - stations.json rows are {code, name} only -> zone emitted as "".
 *
 * Usage: node tools/extract-catalog.mjs
 */

import { mkdirSync, writeFileSync, statSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const OUT_DIR = path.join(ROOT, "app", "src", "main", "assets");

const RAW_BASE =
  "https://raw.githubusercontent.com/Yash121l/railway/main/src/data/";
const API_BASE =
  "https://api.github.com/repos/Yash121l/railway/contents/src/data/";

/** Fetch with two fallbacks: raw CDN -> API download_url -> error. */
async function fetchJson(fileName) {
  const urls = [RAW_BASE + fileName, API_BASE + fileName];
  for (const url of urls) {
    try {
      const res = await fetch(url, { headers: { "User-Agent": "ticketreminder-catalog-extractor" } });
      if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
      const text = await res.text();
      if (url.startsWith(API_BASE)) {
        const meta = JSON.parse(text);
        if (!meta.download_url) throw new Error(`no download_url for ${fileName}`);
        const bin = await fetch(meta.download_url);
        if (!bin.ok) throw new Error(`HTTP ${bin.status} for ${meta.download_url}`);
        return JSON.parse(await bin.text());
      }
      return JSON.parse(text);
    } catch (err) {
      console.warn(`  fetch failed (${fileName} @ ${url}): ${err.message}`);
    }
  }
  throw new Error(`unreachable: ${fileName} (CDN + API both failed)`);
}

/** Train name suffix words that are never station identifiers. */
const NON_STATION_TOKENS = new Set([
  "EXP", "SF", "SUP", "SPL", "RAJ", "RAJDHANI", "SHATABDI", "SHTBDI", "DURONTO",
  "TEJAS", "VB", "VANDE", "BHARAT", "HUMSAFAR", "GARIB", "RATH", "GRATH",
  "GARIBRATH", "ANTYODAYA", "JAN", "JANSHT", "JSHTBD", "INT", "INTERC",
  "INTERCITY", "MAIL", "PASS", "PASSNG", "PASSENGER", "MEMU", "DEMU", "EMU",
  "SUPERFAST", "EXPRESS", "AC", "DOUBLE", "DECKER", "KANYA", "KONKAN",
  "SUMMER", "WINTER", "SPECIAL", "BHARAT",
]);

function deriveFromTo(rawName, codeSet, nameToCode) {
  const tokens = rawName.split(/\s+/);
  const found = [];
  for (const tok of tokens) {
    if (found.length >= 2) break;
    if (tok.length < 2) break;
    if (NON_STATION_TOKENS.has(tok)) break;
    let code = null;
    if (codeSet.has(tok)) code = tok;
    else if (tok.length > 3 && nameToCode.has(tok)) code = nameToCode.get(tok);
    else break; // first token is neither -> no confident from/to
    if (!found.includes(code)) found.push(code);
  }
  return found; // [from] or [from, to] (best effort)
}

const trainsRaw = await fetchJson("ir-trains.json");
const stationsRaw = await fetchJson("stations.json");

if (!Array.isArray(trainsRaw) || !Array.isArray(stationsRaw)) {
  throw new Error("unexpected source shape");
}

// Station lookup tables.
const byName = new Map(); // exact station name (UPPER) -> first code
for (const { c, n } of stationsRaw) {
  const key = n.toUpperCase();
  if (!byName.has(key)) byName.set(key, c);
}
const codeSet = new Set(stationsRaw.map((s) => s.c));

// Trains: parse "num - RAWNAME", derive from/to best-effort.
const trains = [];
for (const entry of trainsRaw) {
  const dash = entry.indexOf("-");
  if (dash < 0) continue;
  const num = entry.slice(0, dash).trim();
  const name = entry.slice(dash + 1).trim();
  if (!num || !name) continue;
  const [fromCode, toCode] = deriveFromTo(name, codeSet, byName);
  trains.push({
    num,
    name,
    fromCode: fromCode ?? "",
    fromName: fromCode ? (stationsRaw.find((s) => s.c === fromCode)?.n ?? "") : "",
    toCode: toCode ?? "",
    toName: toCode ? (stationsRaw.find((s) => s.c === toCode)?.n ?? "") : "",
    runDays: [], // not published by the source index (unknown, not daily)
  });
}

// Stations: drop lat/lng-bearing extras, dedupe codes (first row wins).
const seen = new Set();
const stations = [];
for (const { c, n } of stationsRaw) {
  if (seen.has(c)) continue;
  seen.add(c);
  stations.push({ code: c, name: n, zone: "" }); // source publishes no zone
}

mkdirSync(OUT_DIR, { recursive: true });
const trainsPath = path.join(OUT_DIR, "trains.json");
const stationsPath = path.join(OUT_DIR, "stations.json");
writeFileSync(trainsPath, JSON.stringify(trains));
writeFileSync(stationsPath, JSON.stringify(stations));

const trainsBytes = statSync(trainsPath).size;
const stationsBytes = statSync(stationsPath).size;
const total = trainsBytes + stationsBytes;
console.log(
  [
    `trains.json   : ${trains.length} rows, ${(trainsBytes / 1024).toFixed(1)} KB`,
    `stations.json : ${stations.length} rows, ${(stationsBytes / 1024).toFixed(1)} KB`,
    `combined      : ${(total / 1024).toFixed(1)} KB (limit 2048 KB)`,
    `train from/to coverage: ${
      trains.filter((t) => t.fromCode && t.toCode).length
    }/${trains.length} fully derived`,
  ].join("\n"),
);
if (total > 2 * 1024 * 1024) {
  throw new Error(`combined assets exceed 2 MB (${total} bytes)`);
}
