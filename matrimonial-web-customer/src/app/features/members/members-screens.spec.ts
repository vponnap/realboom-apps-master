import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { ROU_REFERENCE_FETCHER, RouAppDialogService, RouNotificationService, RouReferencePage } from 'rou-shared-lib';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { ConnectionsService } from '../connections/connections.service';
import { Interest } from '../interests/interests.models';
import { InterestsService } from '../interests/interests.service';
import { MemberDetail } from './detail/member-detail';
import { Discover } from './discover/discover';
import { OtherProfile } from './members.models';
import { MembersService } from './members.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const dialog = { confirm: vi.fn(), form: vi.fn() };
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };

beforeEach(() => {
  TestBed.resetTestingModule();
  for (const m of [dialog.confirm, dialog.form, toast.success, toast.error, toast.info]) m.mockReset();
});

describe('Discover', () => {
  const members = { suggestions: vi.fn(), search: vi.fn(), dismiss: vi.fn() };
  const fetcher = vi.fn();
  let fixture: ComponentFixture<Discover>;
  let cmp: Discover;
  const match = (id: string) => ({ profileId: id, fullName: `M ${id}`, gender: 'MALE', age: 30, city: 'Pune', state: 'MH', community: 'X', score: 1 });
  const hit = (id: string) => ({ profileId: id, fullName: `S ${id}`, gender: 'MALE', age: 28, city: 'Goa', state: null });

  function open(): void {
    fixture = createComponent(Discover, {
      providers: [
        { provide: MembersService, useValue: members },
        { provide: RouNotificationService, useValue: toast },
        { provide: ROU_REFERENCE_FETCHER, useValue: fetcher },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  const page = (...values: string[]): RouReferencePage => ({ content: values.map((value) => ({ value })) });
  const LISTS: Record<string, (parent?: string | null) => RouReferencePage> = {
    COUNTRY: () => page('India', 'Nepal'),
    STATE: (parent) => page(...(parent === 'India' ? ['Karnataka', 'Goa'] : [])),
    CITY: (parent) => page(...(parent === 'Karnataka' ? ['Mysuru'] : [])),
    RELIGION: () => page('Hindu'),
    COMMUNITY: () => page('Kamma'),
    EDUCATION: () => page('B.Tech'),
    PROFESSION: () => page('Engineer'),
  };
  const select = (key: string) => host(fixture).querySelector<HTMLInputElement>('rou-searchable-select #sf-' + key);
  const rows = () => Array.from(document.querySelectorAll('.rou-ss-panel__option')).map((row) => row.textContent?.trim());
  const choose = (key: string, value: string) => {
    select(key)!.click();
    refresh(fixture);
    (Array.from(document.querySelectorAll('.rou-ss-panel__option')).find((row) => row.textContent?.trim() === value) as HTMLElement).click();
    refresh(fixture);
  };

  beforeEach(() => {
    fetcher.mockReset();
    fetcher.mockImplementation((category: string, parent?: string | null) => of(LISTS[category](parent)));
    for (const m of Object.values(members)) m.mockReset();
    members.suggestions.mockReturnValue(of([match('1'), match('2')]));
    members.search.mockReturnValue(of({ content: [hit('9')], last: true, totalElements: 1 }));
  });

  it('shows the suggested members as dismissible cards', () => {
    open();
    expect(host(fixture).querySelectorAll('app-member-card')).toHaveLength(2);
    expect(cmp.suggested[0]).toMatchObject({ profileId: '1', place: 'Pune, MH' });
    expect(cmp.trackMember(0, cmp.suggested[1])).toBe('2');
  });

  it('says so when there are no suggestions, and offers a retry when loading fails', () => {
    members.suggestions.mockReturnValueOnce(of([]));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    members.suggestions.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.loadSuggestions();
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    expect(cmp.suggested).toHaveLength(2);
  });

  it('dismisses a suggestion for good and says so', () => {
    members.dismiss.mockReturnValue(of(undefined));
    open();
    cmp.dismiss(cmp.suggested[0]);
    expect(members.dismiss).toHaveBeenCalledWith('1');
    expect(cmp.suggested.map((m) => m.profileId)).toEqual(['2']);
    expect(toast.info).toHaveBeenCalled();
    expect(cmp.dismissingId).toBeNull();
  });

  it('keeps the suggestion and shows an error when dismissing fails', () => {
    members.dismiss.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.dismiss(cmp.suggested[0]);
    expect(cmp.suggested).toHaveLength(2);
    expect(toast.error).toHaveBeenCalled();
  });

  it('switches to the search tab (no automatic search) and back (reloading suggestions)', () => {
    open();
    cmp.setTab('suggested');
    expect(members.suggestions).toHaveBeenCalledTimes(1);
    cmp.setTab('search');
    refresh(fixture);
    expect(cmp.loading).toBe(false);
    expect(members.search).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('form.discover-filters')).not.toBeNull();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    cmp.setTab('suggested');
    expect(members.suggestions).toHaveBeenCalledTimes(2);
  });

  it('searches with the filled-in filters and shows the results', () => {
    open();
    cmp.setTab('search');
    cmp.form.patchValue({ name: 'Asha', minAge: 25, city: 'Goa' });
    expect(cmp.filtersUsed).toBe(true);
    cmp.search(0);
    expect(members.search).toHaveBeenCalledWith(expect.objectContaining({ name: 'Asha', minAge: 25, city: 'Goa' }), 0, 12);
    refresh(fixture);
    expect(cmp.results).toHaveLength(1);
    expect(host(fixture).querySelectorAll('app-member-card')).toHaveLength(1);
    expect(cmp.total).toBe(1);
  });

  it('does not search with an age outside the allowed range', () => {
    open();
    cmp.setTab('search');
    cmp.form.patchValue({ minAge: 5 });
    cmp.search(0);
    expect(members.search).not.toHaveBeenCalled();
    expect(cmp.form.touched).toBe(true);
  });

  it('says when a search found nobody, then resets the form and results', () => {
    members.search.mockReturnValue(of({ content: [], last: true, totalElements: 0 }));
    open();
    cmp.setTab('search');
    cmp.form.patchValue({ name: 'Nobody' });
    cmp.search(0);
    refresh(fixture);
    expect(cmp.searched).toBe(true);
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    cmp.reset();
    expect(cmp.searched).toBe(false);
    expect(cmp.filtersUsed).toBe(false);
    expect(cmp.results).toEqual([]);
  });

  it('pages through the results', () => {
    members.search.mockReturnValue(of({ content: [hit('9')], last: false, totalElements: 30 }));
    open();
    cmp.setTab('search');
    cmp.search(0);
    refresh(fixture);
    const [prev, next] = Array.from(host(fixture).querySelectorAll('.cu-pager button')) as HTMLButtonElement[];
    expect(prev.disabled).toBe(true);
    next.click();
    expect(members.search).toHaveBeenLastCalledWith(expect.anything(), 1, 12);
    expect(cmp.page).toBe(1);
  });

  it('retries a failed search from the same page', () => {
    open();
    cmp.setTab('search');
    members.search.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.search(2);
    refresh(fixture);
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    expect(members.search).toHaveBeenLastCalledWith(expect.anything(), 2, 12);
  });

  describe('place and background filters', () => {
    afterEach(() => document.querySelectorAll('.cdk-overlay-container').forEach((node) => (node.innerHTML = '')));

    it('draws every place and background filter as a searchable drop-down with Any as the empty choice', () => {
      open();
      cmp.setTab('search');
      refresh(fixture);

      for (const key of ['country', 'state', 'city', 'religion', 'community', 'education', 'profession']) {
        expect(select(key)?.getAttribute('role')).toBe('combobox');
        expect(select(key)?.placeholder).toBe('Any');
      }
      expect(host(fixture).querySelector('#sf-name')?.closest('rou-searchable-select')).toBeNull();
      select('religion')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Hindu']);
    });

    it('searches with the chosen display names, and with nothing chosen sends an empty filter', () => {
      open();
      cmp.setTab('search');
      refresh(fixture);
      choose('country', 'India');
      choose('state', 'Karnataka');
      choose('city', 'Mysuru');
      cmp.search(0);

      expect(members.search).toHaveBeenCalledWith(expect.objectContaining({ country: 'India', state: 'Karnataka', city: 'Mysuru', religion: '' }), 0, 12);
    });

    it('narrows the states to the chosen country and the cities to the chosen state, and clears what no longer fits', () => {
      open();
      cmp.setTab('search');
      refresh(fixture);
      expect(select('state')?.disabled).toBe(true);
      expect(host(fixture).textContent).toContain('Choose Country first');

      choose('country', 'India');
      expect(fetcher).toHaveBeenCalledWith('STATE', 'India');
      select('state')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Karnataka', 'Goa']);
      document.querySelector<HTMLElement>('.rou-ss-panel__option')!.click();
      refresh(fixture);
      choose('city', 'Mysuru');

      choose('country', 'Nepal');
      expect(cmp.form.get('state')?.value).toBe('');
      expect(cmp.form.get('city')?.value).toBe('');
      expect(select('state')?.disabled).toBe(false);
    });

    it('shows a disabled control with a spinner while a list is read, then the list', () => {
      const pending = new Subject<RouReferencePage>();
      fetcher.mockImplementation((category: string, parent?: string | null) => (category === 'RELIGION' ? pending : of(LISTS[category](parent))));
      open();
      cmp.setTab('search');
      refresh(fixture);

      expect(select('religion')?.readOnly).toBe(true);
      expect(select('religion')?.placeholder).toBe('Loading…');
      pending.next(page('Hindu'));
      refresh(fixture);
      expect(select('religion')?.readOnly).toBe(false);
    });

    it('offers a free-text box with a notice and a Retry when a list cannot be read', () => {
      let denied = true;
      fetcher.mockImplementation((category: string, parent?: string | null) =>
        category === 'RELIGION' && denied ? throwError(() => new Error('401')) : of(LISTS[category](parent)));
      open();
      cmp.setTab('search');
      refresh(fixture);

      const notice = host(fixture).querySelector('rou-searchable-select .rou-ss__notice');
      expect(notice?.textContent).toContain('Could not load the list');
      expect(select('religion')?.disabled).toBe(false);

      denied = false;
      (notice!.querySelector('.rou-ss__link') as HTMLButtonElement).click();
      refresh(fixture);
      select('religion')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Hindu']);
    });
  });

  describe('age filters', () => {
    it('does not search when the minimum age is above the maximum and says so', () => {
      open();
      cmp.setTab('search');
      cmp.form.patchValue({ minAge: 40, maxAge: 30 });
      cmp.search(0);
      refresh(fixture);

      expect(members.search).not.toHaveBeenCalled();
      expect(cmp.form.hasError('ageOrder')).toBe(true);
      expect(textOf(host(fixture).querySelector('[data-testid="age-order-error"]'))).toContain('minimum age cannot be more than the maximum');
    });

    it('accepts an equal range and an open-ended one', () => {
      open();
      cmp.setTab('search');
      cmp.form.patchValue({ minAge: 30, maxAge: 30 });
      expect(cmp.form.valid).toBe(true);
      cmp.form.patchValue({ minAge: 30, maxAge: null });
      expect(cmp.form.valid).toBe(true);
    });
  });
});

describe('MemberDetail', () => {
  const members = { member: vi.fn(), report: vi.fn() };
  const connections = { isFavorite: vi.fn(), favorite: vi.fn(), unfavorite: vi.fn(), block: vi.fn() };
  const interests = { with: vi.fn(), send: vi.fn(), accept: vi.fn(), decline: vi.fn(), withdraw: vi.fn() };
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let fixture: ComponentFixture<MemberDetail>;
  let cmp: MemberDetail;
  let navigate: ReturnType<typeof vi.fn>;

  const OTHER: OtherProfile = {
    id: 'o1', fullName: 'Ravi Kumar', gender: 'MALE', age: 31, maritalStatus: 'NEVER_MARRIED', city: 'Pune', state: 'MH', country: 'India',
    community: 'Iyer', religion: 'Hindu', photoIds: ['a', 'b'], emailVerified: true, phoneVerified: false, photoVerified: false,
    fullProfileVisible: true, heightCm: 175, annualIncome: { code: 'INR', value: 900000 }, diet: 'VEGETARIAN', aboutMe: 'About Ravi',
  };
  const interest = (over: Partial<Interest> = {}): Interest => ({
    id: 'i1', senderProfileId: 'o1', senderFullName: 'Ravi Kumar', receiverProfileId: 'me', receiverFullName: 'Me', status: 'PENDING',
    createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', messagingAllowed: false, ...over,
  });

  function open(): void {
    params = new BehaviorSubject(convertToParamMap({ id: 'o1' }));
    fixture = createComponent(MemberDetail, {
      providers: [
        { provide: MembersService, useValue: members },
        { provide: ConnectionsService, useValue: connections },
        { provide: InterestsService, useValue: interests },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouNotificationService, useValue: toast },
        { provide: ActivatedRoute, useValue: { paramMap: params.asObservable() } },
      ],
    });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true) as never;
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    for (const m of [...Object.values(members), ...Object.values(connections), ...Object.values(interests)]) m.mockReset();
    members.member.mockReturnValue(of(OTHER));
    interests.with.mockReturnValue(of(null));
    connections.isFavorite.mockReturnValue(of(false));
  });

  it('shows the member, their place, verification and the visible details', () => {
    open();
    expect(members.member).toHaveBeenCalledWith('o1');
    expect(textOf(host(fixture).querySelector('.member-summary h2'))).toBe('Ravi Kumar, 31');
    expect(cmp.place).toBe('Pune, MH, India');
    const facts = Array.from(host(fixture).querySelectorAll('.member-facts__row')).map(textOf).join('|');
    expect(facts).toContain('Hindu');
    expect(facts).toContain('9,00,000');
    expect(facts).not.toContain('Gothram');
    expect(textOf(host(fixture).querySelector('.member-about'))).toBe('About Ravi');
    expect(host(fixture).querySelector('.member-contact')).toBeNull();
  });

  it('shows contact details only when the API sent them', () => {
    members.member.mockReturnValue(of({ ...OTHER, phoneNumber: '+919876543210', email: 'r@x.com' }));
    open();
    expect(host(fixture).querySelectorAll('.member-contact')).toHaveLength(2);
  });

  it('shows only the always-visible details of a private profile', () => {
    members.member.mockReturnValue(of({ ...OTHER, fullProfileVisible: false }));
    open();
    const keys = cmp.visibleFields().map((f) => f.key);
    expect(keys).toEqual(['maritalStatus', 'religion', 'community']);
    expect(host(fixture).querySelector('.member-page__state .bi-lock')).not.toBeNull();
  });

  it('switches the large photo from the thumbnails', () => {
    open();
    const thumbs = host(fixture).querySelectorAll('.member-gallery__thumb');
    expect(thumbs).toHaveLength(2);
    (thumbs[1] as HTMLButtonElement).click();
    expect(cmp.selectedPhoto).toBe(1);
  });

  it('shows an error when the member cannot be loaded and reloads when the route changes', () => {
    members.member.mockReturnValueOnce(throwError(() => new Error('x')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    params.next(convertToParamMap({ id: 'o2' }));
    expect(members.member).toHaveBeenLastCalledWith('o2');
    expect(cmp.failed).toBe(false);
  });

  it('sends an interest when there is none, then reloads', () => {
    interests.send.mockReturnValue(of(interest()));
    open();
    (host(fixture).querySelector('.member-interest .btn-primary') as HTMLButtonElement).click();
    expect(interests.send).toHaveBeenCalledWith('o1');
    expect(toast.success).toHaveBeenCalled();
    expect(members.member).toHaveBeenCalledTimes(2);
  });

  it('lets the member accept or decline an interest they received', () => {
    interests.with.mockReturnValue(of(interest()));
    interests.accept.mockReturnValue(of(interest({ status: 'ACCEPTED' })));
    interests.decline.mockReturnValue(of(interest({ status: 'DECLINED' })));
    open();
    expect(cmp.receivedFromThem).toBe(true);
    const buttons = Array.from(host(fixture).querySelectorAll('.member-interest button')).map(textOf);
    expect(buttons).toEqual(['Decline', 'Accept']);
    cmp.accept();
    expect(interests.accept).toHaveBeenCalledWith('i1');
    cmp.decline();
    expect(interests.decline).toHaveBeenCalledWith('i1');
  });

  it('lets the member withdraw one they sent, after confirming', () => {
    interests.with.mockReturnValue(of(interest({ senderProfileId: 'me', receiverProfileId: 'o1', receiverFullName: 'Ravi Kumar' })));
    interests.withdraw.mockReturnValue(of(undefined));
    open();
    expect(cmp.receivedFromThem).toBe(false);
    expect(Array.from(host(fixture).querySelectorAll('.member-interest button')).map(textOf)).toEqual(['Withdraw']);
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.withdraw();
    expect(interests.withdraw).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.withdraw();
    expect(interests.withdraw).toHaveBeenCalledWith('i1');
  });

  it('offers messaging once the interest allows it', () => {
    interests.with.mockReturnValue(of(interest({ status: 'ACCEPTED', messagingAllowed: true })));
    open();
    expect(host(fixture).querySelector('.member-interest a.btn-primary')).not.toBeNull();
    expect(host(fixture).querySelector('.member-interest button')).toBeNull();
  });

  it('does nothing for actions without a loaded member or interest', () => {
    members.member.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.sendInterest();
    cmp.accept();
    cmp.decline();
    cmp.withdraw();
    cmp.toggleFavorite();
    cmp.report();
    cmp.block();
    expect(dialog.form).not.toHaveBeenCalled();
    expect(dialog.confirm).not.toHaveBeenCalled();
    expect(interests.send).not.toHaveBeenCalled();
    expect(cmp.visibleFields()).toEqual([]);
    expect(cmp.place).toBe('');
  });

  it('shows an error toast when an interest action fails', () => {
    interests.send.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.sendInterest();
    expect(toast.error).toHaveBeenCalled();
  });

  it('adds and removes a favourite', () => {
    connections.favorite.mockReturnValue(of(undefined));
    connections.unfavorite.mockReturnValue(of(undefined));
    open();
    cmp.toggleFavorite();
    expect(connections.favorite).toHaveBeenCalledWith('o1');
    expect(cmp.favorited).toBe(true);
    cmp.toggleFavorite();
    expect(connections.unfavorite).toHaveBeenCalledWith('o1');
    expect(cmp.favorited).toBe(false);
    expect(toast.success).toHaveBeenCalledTimes(2);
  });

  it('keeps the favourite state when the call fails', () => {
    connections.favorite.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.toggleFavorite();
    expect(cmp.favorited).toBe(false);
    expect(toast.error).toHaveBeenCalled();
  });

  it('reports a member with the chosen reason and trimmed notes', () => {
    members.report.mockReturnValue(of(undefined));
    dialog.form.mockReturnValue(of({ reason: 'SPAM', notes: '  too many messages  ' }));
    open();
    cmp.report();
    expect(dialog.form.mock.calls[0][0].fields[0].options).toHaveLength(5);
    expect(members.report).toHaveBeenCalledWith('o1', 'SPAM', 'too many messages');
    expect(toast.success).toHaveBeenCalled();
  });

  it('does not report when the dialog is cancelled or no reason is chosen', () => {
    open();
    dialog.form.mockReturnValueOnce(of(null));
    cmp.report();
    dialog.form.mockReturnValueOnce(of({ reason: '', notes: '' }));
    cmp.report();
    expect(members.report).not.toHaveBeenCalled();
  });

  it('shows a failure toast when the report cannot be sent', () => {
    members.report.mockReturnValue(throwError(() => new Error('x')));
    dialog.form.mockReturnValue(of({ reason: 'SPAM' }));
    open();
    cmp.report();
    expect(toast.error).toHaveBeenCalled();
    expect(members.report).toHaveBeenCalledWith('o1', 'SPAM', '');
  });

  it('blocks after confirmation and goes back to search', () => {
    connections.block.mockReturnValue(of(undefined));
    open();
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.block();
    expect(connections.block).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.block();
    expect(connections.block).toHaveBeenCalledWith('o1');
    expect(navigate).toHaveBeenCalledWith('/search');
  });

  it('stays on the page when blocking fails', () => {
    connections.block.mockReturnValue(throwError(() => new Error('x')));
    dialog.confirm.mockReturnValue(of(true));
    open();
    cmp.block();
    expect(toast.error).toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('disables the actions while one is running', () => {
    const pending = new Subject<unknown>();
    interests.send.mockReturnValue(pending);
    open();
    cmp.sendInterest();
    refresh(fixture);
    expect(cmp.acting).toBe(true);
    expect(Array.from(host(fixture).querySelectorAll('.member-extras__btn')).every((b) => (b as HTMLButtonElement).disabled)).toBe(true);
    pending.complete();
  });
});
