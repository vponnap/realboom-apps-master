import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { describe, expect, it } from 'vitest';

import { HOST_ACCESS_TOKEN_KEY, HOST_USER_KEY } from '../shared/services/host-session.constants';
import { SessionRequired } from './session-required';

describe('SessionRequired', () => {
  it('tells the developer which host localStorage keys to set', () => {
    TestBed.configureTestingModule({ declarations: [SessionRequired], imports: [TranslateModule.forRoot()] });
    const fixture = TestBed.createComponent(SessionRequired);
    fixture.detectChanges();
    const codes = Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('code')).map((c) => c.textContent);
    expect(codes).toEqual([HOST_ACCESS_TOKEN_KEY, HOST_USER_KEY]);
  });
});
