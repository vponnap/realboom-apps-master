import { TestBed } from '@angular/core/testing';
import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { vi } from 'vitest';
import { IDLE_TIMEOUT_I18N } from '../../constants/idle-timeout.constants';
import { IdleTimeoutDialog, IdleTimeoutDialogData } from './idle-timeout-dialog';

describe('IdleTimeoutDialog', () => {
  const ref = { close: vi.fn() };
  afterEach(() => {
    ref.close.mockClear();
    TestBed.resetTestingModule();
  });

  function create(data: IdleTimeoutDialogData): IdleTimeoutDialog {
    TestBed.configureTestingModule({
      providers: [
        { provide: DialogRef, useValue: ref },
        { provide: DIALOG_DATA, useValue: data },
      ],
    });
    return TestBed.runInInjectionContext(() => new IdleTimeoutDialog());
  }

  it('is a warning in warning mode and closes with the user choice', () => {
    const d = create({ mode: 'warning' });
    expect(d.isWarning).toBe(true);
    expect(d.i18n).toBe(IDLE_TIMEOUT_I18N);
    d.stay();
    expect(ref.close).toHaveBeenLastCalledWith('stay');
    d.logout();
    expect(ref.close).toHaveBeenLastCalledWith('logout');
  });

  it('is a plain notice once expired, dismissed without a choice', () => {
    const d = create({ mode: 'expired' });
    expect(d.isWarning).toBe(false);
    d.dismiss();
    expect(ref.close).toHaveBeenCalledWith();
  });
});
