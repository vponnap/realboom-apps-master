import { Component, Input, OnChanges, inject } from '@angular/core';
import {
  ROU_SCREEN_HELP_COLLAPSED_PREFIX,
  ROU_SCREEN_HELP_DEFAULT_TEXTS,
  ROU_SCREEN_HELP_TEXTS,
  RouScreenHelpContent,
} from './rou-screen-help.texts';

/**
 * A short "how this screen works" panel: what the screen is for, the steps for the usual task and one thing worth knowing.
 * The text comes from the app's ROU_SCREEN_HELP_TEXTS provider. A person can close it and it stays closed on that screen
 * (on that device) until they open it again. Nothing is shown for a screen without help text.
 */
@Component({
  selector: 'rou-screen-help',
  templateUrl: './rou-screen-help.html',
  styleUrl: './rou-screen-help.scss',
  standalone: false,
})
export class RouScreenHelp implements OnChanges {
  private readonly texts = inject(ROU_SCREEN_HELP_TEXTS, { optional: true }) ?? ROU_SCREEN_HELP_DEFAULT_TEXTS;

  /** The screen's help key, as the app's texts know it. */
  @Input({ required: true }) screen = '';

  closed = false;
  content: RouScreenHelpContent | null = null;

  get title(): string {
    return this.texts.title();
  }

  ngOnChanges(): void {
    this.closed = this.readClosed();
    const content = this.texts.read(this.screen);
    this.content = content && content.what ? content : null;
  }

  toggle(): void {
    this.closed = !this.closed;
    try {
      if (this.closed) localStorage.setItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + this.screen, '1');
      else localStorage.removeItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + this.screen);
    } catch {
      /* storage unavailable: the choice lasts for this view only */
    }
  }

  private readClosed(): boolean {
    try {
      return localStorage.getItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + this.screen) === '1';
    } catch {
      return false;
    }
  }
}
