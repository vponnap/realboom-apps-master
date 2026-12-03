import { InjectionToken } from '@angular/core';

/**
 * The words RouLookupDialog needs. The consuming app provides ROU_LOOKUP_TEXTS with its own translated text
 * (each member is called when needed, so a language switch is picked up); without it the English defaults are used.
 */
export interface RouLookupTexts {
  search(): string;
  typeToSearch(minLength: number): string;
  noResults(): string;
  loadFailed(): string;
  retry(): string;
  selected(count: number): string;
  clearSelection(): string;
  cancel(): string;
  select(): string;
}

export const ROU_LOOKUP_TEXTS = new InjectionToken<RouLookupTexts>('ROU_LOOKUP_TEXTS');

export const ROU_LOOKUP_DEFAULT_TEXTS: RouLookupTexts = {
  search: () => 'Search...',
  typeToSearch: (minLength) => `Type at least ${minLength} characters to search.`,
  noResults: () => 'No matching records.',
  loadFailed: () => 'Failed to load data.',
  retry: () => 'Try again',
  selected: (count) => `${count} selected`,
  clearSelection: () => 'Clear selection',
  cancel: () => 'Cancel',
  select: () => 'Select',
};
