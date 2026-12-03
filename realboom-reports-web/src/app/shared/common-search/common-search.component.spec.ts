import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ErrorHandler } from '@angular/core';
import { chooseByLabel, offeredValues } from '../testing/searchable-select.testing';
import { fireAll, refresh } from '../../../testing/render-harness';
import { APIPath } from '../api-enum';
import { searchObj } from '../model';
import { PostService } from '../service/post.service';
import { ToastService } from '../service/toast.service';
import { SharedModule } from '../shared.module';
import { CommonSearchComponent } from './common-search.component';

type Spy = ReturnType<typeof vi.fn>;

describe('CommonSearchComponent (inline filter bar)', () => {
  let fixture: ComponentFixture<CommonSearchComponent>;
  let c: CommonSearchComponent;
  let post: { getAllData: Spy };
  let toaster: { success: Spy; error: Spy };
  let errors: unknown[] = [];
  let applied: unknown[] = [];
  let cleared = 0;
  const root = () => fixture.nativeElement as HTMLElement;
  const controls = () => Array.from(root().querySelectorAll('.input, rou-searchable-select'));

  async function open(
    tableID: string,
    filters: searchObj | null = new searchObj(),
    response: unknown = { success: true, message: 'ok', responseObject: [{ productName: 'P1' }, { productName: 'P2' }] },
  ): Promise<void> {
    errors = [];
    applied = [];
    cleared = 0;
    post = { getAllData: vi.fn(() => (response instanceof Error ? throwError(() => ({ errorMessage: response.message })) : of(response))) };
    toaster = { success: vi.fn(), error: vi.fn() };
    TestBed.configureTestingModule({
      imports: [SharedModule, TranslateModule.forRoot()],
      providers: [
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
      ],
    });
    fixture = TestBed.createComponent(CommonSearchComponent);
    c = fixture.componentInstance;
    c.tableID = tableID;
    c.appliedFilters = filters;
    c.applied.subscribe((f) => applied.push(f));
    c.cleared.subscribe(() => cleared++);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  describe('the filter fields of each list', () => {
    it.each([
      ['REPORTS_CONFIGURATION', 1],
      ['REPORTS_CUSTOM_FIELDS', 1],
      ['SYSTEM_CONFIGURATION', 4],
      ['REPORTS', 9],
      ['REPORTS_TEMPLATE', 4],
    ])('%s shows %i filter fields', async (tableID, count) => {
      await open(tableID);
      expect(controls().length).toBe(count);
    });

    it.each(['REPORTS_CONFIGURATION', 'REPORTS_CUSTOM_FIELDS', 'SYSTEM_CONFIGURATION', 'REPORTS', 'REPORTS_TEMPLATE'])(
      '%s: every field writes its value into the filters',
      async (tableID) => {
        await open(tableID);
        const skipButtons = (el: { nativeElement: unknown }): boolean => {
          const node = el.nativeElement as HTMLElement;
          return node instanceof HTMLElement && node.tagName === 'BUTTON';
        };
        const { fired, own } = await fireAll(fixture, errors, 'common-search.component', skipButtons);
        expect(own).toEqual([]);
        expect(fired).toBeGreaterThan(0);
        expect(c.isAnyFilterSet()).toBe(true);
      },
    );

    it('shows no field for a list without filters', async () => {
      await open('AUDITLOG');
      expect(controls().length).toBe(0);
    });

    it('is a Rider_Web style filter bar with no Material markup', async () => {
      await open('REPORTS');
      expect(root().querySelector('form.list-filters')).not.toBeNull();
      expect(Array.from(root().querySelectorAll('*')).filter((el) => el.tagName.toLowerCase().startsWith('mat')).length).toBe(0);
    });
  });

  describe('loading the products', () => {
    it('loads the product names for the pickers without a success toast', async () => {
      await open('REPORTS');
      expect(post.getAllData).toHaveBeenCalledWith(APIPath.SYSTEM_PRODUCTNAMES);
      expect(c.productNames.map((p) => p.productName)).toEqual(['P1', 'P2']);
      expect(toaster.success).not.toHaveBeenCalled();
      expect(c.isLoading).toBe(false);
    });

    it('tells the user when the products are refused and when the call fails', async () => {
      await open('REPORTS', new searchObj(), { success: false, message: 'refused' });
      expect(toaster.error).toHaveBeenCalledWith(expect.any(String), 'refused');
      TestBed.resetTestingModule();
      await open('REPORTS', new searchObj(), new Error('down'));
      expect(toaster.error).toHaveBeenCalledWith(expect.any(String), 'down');
      expect(c.productNames).toEqual([]);
      expect(c.isLoading).toBe(false);
    });
  });

  describe('filters', () => {
    it('starts from a copy of the applied filters and never edits the original', async () => {
      const original = Object.assign(new searchObj(), { productName: 'P2' });
      await open('REPORTS', original);
      expect(c.filters.productName).toBe('P2');
      c.filters.productName = 'P1';
      expect(original.productName).toBe('P2');
    });

    it('Filter is enabled only when a filter is set and emits the filters', async () => {
      await open('REPORTS');
      const apply = () => root().querySelector<HTMLButtonElement>('button[type="submit"]')!;
      expect(c.isAnyFilterSet()).toBe(false);
      expect(apply().disabled).toBe(true);
      c.filters.fileName = 'daily';
      await refresh(fixture);
      expect(apply().disabled).toBe(false);
      apply().click();
      expect(applied).toEqual([c.filters]);
    });

    it('does not emit when nothing is set', async () => {
      await open('REPORTS');
      c.applyFilters();
      expect(applied).toEqual([]);
    });

    it('counts a filled array and ignores an empty one, null, undefined and empty text', async () => {
      await open('REPORTS');
      c.filters = Object.assign(new searchObj(), { productName: null, fileName: '', filePath: undefined, reportFormat: [] as never });
      expect(c.isAnyFilterSet()).toBe(false);
      c.filters = Object.assign(new searchObj(), { reportFormat: ['CSV'] as never });
      expect(c.isAnyFilterSet()).toBe(true);
      c.filters = undefined as never;
      expect(c.isAnyFilterSet()).toBe(false);
    });

    it('Clear empties the bar and tells the list to reset', async () => {
      await open('REPORTS', Object.assign(new searchObj(), { productName: 'P1' }));
      root().querySelector<HTMLButtonElement>('button.btn-secondary')!.click();
      expect(c.isAnyFilterSet()).toBe(false);
      expect(cleared).toBe(1);
    });

    it('uses native controls: a date input capped at today and pickers with an empty first choice', async () => {
      await open('REPORTS');
      const date = root().querySelector<HTMLInputElement>('input[type="date"]')!;
      expect(date.max).toBe(c.todayIso);
      expect(c.todayIso).toMatch(/^\d{4}-\d{2}-\d{2}$/);
      // the blank "any" choice is the dropdown's own first (undefined) entry; the rest are the statuses
      expect(offeredValues(fixture, 'rou-searchable-select[name="flsts"]').slice(1)).toEqual(['GENERATED', 'SENT', 'UPLOADED', 'FAILED']);
    });

    it('a picked product and a typed date land in the filters', async () => {
      await open('REPORTS');
      chooseByLabel(fixture, 'rou-searchable-select[name="prodName"]', 'P2');
      const date = root().querySelector<HTMLInputElement>('input[type="date"]')!;
      date.value = '2026-01-05';
      date.dispatchEvent(new Event('input'));
      expect(c.filters.productName).toBe('P2');
      expect(c.filters.fileGeneratedDate).toBe('2026-01-05');
    });

    it('works without applied filters', async () => {
      await open('REPORTS', null);
      expect(c.isAnyFilterSet()).toBe(false);
    });
  });
});
