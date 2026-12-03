import { InjectionToken } from '@angular/core';

/**
 * The words RouTableFooter shows. The consuming app provides ROU_TABLE_FOOTER_TEXTS with its own
 * translated text (each member is called when needed, so a language switch is picked up);
 * without it the English defaults below are used.
 */
export interface RouTableFooterTexts {
  /** Shown instead of the range when the page holds no items. */
  noResults(): string;
  /** Leads the range: "Showing 1–20". */
  showing(): string;
  /** Joins the range and the total: "Showing 1–20 of 134". */
  of(): string;
  /** Label of the page-size selector. */
  rows(): string;
  /** Accessible label / tooltip of the first-page button. */
  firstPage(): string;
  /** Accessible label / tooltip of the previous-page button. */
  previousPage(): string;
  /** Accessible label / tooltip of the next-page button. */
  nextPage(): string;
}

export const ROU_TABLE_FOOTER_TEXTS = new InjectionToken<RouTableFooterTexts>('ROU_TABLE_FOOTER_TEXTS');

export const ROU_TABLE_FOOTER_DEFAULT_TEXTS: RouTableFooterTexts = {
  noResults: () => 'No results',
  showing: () => 'Showing',
  of: () => 'of',
  rows: () => 'Rows',
  firstPage: () => 'First page',
  previousPage: () => 'Previous page',
  nextPage: () => 'Next page',
};
