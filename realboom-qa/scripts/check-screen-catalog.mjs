#!/usr/bin/env node
// Fails when a screen of a portal's sidebar has no test case in the screen catalogs, or a path is claimed by two catalogs, so a new
// screen cannot ship untested.   node scripts/check-screen-catalog.mjs
// Add the missing line to the right qa-ui/src/test/resources/data/screens-<app>.csv and run scripts/gen-screen-features.mjs.
import { readFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { APPS, parseCatalog } from './gen-screen-features.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const repo = join(root, '..');
export const DATA_DIR = join(root, 'qa-ui/src/test/resources/data');

/**
 * The sidebars to check. `prefix` is where the portal is mounted in the staff portal (the remotes keep their own relative paths);
 * `catalogs` are the apps whose catalogs together must cover it.
 */
export const SIDEBARS = [
  { name: 'Rider_Web', file: join(repo, 'Rider_Web/src/app/layout/nav-items.constants.ts'), prefix: '', catalogs: ['riderweb', 'adminweb', 'walletweb', 'reportsweb', 'matrimonyops'] },
  { name: 'wallet portal', file: join(repo, 'realboom-wallet-web/src/app/layout/nav-items.constants.ts'), prefix: '/wallet', catalogs: ['walletweb'] },
  { name: 'matrimony ops portal', file: join(repo, 'matrimonial-web-ops/src/app/shared/nav-items.ts'), prefix: '/matrimony', catalogs: ['matrimonyops'] },
];

/** Paths of the sidebar items (`path: '/x/y'`), without duplicates. */
export function navPaths(source) {
  return [...new Set([...source.matchAll(/path:\s*'([^']+)'/g)].map((m) => m[1]))];
}

/** Sidebar paths (with the mount prefix) that no catalog line covers. */
export function missingFromCatalog(navSource, catalogTexts, prefix = '') {
  const covered = new Set(catalogTexts.flatMap((t) => parseCatalog(t).map((r) => r.path)));
  return navPaths(navSource).map((p) => prefix + p).filter((p) => !covered.has(p));
}

/** Paths that more than one line (in one or several catalogs) claim. */
export function duplicatePaths(catalogTexts) {
  const seen = new Set();
  const dup = new Set();
  for (const p of catalogTexts.flatMap((t) => parseCatalog(t).map((r) => r.path))) {
    if (seen.has(p)) dup.add(p);
    seen.add(p);
  }
  return [...dup];
}

/** The apps that run inside the staff portal share one address space, so their paths must not overlap (the customer app has its own address). */
export const STAFF_APPS = APPS.filter((a) => a.tags.includes('@staff')).map((a) => a.key);

export function readCatalogs(keys = STAFF_APPS) {
  return Object.fromEntries(keys.map((k) => [k, readFileSync(join(DATA_DIR, `screens-${k}.csv`), 'utf8')]));
}

function main() {
  const catalogs = readCatalogs();
  let failed = false;
  const dups = duplicatePaths(Object.values(catalogs));
  if (dups.length) {
    console.error(`Paths in more than one test case:\n  ${dups.join('\n  ')}`);
    failed = true;
  }
  for (const s of SIDEBARS) {
    if (!existsSync(s.file)) {
      console.log(`${s.name}: sidebar file not found next to realboom-qa, skipped`);
      continue;
    }
    const missing = missingFromCatalog(readFileSync(s.file, 'utf8'), s.catalogs.map((k) => catalogs[k]), s.prefix);
    if (missing.length) {
      console.error(`${s.name}: screens without a test case (${s.catalogs.map((k) => `screens-${k}.csv`).join(', ')}):\n  ${missing.join('\n  ')}`);
      failed = true;
    } else {
      console.log(`${s.name}: every sidebar screen has a test case`);
    }
  }
  process.exit(failed ? 1 : 0);
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) main();
