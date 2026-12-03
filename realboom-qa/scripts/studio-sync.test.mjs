import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, writeFileSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { validateCase, renderStudioFeature, main, MAX_CASES } from './studio-sync.mjs';

const ok = (o) => ({ ok: true, status: 200, text: async () => JSON.stringify({ responseObject: o }) });
const good = {
  tcId: 'ROU_ST_001', name: 'Login is rejected when the password is wrong', module: 'uam', suite: 'REGRESSION', auth: 'NONE',
  method: 'POST', path: '/api/v1/uam/identity/auth/login', query: {}, headers: {}, body: '{"requestObject":{"username":"x"}}',
  assertions: [{ type: 'STATUS', expected: [400, 401] }, { type: 'JSON_PATH_EXISTS', path: '$.message' }],
};

test('a case becomes one tagged scenario with its request and assertions as doc strings', () => {
  const text = renderStudioFeature([good, { ...good, tcId: 'ROU_ST_002', suite: 'SMOKE', auth: 'QA_ADMIN', method: 'GET', body: null, path: '/api/v1/uam/users' }]);
  assert.match(text, /@ROU_ST_001 @uam @regression @studio\n  Scenario: ROU_ST_001 Login is rejected when the password is wrong\n    When I send the studio request\n      """\n/);
  assert.match(text, /@ROU_ST_002 @uam @smoke @studio\n.*\n    Given I am signed in as the QA admin\n    When/);
  const requests = [...text.matchAll(/send the studio request\n\s+"""\n\s+(.*)\n/g)].map((m) => JSON.parse(m[1]));
  assert.equal(requests[0].path, '/api/v1/uam/identity/auth/login');
  assert.equal(requests[1].body, null);
  assert.ok(!/Given/.test(text.split('@ROU_ST_002')[0]), 'no sign-in step for auth NONE');
});

test('customer profiles use the customer sign-in steps', () => {
  assert.match(renderStudioFeature([{ ...good, auth: 'CUSTOMER_A' }]), /Given I am signed in as customer A/);
  assert.match(renderStudioFeature([{ ...good, auth: 'CUSTOMER_B' }]), /Given I am signed in as customer B/);
});

test('an unsafe or malformed case is refused', () => {
  for (const [change, why] of [
    [{ tcId: 'TC1' }, /number/], [{ module: 'UAM!' }, /module/], [{ suite: 'NIGHTLY' }, /suite/], [{ auth: 'ROOT' }, /auth/], [{ method: 'TRACE' }, /method/],
    [{ path: 'http://evil/api/x' }, /path/], [{ path: '/api/../x' }, /path/], [{ path: '/other' }, /path/], [{ assertions: [] }, /assertions/],
    [{ assertions: [{ type: 'JSON_PATH_EXISTS', path: '$.a' }] }, /STATUS/],
  ]) assert.throws(() => validateCase({ ...good, ...change }), why);
  // quotes inside a value are escaped, so a value can never end the doc string
  const text = renderStudioFeature([{ ...good, assertions: [{ type: 'STATUS', expected: [200] }, { type: 'JSON_PATH_EQUALS', path: '$.a', expected: '"""' }] }]);
  assert.ok(!text.split('\n').some((l) => l.trim() !== '"""' && l.includes('"""')));
});

test('a scenario name cannot break the feature file', () => {
  const text = renderStudioFeature([{ ...good, name: 'two\nlines ' + 'x'.repeat(300) }]);
  assert.match(text, /Scenario: ROU_ST_001 two lines x+\n/);
  assert.ok(text.split('\n').find((l) => l.includes('Scenario:')).length < 200);
});

test('live and production never run studio cases, before any network call', async () => {
  let calls = 0;
  const fetchImpl = async () => { calls += 1; throw new Error('network must not be used'); };
  for (const TEST_ENV of ['live', 'production']) {
    await assert.rejects(main(['--base-url', 'http://gw'], { TEST_ENV, QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} }), /never run/);
  }
  assert.equal(calls, 0);
});

test('the cases are fetched with the QA admin token and written to the feature file', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'qa-studio-'));
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url: url.replace('http://gw', ''), init });
    return url.endsWith('/auth/login') ? ok({ token: 'T0K', userId: 'u1' }) : ok([good]);
  };
  const out = join(dir, 'studio', 'studio-cases.feature');
  const r = await main(['--base-url', 'http://gw/', '--out', out], { TEST_ENV: 'qa', QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' }, { fetchImpl, log() {} });
  assert.equal(r.cases, 1);
  assert.deepEqual(calls.map((c) => c.url), ['/api/v1/uam/identity/auth/login', '/api/v1/config/qa/studio/cases/export']);
  assert.equal(calls[1].init.headers.Authorization, 'Bearer T0K');
  assert.match(readFileSync(out, 'utf8'), /@ROU_ST_001/);
});

test('a rejected export, a non-list and too many cases are errors', async () => {
  const env = { TEST_ENV: 'qa', QA_ADMIN_USERNAME: 'a', QA_ADMIN_PASSWORD: 'p' };
  const dir = mkdtempSync(join(tmpdir(), 'qa-studio-'));
  const denied = async (url) => (url.endsWith('/auth/login') ? ok({ token: 'T' }) : { ok: false, status: 403, text: async () => '{}' });
  await assert.rejects(main(['--base-url', 'http://gw', '--out', join(dir, 'a.feature')], env, { fetchImpl: denied, log() {} }), /HTTP 403/);
  const file = join(dir, 'cases.json');
  writeFileSync(file, '{"not":"a list"}');
  await assert.rejects(main(['--input', file, '--out', join(dir, 'b.feature')], env, { log() {} }), /not a list/);
  writeFileSync(file, JSON.stringify(Array.from({ length: MAX_CASES + 1 }, () => good)));
  await assert.rejects(main(['--input', file, '--out', join(dir, 'c.feature')], env, { log() {} }), /more than/);
});
