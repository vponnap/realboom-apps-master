import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminClassCommissions } from './class-commissions';
import { ClassCommission } from './class-commissions.models';
import { TrainCommissionService } from './class-commissions.service';

function rule(id: number, type: 'flat' | 'percentage' = 'flat', over: Partial<ClassCommission> = {}): ClassCommission {
  return {
    id, class_code: `C${id}`, commission_type: type, commission_value: type === 'percentage' ? 10 : null,
    commission_amount: type === 'percentage' ? null : { code: 'INR', value: 10 }, description: null, updated_at: null, ...over,
  };
}

describe('TrainAdminClassCommissions', () => {
  const service = { list: vi.fn(), create: vi.fn(), update: vi.fn(), remove: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'boom'), notify: vi.fn() };
  const notifier = { success: vi.fn() };
  let granted: string[];
  let canManage: boolean;
  const changes = new Subject<void>();

  beforeEach(async () => {
    vi.useFakeTimers();
    granted = ['TRAIN_ADMIN_COMMISSION_UPDATE', 'TRAIN_ADMIN_COMMISSION_DELETE', 'TRAIN_ADMIN_COMMISSION_CREATE'];
    canManage = true;
    service.list.mockReset().mockReturnValue(of([rule(1), rule(2, 'percentage')]));
    service.create.mockReset().mockReturnValue(of(rule(3)));
    service.update.mockReset().mockReturnValue(of(undefined));
    service.remove.mockReset().mockReturnValue(of(undefined));
    errors.messageFor.mockClear();
    errors.notify.mockClear();
    notifier.success.mockClear();
    await TestBed.configureTestingModule({
      declarations: [TrainAdminClassCommissions],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), SharedUiModule, RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: TrainCommissionService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: AuthService, useValue: { canAccess: () => canManage } },
        {
          provide: RouPrivilegeAccessService,
          useValue: { changes$: changes, can: (c: string | readonly string[]) => (Array.isArray(c) ? c : [c]).some((x) => granted.includes(x as string)) },
        },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminClassCommissions {
    const fixture = TestBed.createComponent(TrainAdminClassCommissions);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads rules, builds stat cards and renders columns', () => {
    const c = create();
    expect(c.rows).toHaveLength(2);
    expect(c.statCards.length).toBeGreaterThan(0);
    expect(c.statCards[0].value).toBe(2);
    expect(c.columns.find((x) => x.key === 'commission_value')?.render?.(rule(1, 'percentage'))).toContain('%');
    expect(c.columns.find((x) => x.key === 'commission_value')?.render?.(rule(1))).toContain('10.00');
    // a legacy server sent a flat amount as a bare commission_value
    expect(c.columns.find((x) => x.key === 'commission_value')?.render?.(rule(1, 'flat', { commission_amount: null, commission_value: 7 }))).toContain('7.00');
    expect(c.columns.find((x) => x.key === 'description')?.render?.(rule(1))).toBe('adminShared.fields.none');
    expect(c.columns.find((x) => x.key === 'description')?.render?.(rule(1, 'flat', { description: 'hi' }))).toBe('hi');
    expect(c.typeLabel('weird')).toBe('weird');
    expect(c.typeLabel('flat')).toBeTruthy();
  });

  it('shows a load error message', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('boom');
    expect(c.loading).toBe(false);
  });

  it('creates a rule through the form and reloads', () => {
    const c = create();
    c.openCreate();
    expect(c.formOpen).toBe(true);
    c.submit();
    expect(service.create).not.toHaveBeenCalled();
    c.form.patchValue({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: 5 }, description: ' note ' });
    c.submit();
    expect(service.create).toHaveBeenCalledWith({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: 5 }, description: 'note' });
    expect(notifier.success).toHaveBeenCalled();
    expect(c.formOpen).toBe(false);
    expect(service.list).toHaveBeenCalledTimes(2);
  });

  it('rejects a value above the class cap', () => {
    const c = create();
    c.openCreate();
    c.form.patchValue({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: 999 } });
    expect(c.form.controls.commission_amount.hasError('maxValue')).toBe(true);
    expect(c.maxValue).toBe(20);
    c.form.patchValue({ commission_type: 'percentage', commission_value: 15 });
    expect(c.form.controls.commission_value.valid).toBe(true);
    expect(c.form.controls.commission_amount.valid).toBe(true); // the flat amount is not checked for a percentage
  });

  it('sends a percentage as commission_value and needs only the value of the chosen type', () => {
    const c = create();
    c.openCreate();
    c.form.patchValue({ class_code: '3A', commission_type: 'percentage', commission_value: null, commission_amount: { code: 'INR', value: 5 } });
    expect(c.form.controls.commission_value.hasError('required')).toBe(true);
    expect(c.valueControl).toBe(c.form.controls.commission_value);
    c.form.patchValue({ commission_value: 12 });
    c.submit();
    expect(service.create).toHaveBeenCalledWith({ class_code: '3A', commission_type: 'percentage', commission_value: 12 });
    c.openCreate();
    c.form.patchValue({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: null } });
    expect(c.form.controls.commission_amount.hasError('required')).toBe(true);
    expect(c.valueControl).toBe(c.form.controls.commission_amount);
  });

  it('reports a create failure on the form', () => {
    service.create.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.openCreate();
    c.form.patchValue({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: 5 } });
    c.submit();
    expect(c.formError).toBe('boom');
    expect(c.saving).toBe(false);
  });

  it('edit with no change just closes; with a change asks for a reason first', () => {
    const c = create();
    c.openEdit(rule(1, 'flat', { class_code: 'SL' }));
    expect(c.isEdit).toBe(true);
    c.submit();
    expect(c.formOpen).toBe(false);
    expect(c.pendingEdit).toBeNull();

    c.openEdit(rule(1, 'flat', { class_code: 'SL' }));
    expect(c.form.controls.commission_amount.value).toEqual({ code: 'INR', value: 10 });
    c.form.patchValue({ commission_amount: { code: 'INR', value: 12 } });
    c.submit();
    expect(c.pendingEdit?.patch).toEqual({ commission_amount: { code: 'INR', value: 12 } });
    c.confirmEdit();
    expect(c.reasonMissing).toBe(true);
    expect(service.update).not.toHaveBeenCalled();
    c.reason.setValue(' fee change ');
    c.confirmEdit();
    expect(service.update).toHaveBeenCalledWith(1, { commission_amount: { code: 'INR', value: 12 }, reason: 'fee change' });
    expect(c.pendingEdit).toBeNull();
  });

  it('keeps the edit open when the update fails and can cancel the confirmation', () => {
    service.update.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.openEdit(rule(1, 'flat', { class_code: 'SL' }));
    c.form.patchValue({ commission_amount: { code: 'INR', value: 12 } });
    c.submit();
    c.reason.setValue('why');
    c.confirmEdit();
    expect(c.formError).toBe('boom');
    c.cancelEditConfirm();
    expect(c.pendingEdit).toBeNull();
    c.confirmEdit();
    expect(service.update).toHaveBeenCalledTimes(1);
  });

  it('deletes after inline confirmation and handles failures', () => {
    const c = create();
    c.confirmRemove();
    expect(service.remove).not.toHaveBeenCalled();
    c.requestRemove(rule(1));
    c.cancelRemove();
    expect(c.pendingDelete).toBeNull();
    c.requestRemove(rule(1));
    c.confirmRemove();
    expect(service.remove).toHaveBeenCalledWith(1);
    expect(notifier.success).toHaveBeenCalled();
    service.remove.mockReturnValue(throwError(() => new Error('x')));
    c.requestRemove(rule(2));
    c.confirmRemove();
    expect(errors.notify).toHaveBeenCalled();
  });

  it('closeForm is blocked while saving and restores focus later', () => {
    const c = create();
    c.openCreate();
    c.saving = true;
    c.closeForm();
    expect(c.formOpen).toBe(true);
    c.saving = false;
    c.closeForm();
    vi.runAllTimers();
    expect(c.formOpen).toBe(false);
  });

  it('shows row actions only for the granted privileges', () => {
    const fixture = TestBed.createComponent(TrainAdminClassCommissions);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(fixture.componentInstance.showActions).toBe(true);
    expect(root.querySelector('.bi-pencil')).not.toBeNull();
    expect(root.querySelector('.bi-trash')).not.toBeNull();

    granted = ['TRAIN_ADMIN_COMMISSION_UPDATE'];
    changes.next();
    fixture.componentInstance.load();
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(root.querySelector('.bi-pencil')).not.toBeNull();
    expect(root.querySelector('.bi-trash')).toBeNull();

    granted = [];
    expect(fixture.componentInstance.showActions).toBe(false);
    canManage = false;
    expect(fixture.componentInstance.canManage).toBe(false);
  });
});
