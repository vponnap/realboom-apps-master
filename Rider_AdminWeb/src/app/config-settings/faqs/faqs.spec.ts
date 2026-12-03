import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, pageOf, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { ConfigCitiesService } from '../cities/cities.service';
import { ConfigFaqs } from './faqs';
import { FaqView } from './faqs.models';
import { ConfigFaqsService } from './faqs.service';

const faq = (id: number, over: Partial<FaqView> = {}): FaqView =>
  partial<FaqView>({ id, question: `Q${id}`, answer: 'A  long\nanswer', audience: 'ALL', language: 'en', cityCode: null, displayOrder: id, active: true, ...over });

describe('ConfigFaqs', () => {
  const service = { list: vi.fn(), create: vi.fn(), update: vi.fn(), setActive: vi.fn(), remove: vi.fn() };
  const cities = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn(), fieldErrorsFor: vi.fn((): { field: string; message: string }[] => []) };
  const notifier = { success: vi.fn() };
  let access: PrivilegeStub;

  beforeEach(async () => {
    vi.useFakeTimers();
    access = new PrivilegeStub(['CONFIG_FAQ_CREATE', 'CONFIG_FAQ_UPDATE', 'CONFIG_FAQ_DELETE']);
    service.list.mockReset().mockReturnValue(of(pageOf([faq(1), faq(2, { active: false, audience: 'WEIRD', cityCode: 'BLR' })], 2)));
    service.create.mockReset().mockReturnValue(of(faq(3)));
    service.update.mockReset().mockReturnValue(of(faq(1)));
    service.setActive.mockReset().mockReturnValue(of(faq(1)));
    service.remove.mockReset().mockReturnValue(of(undefined));
    cities.list.mockReset().mockReturnValue(of([{ code: 'BLR' }, { code: 'DEL' }]));
    errors.notify.mockClear();
    errors.fieldErrorsFor.mockReset().mockReturnValue([]);
    notifier.success.mockClear();
    await TestBed.configureTestingModule({
      declarations: [ConfigFaqs],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ConfigFaqsService, useValue: service },
        { provide: ConfigCitiesService, useValue: cities },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.useRealTimers());

  function create(): ConfigFaqs {
    const fixture = TestBed.createComponent(ConfigFaqs);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads faqs and city codes, and builds column text', () => {
    const c = create();
    expect(c.rows()).toHaveLength(2);
    expect(c.total()).toBe(2);
    expect(c.cityCodes()).toEqual(['BLR', 'DEL']);
    const cell = (k: string, f: FaqView): string | undefined => c.columns.find((x) => x.key === k)?.render?.(f);
    expect(cell('answer', faq(1))).toBe('A long answer');
    expect(cell('audience', faq(2, { cityCode: 'BLR', audience: 'WEIRD' }))).toContain('WEIRD');
    expect(cell('audience', faq(1))).toContain('adminConfigContent.allCities');
    expect(cell('displayOrder', faq(4))).toBe('4');
    expect(cell('active', faq(1))).toBe('adminConfigContent.active');
    expect(cell('active', faq(1, { active: false }))).toBe('adminConfigContent.inactive');
    expect(c.audienceLabel('NOPE')).toBe('NOPE');
    expect(c.languageLabel('xx')).toBe('xx');
  });

  it('survives load and city failures', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    cities.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.loadError()).toBe('failed');
    expect(c.cityCodes()).toEqual([]);
    expect(c.loading()).toBe(false);
  });

  it('filters: apply, reset, active toggle and page size', () => {
    const c = create();
    c.patchFilter({ q: 'abc' });
    c.applyFilter();
    expect(service.list).toHaveBeenLastCalledWith(1, c.pageSize(), expect.objectContaining({ q: 'abc' }));
    c.onActiveFilter('true');
    expect(c.filter().active).toBe(true);
    expect(c.activeFilterValue()).toBe('true');
    c.onActiveFilter('all');
    expect(c.activeFilterValue()).toBe('all');
    c.resetFilter();
    expect(c.filter().q).toBe('');
    c.setPageSize(50);
    expect(service.list).toHaveBeenLastCalledWith(1, 50, expect.anything());
  });

  it('creates a faq from the drawer form', () => {
    const c = create();
    c.openCreate();
    expect(c.drawerOpen()).toBe(true);
    c.save();
    expect(service.create).not.toHaveBeenCalled();
    c.form.patchValue({ question: 'Why?', answer: 'Because', cityCode: 'blr' });
    c.upperCity();
    expect(c.form.controls.cityCode.value).toBe('BLR');
    c.save();
    expect(service.create).toHaveBeenCalledTimes(1);
    expect(notifier.success).toHaveBeenCalled();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();
  });

  it('edits a faq, keeps an unknown audience selectable and respects canUpdate', () => {
    const c = create();
    c.openEdit(faq(2, { audience: 'WEIRD' }));
    expect(c.audienceChoices()).toContain('WEIRD');
    expect(c.editing()?.id).toBe(2);
    c.save();
    expect(service.update).toHaveBeenCalledWith(2, expect.objectContaining({ question: 'Q2' }));
    c.closeDrawer();
    c.saving.set(true);
    c.drawerOpen.set(true);
    c.closeDrawer();
    expect(c.drawerOpen()).toBe(true);
  });

  it('does not open the editor without the update privilege', () => {
    access.grant([]);
    const c = create();
    expect(c.canUpdate).toBe(false);
    c.openEdit(faq(1));
    expect(c.drawerOpen()).toBe(false);
  });

  it('maps server field errors onto the form, else notifies', () => {
    const c = create();
    service.create.mockReturnValue(throwError(() => new Error('x')));
    c.openCreate();
    c.form.patchValue({ question: 'Q', answer: 'A' });
    errors.fieldErrorsFor.mockReturnValue([{ field: 'question', message: 'dup' }]);
    c.save();
    expect(c.form.controls.question.errors).toEqual({ server: 'dup' });
    expect(errors.notify).not.toHaveBeenCalled();
    c.form.controls.question.setErrors(null);
    errors.fieldErrorsFor.mockReturnValue([{ field: 'unknown', message: 'x' }]);
    c.save();
    expect(errors.notify).toHaveBeenCalled();
    expect(c.saving()).toBe(false);
  });

  it('toggles active after inline confirmation, and reports failure', () => {
    const c = create();
    c.toggleActive(faq(1));
    expect(c.pending()?.variant).toBe('warning');
    c.cancelPending();
    expect(c.pending()).toBeNull();
    c.toggleActive(faq(2, { active: false }));
    expect(c.pending()?.variant).toBe('primary');
    c.confirmPending();
    expect(service.setActive).toHaveBeenCalledWith(expect.objectContaining({ id: 2 }), true);
    expect(notifier.success).toHaveBeenCalled();
    service.setActive.mockReturnValue(throwError(() => new Error('x')));
    c.toggleActive(faq(1));
    c.confirmPending();
    expect(errors.notify).toHaveBeenCalled();
    vi.runAllTimers();
  });

  it('removes after confirmation and steps back a page when the last row goes', () => {
    const c = create();
    c.remove(faq(1));
    expect(c.pending()?.variant).toBe('danger');
    c.confirmPending();
    expect(service.remove).toHaveBeenCalledWith(1);
    service.list.mockReturnValue(of(pageOf([faq(9)], 11, 2, 10)));
    c.load(2);
    c.remove(faq(9));
    c.confirmPending();
    expect(service.list).toHaveBeenLastCalledWith(1, c.pageSize(), expect.anything());
    service.remove.mockReturnValue(throwError(() => new Error('x')));
    c.remove(faq(9));
    c.confirmPending();
    expect(errors.notify).toHaveBeenCalled();
    c.busyId.set(5);
    c.remove(faq(9));
    expect(c.pending()).toBeNull();
    c.toggleActive(faq(9));
    expect(c.pending()).toBeNull();
    vi.runAllTimers();
  });

  it('shows create, edit and delete buttons only for granted privileges', () => {
    const fixture = TestBed.createComponent(ConfigFaqs);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const buttons = (): string[] => Array.from(root.querySelectorAll('button')).map((b) => b.textContent?.trim() ?? '');
    expect(buttons()).toContain('adminConfigFaqs.add');
    expect(buttons()).toContain('adminShared.buttons.edit');
    expect(buttons()).toContain('adminShared.buttons.delete');

    access.grant(['CONFIG_FAQ_UPDATE']);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(buttons()).not.toContain('adminConfigFaqs.add');
    expect(buttons()).toContain('adminShared.buttons.edit');
    expect(buttons()).not.toContain('adminShared.buttons.delete');

    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(buttons()).not.toContain('adminShared.buttons.edit');
  });
});
