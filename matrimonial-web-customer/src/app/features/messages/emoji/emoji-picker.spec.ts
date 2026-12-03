import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { createComponent, host, refresh } from '../../../testing/component-test.utils';
import { EMOJI_CATEGORIES, EMOJI_RECENT_MAX, EMOJI_RECENT_STORAGE_KEY } from './emoji.constants';
import { EmojiPicker } from './emoji-picker';

describe('EmojiPicker', () => {
  let fixture: ComponentFixture<EmojiPicker>;
  let cmp: EmojiPicker;

  function open(): void {
    fixture = createComponent(EmojiPicker);
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  const tabs = () => Array.from(host(fixture).querySelectorAll('.emoji__tab')) as HTMLElement[];
  const grid = () => Array.from(host(fixture).querySelectorAll('.emoji__grid .emoji__item')) as HTMLElement[];
  const recent = () => Array.from(host(fixture).querySelectorAll('.emoji__recent .emoji__item')) as HTMLElement[];

  beforeEach(() => {
    TestBed.resetTestingModule();
    localStorage.removeItem(EMOJI_RECENT_STORAGE_KEY);
  });
  afterEach(() => vi.restoreAllMocks());

  it('has a tab per category, names each by its translated label, and shows the first category first', () => {
    open();

    expect(tabs()).toHaveLength(EMOJI_CATEGORIES.length);
    expect(tabs()[0].classList.contains('active')).toBe(true);
    expect(tabs()[1].getAttribute('aria-label')).toBe('Gestures');
    expect(grid().map((b) => b.textContent?.trim())).toEqual([...EMOJI_CATEGORIES[0].emojis]);
    expect(host(fixture).querySelector('.emoji__recent')).toBeNull();
  });

  it('switches the grid to the chosen category', () => {
    open();

    tabs()[2].click();
    refresh(fixture);

    expect(tabs()[2].classList.contains('active')).toBe(true);
    expect(tabs()[0].classList.contains('active')).toBe(false);
    expect(grid().map((b) => b.textContent?.trim())).toEqual([...EMOJI_CATEGORIES[2].emojis]);
  });

  it('raises the chosen emoji, puts it first in the recent list and remembers it', () => {
    open();
    const picked: string[] = [];
    cmp.picked.subscribe((e) => picked.push(e));

    grid()[1].click();
    refresh(fixture);
    grid()[3].click();
    refresh(fixture);
    grid()[1].click();
    refresh(fixture);

    expect(picked).toEqual([EMOJI_CATEGORIES[0].emojis[1], EMOJI_CATEGORIES[0].emojis[3], EMOJI_CATEGORIES[0].emojis[1]]);
    expect(recent().map((b) => b.textContent?.trim())).toEqual([EMOJI_CATEGORIES[0].emojis[1], EMOJI_CATEGORIES[0].emojis[3]]);
    expect(JSON.parse(localStorage.getItem(EMOJI_RECENT_STORAGE_KEY) ?? '[]')).toEqual([EMOJI_CATEGORIES[0].emojis[1], EMOJI_CATEGORIES[0].emojis[3]]);
  });

  it('shows the recent emoji of an earlier visit and never more than the limit', () => {
    localStorage.setItem(EMOJI_RECENT_STORAGE_KEY, JSON.stringify(EMOJI_CATEGORIES.flatMap((c) => c.emojis).slice(0, EMOJI_RECENT_MAX + 5)));

    open();

    expect(recent()).toHaveLength(EMOJI_RECENT_MAX);
  });

  it('works when the browser storage is not available', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
    open();
    const picked: string[] = [];
    cmp.picked.subscribe((e) => picked.push(e));

    grid()[0].click();

    expect(picked).toHaveLength(1);
    expect(cmp.recent).toEqual([picked[0]]);
  });

  it('tracks emoji by themselves', () => {
    open();

    expect(cmp.trackEmoji(0, '😀')).toBe('😀');
  });
});
