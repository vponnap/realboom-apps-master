import { Component, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { MatchDigestSummary } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { MATCH_DIGEST_I18N } from './match-digest.constants';

@Component({
  selector: 'app-match-digest',
  standalone: false,
  templateUrl: './match-digest.html',
  styleUrl: './match-digest.scss',
})
export class MatchDigest {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  sending = false;
  lastResult: MatchDigestSummary | null = null;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  send(): void {
    if (!this.access.can('MATRIMONY_MATCH_DIGEST_SEND')) return;
    this.appDialog
      .confirm({
        icon: 'bi-envelope-paper',
        title: this.translate.instant(`${MATCH_DIGEST_I18N}confirm.title`),
        message: this.translate.instant(`${MATCH_DIGEST_I18N}confirm.message`),
        confirmLabel: this.translate.instant(`${MATCH_DIGEST_I18N}confirm.confirmLabel`),
      })
      .subscribe((confirmed) => {
        if (confirmed === null) return;
        this.sending = true;
        this.api.post<MatchDigestSummary>('/ops/matchmaking/digests/send').subscribe({
          next: (result) => {
            this.sending = false;
            this.lastResult = result;
            this.toast.success(
              this.translate.instant(`${MATCH_DIGEST_I18N}toast.sent`, { count: result.digestsSent }),
            );
          },
          error: () => {
            this.sending = false;
            this.toast.error(this.translate.instant(`${MATCH_DIGEST_I18N}toast.failed`));
          },
        });
      });
  }
}
