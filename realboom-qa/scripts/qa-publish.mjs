#!/usr/bin/env node
// Publishes one QA run to the staff portal (System > QA automation): parses the Cucumber JSON reports, renders the
// per-run "QA document" PDF, uploads it to Rider_DMS, POSTs the run to /api/v1/config/qa/runs and publishes the two
// markdown documents (test automation plan, pilot test script) to /api/v1/config/qa/documents.
//
// Usage: node scripts/qa-publish.mjs [--env dev] [--base-url http://localhost:9101] [--input a.json --input b.json]
//          [--tags "@smoke"] [--pdf out.pdf] [--docs-dir ../docs] [--dry-run]
// Credentials come only from the environment: QA_ADMIN_USERNAME / QA_ADMIN_PASSWORD (never arguments, never logged).
// Other environment: TEST_ENV, TAGS, JOB_NAME, BUILD_NUMBER, BUILD_URL, BASE_URL, STARTED_AT (ISO, optional).
// Node 20+, no npm packages (built-in fetch/FormData; the PDF is written by ./qa-pdf.mjs).
import { readFileSync, writeFileSync, existsSync, mkdirSync } from 'node:fs';
import { dirname, resolve, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { PdfDoc } from './qa-pdf.mjs';

export const UPLOAD_ENVIRONMENTS = ['dev', 'qa', 'uat', 'local', 'pilot'];
export const DMS_CATEGORY = 'qa-runs';
export const MAX_FAILURE_CHARS = 2000;
export const MAX_SCENARIOS = 5000;
const REQUEST_TIMEOUT_MS = 60000;
const PILOT_TAG = /^@[A-Z]\d+/;
// Test case identity (see docs/QA_DASHBOARD_DESIGN.md section 2): the ROU_ number, the screen key and the area tag of a scenario.
const TC_TAG = /^@(ROU_[A-Z]+_\d{3,})$/;
const SCREEN_TAG = /^@screen-([a-z][a-z0-9_]*\.[a-z0-9_]+)$/;
/** One tag per web app that has a screen catalog (screens-<app>.csv). */
export const APP_TAGS = ['riderweb', 'adminweb', 'walletweb', 'reportsweb', 'matrimonyops', 'matrimonycustomer'];
/** The area tags of the suite (realboom-qa/README.md); a scenario without one is module "general". */
export const AREA_TAGS = ['uam', 'matrimony', 'platform', 'wallet', 'payment', 'customer-service', 'ride', 'dispatch', 'pricing',
  'config', 'audit', 'workflow', 'admin', 'reports', 'onboarding', 'location', 'train', 'driver-earnings', 'nms', 'nms-safety', 'search',
  'bookings', 'dms'];
export const WORKSPACE_UI = 'UI';
export const WORKSPACE_API = 'API';
const MAX_TEST_KEY = 120;
/** Scenario attachment written by qa-core EndpointLog: the API endpoints the scenario called. */
export const ENDPOINTS_MIME = 'application/vnd.realboom.endpoints+json';
const MAX_ENDPOINTS_PER_SCENARIO = 100;
const MAX_ENDPOINT_PATH = 300;
const HTTP_METHODS = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'];
export const MAX_CATALOG_ENTRIES = 5000;
/** One screenshot per UI scenario, saved by qa-ui Hooks as a file; the Cucumber result only holds this pointer (design doc section 11). */
export const EVIDENCE_MIME = 'application/vnd.realboom.evidence+json';
export const EVIDENCE_CATEGORY = 'qa-evidence';
export const MAX_EVIDENCE_PER_RUN = 600;
export const MAX_EVIDENCE_BYTES = 2 * 1024 * 1024;
const MAX_EVIDENCE_PER_SCENARIO = 3;
const EVIDENCE_FILE = /^[A-Za-z0-9._-]{1,80}\.png$/;
const OPERATION_METHODS = { CREATE: ['POST'], READ: ['GET'], LIST: ['GET'], UPDATE: ['PUT', 'PATCH'], DELETE: ['DELETE'], MANAGE: HTTP_METHODS };

const slug = (text) => String(text ?? '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');

/** The identity fields of one scenario: tcId, testKey, app, module, subModule. */
export function identify(feature, name, tags) {
  const bare = tags.map((t) => t.replace(/^@/, ''));
  const tcId = tags.map((t) => TC_TAG.exec(t)?.[1]).find(Boolean) ?? null;
  const screenKey = tags.map((t) => SCREEN_TAG.exec(t)?.[1]).find(Boolean) ?? null;
  const app = APP_TAGS.find((a) => bare.includes(a)) ?? null;
  const module = AREA_TAGS.find((a) => bare.includes(a)) ?? 'general';
  const featureSlug = slug(feature);
  const subModule = screenKey ?? (featureSlug || 'general');
  // A Test Case Studio case keeps its number as its identity, so renaming the case in the portal never splits its history.
  const studio = tcId?.startsWith('ROU_ST_');
  const testKey = (studio ? `${module}:studio:${tcId}` : screenKey && app ? `${app}:${screenKey}` : `${module}:${featureSlug}:${slug(name)}`).slice(0, MAX_TEST_KEY);
  return { tcId, testKey, app, module, subModule };
}

/**
 * The screenshots of a scenario: pointers {file, kind} from its attachments, resolved inside `dir` (the qa-evidence folder of the module
 * that wrote the report). A file name that is not a plain png name, or a file that is missing, is skipped, never an error.
 */
export function readEvidence(parts, dir) {
  const found = [];
  if (!dir) return found;
  for (const part of parts) {
    for (const e of part?.embeddings ?? []) {
      if (e?.mime_type !== EVIDENCE_MIME) continue;
      let pointer;
      try { pointer = JSON.parse(Buffer.from(String(e.data), 'base64').toString('utf8')); } catch { continue; }
      const file = String(pointer?.file ?? '');
      const kind = pointer?.kind === 'FAILURE' ? 'FAILURE' : 'SCREEN';
      const path = join(dir, file);
      if (EVIDENCE_FILE.test(file) && existsSync(path) && found.length < MAX_EVIDENCE_PER_SCENARIO) found.push({ path, kind });
    }
  }
  return found;
}

/** The endpoints a scenario called, read from its attachments (anything malformed is skipped, never fatal). */
export function readEndpoints(parts) {
  const found = new Map();
  for (const part of parts) {
    for (const e of part?.embeddings ?? []) {
      if (e?.mime_type !== ENDPOINTS_MIME) continue;
      let list;
      try { list = JSON.parse(Buffer.from(String(e.data), 'base64').toString('utf8')); } catch { continue; }
      for (const c of Array.isArray(list) ? list : []) {
        const method = String(c?.method ?? '').toUpperCase();
        const path = String(c?.path ?? '');
        if (!HTTP_METHODS.includes(method) || !path.startsWith('/') || path.length > MAX_ENDPOINT_PATH) continue;
        const key = `${method} ${path}`;
        const entry = found.get(key) ?? { method, path, count: 0, status: [] };
        entry.count += Math.max(1, Number.parseInt(c.count, 10) || 1);
        for (const st of Array.isArray(c.status) ? c.status : []) {
          const code = Number.parseInt(st, 10);
          if (code >= 100 && code <= 599 && !entry.status.includes(code)) entry.status.push(code);
        }
        found.set(key, entry);
      }
    }
  }
  return [...found.values()].slice(0, MAX_ENDPOINTS_PER_SCENARIO);
}

/** The privilege catalog (privilege.json) as the sync request entries: only API entries, with the HTTP methods of their operation. */
export function catalogEntries(catalog) {
  return (Array.isArray(catalog) ? catalog : [])
    .filter((c) => (c?.type ?? 'API') === 'API' && typeof c?.apipath === 'string' && c.apipath.startsWith('/') && c.name)
    .map((c) => ({
      privilegeId: c.privilegeId ?? null,
      privilegeName: c.name,
      method: OPERATION_METHODS[String(c.operation).toUpperCase()] ?? HTTP_METHODS,
      path: c.apipath,
      service: c.service ?? '',
      module: c.module ?? '',
      subModule: c.submodule ?? '',
      operation: c.operation ?? '',
      description: c.description ?? '',
    }));
}

/** REGRESSION / SMOKE / OTHER from the Cucumber tag filter (SUITE overrides it). */
export function suiteFrom(tags, override) {
  const given = String(override ?? '').trim().toUpperCase();
  if (['REGRESSION', 'SMOKE', 'OTHER'].includes(given)) return given;
  const t = String(tags ?? '');
  if (/@regression/i.test(t)) return 'REGRESSION';
  if (/@smoke/i.test(t)) return 'SMOKE';
  return 'OTHER';
}
const DOCUMENTS = [
  { name: 'test-automation-plan', file: 'TEST_AUTOMATION_PLAN.md' },
  { name: 'pilot-test-script', file: 'PILOT_TEST_SCRIPT.md' },
];

/** Replaces anything that looks like a secret (bearer token, JWT, password, OTP, PIN) with *** . */
export function maskSecrets(text) {
  if (text == null) return null;
  return String(text)
    .replace(/Bearer\s+[A-Za-z0-9._~+/=-]+/gi, 'Bearer ***')
    .replace(/eyJ[A-Za-z0-9_-]{5,}\.[A-Za-z0-9_-]{5,}\.[A-Za-z0-9_-]*/g, '***')
    .replace(/(["']?(?:password|passwd|pwd|secret|otp|pin|token|access_?token|refresh_?token|api[_-]?key)["']?\s*[:=]\s*)("[^"]*"|'[^']*'|[^\s,;&}]+)/gi, '$1***')
    .replace(/\b(otp|pin|code)\b(\s+(?:is|was|=)?\s*)\d{4,8}\b/gi, '$1$2***');
}

function scenarioStatus(steps) {
  const statuses = steps.map((s) => String(s?.result?.status ?? '').toLowerCase());
  if (statuses.some((s) => s === 'failed' || s === 'ambiguous')) return 'FAILED';
  if (statuses.length === 0 || statuses.some((s) => s === 'skipped' || s === 'pending' || s === 'undefined' || s === 'unknown')) return 'SKIPPED';
  return 'PASSED';
}

/** Cucumber JSON (array of features) -> scenarios of the contract. Durations are nanoseconds in cucumber-jvm. */
export function parseCucumber(features, { evidenceDir = null } = {}) {
  const scenarios = [];
  let startedAt = null;
  for (const feature of Array.isArray(features) ? features : []) {
    const featureTags = (feature.tags ?? []).map((t) => t.name);
    for (const el of feature.elements ?? []) {
      if (el.type && el.type !== 'scenario') continue;
      const tags = [...new Set([...featureTags, ...(el.tags ?? []).map((t) => t.name)])];
      const parts = [...(el.before ?? []), ...(el.steps ?? []), ...(el.after ?? [])];
      const status = scenarioStatus(parts.filter((p) => p?.result));
      const nanos = parts.reduce((sum, p) => sum + (Number(p?.result?.duration) || 0), 0);
      const failed = parts.find((p) => String(p?.result?.status).toLowerCase() === 'failed');
      const message = failed?.result?.error_message ? String(failed.result.error_message).split('\n').slice(0, 8).join('\n') : null;
      if (el.start_timestamp && (!startedAt || el.start_timestamp < startedAt)) startedAt = el.start_timestamp;
      scenarios.push({
        feature: feature.name ?? '',
        name: el.name ?? '',
        tags,
        ...identify(feature.name ?? '', el.name ?? '', tags),
        endpoints: readEndpoints(parts),
        evidence: [],
        evidenceFiles: readEvidence(parts, evidenceDir),
        pilotId: tags.find((t) => PILOT_TAG.test(t))?.slice(1).match(/^[A-Z]\d+/)?.[0] ?? null,
        status,
        durationMs: Math.round(nanos / 1e6),
        failureMessage: message ? maskSecrets(message).slice(0, MAX_FAILURE_CHARS) : null,
      });
    }
  }
  return { scenarios, startedAt };
}

export function totals(scenarios) {
  const count = (s) => scenarios.filter((x) => x.status === s).length;
  return { total: scenarios.length, passed: count('PASSED'), failed: count('FAILED'), skipped: count('SKIPPED') };
}

/** The create-run request of the contract (counts are derived server side). */
export function buildRun({ scenarios, startedAt }, env = process.env, opts = {}) {
  const environment = opts.env ?? env.TEST_ENV;
  const durationMs = scenarios.reduce((s, x) => s + x.durationMs, 0);
  const started = opts.startedAt ?? env.STARTED_AT ?? startedAt ?? new Date(Date.now() - durationMs).toISOString();
  const run = {
    environment,
    tags: opts.tags ?? env.TAGS ?? '',
    jenkinsJob: env.JOB_NAME || 'local',
    jenkinsBuildNumber: Number.parseInt(env.BUILD_NUMBER ?? '0', 10) || 0,
    jenkinsUrl: env.BUILD_URL || null,
    startedAt: new Date(started).toISOString(),
    durationMs,
    documentId: null,
    workspace: opts.workspace ?? WORKSPACE_API,
    suite: suiteFrom(opts.tags ?? env.TAGS, env.SUITE),
    // Left empty when Jenkins did not name the release: the portal then derives it (ENV_SUITE_DDMMM_Rn).
    release: env.RELEASE || null,
    // Link to the generated Allure report of this run (scripts/allure-report.sh); only an http(s) address is accepted.
    reportUrl: /^https?:\/\/\S{1,480}$/.test(env.REPORT_URL ?? '') ? env.REPORT_URL : null,
    testSetId: env.TEST_SET_ID || null,
    triggeredBy: env.TRIGGERED_BY || null,
    scenarios: scenarios.slice(0, MAX_SCENARIOS),
  };
  return run;
}

/**
 * The live environment (the real running addresses, read-only scenarios) uploads a SUMMARY only: pass/fail per scenario,
 * with no failure text, no PDF and no documents, because production screens and messages can contain personal data.
 */
export const SUMMARY_ONLY_ENVIRONMENTS = ['live'];

/** True when the run of this environment may publish its summary only (see SUMMARY_ONLY_ENVIRONMENTS). */
export function isSummaryOnly(environment) {
  return SUMMARY_ONLY_ENVIRONMENTS.includes(environment);
}

/** Throws unless the environment may upload: the test environments in full, live as a summary, never production. */
export function assertUploadAllowed(environment) {
  if (!UPLOAD_ENVIRONMENTS.includes(environment) && !isSummaryOnly(environment)) {
    throw new Error(`Refusing to publish: TEST_ENV "${environment ?? ''}" is not one of ${[...UPLOAD_ENVIRONMENTS, ...SUMMARY_ONLY_ENVIRONMENTS].join(', ')} (production never uploads).`);
  }
}

/** The per-run QA document: title, environment, date, build link, totals, failures first, then every scenario. */
export function renderPdf(run) {
  const t = totals(run.scenarios);
  const doc = new PdfDoc(`RealBoom QA run - ${run.environment} - ${run.jenkinsJob} #${run.jenkinsBuildNumber}`);
  doc.heading('RealBoom QA run report', 18);
  doc.paragraph(`Environment: ${run.environment}`, 10);
  doc.paragraph(`Date: ${run.startedAt}   Duration: ${(run.durationMs / 1000).toFixed(1)} s`, 10);
  doc.paragraph(`Tags: ${run.tags || '(none)'}`, 10);
  doc.paragraph(`Build: ${run.jenkinsJob} #${run.jenkinsBuildNumber}${run.jenkinsUrl ? ` - ${run.jenkinsUrl}` : ''}`, 10);
  doc.paragraph(`Totals: ${t.total} scenarios, ${t.passed} passed, ${t.failed} failed, ${t.skipped} skipped`, 10);
  const failures = run.scenarios.filter((s) => s.status === 'FAILED');
  doc.heading(`Failures (${failures.length})`);
  if (failures.length === 0) doc.paragraph('No failed scenarios.');
  else {
    doc.table([
      { title: 'Pilot', width: 40, key: 'pilot' },
      { title: 'Feature / scenario', width: 200, key: 'name' },
      { title: 'Failure', width: 275, key: 'failure' },
    ], failures.map((s) => ({ pilot: s.pilotId ?? '', name: `${s.feature}: ${s.name}`, failure: s.failureMessage ?? '' })));
  }
  doc.heading(`All scenarios (${t.total})`);
  doc.table([
    { title: 'Status', width: 50, key: 'status' },
    { title: 'Pilot', width: 40, key: 'pilot' },
    { title: 'Feature / scenario', width: 345, key: 'name' },
    { title: 'ms', width: 80, key: 'ms' },
  ], run.scenarios.map((s) => ({ status: s.status, pilot: s.pilotId ?? '', name: `${s.feature}: ${s.name}`, ms: String(s.durationMs) })));
  return doc.build();
}

function apiUrl(baseUrl, path) {
  let u;
  try { u = new URL(baseUrl); } catch { throw new Error('--base-url (or BASE_URL) must be an absolute http(s) URL'); }
  if (u.protocol !== 'http:' && u.protocol !== 'https:') throw new Error('--base-url must be http(s)');
  return `${baseUrl.replace(/\/+$/, '')}${path}`;
}

async function call(fetchImpl, url, init, what) {
  let res;
  try {
    res = await fetchImpl(url, { ...init, signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS) });
  } catch (e) {
    throw new Error(`${what} failed: ${e?.cause?.code ?? e?.message ?? 'network error'}`);
  }
  const text = await res.text();
  let body = null;
  try { body = JSON.parse(text); } catch { body = null; }
  if (!res.ok) {
    const detail = typeof body?.message === 'string' ? `: ${body.message.slice(0, 200)}` : '';
    throw new Error(`${what} rejected with HTTP ${res.status}${detail}`);
  }
  return body;
}

/** Signs in like Devops/Jenkins-files/realboom/Coverage/get-token.mjs; returns { token, userId } (never logged). */
export async function signIn(baseUrl, username, password, fetchImpl = fetch) {
  if (!username || !password) throw new Error('QA_ADMIN_USERNAME and QA_ADMIN_PASSWORD must be set in the environment');
  const body = await call(fetchImpl, apiUrl(baseUrl, '/api/v1/uam/identity/auth/login'), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ requestObject: { username, password } }),
  }, 'sign-in');
  const r = body?.responseObject;
  const token = r?.token ?? r?.accessToken;
  if (!token) throw new Error('sign-in answered without a token');
  return { token, userId: r?.userId ?? null };
}

/**
 * Uploads the PDF to Rider_DMS: POST {base}/api/v1/dms/documents, multipart fields file, category, ownerId, checksum
 * (same as RouDocumentService.upload). Returns the DMS document id (responseObject.id).
 */
export async function uploadFile(baseUrl, token, ownerId, bytes, fileName, contentType, category, fetchImpl = fetch) {
  const { createHash } = await import('node:crypto');
  const form = new FormData();
  form.append('file', new Blob([bytes], { type: contentType }), fileName);
  form.append('category', category);
  form.append('ownerId', ownerId);
  form.append('checksum', createHash('sha256').update(bytes).digest('hex'));
  const body = await call(fetchImpl, apiUrl(baseUrl, '/api/v1/dms/documents'), {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  }, `${category} upload to DMS`);
  const id = body?.responseObject?.id;
  if (typeof id !== 'string' || !id) throw new Error('DMS answered without a document id');
  return id;
}

export function uploadPdf(baseUrl, token, ownerId, pdf, fileName, fetchImpl = fetch) {
  return uploadFile(baseUrl, token, ownerId, pdf, fileName, 'application/pdf', DMS_CATEGORY, fetchImpl);
}

/**
 * Uploads the screenshots of a run to the DMS and turns each scenario's `evidenceFiles` into `evidence` entries
 * {documentId, kind, name}; the files are never sent to the portal itself. Returns how many were uploaded and a warning text for the
 * ones that were skipped (too large, over the run limit, upload refused). A failed upload never stops the run.
 */
export async function attachEvidence(run, baseUrl, token, ownerId, fetchImpl = fetch) {
  let uploaded = 0;
  const skipped = [];
  for (const scenario of run.scenarios) {
    for (const file of scenario.evidenceFiles ?? []) {
      if (uploaded >= MAX_EVIDENCE_PER_RUN) { skipped.push('run limit'); continue; }
      try {
        const bytes = readFileSync(file.path);
        if (bytes.length > MAX_EVIDENCE_BYTES) { skipped.push('too large'); continue; }
        const name = `${scenario.tcId ?? 'scenario'}-${file.kind.toLowerCase()}.png`;
        const documentId = await uploadFile(baseUrl, token, ownerId, bytes, name, 'image/png', EVIDENCE_CATEGORY, fetchImpl);
        scenario.evidence.push({ documentId, kind: file.kind, name });
        uploaded += 1;
      } catch (e) {
        skipped.push(maskSecrets(e.message).slice(0, 80));
      }
    }
  }
  return { uploaded, warning: skipped.length ? `${skipped.length} screenshot(s) not uploaded (${[...new Set(skipped)].join('; ')})` : null };
}

async function postJson(baseUrl, path, token, payload, what, fetchImpl) {
  return call(fetchImpl, apiUrl(baseUrl, path), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: JSON.stringify(payload),
  }, what);
}

/** Markdown file -> {name, title (first heading), markdown}. */
export function readMarkdownDocument(name, path) {
  const markdown = readFileSync(path, 'utf8');
  const title = markdown.match(/^#{1,6}\s+(.+?)\s*#*\s*$/m)?.[1]?.trim() || name;
  return { name, title, markdown };
}

export function parseArgs(argv) {
  const a = { inputs: [], dryRun: false };
  for (let i = 0; i < argv.length; i++) {
    const k = argv[i];
    if (k === '--dry-run') a.dryRun = true;
    else if (k === '--input') a.inputs.push(argv[++i]);
    else if (['--env', '--base-url', '--tags', '--pdf', '--docs-dir', '--catalog'].includes(k)) a[k.slice(2).replace(/-(\w)/g, (_, c) => c.toUpperCase())] = argv[++i];
    else throw new Error(`unknown argument ${k}`);
  }
  return a;
}

export async function main(argv, env = process.env, { fetchImpl = fetch, log = console.log } = {}) {
  const args = parseArgs(argv);
  const here = dirname(fileURLToPath(import.meta.url));
  const qaRoot = resolve(here, '..');
  const environment = args.env ?? env.TEST_ENV;
  assertUploadAllowed(environment);
  const inputs = args.inputs.length ? args.inputs
    : ['qa-api', 'qa-ui'].map((m) => join(qaRoot, m, 'build/reports/cucumber/cucumber.json')).filter(existsSync);
  if (inputs.length === 0) throw new Error('no Cucumber JSON report found (run :qa-api:test first, or pass --input)');
  // One Jenkins build can hold both workspaces: qa-ui results become a UI run, everything else an API run.
  const byWorkspace = new Map();
  for (const f of inputs) {
    const workspace = /qa-ui/.test(f.split('\\').join('/')) ? WORKSPACE_UI : WORKSPACE_API;
    const parsed = byWorkspace.get(workspace) ?? { scenarios: [], startedAt: null };
    // <module>/build/reports/cucumber/cucumber.json -> <module>/build/qa-evidence (the screenshots the UI tests saved)
    const p = parseCucumber(JSON.parse(readFileSync(f, 'utf8')), { evidenceDir: resolve(dirname(f), '..', '..', 'qa-evidence') });
    parsed.scenarios.push(...p.scenarios);
    if (p.startedAt && (!parsed.startedAt || p.startedAt < parsed.startedAt)) parsed.startedAt = p.startedAt;
    byWorkspace.set(workspace, parsed);
  }
  const summaryOnly = isSummaryOnly(environment);
  const runs = [...byWorkspace.entries()].map(([workspace, parsed]) => {
    const run = buildRun(parsed, env, { env: environment, tags: args.tags, workspace });
    if (summaryOnly) {
      // Production: keep only what each scenario did, never why (messages can quote what was on a real customer's screen).
      for (const s of run.scenarios) { s.failureMessage = null; s.evidenceFiles = []; }
    }
    return run;
  });
  const several = runs.length > 1;
  const pdfs = runs.map((run) => {
    const suffix = several ? `-${run.workspace.toLowerCase()}` : '';
    const wanted = args.pdf ? args.pdf.replace(/(\.pdf)?$/i, `${suffix}.pdf`) : join(qaRoot, 'build/reports', `qa-run-${environment}-${run.jenkinsBuildNumber}${suffix}.pdf`);
    const pdfPath = resolve(wanted);
    mkdirSync(dirname(pdfPath), { recursive: true });
    const pdf = renderPdf(run);
    writeFileSync(pdfPath, pdf);
    log(`QA document written to ${pdfPath}`);
    return { run, pdf, pdfPath };
  });
  const docsDir = resolve(args.docsDir ?? join(qaRoot, '..', 'docs'));
  const documents = DOCUMENTS.map((d) => ({ ...d, path: join(docsDir, d.file) })).filter((d) => existsSync(d.path))
    .map((d) => readMarkdownDocument(d.name, d.path));
  const result = { run: runs[0], runs, pdfPath: pdfs[0].pdfPath, documents };
  const withoutLocalFiles = (r) => ({ ...r, scenarios: r.scenarios.map(({ evidenceFiles, ...rest }) => rest) });
  if (args.dryRun) {
    log(JSON.stringify({ runs: runs.map(withoutLocalFiles), documents: documents.map((d) => ({ name: d.name, title: d.title, bytes: d.markdown.length })) }, null, 2));
    return result;
  }
  const baseUrl = args.baseUrl ?? env.BASE_URL;
  if (!baseUrl) throw new Error('--base-url (or BASE_URL) is required');
  // The portal keeps one run per environment + job + build number + workspace and refuses build 0, so a run outside Jenkins
  // (no BUILD_NUMBER) cannot be published: it would either be rejected or overwrite another run.
  if (!(runs[0].jenkinsBuildNumber >= 1)) {
    throw new Error('BUILD_NUMBER is not set (a positive Jenkins build number is needed to publish); use --dry-run for a local run');
  }
  const { token, userId } = await signIn(baseUrl, env.QA_ADMIN_USERNAME, env.QA_ADMIN_PASSWORD, fetchImpl);
  let warning = null;
  for (const { run, pdf } of pdfs) {
    if (!summaryOnly) {
      try {
        if (!userId) throw new Error('sign-in answered without a user id (needed as the DMS owner)');
        const suffix = several ? `-${run.workspace.toLowerCase()}` : '';
        run.documentId = await uploadPdf(baseUrl, token, userId, pdf, `qa-run-${environment}-${run.jenkinsBuildNumber}${suffix}.pdf`, fetchImpl);
      } catch (e) {
        warning = e.message; // the run is still published, without the PDF link
        log(`WARNING: ${warning}`);
      }
    }
    if (!summaryOnly && userId && run.scenarios.some((x) => x.evidenceFiles?.length)) {
      const evidence = await attachEvidence(run, baseUrl, token, userId, fetchImpl);
      log(`screenshots uploaded: ${evidence.uploaded}`);
      if (evidence.warning) { warning = warning ?? evidence.warning; log(`WARNING: ${evidence.warning}`); }
    }
    await postJson(baseUrl, '/api/v1/config/qa/runs', token, withoutLocalFiles(run), 'run upload', fetchImpl);
    log(`QA run published (${run.workspace}: ${run.scenarios.length} scenarios${summaryOnly ? ', summary only' : run.documentId ? ', with PDF' : ', without PDF'})`);
  }
  if (!summaryOnly) {
    const catalogFile = resolve(args.catalog ?? join(qaRoot, '..', 'Rider_ApiGateway/src/main/resources/privilege.json'));
    if (existsSync(catalogFile)) {
      try {
        const entries = catalogEntries(JSON.parse(readFileSync(catalogFile, 'utf8'))).slice(0, MAX_CATALOG_ENTRIES);
        await postJson(baseUrl, '/api/v1/config/qa/endpoints/sync', token, { source: 'privilege.json', entries }, 'endpoint catalog sync', fetchImpl);
        log(`endpoint catalog synced (${entries.length} endpoints)`);
      } catch (e) {
        warning = warning ?? `endpoint catalog sync: ${e.message}`;   // never hides the run, but turns the stage yellow
        log(`WARNING: ${e.message}`);
      }
    }
  }
  for (const d of summaryOnly ? [] : documents) {
    await postJson(baseUrl, '/api/v1/config/qa/documents', token, { name: d.name, title: d.title, markdown: d.markdown }, `document ${d.name}`, fetchImpl);
    log(`document ${d.name} published`);
  }
  if (warning) throw new Error(`run published, but: ${warning}`);
  return result;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main(process.argv.slice(2)).catch((e) => {
    console.error(`qa-publish: ${maskSecrets(e.message)}`);
    process.exit(1);
  });
}
