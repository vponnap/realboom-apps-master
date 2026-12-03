import { DiffEntry } from './change-requests.models';
import { diffValueText, hasText, isTerminal, jsonLines, lineHighlight, parseConfigSubject } from './change-requests.util';

describe('change-requests util extras', () => {
  it('parses config subjects: wrong type, malformed id and city', () => {
    expect(parseConfigSubject('OTHER', 'a|b')).toBeNull();
    expect(parseConfigSubject('CONFIG_SETTING', 'solo')).toBeNull();
    expect(parseConfigSubject('CONFIG_SETTING', '|GLOBAL')).toBeNull();
    expect(parseConfigSubject('CONFIG_SETTING', 'k|CITY|HYD')).toEqual({ key: 'k', scope: 'CITY', cityCode: 'HYD' });
  });

  it('hasText rejects blank, null and undefined', () => {
    expect(hasText('  ')).toBe(false);
    expect(hasText(null)).toBe(false);
    expect(hasText(undefined)).toBe(false);
    expect(hasText(' a ')).toBe(true);
  });

  it('prints empty and nested structures with quoted keys', () => {
    expect(jsonLines([]).map((l) => l.text)).toEqual(['[]']);
    expect(jsonLines({}).map((l) => l.text)).toEqual(['{}']);
    expect(jsonLines(undefined).map((l) => l.text)).toEqual(['null']);
    const lines = jsonLines({ 'a b': [1, { c: 'x' }], 'q"z': {} });
    expect(lines.map((l) => l.path)).toContain('["a b"][1].c');
    expect(lines.map((l) => l.path)).toContain('["q\\"z"]');
  });

  it('highlights by side and change type', () => {
    const e = (path: string, change: DiffEntry['change']): DiffEntry => ({ path, change, before: 1, after: 2 });
    expect(lineHighlight('a.b', [e('a', 'CHANGED')], 'after')).toBe('changed');
    expect(lineHighlight('a[0]', [e('a', 'REMOVED')], 'before')).toBe('removed');
    expect(lineHighlight('a', [e('a', 'REMOVED')], 'after')).toBe('');
    expect(lineHighlight('a', [e('a', 'ADDED')], 'after')).toBe('added');
    expect(lineHighlight('a', [e('a', 'ADDED')], 'before')).toBe('');
    expect(lineHighlight('x', [e('a', 'CHANGED')], 'after')).toBe('');
    expect(lineHighlight('x', [e('$', 'ADDED')], 'after')).toBe('added');
  });

  it('diffValueText and isTerminal', () => {
    expect(diffValueText(undefined)).toBe('');
    expect(diffValueText(() => 1)).toBe('');
    expect(diffValueText('a')).toBe('"a"');
    expect(isTerminal('APPLIED')).toBe(true);
    expect(isTerminal('REJECTED')).toBe(true);
    expect(isTerminal('WITHDRAWN')).toBe(true);
    expect(isTerminal('STALE')).toBe(true);
    expect(isTerminal('PENDING')).toBe(false);
  });
});
