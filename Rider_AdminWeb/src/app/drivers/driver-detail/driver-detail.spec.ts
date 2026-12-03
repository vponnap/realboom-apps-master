import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { PrivilegeStub, ROU_DOC_UPLOAD_TEST_PROVIDERS, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { OnboardingRuntimeService } from '../driver-onboarding/onboarding-runtime.service';
import { DriverFranchiseLinkService } from '../driver-franchise-link.service';
import { Driver } from '../drivers.models';
import { DriverDetailPage } from './driver-detail';

const LINK_PRIVILEGES = ['DRIVER_ONBOARDING_FRANCHISE_LIST', 'FRANCHISE_ADMIN_DRIVER_CREATE', 'FRANCHISE_ADMIN_DRIVER_DELETE'];
const OPTIONS = [
  { franchiseId: 'f1', code: 'RBM-00001', name: 'RBM-00001', cityId: 'c1', cityName: 'Hyderabad' },
  { franchiseId: 'f2', code: 'RBM-00002', name: '', cityId: null, cityName: null },
];

const raw = (status = 'UNDER_REVIEW'): Driver =>
  partial<Driver>({ id: 'd1', fullName: 'Asha', phone: '90', status, documents: [{ documentType: 'aadhaar_front', documentUrl: 'https://x/a.png' }] as never });

describe('DriverDetailPage', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const dialog = { confirm: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const errors = { toError: vi.fn((e: unknown) => e as { status: number }), messageFor: vi.fn(() => 'failed') };
  const onboarding = { getDriverFranchiseOptions: vi.fn() };
  const link = { link: vi.fn(), unlink: vi.fn() };
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let access: PrivilegeStub;

  beforeEach(async () => {
    onboarding.getDriverFranchiseOptions.mockReset().mockReturnValue(of(OPTIONS));
    link.link.mockReset().mockReturnValue(of({ memberId: 'm1', franchiseId: 'f1', userId: 'd1', created: true }));
    link.unlink.mockReset().mockReturnValue(of(undefined));
    access = new PrivilegeStub(['ADMIN_DRIVER_SUSPEND', 'ADMIN_DRIVER_REACTIVATE', 'ADMIN_DRIVER_APPROVE', 'ADMIN_DRIVER_REJECT']);
    params = new BehaviorSubject(convertToParamMap({ id: 'd1' }));
    api.get.mockReset().mockReturnValue(of(raw()));
    api.post.mockReset().mockReturnValue(of({}));
    dialog.confirm.mockReset().mockReturnValue(of(true));
    notify.success.mockClear();
    notify.error.mockClear();
    await TestBed.configureTestingModule({
      declarations: [DriverDetailPage],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), SharedUiModule, RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        ...ROU_DOC_UPLOAD_TEST_PROVIDERS,
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: dialog },
        { provide: NotificationService, useValue: notify },
        { provide: ApiErrorService, useValue: errors },
        { provide: ActivatedRoute, useValue: { paramMap: params } },
        { provide: RouPrivilegeAccessService, useValue: access },
        { provide: OnboardingRuntimeService, useValue: onboarding },
        { provide: DriverFranchiseLinkService, useValue: link },
      ],
    }).compileComponents();
  });

  function create(): DriverDetailPage {
    const fixture = TestBed.createComponent(DriverDetailPage);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads and normalizes the driver, exposing documents', () => {
    const c = create();
    expect(api.get).toHaveBeenCalledWith('/admin/drivers/d1');
    expect(c.driverId).toBe('d1');
    expect(c.driver?.fullName).toBe('Asha');
    expect(c.kycPending).toBe(true);
    expect(c.documents.map(([k]) => k)).toEqual(['aadhaar']);
    expect(c.documentLink(c.documents[0][1])).toBe('https://x/a.png');
    expect(c.documentLink(partial({ preview_url: 'p' }))).toBe('p');
    expect(c.documentLink(partial({ storage_url: 's' }))).toBe('s');
    expect(c.documentLink(partial({}))).toBe('');
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
  });

  it('flags not found for 404 and shows a message for other failures; refresh keeps working', () => {
    api.get.mockReturnValue(throwError(() => ({ status: 404 })));
    const c = create();
    expect(c.notFound).toBe(true);
    expect(c.errorMessage).toBe('');
    api.get.mockReturnValue(throwError(() => ({ status: 500 })));
    c.load();
    expect(c.notFound).toBe(false);
    expect(c.errorMessage).toBe('failed');
    api.get.mockReturnValue(of(raw('ACTIVE')));
    c.load();
    expect(c.driver?.status).toBe('ACTIVE');
    expect(c.kycPending).toBe(false);
  });

  it('does not load without an id', () => {
    params.next(convertToParamMap({}));
    create();
    expect(api.get).not.toHaveBeenCalled();
  });

  it('approves a pending driver once; rejects only with notes', () => {
    const c = create();
    c.reject();
    expect(api.post).not.toHaveBeenCalled();
    c.reviewNotes = ' bad docs ';
    c.reject();
    expect(api.post).toHaveBeenCalledWith('/admin/drivers/d1/reject', { reason: ' bad docs ' });
    expect(c.reviewNotes).toBe('');
    c.approve();
    expect(api.post).toHaveBeenLastCalledWith('/admin/drivers/d1/approve');
    expect(notify.success).toHaveBeenCalledWith('adminDrivers.toast.approved');
    expect(c.acting).toBe(false);
  });

  it('ignores approve and reject when the driver is not pending or an action is running', () => {
    api.get.mockReturnValue(of(raw('ACTIVE')));
    const c = create();
    c.approve();
    c.reviewNotes = 'x';
    c.reject();
    expect(api.post).not.toHaveBeenCalled();
    c.detail = { driver: raw() };
    c.acting = true;
    c.approve();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('reports action failures with the server detail or a fallback', () => {
    const c = create();
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'nope' } })));
    c.approve();
    expect(notify.error).toHaveBeenLastCalledWith('nope');
    api.post.mockReturnValue(throwError(() => ({})));
    c.approve();
    expect(notify.error).toHaveBeenLastCalledWith('adminDrivers.toast.approveFailed');
  });

  it('suspends and activates only after confirmation', () => {
    const c = create();
    c.suspend();
    expect(api.post).toHaveBeenLastCalledWith('/admin/drivers/d1/suspend', { reason: expect.any(String) });
    c.activate();
    expect(api.post).toHaveBeenLastCalledWith('/admin/drivers/d1/reactivate');
    expect(api.post).toHaveBeenCalledTimes(2);
    dialog.confirm.mockReturnValue(of(false));
    c.suspend();
    expect(api.post).toHaveBeenCalledTimes(2);
    c.acting = true;
    dialog.confirm.mockClear();
    c.suspend();
    expect(dialog.confirm).not.toHaveBeenCalled();
  });

  it('shows approve, reject and status actions only for granted privileges', () => {
    const fixture = TestBed.createComponent(DriverDetailPage);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const count = (): number => root.querySelectorAll('button').length;
    const before = count();
    expect(before).toBeGreaterThan(0);
    access.grant(['ADMIN_DRIVER_APPROVE']);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    const approveOnly = count();
    expect(approveOnly).toBeLessThan(before);
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(count()).toBeLessThan(approveOnly);
  });

  describe('franchise link', () => {
    it('neither loads franchises nor offers the card without the privileges', () => {
      const c = create();
      expect(c.canLinkFranchise).toBe(false);
      expect(c.canUnlinkFranchise).toBe(false);
      expect(onboarding.getDriverFranchiseOptions).not.toHaveBeenCalled();
      c.selectedFranchiseId = 'f1';
      c.linkToFranchise();
      c.removeFromFranchise();
      expect(link.link).not.toHaveBeenCalled();
      expect(link.unlink).not.toHaveBeenCalled();
    });

    it('needs the franchise list privilege as well as link or remove', () => {
      access.grant(['FRANCHISE_ADMIN_DRIVER_CREATE', 'FRANCHISE_ADMIN_DRIVER_DELETE']);
      const c = create();
      expect(c.canLinkFranchise).toBe(false);
      access.grant(['DRIVER_ONBOARDING_FRANCHISE_LIST', 'FRANCHISE_ADMIN_DRIVER_DELETE']);
      expect(c.canLinkFranchise).toBe(false);
      expect(c.canUnlinkFranchise).toBe(true);
    });

    it('shows link and remove buttons only for their own privilege', () => {
      access.grant(LINK_PRIVILEGES);
      const fixture = TestBed.createComponent(DriverDetailPage);
      fixture.detectChanges();
      const root = fixture.nativeElement as HTMLElement;
      const labels = (): string[] => Array.from(root.querySelectorAll('button')).map((b) => b.textContent?.trim() ?? '');
      expect(labels()).toContain('adminDrivers.franchiseLink.link');
      expect(labels()).toContain('adminDrivers.franchiseLink.unlink');
      access.grant(['DRIVER_ONBOARDING_FRANCHISE_LIST', 'FRANCHISE_ADMIN_DRIVER_CREATE']);
      fixture.changeDetectorRef.markForCheck();
      fixture.detectChanges();
      expect(labels()).toContain('adminDrivers.franchiseLink.link');
      expect(labels()).not.toContain('adminDrivers.franchiseLink.unlink');
    });

    it('loads the franchise options and labels them by city and code', () => {
      access.grant(LINK_PRIVILEGES);
      const c = create();
      expect(c.franchiseOptions).toEqual(OPTIONS);
      expect(c.franchiseLabel(OPTIONS[0])).toBe('Hyderabad · RBM-00001');
      expect(c.franchiseLabel(OPTIONS[1])).toBe('RBM-00002');
      onboarding.getDriverFranchiseOptions.mockReturnValue(throwError(() => ({ status: 500 })));
      c.loadFranchiseOptions();
      expect(c.franchisesFailed).toBe(true);
      expect(c.franchiseOptions).toEqual([]);
    });

    it('links the driver (by their user id) to the chosen franchise after confirmation', () => {
      access.grant(LINK_PRIVILEGES);
      const c = create();
      c.linkToFranchise();
      expect(dialog.confirm).not.toHaveBeenCalled();
      c.selectedFranchiseId = 'f1';
      c.linkToFranchise();
      expect(link.link).toHaveBeenCalledWith('f1', 'd1', { name: 'Asha', phone: '90', email: undefined });
      expect(notify.success).toHaveBeenLastCalledWith('adminDrivers.franchiseLink.toast.linked');
      link.link.mockReturnValue(of({ memberId: 'm1', franchiseId: 'f1', userId: 'd1', created: false }));
      c.linkToFranchise();
      expect(notify.success).toHaveBeenLastCalledWith('adminDrivers.franchiseLink.toast.alreadyLinked');
      dialog.confirm.mockReturnValue(of(false));
      c.linkToFranchise();
      expect(link.link).toHaveBeenCalledTimes(2);
      expect(c.acting).toBe(false);
    });

    it('explains a driver of another franchise and other link failures', () => {
      access.grant(LINK_PRIVILEGES);
      const c = create();
      c.selectedFranchiseId = 'f1';
      link.link.mockReturnValue(throwError(() => ({ status: 409 })));
      c.linkToFranchise();
      expect(notify.error).toHaveBeenLastCalledWith('adminDrivers.franchiseLink.toast.otherFranchise');
      link.link.mockReturnValue(throwError(() => ({ status: 500 })));
      c.linkToFranchise();
      expect(errors.messageFor).toHaveBeenLastCalledWith({ status: 500 }, 'adminDrivers.franchiseLink.toast.linkFailed');
      expect(c.acting).toBe(false);
    });

    it('removes the driver from the chosen franchise after confirmation and explains failures', () => {
      access.grant(LINK_PRIVILEGES);
      const c = create();
      c.selectedFranchiseId = 'f2';
      c.removeFromFranchise();
      expect(link.unlink).toHaveBeenCalledWith('f2', 'd1');
      expect(notify.success).toHaveBeenLastCalledWith('adminDrivers.franchiseLink.toast.unlinked');
      link.unlink.mockReturnValue(throwError(() => ({ status: 404 })));
      c.removeFromFranchise();
      expect(notify.error).toHaveBeenLastCalledWith('adminDrivers.franchiseLink.toast.notInFranchise');
      link.unlink.mockReturnValue(throwError(() => ({ status: 503 })));
      c.removeFromFranchise();
      expect(errors.messageFor).toHaveBeenLastCalledWith({ status: 503 }, 'adminDrivers.franchiseLink.toast.unlinkFailed');
      c.selectedFranchiseId = 'unknown';
      link.unlink.mockClear();
      c.removeFromFranchise();
      expect(link.unlink).not.toHaveBeenCalled();
    });
  });
});
