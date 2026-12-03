import { describe, expect, it } from 'vitest';
import ar from '../../../assets/i18n/ar.json';
import en from '../../../assets/i18n/en.json';
import hi from '../../../assets/i18n/hi.json';
import kn from '../../../assets/i18n/kn.json';
import ml from '../../../assets/i18n/ml.json';
import ta from '../../../assets/i18n/ta.json';
import te from '../../../assets/i18n/te.json';
import { SHELL_I18N } from '../shell.constants';

type Tree = { [key: string]: string | Tree };
const LANGUAGES: Record<string, unknown> = { en, hi, ta, te, kn, ml, ar };

const sidebarOf = (language: unknown): Tree => (language as { customerApp: { shell: { sidebar: Tree } } }).customerApp.shell.sidebar;

/** Every dotted key of the tree with its text. */
function flatten(tree: Tree, prefix = ''): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    if (typeof value === 'string') out[prefix + key] = value;
    else Object.assign(out, flatten(value, `${prefix}${key}.`));
  }
  return out;
}

const params = (text: string) => (text.match(/{{\s*\w+\s*}}/g) ?? []).map((p) => p.replace(/\s/g, '')).sort();

describe('sidebar translations', () => {
  const english = flatten(sidebarOf(en));

  it('has the same keys in all 7 languages', () => {
    for (const [language, json] of Object.entries(LANGUAGES)) {
      expect(Object.keys(flatten(sidebarOf(json))).sort(), language).toEqual(Object.keys(english).sort());
    }
  });

  it('keeps the same {{params}} in every language and has no empty text', () => {
    for (const [language, json] of Object.entries(LANGUAGES)) {
      for (const [key, text] of Object.entries(flatten(sidebarOf(json)))) {
        expect(text.trim(), `${language} ${key}`).not.toBe('');
        expect(params(text), `${language} ${key}`).toEqual(params(english[key]));
      }
    }
  });

  it('translates the non-English texts instead of copying the English ones', () => {
    for (const [language, json] of Object.entries(LANGUAGES)) {
      if (language === 'en') continue;
      const own = flatten(sidebarOf(json));
      for (const key of ['search.placeholder', 'pinned.title', 'pinned.add', 'recent.title', 'openProfile']) {
        expect(own[key], `${language} ${key}`).not.toBe(english[key]);
      }
    }
  });

  it('has a text for every shell key the sidebar uses', () => {
    const used = Object.values(SHELL_I18N).filter((key) => key.startsWith('customerApp.shell.sidebar.'));
    for (const key of used) {
      expect(english[key.replace('customerApp.shell.sidebar.', '')], key).toBeTruthy();
    }
  });
});
