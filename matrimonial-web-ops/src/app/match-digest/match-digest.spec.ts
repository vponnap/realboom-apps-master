import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { MatchDigest } from './match-digest';

describe('MatchDigest privilege gating', () => {
  const api = { post: vi.fn() };
  let granted: boolean;

  beforeEach(async () => {
    granted = false;
    api.post.mockReset().mockReturnValue(of({ profilesConsidered: 1, digestsSent: 1 }));
    await TestBed.configureTestingModule({
      declarations: [MatchDigest],
      imports: [TranslateModule.forRoot()],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: RouPrivilegeAccessService, useValue: { can: () => granted } },
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm: () => of(true) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    }).compileComponents();
  });

  it('does not call the send endpoint without MATRIMONY_MATCH_DIGEST_SEND', () => {
    TestBed.createComponent(MatchDigest).componentInstance.send();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('sends when the privilege is held', () => {
    granted = true;
    TestBed.createComponent(MatchDigest).componentInstance.send();
    expect(api.post).toHaveBeenCalledWith('/ops/matchmaking/digests/send');
  });
});
