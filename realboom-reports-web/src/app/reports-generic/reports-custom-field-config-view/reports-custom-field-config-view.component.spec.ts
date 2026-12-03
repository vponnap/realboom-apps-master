import { TestBed } from '@angular/core/testing';
import { RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { ReportsCustomFieldConfigViewComponent } from './reports-custom-field-config-view.component';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';

describe('ReportsCustomFieldConfigViewComponent', () => {
  let post: { doPostInq: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };

  function create(): ReportsCustomFieldConfigViewComponent {
    return TestBed.runInInjectionContext(
      () =>
        new ReportsCustomFieldConfigViewComponent(
          { element: { id: 'C1' } },
          post as unknown as PostService,
          router as unknown as Router,
          dialogRef as unknown as RptDialogRef<ReportsCustomFieldConfigViewComponent>,
          toaster as unknown as ToastService,
        ),
    );
  }

  beforeEach(() => {
    post = { doPostInq: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    dialogRef = { close: vi.fn() };
    router = { navigate: vi.fn() };
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  const response = {
    success: true,
    message: 'ok',
    responseObject: {
      id: 'C1',
      productName: 'P',
      customFieldConfigData: [
        { sourceCollection: 'orders', fields: [{ fieldName: 'amt', headerName: 'Amount', dataType: 'DECIMAL', sensitive: true, amountGroup: 'A', dateGroup: null }] },
      ],
    },
  };

  it('builds the field rows of every collection from the configuration', () => {
    post.doPostInq.mockReturnValue(of(response));
    const c = create();
    c.ngOnInit();
    expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORT_CUSTOMFIELDS_INQ, 'C1');
    expect(c.CollectionDataSource).toHaveLength(1);
    expect(c.FieldsDataSource[0]).toEqual([
      { key: 'amt', value: 'Amount', dataType: 'DECIMAL', sensitive: true, amountGroup: 'A', dateGroup: null },
    ]);
  });

  it('treats a collection without fields as an empty list', () => {
    post.doPostInq.mockReturnValue(of({ ...response, responseObject: { id: 'C1', customFieldConfigData: [{ sourceCollection: 'x' }] } }));
    const c = create();
    c.ngOnInit();
    expect(c.FieldsDataSource[0]).toEqual([]);
  });

  it('shows the API message or the error text in a toast', () => {
    post.doPostInq.mockReturnValueOnce(of({ success: false, message: 'denied' }));
    create().ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.customFields.toasts.apiFailed', 'denied');
    post.doPostInq.mockReturnValueOnce(throwError(() => ({ errorMessage: 'boom' })));
    create().ngOnInit();
    expect(toaster.error).toHaveBeenLastCalledWith('reports.customFields.toasts.apiFailed', 'boom');
  });

  it('edit closes the dialog and opens the form of the configuration', () => {
    post.doPostInq.mockReturnValue(of(response));
    const c = create();
    c.ngOnInit();
    c.edit();
    expect(dialogRef.close).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['reports/reports-custom-fields/C1']);
  });

  it('groups entries for the legacy row view', () => {
    const c = create();
    expect(c.convertToGroupedRows(null)).toEqual([]);
    expect(c.convertToGroupedRows({ customFieldConfigData: [{ sourceCollection: 's', fields: { a: 'A' } }] })).toEqual([
      { collection: 's', data: [{ keyValue: 'a', displayValue: 'A' }] },
    ]);
  });
});
