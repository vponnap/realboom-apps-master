import { describe, expect, it } from 'vitest';

import { OPS_SUPPORTED_LANGUAGES, OPS_TRANSLATION_LOADERS, OpsTranslationTree } from './ops-i18n.constants';

function keys(tree: OpsTranslationTree, prefix = ''): string[] {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === 'string' ? [`${prefix}${key}`] : keys(value, `${prefix}${key}.`),
  );
}

function placeholders(tree: OpsTranslationTree, prefix = ''): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    if (typeof value === 'string') {
      out[`${prefix}${key}`] = (value.match(/\{\{\s*\w+\s*\}\}/g) ?? []).map((p) => p.replace(/\s/g, '')).sort().join(',');
    } else {
      Object.assign(out, placeholders(value, `${prefix}${key}.`));
    }
  }
  return out;
}

describe('portal translation bundles', () => {
  it('has a loader for each supported language', () => {
    expect(Object.keys(OPS_TRANSLATION_LOADERS).sort()).toEqual([...OPS_SUPPORTED_LANGUAGES].sort());
  });

  it('every language carries the same key set and {{param}} names as English', async () => {
    const en = (await OPS_TRANSLATION_LOADERS.en()).default;
    const enKeys = keys(en).sort();
    const enParams = placeholders(en);
    expect(enKeys.length).toBeGreaterThan(0);
    for (const lang of OPS_SUPPORTED_LANGUAGES) {
      const bundle = (await OPS_TRANSLATION_LOADERS[lang]()).default;
      expect(keys(bundle).sort(), `${lang} key set`).toEqual(enKeys);
      const params = placeholders(bundle);
      const mismatched = enKeys.filter((key) => params[key] !== enParams[key]);
      expect(mismatched, `${lang} placeholders`).toEqual([]);
    }
  }, 60_000);
});
