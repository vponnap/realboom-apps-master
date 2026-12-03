import { Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { TestBed } from '@angular/core/testing';
import { RouDocument } from 'rou-shared-lib';
import { partial } from '../../../testing/component-test.helpers';
import { NotificationService } from '../../shared/services/notification-service';
import { DOC_REQUIREMENTS } from './vendor-documents.constants';
import { VendorDocuments } from './vendor-documents';

describe('VendorDocuments', () => {
  const router = { getCurrentNavigation: vi.fn(), navigate: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const doc = partial<RouDocument>({ id: 'd1' });
  let scroll: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    router.getCurrentNavigation.mockReset().mockReturnValue(null);
    router.navigate.mockReset();
    notify.success.mockReset();
    notify.error.mockReset();
    sessionStorage.clear();
    history.replaceState(null, '');
    scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  afterEach(() => {
    scroll.mockRestore();
    sessionStorage.clear();
    history.replaceState(null, '');
  });

  function create(): VendorDocuments {
    return new VendorDocuments(router as unknown as Router, notify as unknown as NotificationService, TestBed.inject(TranslateService));
  }

  it('takes the vendor id from the navigation state', () => {
    router.getCurrentNavigation.mockReturnValue({ extras: { state: { vendor_id: 'nav1' } } });
    const c = create();
    c.ngOnInit();
    expect(c.vendorId).toBe('nav1');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('falls back to history state, then to session storage', () => {
    history.replaceState({ vendor_id: 'hist1' }, '');
    const c = create();
    c.ngOnInit();
    expect(c.vendorId).toBe('hist1');

    history.replaceState(null, '');
    sessionStorage.setItem('railcab_vendor_application_id', 'sess1');
    const d = create();
    d.ngOnInit();
    expect(d.vendorId).toBe('sess1');
  });

  it('sends the user to registration when no vendor id is known', () => {
    const c = create();
    c.ngOnInit();
    expect(c.vendorId).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/vendor/register']);
  });

  it('tracks uploads, progress and missing documents', () => {
    const c = create();
    expect(c.categoryFor('pan_card')).toBe('vendor-pan_card');
    expect(c.uploadedCount).toBe(0);
    expect(c.progressPercent).toBe(0);
    expect(c.allUploaded).toBe(false);
    expect(c.missingDocs).toHaveLength(DOC_REQUIREMENTS.length);
    c.onChange('pan_card', doc);
    expect(c.hasFile('pan_card')).toBe(true);
    expect(c.uploadedCount).toBe(1);
    expect(c.progressPercent).toBe(20);
    expect(c.isMissing('gst_cert')).toBe(false);
    c.attemptedSubmit = true;
    expect(c.isMissing('gst_cert')).toBe(true);
    expect(c.isMissing('pan_card')).toBe(false);
    c.onChange('pan_card', null);
    expect(c.hasFile('pan_card')).toBe(false);
  });

  it('shows rejected file messages as errors', () => {
    create().onRejected('too big');
    expect(notify.error).toHaveBeenCalledWith('too big');
  });

  it('refuses to submit without a vendor id', () => {
    const c = create();
    c.onSubmit();
    expect(c.attemptedSubmit).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.documents.toast.missingVendorId');
    expect(router.navigate).toHaveBeenCalledWith(['/vendor/register']);
  });

  it('refuses to submit while documents are missing', () => {
    const c = create();
    c.vendorId = 'v1';
    c.onChange('pan_card', doc);
    c.onSubmit();
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.documents.toast.uploadAll');
    expect(c.isSuccess).toBe(false);
  });

  it('completes when every document is uploaded and clears the stored application id', () => {
    sessionStorage.setItem('railcab_vendor_application_id', 'v1');
    const c = create();
    c.vendorId = 'v1';
    DOC_REQUIREMENTS.forEach((d) => c.onChange(d.id, doc));
    expect(c.allUploaded).toBe(true);
    c.onSubmit();
    expect(c.isSuccess).toBe(true);
    expect(notify.success).toHaveBeenCalledWith('adminVendorPortal.documents.toast.success');
    expect(sessionStorage.getItem('railcab_vendor_application_id')).toBeNull();
    expect(scroll).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' });
  });
});
