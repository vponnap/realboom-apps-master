import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouScreenHelpContent, RouScreenHelpTexts } from 'rou-shared-lib';
import { SCREEN_HELP_KEY_PREFIX, SCREEN_HELP_MAX_STEPS } from './screen-help.constants';

/** The words rou-shared-lib's "How this screen works" panel shows, in the user's language (adminHelp.* keys). */
export function screenHelpTexts(): RouScreenHelpTexts {
  const t = inject(TranslateService);
  const text = (key: string): string | null => {
    const value = t.instant(key);
    return typeof value === 'string' && value !== key ? value : null;
  };
  return {
    title: () => t.instant(`${SCREEN_HELP_KEY_PREFIX}.title`),
    read: (screen: string): RouScreenHelpContent | null => {
      const base = `${SCREEN_HELP_KEY_PREFIX}.${screen}`;
      const what = text(`${base}.what`);
      if (!what) {
        return null;
      }
      const steps: string[] = [];
      for (let i = 1; i <= SCREEN_HELP_MAX_STEPS; i++) {
        const step = text(`${base}.step${i}`);
        if (step) {
          steps.push(step);
        }
      }
      return { what, steps, tip: text(`${base}.tip`) ?? '' };
    },
  };
}
