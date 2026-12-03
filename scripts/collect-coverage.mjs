#!/usr/bin/env node
/**
 * Collects code-coverage summaries from every web app and backend service into ONE JSON document.
 * Reads only what already exists on disk (never runs tests). Plain Node 22 ESM, no dependencies.
 *
 * Usage: node scripts/collect-coverage.mjs [--out coverage-report.json] [--only Rider_UAM,Rider_Web] [--upload https://host]
 *   --upload <baseUrl>: also POST the document to <baseUrl>/api/v1/config/coverage/runs with the bearer token read from
 *   the env var COVERAGE_UPLOAD_TOKEN (never a CLI argument; never printed). 15 s timeout; exit 1 on any failure.
 *   default output: build/coverage-report.json (repo root; build/ is already git-ignored)
 *   exit 0 even when projects are missing; exit 1 only when a coverage file is unreadable/invalid.
 *
 * Output schema (schemaVersion 1; also documented in docs/CODE_COVERAGE_REPORT.md):
 * {
 *   schemaVersion: 1,
 *   generatedAt: ISO-8601 UTC,
 *   source: { gitBranch: string|null, gitCommit: string|null (short) },
 *   thresholds: { floor: 70, target: 90 },
 *   projects: [{
 *     key: 'Rider_UAM',                 // folder name (web: rou-shared-lib for Rider-angular-common)
 *     kind: 'backend' | 'web',
 *     status: 'ok' | 'missing',
 *     measuredAt: ISO mtime of the coverage file | null,
 *     metrics: null (when missing) | {
 *       lines: {covered,total,pct}, branches: {covered,total,pct},
 *       statements: {..}|null (web only), functions: {..} (web only), methods: {..} (backend only),
 *       instructions: {..}|null (backend only), classes: {..}|null (backend only)
 *     },
 *     groups: [{ name, lines: {covered,total,pct} }]
 *       web: top-level dirs under src/app (or src/lib); backend: JaCoCo packages, the 25 lowest by pct with total >= 20 lines
 *   }]
 * }
 * pct = round(covered / total * 100, 2), always recomputed (0 when total is 0). No absolute paths are emitted.
 */
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

export const THRESHOLDS = { floor: 70, target: 90 };
export const SCHEMA_VERSION = 1;
const MAX_BACKEND_GROUPS = 25;
const MIN_GROUP_LINES = 20;

/** Angular apps: key -> folder relative to repo root. */
export const WEB_APPS = [
  ['Rider_Web', 'Rider_Web'],
  ['Rider_AdminWeb', 'Rider_AdminWeb'],
  ['realboom-wallet-web', 'realboom-wallet-web'],
  ['matrimonial-web-ops', 'matrimonial-web-ops'],
  ['matrimonial-web-customer', 'matrimonial-web-customer'],
  ['realboom-reports-web', 'realboom-reports-web'],
  ['rou-shared-lib', 'Rider-angular-common'],
];

const JACOCO_XML = path.join('build', 'reports', 'jacoco', 'test', 'jacocoTestReport.xml');

/** Builds a {covered,total,pct} figure; pct is recomputed, never copied. */
export function figure(covered, total) {
  const c = Number(covered);
  const t = Number(total);
  if (!Number.isFinite(c) || !Number.isFinite(t) || c < 0 || t < 0 || c > t) {
    throw new Error(`invalid figure covered=${covered} total=${total}`);
  }
  return { covered: c, total: t, pct: t === 0 ? 0 : Math.round((c / t) * 10000) / 100 };
}

function walkFind(dir, fileName, depth, out) {
  if (depth < 0 || !fs.existsSync(dir)) return;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walkFind(p, fileName, depth - 1, out);
    else if (e.name === fileName) out.push(p);
  }
}

/** Newest coverage-summary.json under the app's coverage/ folder (or projects/<lib>/coverage for libraries). */
function findWebSummary(appDir) {
  const found = [];
  walkFind(path.join(appDir, 'coverage'), 'coverage-summary.json', 4, found);
  const projectsDir = path.join(appDir, 'projects');
  if (fs.existsSync(projectsDir)) {
    for (const e of fs.readdirSync(projectsDir, { withFileTypes: true })) {
      if (e.isDirectory()) walkFind(path.join(projectsDir, e.name, 'coverage'), 'coverage-summary.json', 4, found);
    }
  }
  found.sort((a, b) => fs.statSync(b).mtimeMs - fs.statSync(a).mtimeMs);
  return found[0] ?? null;
}

function webGroupName(fileKey) {
  const norm = fileKey.replaceAll('\\', '/');
  const m = /(?:^|\/)src\/(?:app|lib)\/(.*)$/.exec(norm);
  if (!m) return null;
  const rest = m[1].split('/');
  return rest.length > 1 ? rest[0] : '(root)';
}

/** Parses a Vitest/Istanbul json-summary file into a project record. */
export function parseWebSummary(file, key) {
  let json;
  try {
    json = JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch (e) {
    throw new Error(`${key}: unreadable coverage summary (${e.message})`);
  }
  const total = json?.total;
  if (!total || !total.lines || !total.branches) throw new Error(`${key}: coverage summary has no 'total' block`);
  const fig = (k) => (total[k] ? figure(total[k].covered, total[k].total) : null);
  const groupsMap = new Map();
  for (const [name, v] of Object.entries(json)) {
    if (name === 'total' || !v?.lines) continue;
    const g = webGroupName(name);
    if (!g) continue;
    const cur = groupsMap.get(g) ?? { covered: 0, total: 0 };
    cur.covered += v.lines.covered;
    cur.total += v.lines.total;
    groupsMap.set(g, cur);
  }
  const groups = [...groupsMap.entries()]
    .map(([name, v]) => ({ name, lines: figure(v.covered, v.total) }))
    .sort((a, b) => a.name.localeCompare(b.name));
  return {
    key,
    kind: 'web',
    status: 'ok',
    measuredAt: fs.statSync(file).mtime.toISOString(),
    metrics: {
      lines: fig('lines'),
      statements: fig('statements'),
      branches: fig('branches'),
      functions: fig('functions'),
    },
    groups,
  };
}

function counters(xmlFragment) {
  const out = {};
  const re = /<counter\s+([^>]*?)\/>/g;
  let m;
  while ((m = re.exec(xmlFragment))) {
    const attr = (n) => new RegExp(`${n}="([^"]*)"`).exec(m[1])?.[1];
    const type = attr('type');
    if (type) out[type] = figure(Number(attr('covered')), Number(attr('missed')) + Number(attr('covered')));
  }
  return out;
}

/** Parses a JaCoCo XML report into a project record. */
export function parseJacocoXml(file, key) {
  let xml;
  try {
    xml = fs.readFileSync(file, 'utf8');
  } catch (e) {
    throw new Error(`${key}: unreadable JaCoCo report (${e.message})`);
  }
  if (!/<report[\s>]/.test(xml)) throw new Error(`${key}: not a JaCoCo report`);
  const pkgRe = /<package\s+name="([^"]*)">([\s\S]*?)<\/package>/g;
  const packages = [];
  let m;
  while ((m = pkgRe.exec(xml))) {
    const body = m[2].replace(/<class[\s\S]*?<\/class>/g, '').replace(/<sourcefile[\s\S]*?<\/sourcefile>/g, '');
    packages.push({ name: m[1].replaceAll('/', '.'), c: counters(body) });
  }
  const top = counters(xml.replace(/<package[\s\S]*?<\/package>/g, ''));
  if (!top.LINE) throw new Error(`${key}: JaCoCo report has no LINE counter`);
  const groups = packages
    .filter((p) => p.c.LINE && p.c.LINE.total >= MIN_GROUP_LINES)
    .map((p) => ({ name: p.name, lines: p.c.LINE }))
    .sort((a, b) => a.lines.pct - b.lines.pct || a.name.localeCompare(b.name))
    .slice(0, MAX_BACKEND_GROUPS);
  return {
    key,
    kind: 'backend',
    status: 'ok',
    measuredAt: fs.statSync(file).mtime.toISOString(),
    metrics: {
      lines: top.LINE,
      statements: null,
      branches: top.BRANCH ?? figure(0, 0),
      methods: top.METHOD ?? figure(0, 0),
      instructions: top.INSTRUCTION ?? null,
      classes: top.CLASS ?? null,
    },
    groups,
  };
}

function missing(key, kind) {
  return { key, kind, status: 'missing', measuredAt: null, metrics: null, groups: [] };
}

function discoverBackends(root) {
  return fs
    .readdirSync(root, { withFileTypes: true })
    .filter((e) => e.isDirectory() && (e.name.startsWith('Rider_') || e.name === 'matrimonial-api'))
    .filter((e) => ['build.gradle', 'build.gradle.kts'].some((f) => fs.existsSync(path.join(root, e.name, f))))
    .map((e) => e.name)
    .sort();
}

function git(root, args) {
  try {
    return execFileSync('git', args, { cwd: root, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim() || null;
  } catch {
    return null;
  }
}

/** Collects the full report for `root`, optionally limited to the `only` project keys. */
export function collect(root, only = null) {
  const wanted = (k) => !only || only.includes(k);
  const projects = [];
  for (const [key, dir] of WEB_APPS) {
    if (!wanted(key)) continue;
    const file = findWebSummary(path.join(root, dir));
    projects.push(file ? parseWebSummary(file, key) : missing(key, 'web'));
  }
  for (const key of discoverBackends(root)) {
    if (!wanted(key)) continue;
    const file = path.join(root, key, JACOCO_XML);
    projects.push(fs.existsSync(file) ? parseJacocoXml(file, key) : missing(key, 'backend'));
  }
  return {
    schemaVersion: SCHEMA_VERSION,
    generatedAt: new Date().toISOString(),
    source: {
      gitBranch: git(root, ['rev-parse', '--abbrev-ref', 'HEAD']),
      gitCommit: git(root, ['rev-parse', '--short', 'HEAD']),
    },
    thresholds: { ...THRESHOLDS },
    projects,
  };
}

function verdict(pct) {
  if (pct == null) return '-';
  if (pct >= THRESHOLDS.target) return 'target';
  if (pct >= THRESHOLDS.floor) return 'ok';
  return 'BELOW FLOOR';
}

export function formatTable(report) {
  const rows = [['project', 'kind', 'status', 'lines %', 'branches %', 'vs floor/target']];
  for (const p of report.projects) {
    const l = p.metrics?.lines.pct;
    const b = p.metrics?.branches.pct;
    const worst = p.metrics ? Math.min(l, b) : null;
    rows.push([p.key, p.kind, p.status, l == null ? '-' : l.toFixed(2), b == null ? '-' : b.toFixed(2), verdict(worst)]);
  }
  const w = rows[0].map((_, i) => Math.max(...rows.map((r) => r[i].length)));
  return rows.map((r) => r.map((c, i) => c.padEnd(w[i])).join('  ')).join('\n');
}

export const UPLOAD_PATH = '/api/v1/config/coverage/runs';
export const UPLOAD_TOKEN_ENV = 'COVERAGE_UPLOAD_TOKEN';
export const UPLOAD_TIMEOUT_MS = 15_000;

/** The full upload URL for a base URL (http or https only, trailing slashes ignored). */
export function uploadUrl(baseUrl) {
  let parsed;
  try {
    parsed = new URL(baseUrl);
  } catch {
    throw new Error('--upload needs an absolute http(s) base URL');
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') throw new Error('--upload needs an http(s) base URL');
  return `${baseUrl.replace(/\/+$/, '')}${UPLOAD_PATH}`;
}

/**
 * POSTs the report to the Rider_ConfigService coverage API and returns the new runId. The token is only put in the
 * Authorization header; error messages carry the HTTP status and the server's message, never the token.
 */
export async function uploadReport(baseUrl, report, token, { timeoutMs = UPLOAD_TIMEOUT_MS, fetchImpl = fetch } = {}) {
  if (!token) throw new Error(`upload needs the ${UPLOAD_TOKEN_ENV} environment variable`);
  const url = uploadUrl(baseUrl);
  let res;
  try {
    res = await fetchImpl(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify(report),
      signal: AbortSignal.timeout(timeoutMs),
    });
  } catch (e) {
    const timedOut = e && (e.name === 'TimeoutError' || e.name === 'AbortError');
    throw new Error(timedOut ? `upload timed out after ${timeoutMs} ms` : `upload failed: ${e?.cause?.code ?? e?.message ?? 'network error'}`);
  }
  const text = await res.text();
  let body = null;
  try {
    body = JSON.parse(text);
  } catch {
    body = null;
  }
  if (!res.ok) {
    const detail = typeof body?.message === 'string' ? `: ${body.message.slice(0, 200)}` : '';
    throw new Error(`upload rejected with HTTP ${res.status}${detail}`);
  }
  const runId = body?.responseObject?.runId ?? body?.runId;
  if (typeof runId !== 'string') throw new Error('upload answered without a runId');
  return runId;
}

function parseArgs(argv) {
  const args = { out: null, only: null, root: null, upload: null };
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === '--out') args.out = argv[++i];
    else if (argv[i] === '--only') args.only = argv[++i].split(',').map((s) => s.trim()).filter(Boolean);
    else if (argv[i] === '--upload') args.upload = argv[++i];
    else if (argv[i] === '--root') args.root = argv[++i]; // used by the self check (fixtures)
    else throw new Error(`unknown argument ${argv[i]}`);
  }
  return args;
}

async function main() {
  const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
  try {
    const args = parseArgs(process.argv.slice(2));
    const root = args.root ? path.resolve(args.root) : repoRoot;
    const report = collect(root, args.only);
    const outFile = args.out
      ? path.resolve(process.cwd(), args.out)
      : path.join(repoRoot, 'build', 'coverage-report.json');
    fs.mkdirSync(path.dirname(outFile), { recursive: true });
    fs.writeFileSync(outFile, JSON.stringify(report, null, 2) + '\n');
    console.log(formatTable(report));
    console.log(`\nfloor ${THRESHOLDS.floor}% / target ${THRESHOLDS.target}% (worst of lines and branches)`);
    console.log(`wrote ${outFile}`);
    if (args.upload) {
      const runId = await uploadReport(args.upload, report, process.env[UPLOAD_TOKEN_ENV]);
      console.log(`uploaded, runId ${runId}`);
    }
  } catch (e) {
    console.error(`collect-coverage: ${e.message}`);
    process.exit(1);
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await main();
