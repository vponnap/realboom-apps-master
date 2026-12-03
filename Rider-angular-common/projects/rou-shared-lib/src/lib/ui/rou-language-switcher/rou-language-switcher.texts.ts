import { InjectionToken } from '@angular/core';

/**
 * The words RouLanguageSwitcher shows. The consuming app provides ROU_LANGUAGE_SWITCHER_TEXTS with
 * its own translated text (each member is called when needed, so a language switch is picked up);
 * without it the English defaults below are used.
 */
export interface RouLanguageSwitcherTexts {
  /** Accessible label / tooltip of the trigger button. */
  change(): string;
  /** Heading of the dropdown list. */
  label(): string;
}

export const ROU_LANGUAGE_SWITCHER_TEXTS = new InjectionToken<RouLanguageSwitcherTexts>('ROU_LANGUAGE_SWITCHER_TEXTS');

export const ROU_LANGUAGE_SWITCHER_DEFAULT_TEXTS: RouLanguageSwitcherTexts = {
  change: () => 'Change language',
  label: () => 'Language',
};
