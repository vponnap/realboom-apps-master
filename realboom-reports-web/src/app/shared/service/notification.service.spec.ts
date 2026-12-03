import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';

import { NotificationService } from './notification.service';

describe('NotificationService (inert chat transport)', () => {
  let service: NotificationService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(NotificationService);
  });

  it('has no chat answer and sending does nothing, as in the original (websocket never connected)', async () => {
    expect(await firstValueFrom(service.chatResponse$)).toBeNull();
    expect(() => service.sendMessageToBackend('hello')).not.toThrow();
  });

  it('generates distinct message ids', () => {
    expect(service.generateId()).not.toBe(service.generateId());
  });
});
