import { Location } from '@angular/common';
import { ErrorHandler } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { fireAll, refresh, touchAll } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportsCustomFieldsNewComponent } from './reports-custom-fields-new.component';

type Spy = ReturnType<typeof vi.fn>;

const STORED = {
  id: 'cf1',
  productName: 'P1',
  customFieldConfigData: [
    { sourceCollection: 'a', active: true, fields: [{ fieldName: 'x', headerName: 'X', dataType: 'STRING', sensitive: true }, { fieldName: 'y', headerName: 'Y', dataType: 'DATE' }] },
    { sourceCollection: 'b', fields: [{ fieldName: 'z', headerName: 'Z', dataType: 'DECIMAL' }] },
  ],
};

describe('ReportsCustomFieldsNewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportsCustomFieldsNewComponent>;
  let c: ReportsCustomFieldsNewComponent;
  let errors: unknown[] = [];
  let post: Record<'getAllData' | 'doPostInq' | 'doPost' | 'doPostTestConnection', Spy>;
  let toaster: { success: Spy; error: Spy };
  let location: { back: Spy };

  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function fill(value: string): Promise<void> {
    root().querySelectorAll<HTMLInputElement>('input').forEach((input) => {
      if (input.readOnly || ['checkbox', 'file'].includes(input.type)) return;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
    });
    await refresh(fixture);
  }
  async function exercise(): Promise<number> {
    await fill('');
    await touchAll(fixture);
    await fill('zzz-unknown');
    await touchAll(fixture);
    const skip = (el: { nativeElement: unknown }): boolean => {
      const node = el.nativeElement as HTMLElement;
      return node instanceof HTMLElement && (node.classList.contains('cancel-btn') || !!node.closest('.footer-actions') || !!node.closest('[class*="delete"]'));
    };
    const { fired, own } = await fireAll(fixture, errors, 'reports-custom-fields-new.component', skip);
    expect(own).toEqual([]);
    return fired;
  }

  async function setup(id: string | null = null, privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    errors = [];
    post = {
      getAllData: vi.fn(() => of({ success: true, responseObject: [{ productName: 'P1' }, { productName: 'P2' }], message: 'ok' })),
      doPostInq: vi.fn(() => of({ success: true, responseObject: structuredClone(STORED), message: 'ok' })),
      doPost: vi.fn(() => of({ success: true, responseObject: { id: 'new' }, message: 'saved' })),
      doPostTestConnection: vi.fn(() => of({ success: true, responseObject: { collections: ['a', 'b', 'c'], fields: ['x', 'y', 'z'] }, message: 'ok' })),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: Location, useValue: location },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
      ],
    });
    fixture = TestBed.createComponent(ReportsCustomFieldsNewComponent);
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

  it('new configuration: shows the product picker and the empty state', async () => {
    await setup();
    expect(post.getAllData).toHaveBeenCalledWith(APIPath.SYSTEM_PRODUCTNAMES);
    expect(text()).toContain('reports.customFields');
    expect(root().querySelector('.mapping-empty-state')).toBeTruthy();
    c.customfieldsConfig.productName = 'P1';
    await refresh(fixture);
    expect(root().querySelector('.selected-product-wrapper')).toBeTruthy();
    root().querySelector<HTMLElement>('.reset-btn')!.click();
    expect(c.customfieldsConfig.productName).toBe('');
  });

  it('new configuration with collections added from the database', async () => {
    await setup();
    c.customfieldsConfig.productName = 'P1';
    c.getsourceCollections('P1');
    await refresh(fixture);
    expect(c.sourceCollections).toEqual(['a', 'b', 'c']);
    expect(c.CollectionDataSource.length).toBe(1);
    expect(root().querySelectorAll('.collection-block').length).toBe(1);
    expect(root().querySelector('.mapping-empty-state')).toBeNull();
  });

  it('edit mode renders every stored collection with its fields, in view and edit state', async () => {
    await setup('cf1');
    expect(c.isEditMode).toBe(true);
    expect(root().querySelectorAll('.collection-block').length).toBe(2);
    expect(text()).toContain('X');
    expect(text()).toContain('Z');
    c.sourceCollections = ['a', 'b', 'c'];
    c.fieldNames = [['x', 'y'], ['z']];
    root().querySelector<HTMLElement>('.collection-block .edit-collection-btn')!.click();
    expect(c.editIndex).toBe(0);
    await refresh(fixture);
    expect(root().querySelectorAll('input').length).toBeGreaterThan(3);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('flags duplicate collections and duplicate field names', async () => {
    await setup('cf1');
    c.CollectionDataSource[1].sourceCollection = 'a';
    c.checkDupSourceCollections();
    c.editIndex = 0;
    c.FieldsDataSource[0][1].key = 'x';
    c.checkDupFieldNames(0);
    await refresh(fixture);
    expect(text()).toContain('reports.customFields.errors.duplicateCollections');
    expect(text()).toContain('reports.customFields.errors.duplicateFieldNames');
  });

  it('hides the save buttons without the save privilege', async () => {
    await setup('cf1', [REPORTS_PRIVILEGES.customFieldQuery ?? 'OTHER']);
    c.editIndex = 0;
    await refresh(fixture);
    expect(root().querySelectorAll('button.btn-primary').length).toBe(0);
    expect(c.savePrivilege).toBe(REPORTS_PRIVILEGES.customFieldSave);
  });

  it('save posts the collections with their fields and goes back on final submit', async () => {
    await setup('cf1');
    c.save(true);
    const [endpoint, payload] = post.doPost.mock.calls[0];
    expect(endpoint).toBe(APIPath.REPORT_CUSTOMFIELDS_UPD);
    expect(payload.id).toBe('cf1');
    expect(payload.customFieldConfigData.map((d: { sourceCollection: string }) => d.sourceCollection)).toEqual(['a', 'b']);
    expect(payload.customFieldConfigData[0].fields[0]).toEqual({ fieldName: 'x', headerName: 'X', dataType: 'STRING', sensitive: true });
    expect(payload.customFieldConfigData[1].active).toBe(true);
    expect(location.back).toHaveBeenCalled();
    c.cancelEdit();
    expect(post.doPost).toHaveBeenCalledTimes(2);
    c.cancel();
    c.onCancel();
    expect(location.back).toHaveBeenCalledTimes(3);
  });

  it('creating uses the create endpoint and reports failures', async () => {
    await setup();
    c.CollectionDataSource = [{ sourceCollection: 'a' }];
    c.FieldsDataSource = [[{ key: 'x', value: 'X', dataType: 'STRING' }]];
    c.save(false);
    expect(post.doPost.mock.calls[0][0]).toBe(APIPath.REPORT_CUSTOMFIELDS_CRE);
    expect(c.modelkey).toBe('true');
    expect(location.back).not.toHaveBeenCalled();
    post.doPost.mockReturnValue(of({ success: false, message: 'refused' }));
    c.save(false);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
    post.doPost.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
    c.save(false);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
  });

  it('reports failures of the inquiry, product names, collections and fields', async () => {
    await setup('cf1');
    post.doPostInq.mockReturnValue(of({ success: false, message: 'gone' }));
    c.reportConfigInq('cf1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
    c.reportConfigInq('cf1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
    post.getAllData.mockReturnValue(of({ success: false, message: 'none' }));
    c.getProductNames();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'none');
    post.getAllData.mockReturnValue(throwError(() => ({ errorMessage: 'p down' })));
    c.getProductNames();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'p down');
    post.doPostTestConnection.mockReturnValue(of({ success: false, message: 'no cols' }));
    c.getsourceCollections('P1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no cols');
    post.doPostTestConnection.mockReturnValue(throwError(() => ({ errorMessage: 'c down' })));
    c.getsourceCollections('P1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'c down');
    c.getsourceCollections('');
    post.doPostTestConnection.mockReturnValue(of({ success: false, message: 'no fields' }));
    c.getFieldNames('a', 'P1', 0);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no fields');
    post.doPostTestConnection.mockReturnValue(throwError(() => ({ errorMessage: 'f down' })));
    c.getFieldNames('a', 'P1', 0);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'f down');
    c.getFieldNames('', 'P1', 0);
    c.getFieldNames('a', '', 0);
  });

  it('loads the fields of a collection and starts the first field row, but not when the collection is duplicated', async () => {
    await setup();
    c.CollectionDataSource = [{ sourceCollection: 'a' }, { sourceCollection: 'b' }];
    c.FieldsDataSource = [];
    c.getFieldNames('a', 'P1', 0);
    expect(c.fieldNames[0]).toEqual(['x', 'y', 'z']);
    expect(c.enableFields).toBe(true);
    expect(c.FieldsDataSource[0].length).toBe(1);
    c.CollectionDataSource[1].sourceCollection = 'a';
    post.doPostTestConnection.mockClear();
    c.getFieldNames('a', 'P1', 1);
    expect(post.doPostTestConnection).not.toHaveBeenCalled();
  });

  it('adds and deletes collections and fields', async () => {
    await setup();
    c.index = 0;
    c.Addcollection();
    expect(c.CollectionDataSource.length).toBe(1);
    c.AddFields(0);
    c.AddFields(0);
    expect(c.FieldsDataSource[0].length).toBeGreaterThanOrEqual(2);
    const before = c.FieldsDataSource[0].length;
    c.deleteFields(0, 0);
    expect(c.FieldsDataSource[0].length).toBe(before - 1);
    c.deletecollection(0);
    expect(c.CollectionDataSource).toEqual([]);
    c.startEdit(2);
    expect(c.editIndex).toBe(2);
    c.saveEdit(3);
    expect(c.editIndex).toBe(3);
  });

  it('filters collections and fields and validates the typed values', async () => {
    await setup();
    c.sourceCollections = ['alpha', 'beta'];
    c.CollectionDataSource = [{ sourceCollection: 'beta' }, { sourceCollection: '' }];
    c.filterCollections('A', 1);
    expect(c.filteredCollections[1]).toEqual(['alpha']);
    c.filterCollections('', 0);
    expect(c.filteredCollections[0]).toEqual(['alpha', 'beta']);
    c.fieldNames = [['Name', 'City']];
    c.FieldsDataSource = [[{ key: 'City' }, { key: '' }]];
    c.filterFields('n', 0, 1);
    expect(c.filteredFieldNames[0]).toEqual(['Name']);
    const ctl = () => ({ value: 'zzz', control: { setErrors: vi.fn() } });
    let k = ctl();
    c.CollectionDataSource[0].sourceCollection = 'nope';
    c.validateCollection(0, k);
    expect(k.control.setErrors).toHaveBeenCalledWith({ invalidCollection: true });
    k = ctl();
    c.CollectionDataSource[0].sourceCollection = 'alpha';
    c.validateCollection(0, k);
    expect(k.control.setErrors).toHaveBeenCalledWith(null);
    c.CollectionDataSource[0].sourceCollection = '';
    c.validateCollection(0, k);
    k = ctl();
    c.validateFieldName(0, k);
    expect(k.control.setErrors).toHaveBeenCalledWith({ invalidField: true });
    k = { value: 'Name', control: { setErrors: vi.fn() } };
    c.validateFieldName(0, k);
    expect(k.control.setErrors).toHaveBeenCalledWith(null);
    c.validateFieldName(5, k);
  });

  it('converts a stored configuration into grouped rows and maps', async () => {
    await setup();
    expect(c.convertToGroupedRows(null)).toEqual([]);
    expect(c.convertToGroupedRows({ customFieldConfigData: [{ sourceCollection: 'a', fields: { k: 'v' } }] })).toEqual([{ collection: 'a', data: [{ keyValue: 'k', displayValue: 'v' }] }]);
    expect(c.strMapToObj(null)).toBeNull();
    const obj = c.strMapToObj(new Map([['a', 'b']]));
    expect(obj['a']).toBe('b');
    expect(c.trackBy(0, { Id: 5 })).toBe(5);
    expect(c.trackByReason(0, { Id: 6 })).toBe(6);
    const field = { sensitive: true, filterable: true };
    c.onSensitiveChange(field);
    c.onFilterChange(field);
    expect(field.sensitive).toBe(true);
  });
});
