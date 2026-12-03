import { describe, expect, it } from 'vitest';
import { toItem } from '../connections/connections.service';
import { addToList, joinList, parseList, toPreferenceForm, toPreferenceInput, toggleCode } from './settings.helpers';

describe('settings.helpers', () => {
  it('parses a typed list without blanks or repeats', () => {
    expect(parseList(' Pune, Chennai ,, Pune ,')).toEqual(['Pune', 'Chennai']);
    expect(parseList('')).toEqual([]);
    expect(joinList(['a', 'b'])).toBe('a, b');
    expect(joinList(null)).toBe('');
  });

  it('sends only the preferences that were set', () => {
    const form = { ...toPreferenceForm(null), minAge: 25, locations: 'Pune, Mumbai', diets: ['VEGAN'] };
    expect(toPreferenceInput(form)).toEqual({ minAge: 25, preferredLocations: ['Pune', 'Mumbai'], preferredDiets: ['VEGAN'] });
  });

  it('round-trips stored preferences through the form', () => {
    const stored = { minAge: 24, maxAge: 30, preferredCommunities: ['X'], preferredDiets: ['VEGETARIAN' as const], minAnnualIncome: { code: 'INR', value: 0 } };
    expect(toPreferenceInput(toPreferenceForm(stored))).toEqual(stored);
  });

  it('adds and removes a code from a chosen set', () => {
    expect(toggleCode(['A'], 'B', true)).toEqual(['A', 'B']);
    expect(toggleCode(['A', 'B'], 'A', false)).toEqual(['B']);
    expect(toggleCode(['A'], 'A', true)).toEqual(['A']);
  });
});

describe('addToList', () => {
  it('adds a value to the typed list', () => {
    expect(addToList('Iyer', 'Nair')).toBe('Iyer, Nair');
    expect(addToList('', 'Nair')).toBe('Nair');
  });

  it('does not add a value twice, whatever its letter case', () => {
    expect(addToList('Iyer, Nair', 'nair')).toBe('Iyer, Nair');
  });

  it('ignores a blank value and tidies the list', () => {
    expect(addToList('Iyer ,, Nair', '  ')).toBe('Iyer, Nair');
  });
});

describe('connections list rows', () => {
  it('maps each list to the common shape', () => {
    expect(toItem('favorites', { profileId: 'p', fullName: 'A', favoritedAt: 't', primaryPhotoId: 'ph' })).toEqual({ profileId: 'p', fullName: 'A', photoId: 'ph', when: 't', rewardCredits: null });
    expect(toItem('blocked', { profileId: 'p', fullName: 'A', blockedAt: 'b' }).photoId).toBeNull();
    expect(toItem('referrals', { referredUserId: 'u', referredProfileId: 'p', referredProfileFullName: 'A', createdAt: 'c', rewardCredits: 5 })).toMatchObject({ profileId: 'p', fullName: 'A', rewardCredits: 5 });
    expect(toItem('viewers', { profileId: 'p', fullName: 'A', viewedAt: 'v' }).when).toBe('v');
  });
});
