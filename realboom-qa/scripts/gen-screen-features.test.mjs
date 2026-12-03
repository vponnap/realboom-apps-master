import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { APPS, parseCatalog, renderFeature } from './gen-screen-features.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..', 'qa-ui/src/test/resources');

test('parseCatalog reads rows and skips comments and the header', () => {
  const rows = parseCatalog('# c\ntcId,screenKey,path,labelKey,area\nROU_RW_001,today.overview,/today,nav.items.today,platform\n');
  assert.deepEqual(rows, [{ tcId: 'ROU_RW_001', screenKey: 'today.overview', path: '/today', labelKey: 'nav.items.today', area: 'platform', access: 'member', idSource: null }]);
});

test('parseCatalog refuses a duplicate key, a bad key, a bad area and a path without a slash', () => {
  assert.throws(() => parseCatalog('ROU_RW_001,a.b,/a,k,uam\nROU_RW_002,a.b,/b,k,uam'), /Duplicate screen key/);
  assert.throws(() => parseCatalog('ROU_RW_001,AB,/a,k,uam'), /Bad screen key/);
  assert.throws(() => parseCatalog('ROU_RW_001,a.b,a,k,uam'), /Bad path/);
  assert.throws(() => parseCatalog('XX_1,a.b,/a,k,uam'), /Bad test case number/);
  assert.throws(() => parseCatalog('ROU_RW_001,a.b,/a,k,uam\nROU_RW_001,c.d,/b,k,uam'), /Duplicate test case number/);
  assert.throws(() => parseCatalog('ROU_RW_001,a.b,/a,k,'), /Bad area/);
});

test('a public screen needs no sign-in and may run on live; a bad access value is refused', () => {
  const app = APPS.find((a) => a.key === 'matrimonycustomer');
  const rows = parseCatalog('ROU_MC_001,legal.terms,/legal/terms,Terms,matrimony,public\nROU_MC_002,home.main,/home,Home,matrimony,member\nROU_MC_003,help.center,/help,Help,matrimony');
  assert.deepEqual(rows.map((r) => r.access), ['public', 'member', 'member']);
  const text = renderFeature(app, rows);
  assert.match(text, /@screen-legal\.terms @regression @readonly @live\n.*\n    Given I open the customer web app\n/);
  assert.match(text, /@screen-home\.main @regression @readonly\n.*\n    Given I am signed in to the customer web app as customer A/);
  assert.throws(() => parseCatalog('ROU_MC_001,a.b,/a,k,matrimony,secret'), /Bad access/);
});

test('renderFeature gives each screen its own tagged scenario', () => {
  const text = renderFeature(APPS[0], [{ tcId: 'ROU_RW_007', screenKey: 'wallet.agent_load', path: '/wallet/agent/load', labelKey: 'k', area: 'wallet' }]);
  assert.match(text, /@ROU_RW_007 @riderweb @wallet @screen-wallet\.agent_load @regression @readonly/);
  assert.match(text, /Scenario: ROU_RW_007 Screen wallet\.agent_load \(\/wallet\/agent\/load\) opens/);
  assert.match(text, /When I open the staff portal screen "\/wallet\/agent\/load"/);
});

for (const app of APPS) {
  test(`${app.out} matches its catalog (run gen-screen-features.mjs after editing the catalog)`, () => {
    const rows = parseCatalog(readFileSync(join(root, 'data', `screens-${app.key}.csv`), 'utf8'));
    assert.equal(readFileSync(join(root, 'features', app.out), 'utf8'), renderFeature(app, rows));
  });
}

const detailLine = 'ROU_RW_044,access_management.user_detail,/access-management/users/{id},k,uam,member,GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id';

test('a detail page needs {id} and an idSource, both or neither', () => {
  const [row] = parseCatalog(detailLine);
  assert.equal(row.idSource, 'GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id');
  assert.equal(row.path, '/access-management/users/{id}');
  assert.throws(() => parseCatalog('ROU_RW_044,a.b,/x/{id},k,uam'), /needs an idSource/);
  assert.throws(() => parseCatalog('ROU_RW_044,a.b,/x,k,uam,member,GET /api/v1/x | $.a'), /needs an idSource|needs \{id\}/);
  assert.throws(() => parseCatalog('ROU_RW_044,a.b,/x/{id}/y/{id},k,uam,member,GET /api/v1/x | $.a'), /exactly once/);
});

test('an idSource must be a read-only GET under /api/ with a JSON path', () => {
  for (const bad of ['POST /api/v1/x | $.a', 'GET http://evil/api/v1/x | $.a', 'GET /other/x | $.a', 'GET /api/../x | $.a', 'GET /api/v1/x', 'GET /api/v1/x | a.b', 'GET /api/v1/x | $.a;rm']) {
    assert.throws(() => parseCatalog(`ROU_RW_044,a.b,/x/{id},k,uam,member,${bad}`), /idSource must be/, bad);
  }
  assert.throws(() => parseCatalog('ROU_MC_001,a.b,/x/{id},k,matrimony,public,GET /api/v1/x | $.a'), /idSource must be/);
});

test('real audit screen keys with several dots and hyphens are accepted', () => {
  const [row] = parseCatalog('ROU_WW_030,admin.wallet.user-detail,/wallet/admin/users/{id},k,wallet,member,GET /api/v1/wallet/admin/accounts?page=0&size=1&ownerType=CUSTOMER | $.responseObject.content[0].ownerId');
  assert.equal(row.screenKey, 'admin.wallet.user-detail');
});

test('a detail page becomes a @detail scenario that reads the id first and is not run on live', () => {
  const rows = parseCatalog(detailLine);
  const text = renderFeature(APPS[0], rows);
  assert.match(text, /@ROU_RW_044 @riderweb @uam @screen-access_management\.user_detail @detail @regression @readonly\n/);
  assert.ok(!text.includes('@live'));
  assert.match(text, /When I open the staff portal screen "\/access-management\/users\/\{id\}" using the id from "GET \/api\/v1\/uam\/users\?page=0&size=1 \| \$\.responseObject\.content\[0\]\.id"\n/);
  assert.match(text, /Then the staff portal screen "\/access-management\/users\/\{id\}" opened without a problem/);
});

test('a detail page of the customer app signs in as customer A', () => {
  const app = APPS.find((a) => a.key === 'matrimonycustomer');
  const text = renderFeature(app, parseCatalog('ROU_MC_021,members.profile,/members/{id},Member profile,matrimony,member,GET /api/v1/matrimony/profiles/search?page=0&size=1 | $.content[0].profileId'));
  assert.match(text, /Given I am signed in to the customer web app as customer A\n    When I open the customer web app screen "\/members\/\{id\}" using the id from "GET /);
});

test('catalog lines without an idSource still render exactly as before', () => {
  const text = renderFeature(APPS[0], parseCatalog('ROU_RW_001,today.overview,/today,k,platform'));
  assert.match(text, /@ROU_RW_001 @riderweb @platform @screen-today\.overview @regression @readonly\n  Scenario: ROU_RW_001 Screen today\.overview \(\/today\) opens and shows its content\n/);
});
