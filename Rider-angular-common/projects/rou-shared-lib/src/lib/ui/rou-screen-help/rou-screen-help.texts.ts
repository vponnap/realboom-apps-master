import { InjectionToken } from '@angular/core';

/** What a screen's help panel shows: what the screen is for, the steps for its usual task and one thing worth knowing. */
export interface RouScreenHelpContent {
  what: string;
  steps: string[];
  tip: string;
}

/**
 * The words RouScreenHelp shows. The consuming app provides ROU_SCREEN_HELP_TEXTS, reading each screen's text from its own
 * translation files (called when needed, so a language switch is picked up). `read` returns null for a screen with no help.
 */
export interface RouScreenHelpTexts {
  /** Heading of the collapsible panel, e.g. "How this screen works". */
  title(): string;
  /** The help of one screen (its key is the `screen` input), or null when it has none. */
  read(screen: string): RouScreenHelpContent | null;
}

export const ROU_SCREEN_HELP_TEXTS = new InjectionToken<RouScreenHelpTexts>('ROU_SCREEN_HELP_TEXTS');

/** Used when an app provides no texts: the panel stays hidden. */
export const ROU_SCREEN_HELP_DEFAULT_TEXTS: RouScreenHelpTexts = {
  title: () => 'How this screen works',
  read: () => null,
};

/** localStorage key prefix remembering that a person closed a screen's help. */
export const ROU_SCREEN_HELP_COLLAPSED_PREFIX = 'rou_help_closed_';
