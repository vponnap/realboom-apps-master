import { FormControl, FormGroup } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import { counterpartOf } from '../interests/interests.constants';
import { Interest } from '../interests/interests.models';
import { EMPTY_FILTERS } from './members.constants';
import { ageOrderValidator, hasFilters, placeOf, summaryOfMatch, summaryOfSearch, toSearchParams } from './members.helpers';

describe('members.helpers', () => {
  it('joins the place from whatever is known', () => {
    expect(placeOf('Pune', 'Maharashtra')).toBe('Pune, Maharashtra');
    expect(placeOf('Pune', null)).toBe('Pune');
    expect(placeOf(' ', undefined)).toBe('');
  });

  it('turns search and suggestion rows into the same card', () => {
    const search = summaryOfSearch({ profileId: 'p1', fullName: 'Asha', gender: 'FEMALE', age: 28, city: 'Pune', state: 'MH', community: 'X', primaryPhotoId: 'ph1' });
    const match = summaryOfMatch({ profileId: 'p1', fullName: 'Asha', gender: 'FEMALE', age: 28, city: 'Pune', state: 'MH', community: 'X', score: 90, primaryPhotoId: 'ph1' });
    const { matchPercent, ...withoutScore } = match;
    expect(search).toEqual(withoutScore);
    expect(matchPercent).toBe(90);
    expect(search).toEqual({ profileId: 'p1', fullName: 'Asha', age: 28, place: 'Pune, MH', community: 'X', photoId: 'ph1' });
  });

  it('rounds a suggestion\'s score to a whole percent kept between 0 and 100, and drops a score that is not a number', () => {
    const base = { profileId: 'p1', fullName: 'Asha', gender: 'FEMALE' as const, age: 28, primaryPhotoId: null };
    expect(summaryOfMatch({ ...base, score: 87.64 }).matchPercent).toBe(88);
    expect(summaryOfMatch({ ...base, score: 140 }).matchPercent).toBe(100);
    expect(summaryOfMatch({ ...base, score: -5 }).matchPercent).toBe(0);
    expect(summaryOfMatch({ ...base, score: Number.NaN }).matchPercent).toBeNull();
  });

  it('sends only the filters that were filled in, trimmed, plus the page', () => {
    const params = toSearchParams({ ...EMPTY_FILTERS, name: ' Asha ', minAge: 25, city: 'Pune', diet: '' }, 2, 12);
    expect(params).toMatchObject({ name: 'Asha', minAge: 25, city: 'Pune', page: 2, size: 12 });
    expect(params['diet']).toBeUndefined();
    expect(params['maxAge']).toBeUndefined();
  });

  it('knows when the form is empty', () => {
    expect(hasFilters(EMPTY_FILTERS)).toBe(false);
    expect(hasFilters({ ...EMPTY_FILTERS, city: 'Pune' })).toBe(true);
    expect(hasFilters({ ...EMPTY_FILTERS, minAge: 30 })).toBe(true);
  });

  it('shows the sender on the received tab and the receiver on the sent tab', () => {
    const interest = {
      id: 'i1', senderProfileId: 's', senderFullName: 'Sender', senderPrimaryPhotoId: 'sp',
      receiverProfileId: 'r', receiverFullName: 'Receiver', receiverPrimaryPhotoId: null, status: 'PENDING',
      createdAt: '', updatedAt: '', messagingAllowed: false,
    } as Interest;
    expect(counterpartOf(interest, 'received')).toEqual({ profileId: 's', fullName: 'Sender', photoId: 'sp' });
    expect(counterpartOf(interest, 'sent')).toEqual({ profileId: 'r', fullName: 'Receiver', photoId: null });
  });
});

describe('ageOrderValidator', () => {
  const group = (minAge: number | null, maxAge: number | null) => new FormGroup({ minAge: new FormControl(minAge), maxAge: new FormControl(maxAge) });

  it('rejects a minimum above the maximum', () => {
    expect(ageOrderValidator(group(40, 30))).toEqual({ ageOrder: true });
  });

  it('accepts an equal, ordered or open-ended range', () => {
    expect(ageOrderValidator(group(30, 30))).toBeNull();
    expect(ageOrderValidator(group(25, 35))).toBeNull();
    expect(ageOrderValidator(group(25, null))).toBeNull();
    expect(ageOrderValidator(group(null, 35))).toBeNull();
    expect(ageOrderValidator(group(null, null))).toBeNull();
  });
});
