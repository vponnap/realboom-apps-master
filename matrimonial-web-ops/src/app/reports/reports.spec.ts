import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { Reports } from './reports';
import { REPORTS_PRIVILEGES } from './reports.constants';

describe('Reports privilege gating', () => {
  let granted: Set<string>;
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let appDialog: { confirm: ReturnType<typeof vi.fn>; confirmWithSelection: ReturnType<typeof vi.fn> };

  function create(): Reports {
    const access = {
      can: (codes: string | readonly string[]) =>
        (Array.isArray(codes) ? codes : [codes as string]).some((code) => granted.has(code)),
    };
    TestBed.configureTestingModule({
      declarations: [Reports],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    return TestBed.createComponent(Reports).componentInstance;
  }

  beforeEach(() => {
    granted = new Set();
    api = {
      get: vi.fn(() => of({ content: [], last: true, totalElements: 0 })),
      post: vi.fn(() => of(undefined)),
    };
    appDialog = { confirm: vi.fn(() => of(null)), confirmWithSelection: vi.fn(() => of(null)) };
  });

  afterEach(() => TestBed.resetTestingModule());

  it('hides the actions column when the user holds neither action privilege', () => {
    expect(create().canActOnRows).toBe(false);
  });

  it('shows the actions column when either privilege is held', () => {
    granted.add(REPORTS_PRIVILEGES.dismiss);
    expect(create().canActOnRows).toBe(true);
  });

  it('does not open the dismiss or action dialogs without the privilege', () => {
    const component = create();
    component.dismiss({ id: 'r1' } as never);
    component.takeAction({ id: 'r1' } as never);
    expect(appDialog.confirm).not.toHaveBeenCalled();
    expect(appDialog.confirmWithSelection).not.toHaveBeenCalled();
  });

  it('opens the dismiss dialog when MATRIMONY_REPORT_DISMISS is held', () => {
    granted.add(REPORTS_PRIVILEGES.dismiss);
    create().dismiss({ id: 'r1' } as never);
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
  });
});
