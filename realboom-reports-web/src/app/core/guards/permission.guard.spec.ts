import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouNotificationService } from 'rou-shared-lib';
import { REPORTS_PERMISSIONS } from '../constants/reports-access.constants';
import { permissionGuard } from './permission.guard';

function routeWith(permission?: string): ActivatedRouteSnapshot {
  return { data: permission ? { permission } : {} } as unknown as ActivatedRouteSnapshot;
}

function run(permission?: string): boolean | UrlTree {
  return TestBed.runInInjectionContext(() => permissionGuard(routeWith(permission), {} as RouterStateSnapshot)) as boolean | UrlTree;
}

describe('permissionGuard (reports)', () => {
  let errors: string[];

  beforeEach(() => {
    localStorage.clear();
    errors = [];
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [provideRouter([]), { provide: RouNotificationService, useValue: { error: (m: string) => errors.push(m) } }],
    });
  });

  afterEach(() => localStorage.clear());

  it('lets a route without a permission through', () => {
    expect(run()).toBe(true);
  });

  it('opens the screen when no privileges are saved (the gateway stays the gate)', () => {
    expect(run(REPORTS_PERMISSIONS.dashboard)).toBe(true);
  });

  it('opens the screen when a saved privilege matches the permission key', () => {
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['REPORTS_DASHBOARD_QUERY'] }));
    expect(run(REPORTS_PERMISSIONS.dashboard)).toBe(true);
  });

  it('refuses with a toast and redirects to the host landing page when the privilege is missing', () => {
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['SOMETHING_ELSE'] }));
    const result = run(REPORTS_PERMISSIONS.dashboard);
    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/today');
    expect(errors.length).toBe(1);
  });

  it('never blocks a screen key that has no privilege mapping', () => {
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['SOMETHING_ELSE'] }));
    expect(run('view_unmapped_screen')).toBe(true);
    expect(errors).toEqual([]);
  });
});
