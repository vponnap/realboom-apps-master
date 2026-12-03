import { TestBed } from '@angular/core/testing';
import { RouNotificationService } from 'rou-shared-lib';
import { ToastService } from './toast.service';

describe('ToastService', () => {
  let service: ToastService;
  const notifier = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    notifier.success.mockClear();
    notifier.error.mockClear();
    TestBed.configureTestingModule({ providers: [{ provide: RouNotificationService, useValue: notifier }] });
    service = TestBed.inject(ToastService);
  });

  it('raises a success toast with "title: message"', () => {
    service.success('Saved', 'The report was saved');
    expect(notifier.success).toHaveBeenCalledWith('Saved: The report was saved');
  });

  it('raises an error toast with "title: message"', () => {
    service.error('Failed', 'Try again');
    expect(notifier.error).toHaveBeenCalledWith('Failed: Try again');
  });

  it('leaves out an empty part and the text "undefined" that a missing API message turns into', () => {
    service.success('Retrieved', undefined as unknown as string);
    service.error('', 'Only the message');
    service.error('Title', 'undefined');
    expect(notifier.success).toHaveBeenCalledWith('Retrieved');
    expect(notifier.error).toHaveBeenNthCalledWith(1, 'Only the message');
    expect(notifier.error).toHaveBeenNthCalledWith(2, 'Title');
  });
});
