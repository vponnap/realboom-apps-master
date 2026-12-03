import { Component, Input, OnChanges, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { SCREEN_HELP_COLLAPSED_PREFIX, SCREEN_HELP_MAX_STEPS } from './screen-help.constants';

/**
 * A short "how this screen works" panel for operational users: what the screen is for, the steps to do the usual task, and
 * one thing worth knowing. The text comes from `walletHelp.<screen>.*` in the translation files (`what`, `step1..step6`,
 * `tip`). A person can close it and it stays closed on that screen (on that device) until they open it again.
 */
@Component({
  selector: 'app-screen-help',
  standalone: false,
  template: `
    <section class="sh" *ngIf="hasContent" [class.sh--closed]="closed">
      <button type="button" class="sh__toggle" (click)="toggle()" [attr.aria-expanded]="!closed">
        <i class="bi bi-lightbulb" aria-hidden="true"></i>
        <span>{{ 'walletHelp.title' | translate }}</span>
        <i class="bi" [ngClass]="closed ? 'bi-chevron-down' : 'bi-chevron-up'" aria-hidden="true"></i>
      </button>
      <div class="sh__body" *ngIf="!closed">
        <p class="sh__what">{{ what }}</p>
        <ol class="sh__steps" *ngIf="steps.length">
          <li *ngFor="let step of steps">{{ step }}</li>
        </ol>
        <p class="sh__tip" *ngIf="tip"><i class="bi bi-info-circle" aria-hidden="true"></i> {{ tip }}</p>
      </div>
    </section>
  `,
  styleUrl: './screen-help.scss',
})
export class ScreenHelp implements OnChanges {
  private readonly translate = inject(TranslateService);

  /** Which screen's help to show (a key under `walletHelp` in the translation files). */
  @Input() screen = '';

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
    const full = `walletHelp.${this.screen}.${key}`;
    const value = this.translate.instant(full);
    return value === full ? '' : value;
  }
}
