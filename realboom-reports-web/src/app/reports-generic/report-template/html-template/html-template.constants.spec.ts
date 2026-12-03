import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import {
  HTML_FIELD_LABEL_KEYS,
  HTML_ORIENTATION_KEYS,
  HTML_ORIENTATIONS,
  HTML_PAPER_SIZES,
  HTML_TEMPLATE_ERROR_FALLBACK_KEY,
  HTML_TEMPLATE_ERROR_KEYS,
  HTML_TEMPLATE_LIMIT_KEYS,
  HTML_TEMPLATE_STATUS_KEYS,
  HTML_TEMPLATE_TEXT_KEYS,
  HTML_VARIABLE_TYPE_KEYS,
  HTML_WARNING_CODE_KEYS,
  TEMPLATE_KIND_LABEL_KEYS,
} from './html-template.constants';

type Tree = { [key: string]: string | Tree };
const LANGS = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'] as const;

function load(lang: string): Tree {
  return JSON.parse(readFileSync(resolve(process.cwd(), 'src/assets/i18n', lang + '.json'), 'utf8')) as Tree;
}

function lookup(tree: Tree, key: string): string | undefined {
  let node: string | Tree | undefined = tree;
  for (const part of key.split('.')) {
    if (typeof node !== 'object' || node === null) return undefined;
    node = node[part];
  }
  return typeof node === 'string' ? node : undefined;
}

/** Keys the HTML template screens read straight from their templates. */
const TEMPLATE_KEYS = [
  'reports.templates.kind.label', 'reports.templates.kind.hint', 'reports.templates.kind.locked', 'reports.templates.kind.style',
  'reports.templates.kind.styleHint', 'reports.templates.kind.html', 'reports.templates.kind.htmlHint', 'reports.common.columns.templateKind',
  'reports.templates.html.editor.title', 'reports.templates.html.editor.hint', 'reports.templates.html.editor.timeZone',
  'reports.templates.html.editor.timeZoneDefault', 'reports.templates.html.editor.noGuide', 'reports.templates.html.editor.size',
  'reports.templates.html.editor.ariaLabel', 'reports.templates.html.editor.keyboardHint',
  'reports.templates.html.buttons.insertStarter', 'reports.templates.html.buttons.placeholders', 'reports.templates.html.buttons.insert',
  'reports.templates.html.buttons.copy', 'reports.templates.html.buttons.preview', 'reports.templates.html.buttons.cancelPreview',
  'reports.templates.html.buttons.openNewTab', 'reports.templates.html.buttons.download',
  'reports.templates.html.placeholders.hint', 'reports.templates.html.placeholders.empty', 'reports.templates.html.placeholders.anywhere',
  'reports.templates.html.placeholders.inside', 'reports.templates.html.placeholders.insertAria', 'reports.templates.html.placeholders.copyAria',
  'reports.templates.html.preview.title', 'reports.templates.html.preview.hint', 'reports.templates.html.preview.noPrivilege',
  'reports.templates.html.preview.auto', 'reports.templates.html.preview.pending', 'reports.templates.html.preview.loading',
  'reports.templates.html.preview.meta', 'reports.templates.html.preview.frameTitle', 'reports.templates.html.preview.empty',
  'reports.templates.html.warnings.title', 'reports.templates.html.warnings.unknownPlaceholders', 'reports.templates.html.warnings.listSeparator',
  'reports.templates.html.warnings.none', 'reports.templates.html.warnings.removedTag', 'reports.templates.html.warnings.hintTag',
  'reports.templates.html.view.size', 'reports.templates.html.view.hash',
];

const ALL_KEYS = [
  ...TEMPLATE_KEYS,
  ...Object.values(HTML_TEMPLATE_ERROR_KEYS),
  ...Object.values(HTML_TEMPLATE_LIMIT_KEYS),
  ...Object.values(HTML_TEMPLATE_STATUS_KEYS),
  HTML_TEMPLATE_ERROR_FALLBACK_KEY,
  ...Object.values(HTML_WARNING_CODE_KEYS),
  ...Object.values(HTML_FIELD_LABEL_KEYS),
  ...Object.values(HTML_VARIABLE_TYPE_KEYS),
  ...Object.values(HTML_ORIENTATION_KEYS),
  ...Object.values(TEMPLATE_KIND_LABEL_KEYS),
  ...Object.values(HTML_TEMPLATE_TEXT_KEYS),
];

describe('html template constants', () => {
  it('keeps the backend codes the renderer accepts', () => {
    expect(HTML_PAPER_SIZES).toEqual(['A3', 'A4', 'A5', 'LETTER', 'LEGAL']);
    expect(HTML_ORIENTATIONS).toEqual(['PORTRAIT', 'LANDSCAPE']);
  });

  it('maps every warning code of the API (removals and hints)', () => {
    expect(Object.keys(HTML_WARNING_CODE_KEYS).sort()).toEqual([
      'HTML_PARSE_ISSUE', 'REMOVED_ATTRIBUTE', 'REMOVED_CSS_EXPRESSION', 'REMOVED_CSS_IMPORT', 'REMOVED_CSS_URL', 'REMOVED_DATA_URI',
      'REMOVED_ELEMENT', 'REMOVED_FONT_FACE', 'REMOVED_OBFUSCATED_CSS', 'REMOVED_URL', 'UNESCAPED_PLACEHOLDER', 'UNKNOWN_FIELD',
      'UNKNOWN_PLACEHOLDER', 'UNWRAPPED_ELEMENT',
    ]);
  });

  it('maps every HTML-template error code and limit kind', () => {
    for (const code of ['HTML_TEMPLATE_INVALID', 'HTML_TEMPLATE_LIMIT', 'HTML_TEMPLATE_RENDER_BUSY', 'HTML_TEMPLATE_RENDER_FAILED', 'TEMPLATE_KIND_MISMATCH', 'CONFLICT']) {
      expect(HTML_TEMPLATE_ERROR_KEYS[code], code).toBeTruthy();
    }
    expect(Object.keys(HTML_TEMPLATE_LIMIT_KEYS).sort()).toEqual(['PAGES', 'RENDER_TIME', 'ROWS']);
  });

  it.each(LANGS)('has every key of the HTML template screens in %s.json', (lang) => {
    const tree = load(lang);
    for (const key of ALL_KEYS) {
      expect(lookup(tree, key), key + ' in ' + lang).toBeTruthy();
    }
  });

  it.each(LANGS)('keeps the {{params}} of the English text in %s.json', (lang) => {
    const en = load('en');
    const other = load(lang);
    const params = (text: string | undefined) => [...(text ?? '').matchAll(/\{\{\s*(\w+)\s*\}\}/g)].map((m) => m[1]).sort().join();
    for (const key of ALL_KEYS) {
      expect(params(lookup(other, key)), key + ' in ' + lang).toBe(params(lookup(en, key)));
    }
  });

  it('limit messages carry the allowed value and the counter both sizes', () => {
    const en = load('en');
    for (const key of Object.values(HTML_TEMPLATE_LIMIT_KEYS)) {
      expect(lookup(en, key)).toContain('{{allowed}}');
    }
    expect(lookup(en, 'reports.templates.html.editor.size')).toContain('{{max}}');
    expect(lookup(en, HTML_TEMPLATE_TEXT_KEYS.fixMany)).toContain('{{count}}');
  });
});
