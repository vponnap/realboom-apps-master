import { Component, EventEmitter, Output } from '@angular/core';

import { EMOJI_CATEGORIES, EMOJI_RECENT_MAX, EMOJI_RECENT_STORAGE_KEY, EmojiCategory } from './emoji.constants';
import { parseRecentEmoji, pushRecentEmoji } from './emoji.helpers';

/**
 * The emoji panel of the message box: the emoji used last, then one tab per category. Choosing one raises {@link picked};
 * the thread puts it in the box. The recent list is remembered in this browser only.
 */
@Component({
  selector: 'app-emoji-picker',
  templateUrl: './emoji-picker.html',
  styleUrl: './emoji-picker.scss',
  standalone: false,
})
export class EmojiPicker {
  @Output() readonly picked = new EventEmitter<string>();

  readonly categories = EMOJI_CATEGORIES;
  active: EmojiCategory = EMOJI_CATEGORIES[0];
  recent: string[] = this.loadRecent();

  select(category: EmojiCategory): void {
    this.active = category;
  }

  choose(emoji: string): void {
    this.recent = pushRecentEmoji(this.recent, emoji, EMOJI_RECENT_MAX);
    this.saveRecent();
    this.picked.emit(emoji);
  }

  trackEmoji(_: number, emoji: string): string {
    return emoji;
  }

  private loadRecent(): string[] {
    try {
      return parseRecentEmoji(localStorage.getItem(EMOJI_RECENT_STORAGE_KEY)).slice(0, EMOJI_RECENT_MAX);
    } catch {
      return [];
    }
  }

  private saveRecent(): void {
    try {
      localStorage.setItem(EMOJI_RECENT_STORAGE_KEY, JSON.stringify(this.recent));
    } catch {
      // storage unavailable: the list just lasts until reload
    }
  }
}
