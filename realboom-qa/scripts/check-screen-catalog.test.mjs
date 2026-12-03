import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { navPaths, missingFromCatalog, duplicatePaths, readCatalogs, SIDEBARS } from './check-screen-catalog.mjs';

const catalog = 'tcId,screenKey,path,labelKey,area\nROU_RW_001,today.overview,/today,k,platform\n';
const wallet = 'tcId,screenKey,path,labelKey,area\nROU_WW_001,wallet.agent,/wallet/agent,k,wallet\n';

test('navPaths lists each sidebar path once', () => {
  assert.deepEqual(navPaths("{ path: '/a', x: 1 }, { path: '/b' }, { path: '/a' }"), ['/a', '/b']);
});

test('a sidebar screen without a test case is reported', () => {
  assert.deepEqual(missingFromCatalog("{ path: '/today' }, { path: '/new/screen' }", [catalog]), ['/new/screen']);
  assert.deepEqual(missingFromCatalog("{ path: '/today' }", [catalog]), []);
});

test('a remote portal sidebar is read under its mount prefix', () => {
  assert.deepEqual(missingFromCatalog("{ path: '/agent' }, { path: '/agent/load' }", [wallet], '/wallet'), ['/wallet/agent/load']);
});

test('a path claimed by two test cases is reported', () => {
  assert.deepEqual(duplicatePaths([catalog, catalog]), ['/today']);
  assert.deepEqual(duplicatePaths([catalog, wallet]), []);
});

test('no path of the real catalogs is claimed twice', () => {
  assert.deepEqual(duplicatePaths(Object.values(readCatalogs())), []);
});

for (const s of SIDEBARS) {
  test(`every real sidebar screen of the ${s.name} has a test case`, { skip: !existsSync(s.file) }, () => {
    const catalogs = readCatalogs();
    assert.deepEqual(missingFromCatalog(readFileSync(s.file, 'utf8'), s.catalogs.map((k) => catalogs[k]), s.prefix), []);
  });
}

test('detail pages with {id} are not sidebar screens and still count as paths for the duplicate check', () => {
  const withDetail = `${catalog}ROU_RW_002,a.detail,/today/{id},k,platform,member,GET /api/v1/x | $.a\n`;
  assert.deepEqual(missingFromCatalog("{ path: '/today' }", [withDetail]), []);
  assert.deepEqual(duplicatePaths([withDetail, withDetail.replace('ROU_RW_002', 'ROU_RW_003').replace('a.detail', 'b.detail')]), ['/today', '/today/{id}']);
});
