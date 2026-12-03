#!/usr/bin/env node
/**
 * Merges i18n fragments into the 7 the reports app language files, so several people/agents can add keys in parallel
 * without hand-editing (and clobbering) src/assets/i18n/*.json.
 *
 * Fragment files live in i18n-fragments/ and are named  <name>.<lang>.json , e.g. train-bookings.hi.json.
 * Each is a JSON object whose TOP-LEVEL keys are the `reports` namespace (e.g. { "reports": { "systemConfig": { ... } } }).
 *
 * A fragment set <name> is merged only when all 7 languages are present and valid:
 *   - same set of leaf keys in every language,
 *   - the same {{param}} placeholders as English for every key,
 *   - top-level namespaces start with "admin",
 *   - no existing different value would be overwritten (unless --overwrite).
 * Merged fragment files are deleted. A bad set never blocks the good ones; the run then exits 1 and lists every problem.
 * Concurrent runs are serialised with an mkdir lock (i18n-fragments/.merge.lock, stale after 5 minutes).
 *
 * Usage:  node scripts/merge-i18n-fragments.mjs [--dry-run] [--check] [--keep] [--overwrite]
 *   --check      only verify that the 7 language files have identical key sets and {{param}}s, change nothing.
 *   --dry-run    report what would be merged, change nothing.
 *   --keep       do not delete merged fragment files.
 *   --overwrite  replace existing different values instead of reporting a conflict.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const LANGS = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'];
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const FRAG_DIR = path.join(ROOT, 'i18n-fragments');
const I18N_DIR = path.join(ROOT, 'src', 'assets', 'i18n');
const LOCK_DIR = path.join(FRAG_DIR, '.merge.lock');
const LOCK_WAIT_MS = 60_000;
const LOCK_STALE_MS = 5 * 60_000;
const NAMESPACE_PREFIX = 'reports';

/** Flattens nested objects to dotted leaf paths -> string value. */
export function flatten(obj, prefix = '', out = {}) {
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v !== null && typeof v === 'object' && !Array.isArray(v)) flatten(v, key, out);
    else out[key] = v;
  }
  return out;
}

export function params(value) {
  if (typeof value !== 'string') return [];
  return [...value.matchAll(/\{\{\s*([\w.]+)\s*\}\}/g)].map((m) => m[1]).sort();
}

/** @returns {string[]} problems found comparing every language against English. */
export function compareLanguages(byLang, label = '') {
  const problems = [];
  const en = flatten(byLang.en);
  for (const lang of LANGS.filter((l) => l !== 'en')) {
    const other = flatten(byLang[lang]);
    for (const k of Object.keys(en)) {
      if (!(k in other)) problems.push(`${label}${lang}: missing key ${k}`);
      else if (params(en[k]).join() !== params(other[k]).join()) problems.push(`${label}${lang}: {{param}} mismatch at ${k}`);
    }
    for (const k of Object.keys(other)) if (!(k in en)) problems.push(`${label}${lang}: extra key ${k} (not in en)`);
  }
  return problems;
}

/** Deep-merges src into dst; returns conflicts (same path, different existing value). */
export function mergeInto(dst, src, overwrite, trail = '') {
  const conflicts = [];
  for (const [k, v] of Object.entries(src)) {
    const here = trail ? `${trail}.${k}` : k;
    const isObj = v !== null && typeof v === 'object' && !Array.isArray(v);
    if (isObj) {
      if (dst[k] === undefined) dst[k] = {};
      if (typeof dst[k] !== 'object') { conflicts.push(`${here}: existing leaf, fragment has an object`); continue; }
      conflicts.push(...mergeInto(dst[k], v, overwrite, here));
    } else if (dst[k] === undefined) {
      dst[k] = v;
    } else if (dst[k] !== v) {
      if (overwrite) dst[k] = v;
      else conflicts.push(`${here}: existing value differs`);
    }
  }
  return conflicts;
}

function readJson(file) {
  return JSON.parse(fs.readFileSync(file, 'utf8'));
}

function writeJson(file, obj) {
  fs.writeFileSync(file, JSON.stringify(obj, null, 2) + '\n', 'utf8');
}

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

function acquireLock() {
  fs.mkdirSync(FRAG_DIR, { recursive: true });
  const start = Date.now();
  for (;;) {
    try {
      fs.mkdirSync(LOCK_DIR);
      return;
    } catch (e) {
      if (e.code !== 'EEXIST') throw e;
      try {
        if (Date.now() - fs.statSync(LOCK_DIR).mtimeMs > LOCK_STALE_MS) fs.rmSync(LOCK_DIR, { recursive: true, force: true });
      } catch { /* lock vanished: retry */ }
      if (Date.now() - start > LOCK_WAIT_MS) throw new Error('could not acquire i18n merge lock within 60s');
      sleep(300);
    }
  }
}

function releaseLock() {
  fs.rmSync(LOCK_DIR, { recursive: true, force: true });
}

function groupFragments() {
  const sets = new Map();
  if (!fs.existsSync(FRAG_DIR)) return sets;
  for (const f of fs.readdirSync(FRAG_DIR)) {
    const m = f.match(/^(.+)\.(en|hi|ta|te|kn|ml|ar)\.json$/);
    if (!m) continue;
    if (!sets.has(m[1])) sets.set(m[1], {});
    sets.get(m[1])[m[2]] = path.join(FRAG_DIR, f);
  }
  return sets;
}

function checkOnly() {
  const byLang = Object.fromEntries(LANGS.map((l) => [l, readJson(path.join(I18N_DIR, `${l}.json`))]));
  const problems = compareLanguages(byLang);
  if (problems.length) {
    console.error(`i18n check FAILED (${problems.length} problems):`);
    problems.slice(0, 50).forEach((p) => console.error('  ' + p));
    return 1;
  }
  console.log(`i18n check OK: ${LANGS.length} languages, ${Object.keys(flatten(byLang.en)).length} keys each`);
  return 0;
}

function main(argv) {
  const flags = new Set(argv);
  if (flags.has('--check')) return checkOnly();
  const dry = flags.has('--dry-run');
  const keep = flags.has('--keep');
  const overwrite = flags.has('--overwrite');

  acquireLock();
  try {
    const problems = [];
    const sets = groupFragments();
    if (sets.size === 0) console.log('No fragments to merge.');
    const langFiles = Object.fromEntries(LANGS.map((l) => [l, readJson(path.join(I18N_DIR, `${l}.json`))]));
    const merged = [];

    for (const [name, files] of [...sets.entries()].sort()) {
      const missing = LANGS.filter((l) => !files[l]);
      if (missing.length) {
        console.log(`skip ${name}: waiting for ${missing.join(', ')} (set not complete)`);
        continue;
      }
      let byLang;
      try {
        byLang = Object.fromEntries(LANGS.map((l) => [l, readJson(files[l])]));
      } catch (e) {
        problems.push(`${name}: invalid JSON (${e.message})`);
        continue;
      }
      const setProblems = [];
      for (const l of LANGS) {
        for (const ns of Object.keys(byLang[l])) {
          if (!ns.startsWith(NAMESPACE_PREFIX)) setProblems.push(`${name}.${l}: namespace "${ns}" must start with "${NAMESPACE_PREFIX}"`);
        }
      }
      setProblems.push(...compareLanguages(byLang, `${name}.`));
      if (setProblems.length) {
        problems.push(...setProblems);
        continue;
      }
      // dry-run the merge on copies first so a conflict never leaves a language half-merged
      const trial = Object.fromEntries(LANGS.map((l) => [l, structuredClone(langFiles[l])]));
      const conflicts = LANGS.flatMap((l) => mergeInto(trial[l], byLang[l], overwrite).map((c) => `${name}.${l}: ${c}`));
      if (conflicts.length) {
        problems.push(...conflicts);
        continue;
      }
      for (const l of LANGS) langFiles[l] = trial[l];
      merged.push([name, files]);
    }

    if (!dry) {
      if (merged.length) for (const l of LANGS) writeJson(path.join(I18N_DIR, `${l}.json`), langFiles[l]);
      if (!keep) for (const [, files] of merged) for (const f of Object.values(files)) fs.rmSync(f, { force: true });
    }
    console.log(`${dry ? 'would merge' : 'merged'}: ${merged.length ? merged.map(([n]) => n).join(', ') : 'nothing'}`);

    const after = compareLanguages(langFiles);
    problems.push(...after.map((p) => `result: ${p}`));
    if (problems.length) {
      console.error(`${problems.length} problem(s):`);
      problems.slice(0, 80).forEach((p) => console.error('  ' + p));
      return 1;
    }
    return 0;
  } finally {
    releaseLock();
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = main(process.argv.slice(2));
}
