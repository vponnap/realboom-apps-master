/// <reference types="node" />
import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import {
  RC_CRON_SCHEDULES,
  RC_FREQUENCY_OPTIONS,
  RC_I18N,
  RC_OPERATORS_BY_FIELD_TYPE,
  RC_PREVIEW_KEYS,
  RC_REPORT_FORMATS,
  RC_REPORT_TYPES,
  RC_STORAGE_OPTIONS,
  RC_TOAST_KEYS,
  RC_FIELD_TYPE_OPTIONS,
  RC_LAST_STEP,
} from './reports-configuration-new.constants';

const LANGS = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'];

const loaded = new Map<string, Record<string, unknown>>();

function loadLanguage(lang: string): Record<string, unknown> {
  const cached = loaded.get(lang);
  if (cached) return cached;
  const tree = JSON.parse(readFileSync(join(process.cwd(), 'src', 'assets', 'i18n', `${lang}.json`), 'utf8')) as Record<string, unknown>;
  loaded.set(lang, tree);
  return tree;
}

function lookup(tree: Record<string, unknown>, key: string): unknown {
  return key.split('.').reduce<unknown>((node, part) => (node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined), tree);
}

/** Every translation key of this area the constants hand to the templates. */
function constantKeys(): string[] {
  const keys: string[] = [...Object.values(RC_TOAST_KEYS), ...Object.values(RC_PREVIEW_KEYS)];
  for (const card of [...RC_STORAGE_OPTIONS, ...RC_CRON_SCHEDULES, ...RC_REPORT_FORMATS, ...RC_REPORT_TYPES]) {
    keys.push(card.subtitleKey);
    if (card.titleKey) keys.push(card.titleKey);
  }
  keys.push(...RC_FREQUENCY_OPTIONS.map((o) => o.labelKey));
  for (const list of Object.values(RC_OPERATORS_BY_FIELD_TYPE)) {
    keys.push(...list.map((o) => o.labelKey));
  }
  return [...new Set(keys)];
}

/** Keys written literally in the area's templates and component code. */
function keysUsedInSources(): string[] {
  const base = join(process.cwd(), 'src', 'app', 'reports-generic');
  const folders = ['reports-configuration-new', 'report-configuration-view', 'select-product'];
  const found = new Set<string>();
  for (const folder of folders) {
    for (const name of readdirSync(join(base, folder))) {
      if (!/\.(html|ts)$/.test(name) || name.endsWith('.spec.ts')) continue;
      const text = readFileSync(join(base, folder, name), 'utf8');
      for (const m of text.matchAll(/'(reports\.reportConfig\.[A-Za-z0-9_.]+)'/g)) {
        found.add(m[1]);
      }
    }
  }
  return [...found];
}

describe('report configuration translation keys', () => {
  it('every key handed out by the constants exists in all 7 languages', () => {
    const missing: string[] = [];
    for (const lang of LANGS) {
      const tree = loadLanguage(lang);
      for (const key of constantKeys()) {
        if (typeof lookup(tree, key) !== 'string') missing.push(`${lang}: ${key}`);
      }
    }
    expect(missing).toEqual([]);
  });

  it('every key written in the templates and components exists in all 7 languages', () => {
    const used = keysUsedInSources();
    expect(used.length).toBeGreaterThan(100);
    const missing: string[] = [];
    for (const lang of LANGS) {
      const tree = loadLanguage(lang);
      for (const key of used) {
        if (typeof lookup(tree, key) !== 'string') missing.push(`${lang}: ${key}`);
      }
    }
    expect(missing).toEqual([]);
  });

  it('keeps the same {{params}} in every language', () => {
    const params = (text: string) => [...text.matchAll(/\{\{\s*(\w+)\s*\}\}/g)].map((m) => m[1]).sort();
    const english = loadLanguage('en');
    const mismatched: string[] = [];
    for (const key of [...constantKeys(), ...keysUsedInSources()]) {
      const reference = lookup(english, key);
      if (typeof reference !== 'string') continue;
      for (const lang of LANGS.slice(1)) {
        const other = lookup(loadLanguage(lang), key);
        if (typeof other !== 'string' || params(other).join() !== params(reference).join()) mismatched.push(`${lang}: ${key}`);
      }
    }
    expect(mismatched).toEqual([]);
  });

  it('only uses keys below the area namespace', () => {
    for (const key of constantKeys()) {
      expect(key.startsWith(`${RC_I18N}.`)).toBe(true);
    }
  });
});

describe('report configuration option tables', () => {
  it('keeps backend codes untranslated: format, storage and schedule titles are the codes', () => {
    expect(RC_REPORT_FORMATS.map((f) => f.key)).toEqual(['XLSX', 'CSV', 'PDF']);
    expect(RC_REPORT_FORMATS.every((f) => f.title === f.key)).toBe(true);
    expect(RC_STORAGE_OPTIONS.map((o) => o.key)).toEqual(['SFTP', 'MOUNT', 'CLOUD']);
    expect(RC_STORAGE_OPTIONS.every((o) => o.title === o.key)).toBe(true);
    expect(RC_CRON_SCHEDULES.map((o) => o.key)).toEqual(['SCHEDULE_BUILDER', 'MANUAL']);
    expect(RC_REPORT_TYPES.map((o) => o.key)).toEqual(['GENERAL', 'SUMMARY', 'DETAILED_SUMMARY']);
  });

  it('offers daily, weekly and monthly (not the hourly codes)', () => {
    expect(RC_FREQUENCY_OPTIONS.map((o) => o.value)).toEqual(['DAILY', 'WEEKLY', 'MONTHLY']);
  });

  it('has operators for every filter field type, each with a backend code and a label key', () => {
    for (const type of RC_FIELD_TYPE_OPTIONS) {
      const operators = RC_OPERATORS_BY_FIELD_TYPE[type];
      expect(operators?.length, type).toBeGreaterThan(0);
      for (const op of operators) {
        expect(op.value).toMatch(/^[A-Z_]+$/);
        expect(op.labelKey.startsWith(`${RC_I18N}.operators.`)).toBe(true);
      }
    }
    expect(RC_OPERATORS_BY_FIELD_TYPE['DATERANGE'].map((o) => o.value)).toEqual(['BETWEEN']);
    expect(RC_OPERATORS_BY_FIELD_TYPE['BOOLEAN'].map((o) => o.value)).toEqual(['EQ', 'IS_NULL', 'IS_NOT_NULL']);
  });

  it('has five wizard steps (0..4)', () => {
    expect(RC_LAST_STEP).toBe(4);
  });
});
