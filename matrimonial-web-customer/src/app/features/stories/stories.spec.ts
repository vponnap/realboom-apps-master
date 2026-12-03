import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouNotificationService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Stories } from './stories';
import { SuccessStory } from './stories.models';
import { StoriesService } from './stories.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const story = (id: string, over: Partial<SuccessStory> = {}): SuccessStory => ({
  id, submitterProfileId: 's', submitterFullName: 'Asha', partnerProfileId: 'p', partnerFullName: 'Ravi', title: `Story ${id}`,
  story: 'We met at a wedding.', status: 'APPROVED', createdAt: '2026-02-02T00:00:00Z', ...over,
});
const page = (content: SuccessStory[], last = true) => ({ content, last, totalElements: content.length });

describe('Stories', () => {
  const service = { list: vi.fn(), submit: vi.fn(), partners: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };
  let fixture: ComponentFixture<Stories>;
  let cmp: Stories;

  function open(): void {
    fixture = createComponent(Stories, {
      providers: [
        { provide: StoriesService, useValue: service },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(service), toast.success, toast.error]) m.mockReset();
    service.list.mockReturnValue(of(page([story('1'), story('2', { status: 'REJECTED', reviewNotes: 'Needs a photo' })])));
    service.partners.mockReturnValue(of([{ profileId: 'p1', fullName: 'Ravi' }]));
  });

  it('shows the wall of stories with the couple and the date, without review state', () => {
    open();
    expect(service.list).toHaveBeenCalledWith('wall', 0);
    const items = host(fixture).querySelectorAll('.story');
    expect(items).toHaveLength(2);
    expect(textOf(items[0].querySelector('h3'))).toBe('Story 1');
    expect(textOf(items[0].querySelector('.story__couple'))).toContain('Asha & Ravi');
    expect(items[0].querySelector('.story__status')).toBeNull();
    expect(cmp.trackStory(0, cmp.items[0])).toBe('1');
  });

  it('on the member\'s own tab shows each story\'s review state and the reviewer\'s note when rejected', () => {
    open();
    cmp.setTab('mine');
    refresh(fixture);
    expect(service.list).toHaveBeenLastCalledWith('mine', 0);
    const items = host(fixture).querySelectorAll('.story');
    expect(items[0].querySelector('.story__status')).not.toBeNull();
    expect(items[0].querySelector('.story__note')).toBeNull();
    expect(textOf(items[1].querySelector('.story__note'))).toBe('Needs a photo');
    cmp.setTab('mine');
    expect(service.list).toHaveBeenCalledTimes(2);
  });

  it('shows empty and failed states and loads more pages', () => {
    service.list.mockReturnValueOnce(of(page([])));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    service.list.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.load(0);
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    service.list.mockReturnValueOnce(of(page([story('1')], false)));
    cmp.load(0);
    refresh(fixture);
    service.list.mockReturnValueOnce(of(page([story('3')])));
    (host(fixture).querySelector('.stories__more') as HTMLButtonElement).click();
    expect(cmp.items.map((s) => s.id)).toEqual(['1', '3']);
    expect(cmp.page).toBe(1);
  });

  it('opens the form, looks up the members once and offers them', () => {
    open();
    expect(host(fixture).querySelector('.story-form')).toBeNull();
    cmp.compose();
    refresh(fixture);
    expect(host(fixture).querySelector('.story-form')).not.toBeNull();
    expect(host(fixture).querySelectorAll('#ss-partner option')).toHaveLength(2);
    cmp.cancel();
    cmp.compose();
    expect(service.partners).toHaveBeenCalledTimes(1);
  });

  it('says when there is nobody to write about, and when the lookup fails', () => {
    service.partners.mockReturnValueOnce(of([]));
    open();
    cmp.compose();
    refresh(fixture);
    expect(host(fixture).querySelector('.stories__hint + select, #ss-partner')).not.toBeNull();
    expect(cmp.partnersLoaded).toBe(true);
    TestBed.resetTestingModule();
    service.partners.mockReturnValueOnce(throwError(() => new Error('x')));
    open();
    cmp.compose();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.partnersLoaded).toBe(false);
  });

  it('does not submit an incomplete story', () => {
    open();
    cmp.compose();
    cmp.submit();
    expect(service.submit).not.toHaveBeenCalled();
    expect(cmp.form.touched).toBe(true);
  });

  it('submits a trimmed story, thanks the member and shows their own stories', () => {
    service.submit.mockReturnValue(of(story('9')));
    open();
    cmp.compose();
    cmp.form.setValue({ partnerProfileId: 'p1', title: '  How we met ', story: ' At a wedding. ' });
    expect(cmp.storyLength).toBe(15);
    cmp.submit();
    expect(service.submit).toHaveBeenCalledWith({ partnerProfileId: 'p1', title: 'How we met', story: 'At a wedding.' });
    expect(toast.success).toHaveBeenCalled();
    expect(cmp.composing).toBe(false);
    expect(cmp.tab).toBe('mine');
    expect(service.list).toHaveBeenLastCalledWith('mine', 0);
    expect(cmp.form.getRawValue().title).toBe('');
  });

  it('keeps the form and shows an error when submitting fails; ignores a double submit', () => {
    const pending = new Subject<SuccessStory>();
    service.submit.mockReturnValueOnce(pending);
    open();
    cmp.compose();
    cmp.form.setValue({ partnerProfileId: 'p1', title: 'T', story: 'S' });
    cmp.submit();
    cmp.submit();
    expect(service.submit).toHaveBeenCalledTimes(1);
    pending.error(new Error('x'));
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.composing).toBe(true);
    expect(cmp.saving).toBe(false);
  });
});
