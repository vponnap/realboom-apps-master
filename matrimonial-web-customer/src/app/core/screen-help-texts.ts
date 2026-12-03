import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouScreenHelpContent, RouScreenHelpTexts } from 'rou-shared-lib';
import { SCREEN_HELP_KEY_PREFIX, SCREEN_HELP_MAX_STEPS } from './screen-help.constants';

/**
 * The words of the "How this screen works" panel (rou-screen-help), read from this app's i18n files under
 * `customerApp.screenHelp.<screen>`. A screen with no `what` text in the current language shows no panel. Members are
 * called when needed, so a language switch is picked up.
 */
export function screenHelpTexts(): RouScreenHelpTexts {
  const t = inject(TranslateService);
  const lookup = (key: string): string | null => {
    const value = t.instant(key);
    return typeof value === 'string' && value !== key ? value : null;
  };
  return {
    title: () => t.instant(`${SCREEN_HELP_KEY_PREFIX}.title`),
    read: (screen: string): RouScreenHelpContent | null => {
      const base = `${SCREEN_HELP_KEY_PREFIX}.${screen}`;
      const what = lookup(`${base}.what`);
      if (what === null) return null;
      const steps: string[] = [];
      for (let i = 1; i <= SCREEN_HELP_MAX_STEPS; i++) {
        const step = lookup(`${base}.step${i}`);
        if (step !== null) steps.push(step);
      }
      return { what, steps, tip: lookup(`${base}.tip`) ?? '' };
    },
  };
}
