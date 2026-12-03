import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogTexts } from 'rou-shared-lib';

/** The words rou-shared-lib's confirm/prompt dialog shows, in the user's language (translation keys below). */
export function appDialogTexts(): RouAppDialogTexts {
  const t = inject(TranslateService);
  return {
    required: (label) => t.instant('adminShared.validation.required', { field: label }),
    invalidNumber: (label) => t.instant('adminShared.validation.invalidNumber', { field: label }),
    min: (label, min) => t.instant('adminShared.validation.min', { field: label, min }),
    max: (label, max) => t.instant('adminShared.validation.max', { field: label, max }),
    cancel: () => t.instant('adminShared.buttons.cancel'),
    confirm: () => t.instant('adminShared.buttons.ok'),
    working: () => t.instant('adminShared.dialog.working'),
  };
}
