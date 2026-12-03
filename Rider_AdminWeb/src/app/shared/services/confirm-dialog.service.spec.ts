import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { AppDialogService } from './app-dialog-service';
import { ConfirmDialogService } from './confirm-dialog.service';

describe('ConfirmDialogService', () => {
  const dialogs = { confirm: vi.fn(), prompt: vi.fn() };
  let service: ConfirmDialogService;

  beforeEach(() => {
    dialogs.confirm.mockReset().mockReturnValue(of(true));
    dialogs.prompt.mockReset().mockReturnValue(of('  duplicate booking  '));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: AppDialogService, useValue: dialogs }],
    });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      't.title': 'Refund PNR {{pnr}}',
      't.msg': 'Refund {{amount}} to {{user}}',
      'adminShared.buttons.confirm': 'Confirm',
      'adminShared.fields.reason': 'Reason',
    });
    translate.use('en');
    service = TestBed.inject(ConfirmDialogService);
  });

  it('translates keys with params and uses the default confirm button', () => {
    let result: boolean | undefined;
    service.confirm({ titleKey: 't.title', messageKey: 't.msg', params: { pnr: '123', amount: '₹10', user: 'Asha' }, variant: 'danger', icon: 'bi-trash' }).subscribe((v) => (result = v));
    expect(result).toBe(true);
    expect(dialogs.confirm).toHaveBeenCalledWith({
      title: 'Refund PNR 123',
      message: 'Refund ₹10 to Asha',
      variant: 'danger',
      icon: 'bi-trash',
      confirmText: 'Confirm',
      cancelText: undefined,
    });
  });

  it('confirmWithReason asks for a required textarea reason and returns it trimmed', () => {
    let reason: string | null | undefined;
    service.confirmWithReason({ titleKey: 't.title', params: { pnr: '1' } }).subscribe((v) => (reason = v));
    expect(reason).toBe('duplicate booking');
    const arg = dialogs.prompt.mock.calls[0][0];
    expect(arg.field).toEqual({ key: 'reason', label: 'Reason', type: 'textarea', required: true });
  });

  it('confirmWithReason passes a cancel through as null', () => {
    dialogs.prompt.mockReturnValue(of(null));
    let reason: string | null | undefined;
    service.confirmWithReason({ titleKey: 't.title' }).subscribe((v) => (reason = v));
    expect(reason).toBeNull();
  });
});
