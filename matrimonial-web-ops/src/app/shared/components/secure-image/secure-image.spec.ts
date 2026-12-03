import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { environment } from '../../../../environments/environment';
import { SecureImage } from './secure-image';

describe('SecureImage', () => {
  let fixture: ComponentFixture<SecureImage>;
  let http: HttpTestingController;
  let create: ReturnType<typeof vi.fn>;
  let revoke: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    create = vi.fn().mockReturnValue('blob:one');
    revoke = vi.fn();
    (URL as unknown as { createObjectURL: unknown }).createObjectURL = create;
    (URL as unknown as { revokeObjectURL: unknown }).revokeObjectURL = revoke;
    TestBed.configureTestingModule({
      declarations: [SecureImage],
      imports: [TranslateModule.forRoot()],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(SecureImage);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function set(inputs: Partial<SecureImage>): void {
    for (const [key, value] of Object.entries(inputs)) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
  }

  it('shows the unavailable placeholder and makes no request without a photo reference', () => {
    set({});
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[role="img"]')).not.toBeNull();
    expect(el.querySelector('img')).toBeNull();
  });

  it('fetches the profile photo as a blob and renders it with the given alt text', async () => {
    set({ profileId: 'p1', photoId: 'ph1', alt: 'Asha' });
    expect(fixture.nativeElement.querySelector('[role="status"]')).not.toBeNull();
    const req = http.expectOne(`${environment.apiUrl}/profiles/p1/photos/ph1`);
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['x']));
    expect(create).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.objectUrl).toBe('blob:one');
    expect(fixture.componentInstance.loading).toBe(false);
    expect(fixture.componentInstance.alt).toBe('Asha');
  });

  it('prefers an explicit path and revokes the previous object url when inputs change', () => {
    set({ path: '/ops/x' });
    http.expectOne(`${environment.apiUrl}/ops/x`).flush(new Blob(['x']));
    create.mockReturnValue('blob:two');
    set({ path: '/ops/y' });
    expect(revoke).toHaveBeenCalledWith('blob:one');
    http.expectOne(`${environment.apiUrl}/ops/y`).flush(new Blob(['y']));
    expect(fixture.componentInstance.objectUrl).toBe('blob:two');
  });

  it('falls back to the placeholder when the image cannot be loaded', async () => {
    set({ profileId: 'p1', photoId: 'ph1' });
    http.expectOne(`${environment.apiUrl}/profiles/p1/photos/ph1`).flush(new Blob([]), { status: 404, statusText: 'Not Found' });
    expect(fixture.componentInstance.loading).toBe(false);
    expect(fixture.componentInstance.objectUrl).toBeNull();
  });

  it('revokes its object url on destroy', () => {
    set({ path: '/ops/x' });
    http.expectOne(`${environment.apiUrl}/ops/x`).flush(new Blob(['x']));
    fixture.destroy();
    expect(revoke).toHaveBeenCalledWith('blob:one');
  });
});
