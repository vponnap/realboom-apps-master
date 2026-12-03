import { rouSearchableFilter, rouSearchableMatch, rouSearchableSegments, rouSearchableStep } from './rou-searchable-select.helpers';

describe('rou-searchable-select helpers', () => {
  const options = ['Telugu', 'Tamil', 'Hindi', 'Kannada'];

  it('lists every option for an empty or blank term and returns a copy', () => {
    const all = rouSearchableFilter(options, '  ');
    expect(all).toEqual(options);
    expect(all).not.toBe(options);
  });

  it('filters by a case-insensitive contains', () => {
    expect(rouSearchableFilter(options, 'TA')).toEqual(['Tamil']);
    expect(rouSearchableFilter(options, 'an')).toEqual(['Kannada']);
    expect(rouSearchableFilter(options, 'zzz')).toEqual([]);
  });

  it('matches a value to a listed option ignoring case and spaces', () => {
    expect(rouSearchableMatch(options, ' telugu ')).toBe('Telugu');
    expect(rouSearchableMatch(options, 'Tulu')).toBeUndefined();
    expect(rouSearchableMatch(options, '')).toBeUndefined();
    expect(rouSearchableMatch(options, null)).toBeUndefined();
  });

  it('steps without wrapping and starts at the first or last row', () => {
    expect(rouSearchableStep(-1, 1, 3)).toBe(0);
    expect(rouSearchableStep(-1, -1, 3)).toBe(2);
    expect(rouSearchableStep(0, 1, 3)).toBe(1);
    expect(rouSearchableStep(2, 1, 3)).toBe(2);
    expect(rouSearchableStep(0, -1, 3)).toBe(0);
    expect(rouSearchableStep(0, 1, 0)).toBe(-1);
  });

  it('splits an option around the first match so it can be highlighted', () => {
    expect(rouSearchableSegments('Karnataka', 'nat')).toEqual([
      { text: 'Kar', match: false },
      { text: 'nat', match: true },
      { text: 'aka', match: false },
    ]);
    expect(rouSearchableSegments('Goa', 'GO')).toEqual([{ text: 'Go', match: true }, { text: 'a', match: false }]);
    expect(rouSearchableSegments('Goa', 'oa')).toEqual([{ text: 'G', match: false }, { text: 'oa', match: true }]);
    expect(rouSearchableSegments('Goa', '')).toEqual([{ text: 'Goa', match: false }]);
    expect(rouSearchableSegments('Goa', 'zz')).toEqual([{ text: 'Goa', match: false }]);
  });
});
