#!/usr/bin/env node
// One-time backfill of customer attribution from matrimonial-api into Rider_FranchiseService (docs/FRANCHISE_PLAN.md, step 6).
//
// Input: the output of export-attribution.sql (CSV with a header row) or export-attribution.mongo.js (JSON lines). Each row is sent
// through the franchise service's own internal endpoint, PUT /api/v1/franchise/internal/attributions, with the shared service token
// and the row's organization in X-Tenant-Id; nothing is written to the franchise database directly. The endpoint fills only empty
// fields, so the script can be run again safely (a re-run reports every row as unchanged).
//
// Usage:
//   node backfill-attribution.mjs --file attribution.csv --base-url http://franchise:9124 [--application PASUPU_KUMKUMA_MATRIMONY_APP] [--dry-run]
//   node backfill-attribution.mjs --file attribution.csv --base-url http://franchise:9124 --verify
// The service token is read from RIDER_INTERNAL_SERVICE_TOKEN (never a command-line argument, so it stays out of shell history).
// --verify reads every customer back (GET) and lists those whose stored agent, referrer or franchise differ from the export (a
// difference means the franchise service already had an earlier value, which it keeps). Then run verify-attribution.sql.
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

export const ATTRIBUTIONS_PATH = '/api/v1/franchise/internal/attributions';
export const DEFAULT_APPLICATION = 'PASUPU_KUMKUMA_MATRIMONY_APP';

/** Splits one CSV line (double-quoted fields may hold commas and doubled quotes). */
export function splitCsvLine(line) {
  const out = [];
  let field = '';
  let quoted = false;
  for (let i = 0; i < line.length; i += 1) {
    const c = line[i];
    if (quoted) {
      if (c === '"' && line[i + 1] === '"') {
        field += '"';
        i += 1;
      } else if (c === '"') {
        quoted = false;
      } else {
        field += c;
      }
    } else if (c === '"') {
      quoted = true;
    } else if (c === ',') {
      out.push(field);
      field = '';
    } else {
      field += c;
    }
  }
  out.push(field);
  return out;
}

/** The export's rows as objects, from CSV (header row) or JSON lines. Empty, "NULL" and "\N" cells are null. */
export function parseRows(text) {
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter((l) => l.length > 0);
  if (lines.length === 0) {
    return [];
  }
  const blank = (v) => (v === undefined || v === null || v === '' || v === 'NULL' || v === '\\N' ? null : String(v).trim());
  if (lines[0].startsWith('{')) {
    return lines.map((l) => JSON.parse(l)).map((r) => Object.fromEntries(Object.entries(r).map(([k, v]) => [k, blank(v)])));
  }
  const header = splitCsvLine(lines[0]).map((h) => h.trim().toLowerCase());
  return lines.slice(1).map((line) => {
    const cells = splitCsvLine(line);
    return Object.fromEntries(header.map((h, i) => [h, blank(cells[i])]));
  });
}

/** The PUT body for one row, or null when the row has no organization, no customer or nobody to attribute. */
export function toAttribution(row, applicationCode) {
  if (!row.tenant_id || !row.customer_user_id) {
    return null;
  }
  if (!row.franchise_id && !row.agent_user_id && !row.referrer_user_id) {
    return null;
  }
  const body = { applicationCode, customerUserId: row.customer_user_id, source: 'BACKFILL' };
  if (row.franchise_id) body.franchiseId = row.franchise_id;
  if (row.agent_user_id) body.agentUserId = row.agent_user_id;
  if (row.referrer_user_id) body.referrerUserId = row.referrer_user_id;
  if (row.attributed_at) {
    const at = new Date(row.attributed_at);
    if (!Number.isNaN(at.getTime())) body.attributedAt = at.toISOString();
  }
  return { tenantId: row.tenant_id, body };
}

/** Fields of the export the franchise service holds a different value for (it keeps the first one it was given). */
export function differences(expected, stored) {
  return ['franchiseId', 'agentUserId', 'referrerUserId']
    .filter((field) => expected[field] && stored?.[field] !== expected[field]);
}

function parseArgs(argv) {
  const args = { application: DEFAULT_APPLICATION, dryRun: false, verify: false };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--file') args.file = argv[++i];
    else if (a === '--base-url') args.baseUrl = argv[++i];
    else if (a === '--application') args.application = argv[++i];
    else if (a === '--dry-run') args.dryRun = true;
    else if (a === '--verify') args.verify = true;
    else throw new Error(`Unknown argument ${a}`);
  }
  if (!args.file || !args.baseUrl) {
    throw new Error('--file and --base-url are required');
  }
  return args;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const token = process.env.RIDER_INTERNAL_SERVICE_TOKEN;
  if (!token && !args.dryRun) {
    throw new Error('Set RIDER_INTERNAL_SERVICE_TOKEN');
  }
  const items = parseRows(readFileSync(args.file, 'utf8')).map((r) => toAttribution(r, args.application));
  const usable = items.filter(Boolean);
  const totals = { rows: items.length, skipped: items.length - usable.length, changed: 0, unchanged: 0, refused: 0, failed: 0, differing: 0 };
  const base = args.baseUrl.replace(/\/$/, '');
  for (const { tenantId, body } of usable) {
    const headers = { 'Content-Type': 'application/json', 'X-Rider-Service-Token': token ?? '', 'X-Tenant-Id': tenantId };
    if (args.dryRun) {
      console.log(`DRY RUN ${tenantId} ${body.customerUserId} ${JSON.stringify(body)}`);
      continue;
    }
    try {
      if (args.verify) {
        const url = `${base}${ATTRIBUTIONS_PATH}?application=${encodeURIComponent(body.applicationCode)}&customer=${encodeURIComponent(body.customerUserId)}`;
        const res = await fetch(url, { headers });
        const stored = res.ok ? (await res.json()).responseObject : null;
        const diff = differences(body, stored);
        if (diff.length > 0) {
          totals.differing += 1;
          console.log(`DIFFERS ${tenantId} ${body.customerUserId} ${diff.join(',')} (stored ${JSON.stringify(stored)})`);
        }
        continue;
      }
      const res = await fetch(`${base}${ATTRIBUTIONS_PATH}`, { method: 'PUT', headers, body: JSON.stringify(body) });
      if (res.status === 400) {
        totals.refused += 1;
        console.log(`REFUSED ${tenantId} ${body.customerUserId}: ${await res.text()}`);
      } else if (!res.ok) {
        totals.failed += 1;
        console.log(`FAILED ${tenantId} ${body.customerUserId}: HTTP ${res.status}`);
      } else if ((await res.json()).responseObject?.changed) {
        totals.changed += 1;
      } else {
        totals.unchanged += 1;
      }
    } catch (e) {
      totals.failed += 1;
      console.log(`FAILED ${tenantId} ${body.customerUserId}: ${e.message}`);
    }
  }
  console.log(JSON.stringify(totals));
  if (totals.failed > 0) {
    process.exitCode = 1;
  }
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  main().catch((e) => {
    console.error(e.message);
    process.exitCode = 2;
  });
}
