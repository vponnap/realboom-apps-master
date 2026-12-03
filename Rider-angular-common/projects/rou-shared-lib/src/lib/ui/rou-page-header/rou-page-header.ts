import { Component, EventEmitter, Input, Output } from '@angular/core';

/**
 * Title block shown at the top of a screen: optional kicker, title, subtitle, a "last updated" /
 * "loading" status line and an actions slot (`<div actions>`). The library has no translation
 * dependency, so the status texts are passed in already translated.
 */
@Component({
  selector: 'rou-page-header',
  templateUrl: './rou-page-header.html',
  styleUrl: './rou-page-header.scss',
  standalone: false,
})
export class RouPageHeader {
  @Input() kicker = '';
  @Input() title = '';
  @Input() subtitle = '';
  /** When set (and not loading) the status line shows `lastUpdatedLabel` with this time. */
  @Input() lastUpdated: Date | null = null;
  /** Already-translated text for the last-updated line, e.g. "Updated 10:42 AM". */
  @Input() lastUpdatedLabel = '';
  @Input() loading = false;
  /** Already-translated text shown while `loading`. */
  @Input() loadingLabel = '';
  /** Shows a back arrow left of the title; the parent decides where it goes via (backClick). */
  @Input() showBack = false;
  @Input() backLabel = '';
  @Output() backClick = new EventEmitter<void>();
}
