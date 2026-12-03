import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportConfigurationViewComponent } from './report-configuration-view.component';

type Spy = ReturnType<typeof vi.fn>;

const CONFIG = {
  id: 'cfg-9',
  productName: 'P1',
  reportSpecifications: [
    {
      reportFormat: 'PDF', reportType: 'GENERAL', cronScheduleType: 'SCHEDULE_BUILDER', deliveryChannel: 'SMTP', sourceCollection: 'orders',
      customizedColumns: false, headerColumns: ['id', 'total'], emailSubject: 'Daily orders', emailRecipients: ['to@x.com'], emailCcRecipients: ['cc@x.com'],
      reportFrequency: 'DAILY', outputFileName: 'orders',
    },
    { reportFormat: 'CSV', reportType: 'GENERAL', cronScheduleType: 'MANUAL', deliveryChannel: 'NMS', sourceCollection: 'users', customizedColumns: true, customizedHeaderColumns: { u: 'User' } },
  ],
};

describe('ReportConfigurationViewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportConfigurationViewComponent>;
  let c: ReportConfigurationViewComponent;
  let dialogRef: { close: Spy };
  let toaster: { success: Spy; error: Spy };
  let post: Record<'doPostInq' | 'doPostTestConnection' | 'doPostTestCustomFields', Spy>;
  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function open(privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    dialogRef = { close: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    post = {
      doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: structuredClone(CONFIG) })),
      doPostTestConnection: vi.fn(() => of({ success: true, message: 'ok', responseObject: { collections: ['orders'], fields: ['id', 'total'] } })),
      doPostTestCustomFields: vi.fn(() => of({ success: true, message: 'ok', responseObject: { collections: ['users'], fields: { u: 'User' } } })),
    };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'cfg-9' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
      ],
    });
    fixture = TestBed.createComponent(ReportConfigurationViewComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the first specification with its mail details and selected columns', async () => {
    await open();
    expect(c.activeReportIndex).toBe(0);
    expect(text()).toContain('P1');
    expect(text()).toContain('PDF');
    expect(text()).toContain('Daily orders');
    expect(text()).toContain('to@x.com');
    expect(text()).toContain('cc@x.com');
    expect(text()).toContain('orders');
    expect(text()).toContain('total');
    expect(c.totalColumns).toBe(2);
    expect(c.selectedColumns).toEqual(['id', 'total']);
  });

  it('shows the customized columns of another specification and hides the mail block for non-mail channels', async () => {
    await open();
    c.changeTonextReportSpec(1);
    await refresh(fixture);
    expect(text()).not.toContain('Daily orders');
    expect(c.totalColumns).toBe(1);
    expect(c.selectedColumns).toEqual(['u']);
    c.activeReportSpec = { headerColumns: [] };
    await refresh(fixture);
    expect(c.selectedColumns).toEqual([]);
  });

  it('cancel and close dismiss the dialog; edit opens the form when allowed', async () => {
    await open();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    root().querySelector<HTMLElement>('.close-icon')!.click();
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
    root().querySelector<HTMLButtonElement>('button.btn-primary')!.click();
    expect(navigate).toHaveBeenCalledWith(['reports/reports-config/cfg-9']);
    Array.from(root().querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.includes('buttons.cancel'))!.click();
    expect(dialogRef.close).toHaveBeenCalledTimes(3);
  });

  it('hides the edit button without the update privilege', async () => {
    await open([REPORTS_PRIVILEGES.configQuery]);
    expect(root().querySelector('button.btn-primary')).toBeNull();
  });

  it('shows the loader while loading and reports failures of every call', async () => {
    await open();
    c.isLoading = true;
    await refresh(fixture);
    expect(root().querySelector('app-loader')).toBeTruthy();
    post.doPostInq.mockReturnValue(of({ success: false, message: 'gone' }));
    c.view('cfg-9');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
    c.view('cfg-9');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
    post.doPostTestConnection.mockReturnValue(of({ success: false, message: 'no cols' }));
    c.getsourceCollections('P1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no cols');
    post.doPostTestConnection.mockReturnValue(throwError(() => ({ errorMessage: 'cols down' })));
    c.getsourceCollections('P1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'cols down');
    c.getFieldNames('orders', 0);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'cols down');
    post.doPostTestConnection.mockReturnValue(of({ success: false, message: 'no fields' }));
    c.getFieldNames('orders', 0);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no fields');
    post.doPostTestCustomFields.mockReturnValue(of({ success: false, message: 'no custom' }));
    c.customColumns();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no custom');
    c.customFields('users', 1);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no custom');
    post.doPostTestCustomFields.mockReturnValue(throwError(() => ({ errorMessage: 'custom down' })));
    c.customColumns();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'custom down');
    c.customFields('users', 1);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'custom down');
    expect(c.isLoading).toBe(false);
  });

  it('loads the fields of the plain and customized specifications', async () => {
    await open();
    expect(c.fieldNames).toEqual(['id', 'total']);
    expect(c.enableFields).toBe(true);
    expect(c.customizedFieldNames[1]).toEqual({ u: 'User' });
    expect(c.sourceCollections).toEqual(['users']);
    expect(c.isSelected('PDF')).toBe(true);
    expect(c.isSelected('NOPE')).toBe(false);
    expect(c.selectedReportFormat).toEqual(['PDF', 'CSV']);
  });
});
