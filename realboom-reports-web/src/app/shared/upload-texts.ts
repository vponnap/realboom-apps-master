import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouUploadTexts, rouUploadTextsFrom } from 'rou-shared-lib';


/** The words rou-shared-lib's upload components (rou-file-drop, rou-doc-upload, rou-multi-doc-upload) show, read from `reports.common.upload.*`. */
export function uploadTexts(): RouUploadTexts {
  const t = inject(TranslateService);
  return rouUploadTextsFrom((key, params) => t.instant(key, params), 'reports.common.upload');
}
