import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { AuthService } from '../shared/services/auth-service';
import { partial } from '../../testing/component-test.helpers';
import { authGuard } from './auth-guard';
import { permissionGuard } from './permission-guard';

describe('route guards', () => {
  const auth = { isAuthenticated: vi.fn(), canAccess: vi.fn() };
  const tree = partial<UrlTree>({});
  const router = { createUrlTree: vi.fn() };
  const state = partial<RouterStateSnapshot>({});

  beforeEach(() => {
    auth.isAuthenticated.mockReset();
    auth.canAccess.mockReset();
    router.createUrlTree.mockReset().mockReturnValue(tree);
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    });
  });

  const route = (data: Record<string, unknown>) => partial<ActivatedRouteSnapshot>({ data });

  it('authGuard lets an authenticated user through', () => {
    auth.isAuthenticated.mockReturnValue(true);
    expect(TestBed.runInInjectionContext(() => authGuard(route({}), state))).toBe(true);
    expect(router.createUrlTree).not.toHaveBeenCalled();
  });

  it('authGuard redirects an anonymous user to the login page', () => {
    auth.isAuthenticated.mockReturnValue(false);
    expect(TestBed.runInInjectionContext(() => authGuard(route({}), state))).toBe(tree);
    expect(router.createUrlTree).toHaveBeenCalledWith(['/auth/login']);
  });

  it('permissionGuard allows a route without a permission key', () => {
    expect(TestBed.runInInjectionContext(() => permissionGuard(route({}), state))).toBe(true);
    expect(auth.canAccess).not.toHaveBeenCalled();
  });

  it('permissionGuard allows a user who can access the permission', () => {
    auth.canAccess.mockReturnValue(true);
    expect(TestBed.runInInjectionContext(() => permissionGuard(route({ permission: 'view_x' }), state))).toBe(true);
    expect(auth.canAccess).toHaveBeenCalledWith('view_x');
  });

  it('permissionGuard sends a user without the permission to the dashboard', () => {
    auth.canAccess.mockReturnValue(false);
    expect(TestBed.runInInjectionContext(() => permissionGuard(route({ permission: 'view_x' }), state))).toBe(tree);
    expect(router.createUrlTree).toHaveBeenCalledWith(['/dashboard']);
  });
});
