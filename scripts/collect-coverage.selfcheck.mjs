#!/usr/bin/env node
/** Self check for collect-coverage.mjs against tiny fixtures (no test framework needed): node scripts/collect-coverage.selfcheck.mjs */
import assert from 'node:assert/strict';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import http from 'node:http';
import { collect, formatTable, uploadReport, uploadUrl } from './collect-coverage.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.join(here, 'fixtures', 'coverage');
const report = collect(root);

assert.equal(report.schemaVersion, 1);
assert.deepEqual(report.thresholds, { floor: 70, target: 90 });
assert.match(report.generatedAt, /^\d{4}-\d{2}-\d{2}T.*Z$/);
assert.ok(!('host' in report.source));

const byKey = Object.fromEntries(report.projects.map((p) => [p.key, p]));

// web
const web = byKey.Rider_Web;
assert.equal(web.kind, 'web');
assert.equal(web.status, 'ok');
assert.deepEqual(web.metrics.lines, { covered: 80, total: 100, pct: 80 });
assert.deepEqual(web.metrics.statements, { covered: 90, total: 120, pct: 75 });
assert.deepEqual(web.metrics.branches, { covered: 25, total: 50, pct: 50 });
assert.deepEqual(web.metrics.functions, { covered: 30, total: 40, pct: 75 });
assert.deepEqual(web.groups, [
  { name: 'auth', lines: { covered: 60, total: 70, pct: 85.71 } },
  { name: 'shared', lines: { covered: 20, total: 30, pct: 66.67 } },
]);
assert.equal(byKey['Rider_AdminWeb'].status, 'missing');
assert.equal(byKey['Rider_AdminWeb'].metrics, null);

// backend
const be = byKey.Rider_Fake;
assert.equal(be.kind, 'backend');
assert.deepEqual(be.metrics.lines, { covered: 105, total: 140, pct: 75 });
assert.deepEqual(be.metrics.branches, { covered: 28, total: 40, pct: 70 });
assert.deepEqual(be.metrics.methods, { covered: 24, total: 30, pct: 80 });
assert.deepEqual(be.metrics.instructions, { covered: 230, total: 300, pct: 76.67 });
assert.deepEqual(be.metrics.classes, { covered: 5, total: 6, pct: 83.33 });
assert.equal(be.metrics.statements, null);
// 'tiny' is dropped (<20 lines); lowest first; class/sourcefile counters ignored
assert.deepEqual(be.groups.map((g) => g.name), ['com.fake.low', 'com.fake.high']);
assert.deepEqual(be.groups[0].lines, { covered: 10, total: 40, pct: 25 });

// --only
assert.deepEqual(collect(root, ['Rider_Fake']).projects.map((p) => p.key), ['Rider_Fake']);

// no absolute paths or user names leak into the output
const json = JSON.stringify(report);
assert.ok(!/someone|\/home\/ci|C:\\\\|[A-Za-z]:\//.test(json), 'absolute path leaked');

assert.match(formatTable(report), /Rider_Fake\s+backend\s+ok\s+75\.00\s+70\.00\s+ok/);

// upload (local server only, no network)
assert.equal(uploadUrl('https://h.example/'), 'https://h.example/api/v1/config/coverage/runs');
assert.throws(() => uploadUrl('ftp://h'), /http/);
assert.throws(() => uploadUrl('nonsense'), /absolute/);
await assert.rejects(uploadReport('http://127.0.0.1:1', report, ''), /COVERAGE_UPLOAD_TOKEN/);

let seen = null;
let mode = 'ok';
const server = http.createServer((req, res) => {
  let body = '';
  req.on('data', (c) => (body += c));
  req.on('end', () => {
    seen = { method: req.method, url: req.url, auth: req.headers.authorization, body };
    if (mode === 'hang') return;
    res.setHeader('Content-Type', 'application/json');
    if (mode === 'ok') { res.statusCode = 201; res.end(JSON.stringify({ success: true, responseObject: { runId: 'run-1' } })); }
    else if (mode === 'norunid') { res.statusCode = 201; res.end('{}'); }
    else { res.statusCode = 400; res.end(JSON.stringify({ message: 'schemaVersion must be 1' })); }
  });
});
await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
const base = `http://127.0.0.1:${server.address().port}`;
try {
  assert.equal(await uploadReport(base, report, 'secret-token'), 'run-1');
  assert.equal(seen.method, 'POST');
  assert.equal(seen.url, '/api/v1/config/coverage/runs');
  assert.equal(seen.auth, 'Bearer secret-token');
  assert.equal(JSON.parse(seen.body).schemaVersion, 1);

  mode = 'bad';
  await assert.rejects(uploadReport(base, report, 'secret-token'), (e) => /HTTP 400: schemaVersion must be 1/.test(e.message) && !e.message.includes('secret-token'));
  mode = 'norunid';
  await assert.rejects(uploadReport(base, report, 'secret-token'), /without a runId/);
  mode = 'hang';
  await assert.rejects(uploadReport(base, report, 'secret-token', { timeoutMs: 100 }), /timed out/);
} finally {
  server.closeAllConnections();
  await new Promise((resolve) => server.close(resolve));
}
console.log('collect-coverage self check passed');
