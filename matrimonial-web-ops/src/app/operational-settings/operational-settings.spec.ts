import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SETTINGS_UPDATE_PRIVILEGES } from './operational-settings.constants';
import { OperationalSettingsPage } from './operational-settings';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';

describe('OperationalSettingsPage privileges', () => {
  let granted: Set<string>;
  let api: { get: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };

  function create(): OperationalSettingsPage {
    TestBed.configureTestingModule({
      declarations: [OperationalSettingsPage],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        {
          provide: RouPrivilegeAccessService,
          useValue: {
            can: (codes: string | string[]) => [codes].flat().some((code) => granted.has(code)),
            changes$: of(),
          },
        },
      ],
    });
    return TestBed.createComponent(OperationalSettingsPage).componentInstance;
  }

  beforeEach(() => {
    granted = new Set();
    api = { get: vi.fn().mockReturnValue(of({})), put: vi.fn().mockReturnValue(of({})) };
  });

  it('maps every settings card to its own update privilege', () => {
    const codes = Object.values(SETTINGS_UPDATE_PRIVILEGES);
    expect(new Set(codes).size).toBe(codes.length);
  });

  it('does not call the endpoint without the update privilege', () => {
    const page = create();
    page.saveBoost();
    expect(api.put).not.toHaveBeenCalled();
  });

  it('saves only the card whose privilege is held', () => {
    granted.add(SETTINGS_UPDATE_PRIVILEGES.boost);
    const page = create();
    page.saveInterest();
    expect(api.put).not.toHaveBeenCalled();
    page.saveBoost();
    expect(api.put).toHaveBeenCalledTimes(1);
    expect(api.put.mock.calls[0][0]).toBe('/ops/settings/boost');
  });
});
