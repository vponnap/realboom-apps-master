import { describe, expect, it } from 'vitest';
import { foldText, highlightSegments, matchesTokens, searchTokens } from './sidebar-filter.helpers';

describe('sidebar filter helpers', () => {
  it('folds case and Latin accents without changing the length', () => {
    expect(foldText('Café Résumé')).toBe('cafe resume');
    expect(foldText('Café').length).toBe('Café'.length);
  });

  it('keeps the vowel signs of Indic scripts so Hindi and Tamil words still match', () => {
    expect(foldText('उपयोगकर्ता')).toBe('उपयोगकर्ता');
    expect(matchesTokens('उपयोगकर्ता', 'पहुँच प्रबंधन', searchTokens('उपयोग'))).toBe(true);
    expect(matchesTokens('பயனர்கள்', 'அணுகல்', searchTokens('பயனர்'))).toBe(true);
  });

  it('splits a search into folded words and ignores blanks', () => {
    expect(searchTokens('  Profile   VIEWERS ')).toEqual(['profile', 'viewers']);
    expect(searchTokens('   ')).toEqual([]);
  });

  it('matches when every word is in the label or the section, in any order', () => {
    const tokens = searchTokens('viewers more');
    expect(matchesTokens('Profile viewers', 'More', tokens)).toBe(true);
    expect(matchesTokens('Profile viewers', 'Menu', tokens)).toBe(false);
  });

  it('matches everything when there is nothing typed', () => {
    expect(matchesTokens('Anything', 'Any section', [])).toBe(true);
  });

  it('highlights each matched part of a label', () => {
    expect(highlightSegments('Profile viewers', searchTokens('view'))).toEqual([
      { text: 'Profile ', match: false },
      { text: 'view', match: true },
      { text: 'ers', match: false },
    ]);
  });

  it('merges overlapping and repeated matches and finds accented text', () => {
    expect(highlightSegments('Banana', searchTokens('an ana'))).toEqual([
      { text: 'B', match: false },
      { text: 'anana', match: true },
    ]);
    expect(highlightSegments('Café menu', searchTokens('cafe'))).toEqual([
      { text: 'Café', match: true },
      { text: ' menu', match: false },
    ]);
  });

  it('returns the whole label unmarked when nothing is typed or nothing matches, and nothing for empty text', () => {
    expect(highlightSegments('Users', [])).toEqual([{ text: 'Users', match: false }]);
    expect(highlightSegments('Users', searchTokens('zzz'))).toEqual([{ text: 'Users', match: false }]);
    expect(highlightSegments('', searchTokens('a'))).toEqual([]);
  });

  it('keeps one folded character for each character even when it decomposes into several letters (Hangul, musical symbols)', () => {
    expect(foldText('한국')).toBe('한국');
    expect(foldText('한국').length).toBe('한국'.length);
    expect(foldText('\u{1D15E}')).toBe('\u{1D15E}');
    expect(highlightSegments('한국어', searchTokens('한'))).toEqual([
      { text: '한', match: true },
      { text: '국어', match: false },
    ]);
  });

  it('matches Arabic and Malayalam words, which the customer menu also ships in', () => {
    expect(matchesTokens('المفضلة', 'القائمة', searchTokens('مفضل'))).toBe(true);
    expect(matchesTokens('പ്രിയപ്പെട്ടവ', 'മെനു', searchTokens('പ്രിയ'))).toBe(true);
    expect(matchesTokens('المفضلة', 'القائمة', searchTokens('home'))).toBe(false);
  });
});
