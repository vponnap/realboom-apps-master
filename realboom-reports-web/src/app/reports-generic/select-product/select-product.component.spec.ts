import { TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { SelectProductComponent } from './select-product.component';
import { applicationsLookupStub, testApplication } from '../../../testing/applications-lookup.stub';
import { RouApplicationsService } from 'rou-shared-lib';

function setup(response: unknown = { success: true, message: 'ok', responseObject: [{ productName: 'Switch', description: 'd' }] }, apps: ReturnType<typeof testApplication>[] = []) {
  const router = { navigate: vi.fn() };
  const dialogRef = { close: vi.fn() };
  const toaster = { success: vi.fn(), error: vi.fn() };
  const post = { getAllData: vi.fn(() => (response instanceof Error ? throwError(() => ({ errorMessage: response.message })) : of(response))) };
  TestBed.configureTestingModule({
    imports: [TranslateModule.forRoot()],
    providers: [
      { provide: RPT_DIALOG_DATA, useValue: {} },
      { provide: RptDialogRef, useValue: dialogRef },
      { provide: Router, useValue: router },
      { provide: PostService, useValue: post },
      { provide: ToastService, useValue: toaster },
      { provide: RouApplicationsService, useValue: applicationsLookupStub(apps) },
    ],
  });
  TestBed.overrideComponent(SelectProductComponent, { set: { template: '', styles: [], styleUrl: undefined, templateUrl: undefined } });
  const fixture = TestBed.createComponent(SelectProductComponent);
  return { component: fixture.componentInstance, router, dialogRef, toaster, post, lookup: TestBed.inject(RouApplicationsService) as unknown as ReturnType<typeof applicationsLookupStub> };
}

describe('SelectProductComponent', () => {
  it('loads the product list on open', () => {
    const { component, post } = setup();
    component.ngOnInit();
    expect(post.getAllData).toHaveBeenCalledWith(APIPath.SYSTEM_PRODUCTNAMES);
    expect(component.products?.map((p) => p.productName)).toEqual(['Switch']);
    expect(component.isLoading).toBe(false);
  });

  it('shows the API message when the list is refused', () => {
    const { component, toaster } = setup({ success: false, message: 'no access' });
    component.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.reportConfig.toasts.apiFailed', 'no access');
  });

  it('shows the error message when the call fails', () => {
    const { component, toaster } = setup(new Error('down'));
    component.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.reportConfig.toasts.apiFailed', 'down');
    expect(component.isLoading).toBe(false);
  });

  it('opens the new configuration screen for the chosen product and closes the dialog', () => {
    const { component, router, dialogRef } = setup();
    component.selectProduct('Switch');
    expect(router.navigate).toHaveBeenCalledWith(['reports/reports-config/cre'], { queryParams: { productName: 'Switch' } });
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('offers a way to the system configuration when there are no products', () => {
    const { component, router, dialogRef } = setup();
    component.goToSystemConfiguration();
    expect(router.navigate).toHaveBeenCalledWith(['reports/system-config/cre']);
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('closes on cancel', () => {
    const { component, dialogRef } = setup();
    component.cancel();
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('shows the friendly application name for a code and the code itself when UAM does not know it', () => {
    const { component, lookup } = setup(undefined, [testApplication('SWITCH_APP', 'Switch')]);
    component.ngOnInit();
    expect(lookup.load).toHaveBeenCalled();
    expect(component.appName('SWITCH_APP')).toBe('Switch');
    expect(component.appName('LEGACY NAME')).toBe('LEGACY NAME');
  });

  it('keeps working with plain codes when the lookup fails', () => {
    const { component, lookup } = setup(undefined, [testApplication('SWITCH_APP', 'Switch')]);
    lookup.load.mockReturnValue(throwError(() => new Error('down')));
    expect(() => component.ngOnInit()).not.toThrow();
    expect(component.products?.length).toBe(1);
  });
});
