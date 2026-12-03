import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { PlatformConfigOption } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { PlatformConfig } from './platform-config';
import { CONFIG_I18N, PLATFORM_CONFIG_PRIVILEGES, buildConfigOptionsColumns } from './platform-config.constants';

const OPTION = (id: string, active: boolean) => ({ id, value: `Value ${id}`, displayOrder: 1, active }) as PlatformConfigOption;

describe('PlatformConfig', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(): PlatformConfig {
    TestBed.configureTestingModule({
      declarations: [PlatformConfig],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(PlatformConfig);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [OPTION('a', true), OPTION('b', false)], last: false, totalElements: 12 })),
      post: vi.fn().mockReturnValue(of({})),
    };
    confirm = vi.fn().mockReturnValue(of(''));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the options of the default category', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/config/options', { category: 'COMMUNITY', page: 0, size: 10 });
    expect(page.options).toHaveLength(2);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(12);
    expect(page.loadFailed).toBe(false);
  });

  it('flags a failed load', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.loadFailed).toBe(true);
    expect(page.loading).toBe(false);
  });

  it('switching category resets to the first page and reloads; the same category is a no-op', () => {
    const page = create();
    page.page = 4;
    page.setCategory('COMMUNITY');
    expect(api.get).toHaveBeenCalledTimes(1);
    page.setCategory('RELIGION');
    expect(api.get).toHaveBeenLastCalledWith('/ops/config/options', { category: 'RELIGION', page: 0, size: 10 });
    expect(page.page).toBe(0);
  });

  it('pages and resizes', () => {
    const page = create();
    page.goToPage(3);
    expect(api.get).toHaveBeenLastCalledWith('/ops/config/options', { category: 'COMMUNITY', page: 3, size: 10 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/ops/config/options', { category: 'COMMUNITY', page: 0, size: 50 });
  });

  it('adds a trimmed option with the display order, then resets the form and reloads', () => {
    const page = create();
    page.newValue = '  Telugu ';
    page.newDisplayOrder = 5;
    page.create();
    expect(api.post).toHaveBeenCalledWith('/ops/config/options', { category: 'COMMUNITY', value: 'Telugu', displayOrder: 5 });
    expect(page.newValue).toBe('');
    expect(page.newDisplayOrder).toBe(0);
    expect(page.creating).toBe(false);
    expect(toast.success).toHaveBeenCalledWith(CONFIG_I18N.added);
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  it('toasts an error when adding fails', () => {
    const page = create();
    page.newValue = 'X';
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.create();
    expect(toast.error).toHaveBeenCalledWith(CONFIG_I18N.addFailed);
    expect(page.creating).toBe(false);
    expect(page.newValue).toBe('X');
  });

  it('ignores a blank value and a user without the create privilege', () => {
    const page = create();
    page.newValue = '   ';
    page.create();
    expect(api.post).not.toHaveBeenCalled();
    privileges.granted = new Set();
    page.newValue = 'X';
    page.create();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('deactivates an active option after confirmation', () => {
    const page = create();
    page.toggle(OPTION('a', true));
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ icon: 'bi-eye-slash', destructive: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/config/options/a/deactivate');
    expect(page.togglingId).toBeNull();
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  it('activates an inactive option, non-destructively', () => {
    const page = create();
    page.toggle(OPTION('b', false));
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ icon: 'bi-eye', destructive: false }));
    expect(api.post).toHaveBeenCalledWith('/ops/config/options/b/activate');
  });

  it('does nothing when the confirmation is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const page = create();
    page.toggle(OPTION('a', true));
    expect(api.post).not.toHaveBeenCalled();
  });

  it('toasts an error when the toggle fails', () => {
    const page = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.toggle(OPTION('a', true));
    expect(toast.error).toHaveBeenCalledWith(CONFIG_I18N.updateFailed);
    expect(page.togglingId).toBeNull();
  });

  it('checks the privilege of the specific action', () => {
    privileges.granted = new Set([PLATFORM_CONFIG_PRIVILEGES.activate]);
    const page = create();
    expect(page.canToggle).toBe(true);
    page.toggle(OPTION('a', true));
    expect(confirm).not.toHaveBeenCalled();
    page.toggle(OPTION('b', false));
    expect(api.post).toHaveBeenCalledWith('/ops/config/options/b/activate');
    privileges.granted = new Set();
    expect(page.canToggle).toBe(false);
  });

  it('rebuilds the columns on a translation change', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { platformConfig: { columns: { value: 'Value' } } } });
    expect(page.columns[0].label).toBe('Value');
  });

  describe('lists with a parent (states under countries, cities under states)', () => {
    it('has no parent column, input or lookup for a flat list', () => {
      const page = create();
      expect(page.parentCategory).toBeNull();
      expect(page.columns.map((column) => column.key)).toEqual(['value', 'displayOrder', 'active']);
      expect(api.get).toHaveBeenCalledTimes(1);
    });

    it('loads the countries as parent choices and shows the parent column when a state list opens', () => {
      const page = create();
      api.get.mockReturnValue(of({ content: [{ ...OPTION('c1', true), value: 'India' }], last: true, totalElements: 1 }));

      page.setCategory('STATE');

      expect(page.parentCategory).toBe('COUNTRY');
      expect(page.parentPlaceholderKey).toBe(CONFIG_I18N.parentPlaceholderPrefix + 'STATE');
      expect(api.get).toHaveBeenCalledWith('/ops/config/options', { category: 'COUNTRY', size: 1000 });
      expect(page.parentChoices).toEqual(['India']);
      expect(page.columns.map((column) => column.key)).toEqual(['value', 'parentValue', 'displayOrder', 'active']);
    });

    it('sends the parent with a new city and clears it afterwards', () => {
      const page = create();
      page.setCategory('CITY');
      page.newValue = ' Pune ';
      page.newParent = ' Maharashtra ';

      page.create();

      expect(api.post).toHaveBeenCalledWith('/ops/config/options', { category: 'CITY', value: 'Pune', parentValue: 'Maharashtra', displayOrder: 0 });
      expect(page.newParent).toBe('');
    });

    it('refuses a state or city without its parent and tells the user', () => {
      const page = create();
      page.setCategory('STATE');
      page.newValue = 'Goa';
      page.newParent = '  ';

      page.create();

      expect(api.post).not.toHaveBeenCalled();
      expect(toast.error).toHaveBeenCalledWith(CONFIG_I18N.parentRequired);
    });

    it('keeps working when the parent list cannot be read, and forgets the typed parent when the list changes', () => {
      const page = create();
      page.setCategory('CITY');
      page.newParent = 'Goa';
      api.get.mockReturnValue(throwError(() => new Error('x')));
      page.setCategory('STATE');
      expect(page.parentChoices).toEqual([]);
      expect(page.newParent).toBe('');
    });

    it('labels the parent column in the column builder only for a list that has a parent', () => {
      const t = (key: string) => key;
      expect(buildConfigOptionsColumns(t, 'CITY').map((column) => column.key)).toContain('parentValue');
      expect(buildConfigOptionsColumns(t, 'GOTHRAM').map((column) => column.key)).not.toContain('parentValue');
      const parent = buildConfigOptionsColumns(t, 'STATE').find((column) => column.key === 'parentValue');
      expect(parent?.render?.({ parentValue: 'India' } as PlatformConfigOption)).toBe('India');
      expect(parent?.render?.({ parentValue: null } as PlatformConfigOption)).toBe('');
    });
  });
});

describe('config option columns', () => {
  it('shows the active state as a translated label', () => {
    const columns = buildConfigOptionsColumns((key) => `t:${key}`);
    expect(columns.map((c) => c.key)).toEqual(['value', 'displayOrder', 'active']);
    expect(columns[2].render!(OPTION('a', true))).toBe('t:matrimonyOps.shared.common.active');
    expect(columns[2].render!(OPTION('a', false))).toBe('t:matrimonyOps.shared.common.inactive');
  });
});
