import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, writeFileSync, mkdirSync, existsSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { maskSecrets, readEvidence, attachEvidence, EVIDENCE_MIME, MAX_EVIDENCE_BYTES, readEndpoints, catalogEntries, ENDPOINTS_MIME, identify, suiteFrom, parseCucumber, totals, buildRun, assertUploadAllowed, isSummaryOnly, renderPdf, readMarkdownDocument, main, signIn, uploadPdf } from './qa-publish.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const fixture = join(here, 'fixtures/sample-cucumber.json');
const features = () => JSON.parse(readFileSync(fixture, 'utf8'));
const env = { TEST_ENV: 'dev', TAGS: '@smoke', JOB_NAME: 'QA', BUILD_NUMBER: '7', BUILD_URL: 'http://j/7/' };
const ok = (o) => ({ ok: true, status: 200, text: async () => JSON.stringify({ responseObject: o }) });

test('parses statuses, pilot ids, tags and durations (background ignored)', () => {
  const { scenarios } = parseCucumber(features());
  assert.deepEqual(scenarios.map((s) => s.status), ['PASSED', 'FAILED', 'SKIPPED']);
  assert.deepEqual(scenarios.map((s) => s.pilotId), ['A10', 'B2', null]);
  assert.deepEqual(scenarios[0].tags, ['@smoke', '@A10', '@regression']);
  assert.equal(scenarios[0].durationMs, 2500);
  assert.equal(scenarios[0].failureMessage, null);
  assert.deepEqual(totals(scenarios), { total: 3, passed: 1, failed: 1, skipped: 1 });
});

test('failure message is masked and capped', () => {
  const m = parseCucumber(features()).scenarios[1].failureMessage;
  assert.match(m, /expected 401/);
  for (const secret of ['abc.def-123', 'Secret123', 'eyJhbGciOi', '482913']) assert.ok(!m.includes(secret), secret);
  assert.match(m, /\*\*\*/);
  assert.equal(maskSecrets(null), null);
});

test('payload has the contract shape', () => {
  const run = buildRun(parseCucumber(features()), env);
  assert.deepEqual(Object.keys(run).sort(), ['durationMs', 'documentId', 'environment', 'jenkinsBuildNumber', 'jenkinsJob', 'jenkinsUrl', 'release', 'reportUrl', 'scenarios', 'startedAt', 'suite', 'tags', 'testSetId', 'triggeredBy', 'workspace'].sort());
  assert.equal(run.workspace, 'API');
  assert.equal(run.suite, 'SMOKE');
  assert.equal(run.release, null);
  assert.equal(run.environment, 'dev');
  assert.equal(run.tags, '@smoke');
  assert.equal(run.jenkinsBuildNumber, 7);
  assert.equal(run.jenkinsUrl, 'http://j/7/');
  assert.ok(!Number.isNaN(Date.parse(run.startedAt)));
  assert.deepEqual(Object.keys(run.scenarios[0]).sort(), ['app', 'durationMs', 'endpoints', 'evidence', 'evidenceFiles', 'failureMessage', 'feature', 'module', 'name', 'pilotId', 'status', 'subModule', 'tags', 'tcId', 'testKey']);
});

test('test environments upload in full, live as a summary, production never', () => {
  for (const e of ['dev', 'qa', 'uat', 'local', 'pilot', 'live']) assert.doesNotThrow(() => assertUploadAllowed(e));
  for (const e of ['production', undefined, '']) assert.throws(() => assertUploadAllowed(e), /Refusing/);
  assert.equal(isSummaryOnly('live'), true);
  assert.equal(isSummaryOnly('qa'), false);
});

test('PDF is well formed, failures first, with page numbers', () => {
  const pdf = renderPdf(buildRun(parseCucumber(features()), env)).toString('latin1');
  assert.ok(pdf.startsWith('%PDF-1.4'));
  assert.ok(pdf.trimEnd().endsWith('%%EOF'));
  assert.match(pdf, /Page 1 of 1/);
  assert.ok(pdf.indexOf('Failures \\(1') < pdf.indexOf('All scenarios \\(3'));
});

test('markdown title is the first heading', () => {
  const d = readMarkdownDocument('x', join(here, '../../docs/TEST_AUTOMATION_PLAN.md'));
  assert.ok(d.title.length > 0 && d.title !== 'x');
});

test('dry-run writes the PDF and never touches the network', async () => {
  const pdfPath = join(mkdtempSync(join(tmpdir(), 'qa-')), 'o.pdf');
  const logs = [];
  const fetchImpl = () => { throw new Error('network used'); };
  const r = await main(['--dry-run', '--input', fixture, '--pdf', pdfPath], env, { fetchImpl, log: (s) => logs.push(s) });
  assert.ok(existsSync(pdfPath));
  assert.equal(r.run.scenarios.length, 3);
  assert.ok(logs.join('\n').includes('"environment": "dev"'));
});

test('publishing without a Jenkins build number is refused before any network call', async () => {
  let calls = 0;
  const fetchImpl = async () => { calls += 1; throw new Error('network must not be used'); };
  const noBuild = { ...env, BASE_URL: 'http://gw', QA_ADMIN_USERNAME: 'u', QA_ADMIN_PASSWORD: 'p' };
  delete noBuild.BUILD_NUMBER;
  await assert.rejects(main(['--input', fixture, '--pdf', join(tmpdir(), 'qa-nobuild.pdf')], noBuild, { fetchImpl, log() {} }), /BUILD_NUMBER is not set/);
  assert.equal(calls, 0);
});

test('production is refused even in dry-run', async () => {
  await assert.rejects(main(['--dry-run', '--input', fixture], { ...env, TEST_ENV: 'production' }, { log() {} }), /Refusing/);
});

test('live publishes a summary only: no failure text, no PDF upload, no documents', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-live-'));
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url, init });
    if (url.endsWith('/auth/login')) return ok({ token: 'T0K', userId: 'u1' });
    return ok({ id: 'r1' });
  };
  await main(['--input', fixture, '--pdf', join(dir, 'live.pdf'), '--base-url', 'http://gw/'],
    { ...env, TEST_ENV: 'live', QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  const urls = calls.map((c) => c.url.replace('http://gw', ''));
  assert.deepEqual(urls, ['/api/v1/uam/identity/auth/login', '/api/v1/config/qa/runs']);
  const body = JSON.parse(calls[1].init.body);
  assert.equal(body.environment, 'live');
  assert.equal(body.documentId ?? null, null);
  assert.ok(body.scenarios.length > 0);
  assert.ok(body.scenarios.every((s) => s.failureMessage === null));
});

test('publish flow: sign-in, DMS upload, run, documents', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-'));
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url, init });
    if (url.endsWith('/auth/login')) return ok({ token: 'T0K', userId: 'u1' });
    if (url.endsWith('/dms/documents')) return ok({ id: 'doc9' });
    return ok({ id: 'r1' });
  };
  await main(['--input', fixture, '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw/'],
    { ...env, QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  const urls = calls.map((c) => c.url.replace('http://gw', ''));
  assert.deepEqual(urls.slice(0, 3), ['/api/v1/uam/identity/auth/login', '/api/v1/dms/documents', '/api/v1/config/qa/runs']);
  assert.ok(urls.includes('/api/v1/config/qa/documents'));
  const dms = calls[1].init.body;
  assert.equal(dms.get('category'), 'qa-runs');
  assert.equal(dms.get('ownerId'), 'u1');
  assert.ok(dms.get('file'));
  assert.equal(JSON.parse(calls[2].init.body).documentId, 'doc9');
  assert.equal(calls[2].init.headers.Authorization, 'Bearer T0K');
});

test('DMS failure still publishes the run, then fails with a clear message', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-'));
  const posted = [];
  const fetchImpl = async (url) => {
    if (url.endsWith('/auth/login')) return ok({ token: 'T', userId: 'u' });
    if (url.endsWith('/dms/documents')) return { ok: false, status: 503, text: async () => '{}' };
    posted.push(url);
    return ok({});
  };
  await assert.rejects(main(['--input', fixture, '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw'],
    { ...env, QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} }), /HTTP 503/);
  assert.ok(posted.some((u) => u.endsWith('/qa/runs')));
});

test('sign-in needs credentials and errors never contain the password', async () => {
  await assert.rejects(signIn('http://gw', '', ''), /QA_ADMIN_USERNAME/);
  const bad = async () => ({ ok: false, status: 401, text: async () => '{"message":"bad"}' });
  await assert.rejects(signIn('http://gw', 'a', 'sEcRet', bad), (e) => /401/.test(e.message) && !e.message.includes('sEcRet'));
  await assert.rejects(uploadPdf('ftp://x', 't', 'u', Buffer.from('x'), 'f.pdf'), /http/);
});

test('a missing report file is an error', async () => {
  await assert.rejects(main(['--dry-run', '--input', join(tmpdir(), 'nope-qa.json')], env, { log() {} }), /ENOENT/);
});

test('a screen scenario is identified by its ROU number, app, area and screen key', () => {
  const id = identify('Rider_Web (staff portal) - every screen is a test case', 'ROU_RW_036 Screen wallet.agent_load (/wallet/agent/load) opens',
    ['@ui', '@ROU_RW_036', '@riderweb', '@wallet', '@screen-wallet.agent_load', '@regression']);
  assert.deepEqual(id, { tcId: 'ROU_RW_036', testKey: 'riderweb:wallet.agent_load', app: 'riderweb', module: 'wallet', subModule: 'wallet.agent_load' });
});

test('an API scenario is identified by its area, feature and scenario name', () => {
  const id = identify('Staff login', 'Login is rejected when the password is invalid', ['@uam', '@smoke']);
  assert.equal(id.tcId, null);
  assert.equal(id.app, null);
  assert.equal(id.module, 'uam');
  assert.equal(id.subModule, 'staff-login');
  assert.equal(id.testKey, 'uam:staff-login:login-is-rejected-when-the-password-is-invalid');
  assert.equal(identify('x', 'y', []).module, 'general');
  assert.ok(identify('f', 'n'.repeat(300), ['@uam']).testKey.length <= 120);
});

test('the suite comes from SUITE or the tag filter', () => {
  assert.equal(suiteFrom('@regression'), 'REGRESSION');
  assert.equal(suiteFrom('@smoke and @ui'), 'SMOKE');
  assert.equal(suiteFrom('@E4'), 'OTHER');
  assert.equal(suiteFrom('@smoke', 'regression'), 'REGRESSION');
  assert.equal(suiteFrom('@smoke', 'nonsense'), 'SMOKE');
});

test('UI and API results of one build are published as two runs of their workspace', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-ws-'));
  const ui = join(dir, 'qa-ui', 'build', 'reports', 'cucumber');
  mkdirSync(ui, { recursive: true });
  writeFileSync(join(ui, 'cucumber.json'), JSON.stringify(features()));
  const runs = [];
  const fetchImpl = async (url, init) => {
    if (url.endsWith('/auth/login')) return ok({ token: 'T0K', userId: 'u1' });
    if (url.endsWith('/dms/documents')) return ok({ id: 'doc' });
    if (url.endsWith('/qa/runs')) runs.push(JSON.parse(init.body));
    return ok({ id: 'r' });
  };
  const r = await main(['--input', fixture, '--input', join(ui, 'cucumber.json'), '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw'],
    { ...env, RELEASE: 'DEV_SMOKE_OCT26_R2', TEST_SET_ID: 'ts1', QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  assert.deepEqual(runs.map((x) => x.workspace).sort(), ['API', 'UI']);
  assert.ok(runs.every((x) => x.release === 'DEV_SMOKE_OCT26_R2' && x.testSetId === 'ts1' && x.jenkinsBuildNumber === 7));
  assert.equal(r.runs.length, 2);
});

test('the report link is kept only when it is an http(s) address', () => {
  const parsed = parseCucumber(features());
  assert.equal(buildRun(parsed, { ...env, REPORT_URL: 'https://j.example/job/QA/7/AllureReport/' }).reportUrl, 'https://j.example/job/QA/7/AllureReport/');
  assert.equal(buildRun(parsed, { ...env, REPORT_URL: 'javascript:alert(1)' }).reportUrl, null);
  assert.equal(buildRun(parsed, env).reportUrl, null);
});

const embed = (list, mime = ENDPOINTS_MIME) => ({ embeddings: [{ mime_type: mime, data: Buffer.from(JSON.stringify(list)).toString('base64') }] });

test('endpoints are read from the scenario attachments and merged', () => {
  const parts = [
    embed([{ method: 'get', path: '/api/v1/uam/users/{id}', count: 2, status: [200, 404] }, { method: 'POST', path: '/api/v1/uam/users', count: 1, status: [201] }]),
    embed([{ method: 'GET', path: '/api/v1/uam/users/{id}', count: 1, status: [200, 500] }]),
  ];
  assert.deepEqual(readEndpoints(parts), [
    { method: 'GET', path: '/api/v1/uam/users/{id}', count: 3, status: [200, 404, 500] },
    { method: 'POST', path: '/api/v1/uam/users', count: 1, status: [201] },
  ]);
});

test('malformed or foreign attachments and bad calls are skipped', () => {
  assert.deepEqual(readEndpoints([embed([{ method: 'GET', path: '/a', count: 1 }], 'text/plain'), { embeddings: [{ mime_type: ENDPOINTS_MIME, data: '!!not json' }] }, {}]), []);
  assert.deepEqual(readEndpoints([embed([{ method: 'TRACE', path: '/a' }, { method: 'GET', path: 'no-slash' }, { method: 'GET', path: '/' + 'x'.repeat(400) }, 'junk', null])]), []);
  assert.equal(readEndpoints([embed(Array.from({ length: 150 }, (_, i) => ({ method: 'GET', path: `/p${i}`, count: 1 })))]).length, 100);
});

test('a scenario carries the endpoints it called', () => {
  const features = [{ name: 'Staff login', tags: [], elements: [{ type: 'scenario', name: 'Login works', tags: [{ name: '@uam' }],
    steps: [{ result: { status: 'passed', duration: 1e6 } }],
    after: [{ result: { status: 'passed', duration: 1 }, ...embed([{ method: 'POST', path: '/api/v1/uam/identity/auth/login', count: 1, status: [200] }]) }] }] }];
  const { scenarios } = parseCucumber(features);
  assert.deepEqual(scenarios[0].endpoints, [{ method: 'POST', path: '/api/v1/uam/identity/auth/login', count: 1, status: [200] }]);
});

test('catalog entries keep only API entries and map the operation to HTTP methods', () => {
  const entries = catalogEntries([
    { privilegeId: 1, type: 'API', apipath: '/api/v1/uam/users', service: 'uam', name: 'USER_CREATE', operation: 'CREATE', module: 'ADMINISTRATION', submodule: 'MASTER', description: 'd' },
    { privilegeId: 2, apipath: '/api/v1/uam/users/{id}', name: 'USER_READ', operation: 'READ' },
    { privilegeId: 3, apipath: '/api/v1/uam/users/{id}', name: 'USER_UPDATE', operation: 'UPDATE' },
    { privilegeId: 4, apipath: '/api/v1/x/**', name: 'X_MANAGE', operation: 'MANAGE' },
    { privilegeId: 5, type: 'UI', apipath: '/screen', name: 'SCREEN_READ', operation: 'READ' },
    { privilegeId: 6, name: 'NO_PATH', operation: 'READ' },
  ]);
  assert.deepEqual(entries.map((e) => [e.privilegeName, e.method]), [['USER_CREATE', ['POST']], ['USER_READ', ['GET']], ['USER_UPDATE', ['PUT', 'PATCH']], ['X_MANAGE', ['GET', 'POST', 'PUT', 'PATCH', 'DELETE']]]);
  assert.equal(entries[0].subModule, 'MASTER');
  assert.deepEqual(catalogEntries(null), []);
});

test('the privilege catalog is synced after the runs, and a sync failure does not hide the run', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-cat-'));
  const catalog = join(dir, 'privilege.json');
  writeFileSync(catalog, JSON.stringify([{ privilegeId: 1, type: 'API', apipath: '/api/v1/uam/users', name: 'USER_CREATE', operation: 'CREATE' }]));
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url: url.replace('http://gw', ''), init });
    if (url.endsWith('/auth/login')) return ok({ token: 'T0K', userId: 'u1' });
    if (url.endsWith('/dms/documents')) return ok({ id: 'doc' });
    if (url.endsWith('/endpoints/sync')) return { ok: false, status: 503, text: async () => '{"message":"down"}' };
    return ok({ id: 'r' });
  };
  await assert.rejects(main(['--input', fixture, '--catalog', catalog, '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw'],
    { ...env, QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} }), /endpoint catalog sync/);
  const urls = calls.map((c) => c.url);
  assert.ok(urls.indexOf('/api/v1/config/qa/runs') < urls.indexOf('/api/v1/config/qa/endpoints/sync'));
  assert.ok(urls.includes('/api/v1/config/qa/documents'));
  const body = JSON.parse(calls.find((c) => c.url.endsWith('/endpoints/sync')).init.body);
  assert.equal(body.source, 'privilege.json');
  assert.equal(body.entries.length, 1);
});

test('a studio case is identified by its ROU_ST number, not by its name', () => {
  const id = identify('Test case studio - API cases written in the portal', 'ROU_ST_007 Any name', ['@api', '@studio', '@ROU_ST_007', '@uam', '@regression']);
  assert.deepEqual(id, { tcId: 'ROU_ST_007', testKey: 'uam:studio:ROU_ST_007', app: null, module: 'uam', subModule: 'test-case-studio-api-cases-written-in-the-portal' });
});

const pointer = (file, kind = 'SCREEN') => ({ embeddings: [{ mime_type: EVIDENCE_MIME, data: Buffer.from(JSON.stringify({ file, kind })).toString('base64') }] });
const png = Buffer.from([0x89, 0x50, 0x4e, 0x47]);

function evidenceFolder(...names) {
  const dir = mkdtempSync(join(tmpdir(), 'qa-evidence-'));
  for (const n of names) writeFileSync(join(dir, n), png);
  return dir;
}

test('screenshots are found by the pointer the UI tests attach, and only plain png names that exist', () => {
  const dir = evidenceFolder('a1.png', 'b2.png', 'c3.png', 'd4.png');
  const found = readEvidence([pointer('a1.png'), pointer('b2.png', 'FAILURE'), pointer('../secret.png'), pointer('missing.png'), pointer('notes.txt'), pointer('c3.png'), pointer('d4.png')], dir);
  assert.deepEqual(found.map((f) => [f.path.split(/[\\/]/).pop(), f.kind]), [['a1.png', 'SCREEN'], ['b2.png', 'FAILURE'], ['c3.png', 'SCREEN']]);
  assert.deepEqual(readEvidence([pointer('a1.png')], null), []);
  assert.deepEqual(readEvidence([{ embeddings: [{ mime_type: EVIDENCE_MIME, data: '!!not json' }] }, {}], dir), []);
});

test('screenshots are uploaded to the DMS and the scenario keeps only the document id', async () => {
  const dir = evidenceFolder('a1.png', 'big.png');
  writeFileSync(join(dir, 'big.png'), Buffer.alloc(MAX_EVIDENCE_BYTES + 1));
  const uploads = [];
  const fetchImpl = async (url, init) => {
    uploads.push(init.body);
    return ok({ id: `doc${uploads.length}` });
  };
  const run = { scenarios: [{ tcId: 'ROU_RW_001', evidence: [], evidenceFiles: [{ path: join(dir, 'a1.png'), kind: 'SCREEN' }, { path: join(dir, 'big.png'), kind: 'FAILURE' }] }] };
  const r = await attachEvidence(run, 'http://gw', 'T0K', 'u1', fetchImpl);
  assert.equal(r.uploaded, 1);
  assert.match(r.warning, /1 screenshot.*too large/);
  assert.deepEqual(run.scenarios[0].evidence, [{ documentId: 'doc1', kind: 'SCREEN', name: 'ROU_RW_001-screen.png' }]);
  assert.equal(uploads[0].get('category'), 'qa-evidence');
  assert.equal(uploads[0].get('ownerId'), 'u1');
});

test('a refused screenshot upload is a warning, never a stop', async () => {
  const dir = evidenceFolder('a1.png');
  const run = { scenarios: [{ evidence: [], evidenceFiles: [{ path: join(dir, 'a1.png'), kind: 'SCREEN' }] }] };
  const r = await attachEvidence(run, 'http://gw', 'T', 'u1', async () => ({ ok: false, status: 503, text: async () => '{}' }));
  assert.equal(r.uploaded, 0);
  assert.match(r.warning, /not uploaded/);
  assert.deepEqual(run.scenarios[0].evidence, []);
});

test('the published run carries the screenshots as evidence and never the local files', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-ev-run-'));
  const report = join(dir, 'qa-ui', 'build', 'reports', 'cucumber');
  mkdirSync(report, { recursive: true });
  const evidence = join(dir, 'qa-ui', 'build', 'qa-evidence');
  mkdirSync(evidence, { recursive: true });
  writeFileSync(join(evidence, 'shot1.png'), png);
  const features = features_with(pointer('shot1.png'));
  writeFileSync(join(report, 'cucumber.json'), JSON.stringify(features));
  const posted = [];
  const dms = [];
  const fetchImpl = async (url, init) => {
    if (url.endsWith('/auth/login')) return ok({ token: 'T0K', userId: 'u1' });
    if (url.endsWith('/dms/documents')) { dms.push(init.body.get('category')); return ok({ id: `d${dms.length}` }); }
    if (url.endsWith('/qa/runs')) posted.push(JSON.parse(init.body));
    return ok({ id: 'r' });
  };
  await main(['--input', join(report, 'cucumber.json'), '--catalog', join(dir, 'none.json'), '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw'],
    { ...env, QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  assert.deepEqual(dms, ['qa-runs', 'qa-evidence']);
  const scenario = posted[0].scenarios[0];
  assert.deepEqual(scenario.evidence, [{ documentId: 'd2', kind: 'SCREEN', name: 'scenario-screen.png' }]);
  assert.ok(!('evidenceFiles' in scenario));
});

test('live uploads no screenshots at all', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-ev-live-'));
  const report = join(dir, 'qa-ui', 'build', 'reports', 'cucumber');
  mkdirSync(report, { recursive: true });
  mkdirSync(join(dir, 'qa-ui', 'build', 'qa-evidence'), { recursive: true });
  writeFileSync(join(dir, 'qa-ui', 'build', 'qa-evidence', 'shot1.png'), png);
  writeFileSync(join(report, 'cucumber.json'), JSON.stringify(features_with(pointer('shot1.png'))));
  const urls = [];
  const fetchImpl = async (url, init) => {
    urls.push(url.replace('http://gw', ''));
    return url.endsWith('/auth/login') ? ok({ token: 'T', userId: 'u1' }) : ok({ id: 'r' });
  };
  await main(['--input', join(report, 'cucumber.json'), '--pdf', join(dir, 'o.pdf'), '--base-url', 'http://gw'],
    { ...env, TEST_ENV: 'live', QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  assert.ok(!urls.includes('/api/v1/dms/documents'));
});

function features_with(embedding) {
  return [{ name: 'Rider_Web (staff portal)', tags: [], elements: [{ type: 'scenario', name: 'Screen opens', tags: [{ name: '@riderweb' }],
    steps: [{ result: { status: 'passed', duration: 1e6 } }], after: [{ result: { status: 'passed', duration: 1 }, ...embedding }] }] }];
}
