import { TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportConfigurationViewComponent } from './report-configuration-view.component';
import { selectedColumnsOf, totalColumnsOf } from './report-configuration-view.helpers';

const CONFIG = {
  id: 'cfg-9',
  productName: 'P1',
  reportSpecifications: [
    {
      reportFormat: 'CSV',
      reportType: 'GENERAL',
      cronScheduleType: 'MANUAL',
      deliveryChannel: 'NMS',
      sourceCollection: 'orders',
      customizedColumns: true,
      customizedHeaderColumns: { id: 'Order Id', total: 'Total' } as unknown,
    },
  ],
};

function setup(post: Partial<Record<keyof PostService, unknown>> = {}) {
  const router = { navigate: vi.fn() };
  const dialogRef = { close: vi.fn() };
  const toaster = { success: vi.fn(), error: vi.fn() };
  const service = {
    doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: structuredClone(CONFIG) })),
    doPostTestConnection: vi.fn(() => of({ success: true, message: 'ok', responseObject: { collections: ['orders'], fields: ['id'] } })),
    doPostTestCustomFields: vi.fn(() => of({ success: true, message: 'ok', responseObject: { collections: ['orders'], fields: { id: 'Order Id' } } })),
    ...post,
  };
  TestBed.configureTestingModule({
    imports: [TranslateModule.forRoot()],
    providers: [
      { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'cfg-9' } } },
      { provide: RptDialogRef, useValue: dialogRef },
      { provide: Router, useValue: router },
      { provide: PostService, useValue: service },
      { provide: ToastService, useValue: toaster },
    ],
  });
  TestBed.overrideComponent(ReportConfigurationViewComponent, { set: { template: '', styles: [], styleUrl: undefined, templateUrl: undefined } });
  const fixture = TestBed.createComponent(ReportConfigurationViewComponent);
  return { component: fixture.componentInstance, service, router, dialogRef, toaster };
}

describe('ReportConfigurationViewComponent', () => {
  it('loads the configuration and lists the customized columns by code', () => {
    const { component, service } = setup();
    component.ngOnInit();
    expect(service.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_CONFIGURATION_INQ, 'cfg-9');
    expect(component.config.reportSpecifications[0].customizedHeaderColumns).toEqual(['id', 'total']);
    expect(component.selectedReportFormat[0]).toBe('CSV');
    expect(component.activeReportSpec).toBe(component.config.reportSpecifications[0]);
  });

  it('reports an API failure as an error toast and keeps the dialog usable', () => {
    const { component, toaster } = setup({ doPostInq: vi.fn(() => throwError(() => ({ errorMessage: 'boom' }))) });
    component.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.reportConfig.toasts.apiFailed', 'boom');
    expect(component.isLoading).toBe(false);
  });

  it('closes on cancel', () => {
    const { component, dialogRef } = setup();
    component.cancel();
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('edit closes the dialog and opens the edit screen of that configuration', () => {
    const { component, dialogRef, router } = setup();
    component.ngOnInit();
    component.edit();
    expect(dialogRef.close).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['reports/reports-config/cfg-9']);
  });

  it('wraps the edit action with the update privilege', () => {
    const { component } = setup();
    expect(component.privileges.configSave).toBe(REPORTS_PRIVILEGES.configSave);
  });

  it('counts and lists the selected columns of the active specification', () => {
    const { component } = setup();
    component.activeReportSpec = { headerColumns: ['a', 'b'] };
    expect(component.totalColumns).toBe(2);
    expect(component.selectedColumns).toEqual(['a', 'b']);
  });
});

describe('column helpers of the read-only view', () => {
  it('prefer the header column array', () => {
    const spec = { headerColumns: ['a', 'b', 'c'], customizedHeaderColumns: { x: 'X' } };
    expect(totalColumnsOf(spec)).toBe(3);
    expect(selectedColumnsOf(spec)).toEqual(['a', 'b', 'c']);
  });

  it('fall back to the customized header column object values', () => {
    const spec = { customizedHeaderColumns: { x: 'Ex', y: 'Why' } };
    expect(totalColumnsOf(spec)).toBe(2);
    expect(selectedColumnsOf(spec)).toEqual(['Ex', 'Why']);
  });

  it('are empty when nothing is selected', () => {
    expect(totalColumnsOf(null)).toBe(0);
    expect(selectedColumnsOf(undefined)).toEqual([]);
    expect(totalColumnsOf({})).toBe(0);
  });
});
