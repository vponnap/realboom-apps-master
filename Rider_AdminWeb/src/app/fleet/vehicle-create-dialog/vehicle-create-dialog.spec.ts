import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouDocument, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { partial, ROU_DOC_UPLOAD_TEST_PROVIDERS } from '../../../testing/component-test.helpers';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { VehicleCreateDialog } from './vehicle-create-dialog';

describe('VehicleCreateDialog', () => {
  const api = { post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  let backdrop: Subject<void>;
  let keys: Subject<{ key: string }>;
  const ref = { disableClose: false, close: vi.fn(), backdropClick: () => backdrop.asObservable(), keydownEvents: () => keys.asObservable() };
  let fixture: ComponentFixture<VehicleCreateDialog>;
  let c: VehicleCreateDialog;

  beforeEach(async () => {
    backdrop = new Subject<void>();
    keys = new Subject<{ key: string }>();
    api.post.mockReset().mockReturnValue(of({ id: 'veh-1' }));
    notify.success.mockClear();
    notify.error.mockClear();
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    ref.close.mockClear();
    await TestBed.configureTestingModule({
      declarations: [VehicleCreateDialog],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: AppDialogService, useValue: appDialog },
        { provide: MatDialogRef, useValue: ref },
        ...ROU_DOC_UPLOAD_TEST_PROVIDERS,
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(VehicleCreateDialog);
    c = fixture.componentInstance;
    fixture.detectChanges();
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };
  const fill = () => c.form.patchValue({ vehicleNumber: ' ka01ab1234 ', model: ' Dzire ', vendorId: ' v1 ', make: 'Maruti', year: '2021', color: '' });

  it('starts on step 1 with a locked dialog and no changes', () => {
    expect(c.step).toBe(1);
    expect(ref.disableClose).toBe(true);
    expect(c.hasChanges).toBe(false);
    expect(c.progress).toBe(0);
    expect(c.typeKey('BIKE')).toBe('fleet.vehicleTypes.bike');
  });

  it('refuses invalid details and marks fields touched', () => {
    c.submitDetails();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.hasError('vehicleNumber', 'required')).toBe(true);
    expect(c.hasError('missing', 'required')).toBe(false);
    redraw();
    expect(fixture.nativeElement.querySelector('.is-invalid, .invalid-feedback, .text-danger')).not.toBeNull();
  });

  it('creates the vehicle with a normalized payload and moves to documents', () => {
    fill();
    expect(c.hasChanges).toBe(true);
    c.submitDetails();
    expect(api.post).toHaveBeenCalledWith('/admin/vehicles', {
      vehicleNumber: 'KA01AB1234',
      vehicleType: 'CAB_ECONOMY',
      model: 'Dzire',
      vendorId: 'v1',
      make: 'Maruti',
      year: 2021,
      color: null,
    });
    expect(c.vehicleId).toBe('veh-1');
    expect(c.step).toBe(2);
    expect(c.loading).toBe(false);
    expect(c.hasChanges).toBe(false);
    expect(notify.success).toHaveBeenCalledWith('fleet.vehicleCreate.messages.created');
    redraw();
  });

  it('sends zero for an unusable year and a missing id when the server omits it', () => {
    c.form.patchValue({ vehicleNumber: 'A', model: 'B', year: 'abc' });
    api.post.mockReturnValue(of(null));
    c.submitDetails();
    expect((api.post.mock.calls[0][1] as { year: number }).year).toBe(0);
    expect(c.vehicleId).toBe('');
  });

  it('reports create failures with server detail, message, plain message or fallback', () => {
    fill();
    const cases: [unknown, string][] = [
      [{ error: { detail: 'dup' } }, 'dup'],
      [{ error: { message: 'm' } }, 'm'],
      [{ message: 'p' }, 'p'],
      [{}, 'fleet.vehicleCreate.messages.createFailed'],
    ];
    for (const [err, expected] of cases) {
      api.post.mockReturnValue(throwError(() => err));
      c.submitDetails();
      expect(notify.error).toHaveBeenLastCalledWith(expected);
      expect(c.loading).toBe(false);
      expect(c.step).toBe(1);
    }
  });

  it('does not submit while already loading', () => {
    fill();
    c.loading = true;
    c.submitDetails();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('tracks document uploads, progress and labels', () => {
    c.step = 2;
    redraw();
    const doc = partial<RouDocument>({ id: 'd' });
    c.onDocChange('rc', doc);
    c.onDocChange('puc', doc);
    expect(c.uploadedCount).toBe(2);
    expect(c.isDocUploaded('rc')).toBe(true);
    expect(c.progress).toBe(40);
    c.onDocChange('rc', null);
    expect(c.isDocUploaded('rc')).toBe(false);
    expect(c.docCategory('rc')).toBe('vehicle-rc');
    expect(c.getDocLabel('rc')).toBe('fleet.vehicleCreate.docLabels.rc');
    expect(c.getDocLabel('zzz')).toBe('zzz');
    c.onDocRejected('too big');
    expect(notify.error).toHaveBeenCalledWith('too big');
    c.finishDocuments();
    expect(c.step).toBe(3);
    redraw();
  });

  it('styles the wizard steps by progress', () => {
    expect(c.getStepClass(1)).toBe('step-active');
    expect(c.getStepClass(2)).toBe('step-inactive');
    expect(c.getStepLabelClass(1)).toBe('text-primary-wizard');
    expect(c.getStepLabelClass(2)).toBe('text-muted');
    expect(c.getStepIcon({ id: 1, icon: 'bi-x' })).toBe('bi-x');
    c.step = 3;
    expect(c.getStepClass(1)).toBe('step-complete');
    expect(c.getStepLabelClass(1)).toBe('text-success');
    expect(c.getStepIcon({ id: 1, icon: 'bi-x' })).toBe('bi-check-circle-fill');
  });

  it('closes pristine with false, or true once a vehicle exists', () => {
    c.cancel();
    expect(ref.close).toHaveBeenLastCalledWith(false);
    c.vehicleId = 'veh-1';
    c.cancel();
    expect(ref.close).toHaveBeenLastCalledWith(true);
  });

  it('asks before discarding edits and ignores a second prompt', () => {
    fill();
    const pending = new Subject<boolean>();
    appDialog.confirm.mockReturnValue(pending.asObservable());
    c.cancel();
    c.cancel();
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    pending.next(false);
    expect(ref.close).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.cancel();
    expect(ref.close).toHaveBeenCalledWith(false);
  });

  it('routes backdrop and Escape through cancel and guards page unload', () => {
    backdrop.next();
    expect(ref.close).toHaveBeenCalledTimes(1);
    keys.next({ key: 'a' });
    expect(ref.close).toHaveBeenCalledTimes(1);
    keys.next({ key: 'Escape' });
    expect(ref.close).toHaveBeenCalledTimes(2);
    const event = { preventDefault: vi.fn(), returnValue: 'x' } as unknown as BeforeUnloadEvent;
    c.beforeUnload(event);
    expect(event.preventDefault).not.toHaveBeenCalled();
    fill();
    c.beforeUnload(event);
    expect(event.preventDefault).toHaveBeenCalled();
  });
});
