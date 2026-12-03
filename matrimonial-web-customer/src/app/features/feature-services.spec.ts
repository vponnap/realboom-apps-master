import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../core/services/api.service';
import { CreditsService, unwrap } from './credits/credits.service';
import { ConnectionsService, toItem } from './connections/connections.service';
import { InterestsService } from './interests/interests.service';
import { MembersService } from './members/members.service';
import { MessagesService } from './messages/messages.service';
import { ProfileService } from './profile/profile.service';
import { SettingsService } from './settings/settings.service';
import { StoriesService } from './stories/stories.service';
import { StoreService } from './store/store.service';
import { Interest } from './interests/interests.models';
import { SearchFilters } from './members/members.models';
import { Plan } from './store/store.models';

const api = {
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  patch: vi.fn(),
  delete: vi.fn(),
  getBlob: vi.fn(),
};

function last<T>(source: { subscribe: (fn: (v: T) => void) => unknown }): T {
  let value!: T;
  source.subscribe((v) => (value = v));
  return value;
}

beforeEach(() => {
  for (const fn of Object.values(api)) fn.mockReset();
  for (const fn of [api.get, api.post, api.put, api.patch, api.delete, api.getBlob]) fn.mockReturnValue(of({}));
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: api }] });
});

describe('CreditsService', () => {
  it('reads the summary and history from the wallet, unwrapping the envelope', () => {
    api.get.mockReturnValueOnce(of({ success: true, responseObject: { balance: 5 } }));
    const service = TestBed.inject(CreditsService);
    expect(last(service.summary())).toEqual({ balance: 5 });
    expect(api.get).toHaveBeenCalledWith('/me', undefined, 'wallet');

    api.get.mockReturnValueOnce(of({ success: true, responseObject: { content: [] } }));
    service.entries(3).subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/me/transactions', { page: 3, size: 20 }, 'wallet');
  });

  it('turns a refusal or an empty answer into an error', () => {
    expect(() => unwrap({ success: false, message: 'No' })).toThrow('No');
    expect(() => unwrap({ success: true })).toThrow('Wallet request failed');
    expect(() => unwrap({ success: true, responseObject: null as never })).toThrow('Wallet request failed');
    expect(unwrap({ responseObject: 7 })).toBe(7);
  });
});

describe('ConnectionsService', () => {
  it('maps each list\'s own row into the shared item', () => {
    expect(toItem('favorites', { profileId: 'p', fullName: 'A', primaryPhotoId: 'ph', favoritedAt: 't' })).toEqual({
      profileId: 'p', fullName: 'A', photoId: 'ph', when: 't', rewardCredits: null,
    });
    expect(toItem('viewers', { profileId: 'p', fullName: 'A', viewedAt: 'v' })).toMatchObject({ photoId: null, when: 'v' });
    expect(toItem('blocked', { profileId: 'p', fullName: 'A', blockedAt: 'b' })).toMatchObject({ photoId: null, when: 'b' });
    expect(toItem('referrals', { referredProfileId: 'r', referredProfileFullName: 'R', createdAt: 'c', rewardCredits: 50 })).toEqual({
      profileId: 'r', fullName: 'R', photoId: null, when: 'c', rewardCredits: 50,
    });
    expect(toItem('referrals', { referredProfileId: 'r', referredProfileFullName: 'R', createdAt: 'c' }).rewardCredits).toBeNull();
  });

  it('lists a kind from its path and maps the rows', () => {
    api.get.mockReturnValueOnce(of({ content: [{ profileId: 'p', fullName: 'A', blockedAt: 'b' }], totalElements: 1 }));
    const page = last(TestBed.inject(ConnectionsService).list('blocked', 2));
    expect(api.get).toHaveBeenCalledWith('/profiles/blocked', { page: 2, size: 20 });
    expect(page.totalElements).toBe(1);
    expect(page.content[0].profileId).toBe('p');
  });

  it('tells whether a profile is a favourite from the first 200', () => {
    api.get.mockReturnValue(of({ content: [{ profileId: 'x', fullName: 'X', favoritedAt: 't' }] }));
    const service = TestBed.inject(ConnectionsService);
    expect(last(service.isFavorite('x'))).toBe(true);
    expect(last(service.isFavorite('y'))).toBe(false);
    expect(api.get).toHaveBeenCalledWith('/profiles/favorites', { page: 0, size: 200 });
  });

  it('favourites and blocks with the right verbs and an encoded id', () => {
    const service = TestBed.inject(ConnectionsService);
    service.favorite('a/b').subscribe();
    service.unfavorite('a b').subscribe();
    service.block('p1').subscribe();
    service.unblock('p1').subscribe();
    expect(api.post).toHaveBeenCalledWith('/profiles/a%2Fb/favorite');
    expect(api.delete).toHaveBeenCalledWith('/profiles/a%20b/favorite');
    expect(api.post).toHaveBeenCalledWith('/profiles/p1/block');
    expect(api.delete).toHaveBeenCalledWith('/profiles/p1/block');
  });
});

describe('InterestsService', () => {
  it('calls the interest endpoints', () => {
    const s = TestBed.inject(InterestsService);
    s.list('sent', 'PENDING', 1, 12).subscribe();
    expect(api.get).toHaveBeenCalledWith('/interests/sent', { status: 'PENDING', page: 1, size: 12 });
    s.send('p').subscribe();
    expect(api.post).toHaveBeenCalledWith('/interests', { receiverProfileId: 'p' });
    s.accept('i/1').subscribe();
    expect(api.post).toHaveBeenCalledWith('/interests/i%2F1/accept');
    s.decline('i1').subscribe();
    expect(api.post).toHaveBeenCalledWith('/interests/i1/decline');
    s.withdraw('i1').subscribe();
    expect(api.delete).toHaveBeenCalledWith('/interests/i1');
  });

  it('answers null when there is no interest with a profile (204)', () => {
    const s = TestBed.inject(InterestsService);
    api.get.mockReturnValueOnce(of(null));
    expect(last(s.with('p'))).toBeNull();
    api.get.mockReturnValueOnce(of({ id: 'i' }));
    expect(last(s.with('p'))).toEqual({ id: 'i' });
    expect(api.get).toHaveBeenCalledWith('/interests/with/p');
  });
});

describe('MembersService', () => {
  it('suggests, dismisses, reports and loads a member', () => {
    const s = TestBed.inject(MembersService);
    s.suggestions().subscribe();
    expect(api.get).toHaveBeenCalledWith('/profiles/matches');
    s.dismiss('a b').subscribe();
    expect(api.post).toHaveBeenCalledWith('/profiles/matches/a%20b/dismiss');
    s.report('p', 'FAKE_PROFILE' as never, 'notes').subscribe();
    expect(api.post).toHaveBeenCalledWith('/reports', { reportedProfileId: 'p', reason: 'FAKE_PROFILE', notes: 'notes' });
    s.report('p', 'FAKE_PROFILE' as never, '').subscribe();
    expect(api.post).toHaveBeenLastCalledWith('/reports', { reportedProfileId: 'p', reason: 'FAKE_PROFILE', notes: undefined });
    s.member('p/1').subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/profiles/p%2F1');
  });

  it('searches with only the filled-in filters', () => {
    const filters = { name: ' Asha ', minAge: 20, maxAge: null, city: '', state: '', country: '', community: '', religion: '', education: '', profession: '', diet: '', familyType: '' } as SearchFilters;
    TestBed.inject(MembersService).search(filters, 1, 10).subscribe();
    expect(api.get).toHaveBeenCalledWith('/profiles/search', expect.objectContaining({ name: 'Asha', minAge: 20, maxAge: undefined, page: 1, size: 10 }));
  });
});

describe('MessagesService', () => {
  it('calls the messaging endpoints', () => {
    const s = TestBed.inject(MessagesService);
    s.conversations().subscribe();
    expect(api.get).toHaveBeenCalledWith('/conversations', expect.objectContaining({ page: 0 }));
    s.messages('c/1', 2).subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/conversations/c%2F1/messages', expect.objectContaining({ page: 2 }));
    s.send({ conversationId: 'c', content: 'hi' } as never).subscribe();
    expect(api.post).toHaveBeenCalledWith('/messages', { conversationId: 'c', content: 'hi' });
    s.attachment('f 1').subscribe();
    expect(api.getBlob).toHaveBeenCalledWith('/messages/attachments/f%201');
    s.markRead('c1').subscribe();
    expect(api.post).toHaveBeenLastCalledWith('/conversations/c1/read');
    s.remove('m1').subscribe();
    expect(api.delete).toHaveBeenCalledWith('/messages/m1');
  });

  it('uploads an attachment as multipart form data', () => {
    TestBed.inject(MessagesService).uploadAttachment(new File(['x'], 'a.png')).subscribe();
    const [path, form] = api.post.mock.calls[0];
    expect(path).toBe('/messages/attachments');
    expect((form as FormData).get('file')).toBeInstanceOf(File);
    expect(((form as FormData).get('file') as File).name).toBe('a.png');
  });
});

describe('ProfileService', () => {
  it('reads the member\'s profile, treating 404 as no profile yet', () => {
    const s = TestBed.inject(ProfileService);
    api.get.mockReturnValueOnce(of({ id: 'p' }));
    expect(last(s.mine())).toEqual({ id: 'p' });
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 404 })));
    expect(last(s.mine())).toBeNull();
  });

  it('rethrows any other error', () => {
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    let status = 0;
    TestBed.inject(ProfileService).mine().subscribe({ error: (e) => (status = e.status) });
    expect(status).toBe(500);
    api.get.mockReturnValueOnce(throwError(() => new Error('plain')));
    let message = '';
    TestBed.inject(ProfileService).mine().subscribe({ error: (e) => (message = e.message) });
    expect(message).toBe('plain');
  });

  it('creates, updates and manages photos', () => {
    const s = TestBed.inject(ProfileService);
    s.create({ a: 1 } as never).subscribe();
    expect(api.post).toHaveBeenCalledWith('/profiles', { a: 1 });
    s.update({ a: 2 } as never).subscribe();
    expect(api.put).toHaveBeenCalledWith('/profiles/me', { a: 2 });
    s.makePrimary('ph/1').subscribe();
    expect(api.put).toHaveBeenLastCalledWith('/profiles/me/photos/ph%2F1/primary');
    s.deletePhoto('ph1').subscribe();
    expect(api.delete).toHaveBeenCalledWith('/profiles/me/photos/ph1');
    s.photo('p 1', 'ph1').subscribe();
    expect(api.getBlob).toHaveBeenCalledWith('/profiles/p%201/photos/ph1');
  });

  it('uploads a photo and returns its id', () => {
    api.post.mockReturnValueOnce(of({ photoId: 'new' }));
    expect(last(TestBed.inject(ProfileService).uploadPhoto(new File(['x'], 'me.jpg')))).toBe('new');
    expect(api.post.mock.calls[0][0]).toBe('/profiles/me/photos');
  });

  it('lists the active values of a dropdown, and nothing on failure', () => {
    const s = TestBed.inject(ProfileService);
    api.get.mockReturnValueOnce(of({ content: [{ value: 'A', active: true }, { value: 'B', active: false }] }));
    expect(last(s.options('COMMUNITY' as never))).toEqual(['A']);
    api.get.mockReturnValueOnce(throwError(() => new Error('down')));
    expect(last(s.options('COMMUNITY' as never))).toEqual([]);
  });
});

describe('SettingsService', () => {
  it('calls the account endpoints', () => {
    const s = TestBed.inject(SettingsService);
    s.account().subscribe();
    expect(api.get).toHaveBeenCalledWith('/account/me');
    s.sendPhoneCode('+91').subscribe();
    expect(api.post).toHaveBeenCalledWith('/account/phone/send-otp', { phoneNumber: '+91' });
    s.verifyPhone('123456').subscribe();
    expect(api.post).toHaveBeenCalledWith('/account/phone/verify', { code: '123456' });
    s.notificationPreferences().subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/account/notification-preferences');
    s.saveNotificationPreferences({ a: true } as never).subscribe();
    expect(api.put).toHaveBeenCalledWith('/account/notification-preferences', { a: true });
    s.logoutEverywhere().subscribe();
    expect(api.post).toHaveBeenLastCalledWith('/account/logout-all');
    s.deactivate().subscribe();
    expect(api.post).toHaveBeenLastCalledWith('/account/deactivate');
    s.deleteAccount().subscribe();
    expect(api.delete).toHaveBeenCalledWith('/account');
    s.savePartnerPreferences({ x: 1 } as never).subscribe();
    expect(api.put).toHaveBeenLastCalledWith('/profiles/me/preference', { x: 1 });
  });

  it('treats 404 as no stored partner preferences and rethrows the rest', () => {
    const s = TestBed.inject(SettingsService);
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 404 })));
    expect(last(s.partnerPreferences())).toBeNull();
    api.get.mockReturnValueOnce(of({ minAge: 20 }));
    expect(last(s.partnerPreferences())).toEqual({ minAge: 20 });
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    let status = 0;
    s.partnerPreferences().subscribe({ error: (e) => (status = e.status) });
    expect(status).toBe(500);
    api.get.mockReturnValueOnce(throwError(() => new Error('x')));
    let msg = '';
    s.partnerPreferences().subscribe({ error: (e) => (msg = e.message) });
    expect(msg).toBe('x');
  });
});

describe('StoreService', () => {
  it('lists only active plans', () => {
    api.get.mockReturnValueOnce(of({ content: [{ id: 'a', active: true }, { id: 'b', active: false }] as Plan[] }));
    expect(last(TestBed.inject(StoreService).plans()).map((p) => p.id)).toEqual(['a']);
  });

  it('answers null when there is no subscription', () => {
    const s = TestBed.inject(StoreService);
    api.get.mockReturnValueOnce(of(null));
    expect(last(s.mine())).toBeNull();
    api.get.mockReturnValueOnce(of({ id: 's' }));
    expect(last(s.mine())).toEqual({ id: 's' });
  });

  it('purchases, confirms, cancels and reads history and payments', () => {
    const s = TestBed.inject(StoreService);
    s.purchase('p/1').subscribe();
    expect(api.post).toHaveBeenCalledWith('/subscriptions/purchase/p%2F1');
    s.confirm('t1').subscribe();
    expect(api.post).toHaveBeenCalledWith('/subscriptions/confirm/t1');
    s.cancel().subscribe();
    expect(api.post).toHaveBeenCalledWith('/subscriptions/cancel');
    s.history().subscribe();
    expect(api.get).toHaveBeenCalledWith('/subscriptions/history');
    s.payments(2).subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/payments/me', expect.objectContaining({ page: 2 }));
  });
});

describe('StoriesService', () => {
  it('reads the wall or the member\'s own stories', () => {
    const s = TestBed.inject(StoriesService);
    s.list('wall', 1).subscribe();
    expect(api.get).toHaveBeenCalledWith('/success-stories', expect.objectContaining({ page: 1 }));
    s.list('mine', 0).subscribe();
    expect(api.get).toHaveBeenLastCalledWith('/success-stories/mine', expect.objectContaining({ page: 0 }));
    s.submit({ title: 't' } as never).subscribe();
    expect(api.post).toHaveBeenCalledWith('/success-stories', { title: 't' });
  });

  it('offers each accepted partner once, sorted by name, from both directions', () => {
    const interest = (sender: string, receiver: string): Interest => ({
      senderProfileId: sender, senderFullName: sender.toUpperCase(), receiverProfileId: receiver, receiverFullName: receiver.toUpperCase(),
    }) as Interest;
    api.get.mockImplementation((path: string) =>
      of({ content: path === '/interests/received' ? [interest('zed', 'me'), interest('amy', 'me')] : [interest('me', 'amy'), interest('me', 'bob')] }));
    const partners = last(TestBed.inject(StoriesService).partners());
    expect(partners).toEqual([
      { profileId: 'amy', fullName: 'AMY' },
      { profileId: 'bob', fullName: 'BOB' },
      { profileId: 'zed', fullName: 'ZED' },
    ]);
  });
});
