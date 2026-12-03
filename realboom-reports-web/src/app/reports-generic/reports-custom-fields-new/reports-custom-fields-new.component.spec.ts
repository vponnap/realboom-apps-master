import { TestBed } from '@angular/core/testing';
import { Location } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { ReportsCustomFieldsNewComponent } from './reports-custom-fields-new.component';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';

describe('ReportsCustomFieldsNewComponent', () => {
  let post: { doPost: ReturnType<typeof vi.fn>; doPostInq: ReturnType<typeof vi.fn>; getAllData: ReturnType<typeof vi.fn>; doPostTestConnection: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let location: { back: ReturnType<typeof vi.fn> };

  function create(id: string | null = null): ReportsCustomFieldsNewComponent {
    return TestBed.runInInjectionContext(
      () =>
        new ReportsCustomFieldsNewComponent(
          post as unknown as PostService,
          { snapshot: { paramMap: { get: () => id } } } as unknown as ActivatedRoute,
          location as unknown as Location,
          toaster as unknown as ToastService,
        ),
    );
  }

  beforeEach(() => {
    post = {
      doPost: vi.fn(),
      doPostInq: vi.fn(),
      getAllData: vi.fn(() => of({ success: true, responseObject: [{ productName: 'P' }], message: 'm' })),
      doPostTestConnection: vi.fn(),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  it('loads the product names on open', () => {
    const c = create();
    c.ngOnInit();
    expect(post.getAllData).toHaveBeenCalledWith(APIPath.SYSTEM_PRODUCTNAMES);
    expect(c.productNames).toEqual([{ productName: 'P' }]);
  });

  it('save needs the create privilege first and the update privilege once a configuration exists', () => {
    expect(create().savePrivilege).toBe(REPORTS_PRIVILEGES.customFieldCreate);
    post.doPostInq.mockReturnValue(of({ success: false, message: 'm' }));
    const existing = create('5');
    existing.ngOnInit();
    expect(existing.savePrivilege).toBe(REPORTS_PRIVILEGES.customFieldSave);
  });

  describe('duplicate checks', () => {
    it('flags two rows with the same source collection', () => {
      const c = create();
      c.CollectionDataSource = [{ sourceCollection: 'a' }, { sourceCollection: 'b' }];
      c.checkDupSourceCollections();
      expect(c.duplicateEntrySourceCollections).toBe(false);
      c.CollectionDataSource = [{ sourceCollection: 'a' }, { sourceCollection: 'b' }, { sourceCollection: 'a' }];
      c.checkDupSourceCollections();
      expect(c.duplicateEntrySourceCollections).toBe(true);
    });

    it('flags two fields with the same key inside one collection only', () => {
      const c = create();
      c.FieldsDataSource = [[{ key: 'x' }, { key: 'y' }], [{ key: 'x' }, { key: 'x' }]];
      c.checkDupFieldNames(0);
      expect(c.duplicateEntryFieldNames[0]).toBe(false);
      c.checkDupFieldNames(1);
      expect(c.duplicateEntryFieldNames[1]).toBe(true);
    });
  });

  describe('autocomplete filters', () => {
    it('offers collections that match the text and are not chosen in another row', () => {
      const c = create();
      c.sourceCollections = ['orders', 'order_items', 'users'];
      c.CollectionDataSource = [{ sourceCollection: 'orders' }, { sourceCollection: '' }];
      c.filterCollections('ORD', 1);
      expect(c.filteredCollections[1]).toEqual(['order_items']);
      c.filterCollections('ORD', 0);
      expect(c.filteredCollections[0]).toEqual(['orders', 'order_items']);
    });

    it('offers fields that match the text and are not used in another row of the collection', () => {
      const c = create();
      c.fieldNames = [['amount', 'amt_tax', 'name']];
      c.FieldsDataSource = [[{ key: 'amount' }, { key: '' }]];
      c.filterFields('am', 0, 1);
      expect(c.filteredFieldNames[0]).toEqual(['amt_tax', 'name']);
    });
  });

  describe('validators', () => {
    it('marks a collection that is not in the source list', () => {
      const c = create();
      c.sourceCollections = ['orders'];
      c.CollectionDataSource = [{ sourceCollection: 'nope' }];
      const control = { control: { setErrors: vi.fn() } };
      c.validateCollection(0, control);
      expect(control.control.setErrors).toHaveBeenCalledWith({ invalidCollection: true });
      c.CollectionDataSource = [{ sourceCollection: 'orders' }];
      c.validateCollection(0, control);
      expect(control.control.setErrors).toHaveBeenLastCalledWith(null);
    });

    it('marks a field that is not in the collection', () => {
      const c = create();
      c.fieldNames = [['amount']];
      const control = { value: 'zzz', control: { setErrors: vi.fn() } };
      c.validateFieldName(0, control);
      expect(control.control.setErrors).toHaveBeenCalledWith({ invalidField: true });
    });
  });

  describe('save', () => {
    function withData(c: ReportsCustomFieldsNewComponent): void {
      c.customfieldsConfig.productName = 'P';
      c.CollectionDataSource = [{ sourceCollection: 'orders', active: false }, { sourceCollection: 'users' }];
      c.FieldsDataSource = [[{ key: 'amt', value: 'Amount', dataType: 'DECIMAL', sensitive: 1 }], []];
    }

    it('creates from the collections and their fields, and goes back', () => {
      post.doPost.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'N1' } }));
      const c = create();
      withData(c);
      c.save(true);
      expect(post.doPost).toHaveBeenCalledWith(APIPath.REPORT_CUSTOMFIELDS_CRE, {
        productName: 'P',
        customFieldConfigData: [
          { sourceCollection: 'orders', active: false, fields: [{ fieldName: 'amt', headerName: 'Amount', dataType: 'DECIMAL', sensitive: true }] },
          { sourceCollection: 'users', active: true, fields: [] },
        ],
      });
      expect(c.customfieldsConfig.id).toBe('N1');
      expect(location.back).toHaveBeenCalled();
      expect(toaster.success).toHaveBeenCalledWith('reports.customFields.toasts.savedSuccessfully', 'ok');
    });

    it('updates an existing configuration with its id and stays on the page when asked not to leave', () => {
      post.doPost.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'E1' } }));
      const c = create('E1');
      c.modelkey = 'E1';
      withData(c);
      c.customfieldsConfig.id = 'E1';
      c.save(false);
      const payload = post.doPost.mock.calls[0][1] as { id: string };
      expect(post.doPost.mock.calls[0][0]).toBe(APIPath.REPORT_CUSTOMFIELDS_UPD);
      expect(payload.id).toBe('E1');
      expect(location.back).not.toHaveBeenCalled();
      expect(toaster.success).toHaveBeenCalledWith('reports.customFields.toasts.updateSuccessful', 'ok');
    });

    it('shows the API message or the error text in a toast', () => {
      const c = create();
      withData(c);
      post.doPost.mockReturnValueOnce(of({ success: false, message: 'refused' }));
      c.save(true);
      expect(toaster.error).toHaveBeenCalledWith('reports.customFields.toasts.apiFailed', 'refused');
      post.doPost.mockReturnValueOnce(throwError(() => ({ errorMessage: 'down' })));
      c.save(true);
      expect(toaster.error).toHaveBeenLastCalledWith('reports.customFields.toasts.apiFailed', 'down');
      expect(location.back).not.toHaveBeenCalled();
    });
  });

  it('loads an existing configuration into the collection and field tables', () => {
    post.doPostInq.mockReturnValue(
      of({
        success: true,
        message: 'ok',
        responseObject: { id: 'E1', productName: 'P', customFieldConfigData: [{ sourceCollection: 'orders', fields: [{ fieldName: 'amt', headerName: 'Amount', dataType: 'DECIMAL', sensitive: false }] }] },
      }),
    );
    const c = create('E1');
    c.ngOnInit();
    expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORT_CUSTOMFIELDS_INQ, 'E1');
    expect(c.isEditMode).toBe(true);
    expect(c.enableFields).toBe(true);
    expect(c.FieldsDataSource[0][0].key).toBe('amt');
  });

  it('adds and removes field rows and collections', () => {
    const c = create();
    c.CollectionDataSource = [{ sourceCollection: 'a' }, { sourceCollection: 'b' }];
    c.FieldsDataSource = [[{ key: 'x' }, { key: 'y' }], [{ key: 'z' }]];
    c.deleteFields(0, 0);
    expect(c.FieldsDataSource[0]).toEqual([{ key: 'y' }]);
    c.deletecollection(0);
    expect(c.CollectionDataSource).toEqual([{ sourceCollection: 'b' }]);
    expect(c.FieldsDataSource).toEqual([[{ key: 'z' }]]);
    c.AddFields(0);
    expect(c.FieldsDataSource[0]).toHaveLength(2);
  });

  it('reads the collections and the fields of a source through the connection test endpoint', () => {
    post.doPostTestConnection.mockReturnValueOnce(of({ success: true, message: 'ok', responseObject: { collections: ['orders'] } }));
    const c = create();
    c.CollectionDataSource = [];
    c.index = 0;
    c.getsourceCollections('P');
    expect(post.doPostTestConnection).toHaveBeenCalledWith(APIPath.MONGO_TESTCONNECTION, 'P', '', 'COLLECTIONS');
    expect(c.sourceCollections).toEqual(['orders']);
    post.doPostTestConnection.mockReturnValueOnce(of({ success: true, message: 'ok', responseObject: { fields: ['amt'] } }));
    c.CollectionDataSource = [{ sourceCollection: 'orders' }];
    c.FieldsDataSource = [];
    c.getFieldNames('orders', 'P', 0);
    expect(post.doPostTestConnection).toHaveBeenLastCalledWith(APIPath.MONGO_TESTCONNECTION, 'P', 'orders', 'FIELDS');
    expect(c.fieldNames[0]).toEqual(['amt']);
    expect(c.enableFields).toBe(true);
  });

  it('does not read fields while a duplicate collection exists', () => {
    const c = create();
    c.CollectionDataSource = [{ sourceCollection: 'a' }, { sourceCollection: 'a' }];
    c.getFieldNames('a', 'P', 0);
    expect(post.doPostTestConnection).not.toHaveBeenCalled();
  });

  it('cancel goes back', () => {
    create().cancel();
    expect(location.back).toHaveBeenCalled();
  });
});
