import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import {
  BORDER_STYLE_OPTIONS,
  FONT_FAMILIES,
  FONT_SIZES,
  PAGE_ORIENTATIONS,
  PAGE_SIZES,
  TEMPLATE_FORM_ROUTE_PREFIX,
  TEMPLATE_LIST_ROUTE,
  TEMPLATE_TOAST_KEYS,
} from './report-template.constants';

type Tree = { [key: string]: string | Tree };

const LANGS = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'] as const;

function load(lang: string): Tree {
  return JSON.parse(readFileSync(resolve(process.cwd(), 'src/assets/i18n', lang + '.json'), 'utf8')) as Tree;
}

function lookup(tree: Tree, key: string): string | undefined {
  let node: string | Tree | undefined = tree;
  for (const part of key.split('.')) {
    if (typeof node !== 'object' || node === null) {
      return undefined;
    }
    node = node[part];
  }
  return typeof node === 'string' ? node : undefined;
}

describe('report template constants', () => {
  it('lists the backend codes unchanged', () => {
    expect(PAGE_ORIENTATIONS).toEqual(['PORTRAIT', 'LANDSCAPE']);
    expect(PAGE_SIZES).toHaveLength(17);
    expect(PAGE_SIZES[0]).toBe('LETTER');
    expect(FONT_FAMILIES).toHaveLength(14);
    expect(FONT_SIZES[0]).toBe(6);
    expect(FONT_SIZES[FONT_SIZES.length - 1]).toBe(30);
  });

  it('keeps the border style codes and maps each to a label key', () => {
    expect(BORDER_STYLE_OPTIONS.map((o) => o.key)).toEqual(['NONE', 'SOLID']);
    expect(BORDER_STYLE_OPTIONS.map((o) => o.labelKey)).toEqual([
      'reports.templates.borderStyles.none',
      'reports.templates.borderStyles.solid',
    ]);
  });

  it('builds the routes inside the Rider_Web mount prefix', () => {
    expect([...TEMPLATE_LIST_ROUTE]).toEqual(['/reports', 'csearch', 'REPORTS_TEMPLATE']);
    expect(TEMPLATE_FORM_ROUTE_PREFIX).toBe('reports/report-template/');
  });

  it.each(LANGS)('has every key the screens use in %s.json', (lang) => {
    const tree = load(lang);
    const keys = [
      ...Object.values(TEMPLATE_TOAST_KEYS),
      ...BORDER_STYLE_OPTIONS.map((o) => o.labelKey),
      'reports.templates.labels.uploadLogo',
      'reports.templates.view.version',
      'reports.templates.view.active',
      'reports.templates.view.inactive',
    ];
    for (const key of keys) {
      expect(lookup(tree, key), key + ' in ' + lang).toBeTruthy();
    }
  });

  it('keeps the {{version}} parameter in every language', () => {
    for (const lang of LANGS) {
      expect(lookup(load(lang), 'reports.templates.view.version')).toContain('{{version}}');
    }
  });
});
