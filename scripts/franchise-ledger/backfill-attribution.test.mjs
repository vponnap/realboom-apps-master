// node --test scripts/franchise-ledger/backfill-attribution.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { differences, parseRows, splitCsvLine, toAttribution } from './backfill-attribution.mjs';

test('reads the CSV export with its header, quoted cells and SQL nulls', () => {
  const rows = parseRows('tenant_id,customer_user_id,franchise_id,agent_user_id,referrer_user_id,attributed_at\r\n'
    + 'org-a,cust-1,fr-1,agent-9,,2026-01-02 10:00:00\n'
    + '"org-b","cust,2",NULL,\\N,ref-1,\n');
  assert.equal(rows.length, 2);
  assert.deepEqual(rows[0], { tenant_id: 'org-a', customer_user_id: 'cust-1', franchise_id: 'fr-1', agent_user_id: 'agent-9',
    referrer_user_id: null, attributed_at: '2026-01-02 10:00:00' });
  assert.equal(rows[1].customer_user_id, 'cust,2');
  assert.equal(rows[1].franchise_id, null);
  assert.equal(rows[1].agent_user_id, null);
  assert.deepEqual(splitCsvLine('a,"b ""q""",c'), ['a', 'b "q"', 'c']);
});

test('reads the Mongo JSON-lines export', () => {
  const rows = parseRows('{"tenant_id":"org-a","customer_user_id":"c1","franchise_id":null,"agent_user_id":"a1"}\n');
  assert.equal(rows[0].agent_user_id, 'a1');
  assert.equal(rows[0].franchise_id, null);
  assert.deepEqual(parseRows('\n\n'), []);
});

test('builds a BACKFILL attribution under the organization of the row', () => {
  const item = toAttribution({ tenant_id: 'org-a', customer_user_id: 'c1', franchise_id: 'fr-1', agent_user_id: 'a1',
    referrer_user_id: null, attributed_at: '2026-01-02T10:00:00Z' }, 'APP');
  assert.deepEqual(item, { tenantId: 'org-a', body: { applicationCode: 'APP', customerUserId: 'c1', source: 'BACKFILL',
    franchiseId: 'fr-1', agentUserId: 'a1', attributedAt: '2026-01-02T10:00:00.000Z' } });
});

test('skips a row with no organization, no customer or nobody to attribute', () => {
  assert.equal(toAttribution({ tenant_id: null, customer_user_id: 'c1', agent_user_id: 'a1' }, 'APP'), null);
  assert.equal(toAttribution({ tenant_id: 'org-a', customer_user_id: null, agent_user_id: 'a1' }, 'APP'), null);
  assert.equal(toAttribution({ tenant_id: 'org-a', customer_user_id: 'c1' }, 'APP'), null);
  assert.equal(toAttribution({ tenant_id: 'org-a', customer_user_id: 'c1', referrer_user_id: 'r', attributed_at: 'nonsense' }, 'APP')
    .body.attributedAt, undefined);
});

test('verification lists the fields the franchise service holds differently', () => {
  assert.deepEqual(differences({ agentUserId: 'a1', franchiseId: 'f1' }, { agentUserId: 'a1', franchiseId: 'f2' }), ['franchiseId']);
  assert.deepEqual(differences({ referrerUserId: 'r1' }, null), ['referrerUserId']);
  assert.deepEqual(differences({ agentUserId: 'a1' }, { agentUserId: 'a1', referrerUserId: 'other' }), []);
});
