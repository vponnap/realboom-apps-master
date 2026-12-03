import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { MatchDigest } from './match-digest';
import { MATCH_DIGEST_I18N } from './match-digest.constants';

describe('MatchDigest send', () => {
  let api: { post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };

  function create(): MatchDigest {
    TestBed.configureTestingModule({
      declarations: [MatchDigest],
      imports: [TranslateModule.forRoot()],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(new PrivilegeStub('all')),
      ],
    });
    return TestBed.createComponent(MatchDigest).componentInstance;
  }

  beforeEach(() => {
    api = { post: vi.fn().mockReturnValue(of({ profilesConsidered: 9, digestsSent: 4 })) };
    confirm = vi.fn().mockReturnValue(of(''));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('keeps the result and toasts the count after confirmation', () => {
    const page = create();
    page.send();
    expect(page.lastResult).toEqual({ profilesConsidered: 9, digestsSent: 4 });
    expect(page.sending).toBe(false);
    expect(toast.success).toHaveBeenCalledWith(`${MATCH_DIGEST_I18N}toast.sent`);
  });

  it('does nothing when the confirmation is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const page = create();
    page.send();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('toasts and stops sending when the run fails', () => {
    api.post.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    page.send();
    expect(toast.error).toHaveBeenCalledWith(`${MATCH_DIGEST_I18N}toast.failed`);
    expect(page.sending).toBe(false);
    expect(page.lastResult).toBeNull();
  });
});
