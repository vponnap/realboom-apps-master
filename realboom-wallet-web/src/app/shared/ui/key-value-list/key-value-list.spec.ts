import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { vi } from 'vitest';
import { KeyValueList } from './key-value-list';

describe('KeyValueList', () => {
  const notifier = { success: vi.fn(), error: vi.fn() };
  const translate = { instant: vi.fn((key: string, p?: { label: string }) => (p ? `${key}:${p.label}` : `t(${key})`)) };
  const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
  let list: KeyValueList;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        { provide: TranslateService, useValue: translate },
        { provide: RouNotificationService, useValue: notifier },
      ],
    });
    list = TestBed.runInInjectionContext(() => new KeyValueList());
  });
  afterEach(() => {
    notifier.success.mockClear();
    notifier.error.mockClear();
    if (original) Object.defineProperty(navigator, 'clipboard', original);
    else Reflect.deleteProperty(navigator, 'clipboard');
    TestBed.resetTestingModule();
  });

  const clipboard = (writeText: () => Promise<void>) => Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });

  it('translates a label key and uses a ready label otherwise', () => {
    expect(list.labelOf({ labelKey: 'k', value: 1 })).toBe('t(k)');
    expect(list.labelOf({ label: 'Plain', value: 1 })).toBe('Plain');
    expect(list.labelOf({ value: 1 })).toBe('');
  });

  it('knows which items have a value', () => {
    expect(list.hasValue({ value: 0 })).toBe(true);
    expect(list.hasValue({ value: 'x' })).toBe(true);
    expect(list.hasValue({ value: '  ' })).toBe(false);
    expect(list.hasValue({ value: null })).toBe(false);
    expect(list.hasValue({ value: undefined })).toBe(false);
  });

  it('copies a value and confirms with a toast', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    clipboard(writeText);
    await list.copy({ label: 'Id', value: 42 });
    expect(writeText).toHaveBeenCalledWith('42');
    expect(notifier.success).toHaveBeenCalledWith('walletAdminShared.toast.copied:Id');
  });

  it('reports a copy that the browser refused', async () => {
    clipboard(() => Promise.reject(new Error('no')));
    document.execCommand = vi.fn(() => false);
    await list.copy({ label: 'Id', value: 'x' });
    expect(notifier.error).toHaveBeenCalledWith('walletAdminShared.toast.copyFailed:Id');
  });

  it('copies nothing for an empty value', async () => {
    await list.copy({ label: 'Id', value: '' });
    expect(notifier.success).not.toHaveBeenCalled();
    expect(notifier.error).not.toHaveBeenCalled();
  });
});
