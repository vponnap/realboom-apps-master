import { Component, Input, OnChanges, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

import { SCREEN_HELP_COLLAPSED_PREFIX, SCREEN_HELP_I18N, SCREEN_HELP_MAX_STEPS } from './screen-help.constants';

/**
 * A short "how this screen works" panel: what the screen is for, the steps for the usual task and one thing worth knowing.
 * The text comes from `matrimonyOps.help.<screen>.*` in the translation files (`what`, `step1..step6`, `tip`). A person can
 * close it and it stays closed on that screen (on that device) until they open it again.
 */
@Component({
  selector: 'app-screen-help',
  standalone: false,
  templateUrl: './screen-help.html',
  styleUrl: './screen-help.scss',
})
export class ScreenHelp implements OnChanges {
  private readonly translate = inject(TranslateService);

  /** The screen's help key, e.g. `profileReview`. */
  @Input({ required: true }) screen = '';

  closed = false;
  what = '';
  steps: string[] = [];
  tip = '';

  get hasContent(): boolean {
    return !!this.what;
  }

  ngOnChanges(): void {
    this.closed = this.readClosed();
    this.what = this.text('what');
    this.steps = Array.from({ length: SCREEN_HELP_MAX_STEPS }, (_, i) => this.text('step' + (i + 1))).filter((s) => !!s);
    this.tip = this.text('tip');
  }

  toggle(): void {
    this.closed = !this.closed;
    try {
      if (this.closed) localStorage.setItem(SCREEN_HELP_COLLAPSED_PREFIX + this.screen, '1');
      else localStorage.removeItem(SCREEN_HELP_COLLAPSED_PREFIX + this.screen);
    } catch {
      /* storage unavailable: the choice lasts for this view only */
    }
  }

  private readClosed(): boolean {
    try {
      return localStorage.getItem(SCREEN_HELP_COLLAPSED_PREFIX + this.screen) === '1';
    } catch {
      return false;
    }
  }

  /** The translated text, or an empty string when the screen has none for this key. */
  private text(key: string): string {
    const full = `${SCREEN_HELP_I18N}.${this.screen}.${key}`;
    const value = this.translate.instant(full) as string;
    return value && value !== full ? value : '';
  }
}
