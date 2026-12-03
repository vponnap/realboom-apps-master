import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, UrlTree } from '@angular/router';
import { ROU_PERMISSION_PRIVILEGES, RouPrivilegeAccessService } from 'rou-shared-lib';
import { describe, expect, it } from 'vitest';

import { AuthService } from '../services/auth-service';
import { accessGuard } from './access-guard';
import { MATRIMONY_ROUTE_PERMISSIONS, ROUTE_PERMISSION_DATA_KEY } from './access.constants';

interface Session {
  authed: boolean;
  /** The privilege codes the user holds; null = none saved yet (the guard cannot decide). */
  privileges: string[] | null;
}

/** A snapshot chain: root -> 'matrimony' (carries the guard) -> the child being opened, with its own `data.permission`. */
function childRoute(childPath: string, permission?: string): ActivatedRouteSnapshot {
  const root = { url: [], data: {}, routeConfig: null } as unknown as ActivatedRouteSnapshot;
  const shell = {
    url: [{ path: 'matrimony' }],
    data: {},
    routeConfig: { canActivateChild: [accessGuard] },
  } as unknown as ActivatedRouteSnapshot;
  const data = permission ? { [ROUTE_PERMISSION_DATA_KEY]: permission } : {};
  const child = { url: [{ path: childPath }], data, routeConfig: { data } } as unknown as ActivatedRouteSnapshot;
  (root as { pathFromRoot: ActivatedRouteSnapshot[] }).pathFromRoot = [root];
  (shell as { pathFromRoot: ActivatedRouteSnapshot[] }).pathFromRoot = [root, shell];
  (child as { pathFromRoot: ActivatedRouteSnapshot[] }).pathFromRoot = [root, shell, child];
  (child as { root: ActivatedRouteSnapshot }).root = root;
  return child;
}

/** The real decision logic of RouPrivilegeAccessService.canOpen over a fixed set of codes. */
function accessFor(session: Session): Pick<RouPrivilegeAccessService, 'canOpen'> {
  return {
    canOpen: (permission, mapping) => {
      const required = mapping[permission];
      if (!required || session.privileges === null) return null;
      return required.some((code) => session.privileges!.includes(code));
    },
  };
}

function run(session: Session, route: ActivatedRouteSnapshot): boolean | string {
  const redirect = (commands: unknown[]) => ({ redirect: commands.join('/').replace('//', '/') }) as unknown as UrlTree;
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    providers: [
      { provide: Router, useValue: { createUrlTree: redirect } },
      { provide: AuthService, useValue: { isAuthenticated: () => session.authed } },
      { provide: RouPrivilegeAccessService, useValue: accessFor(session) },
    ],
  });
  const result = TestBed.runInInjectionContext(() => accessGuard(route, {} as never));
  return typeof result === 'boolean' ? result : (result as unknown as { redirect: string }).redirect;
}

/** The privilege codes that unlock a screen permission key. */
const codes = (key: string): string[] => [...ROU_PERMISSION_PRIVILEGES[key]];

const P = MATRIMONY_ROUTE_PERMISSIONS;
const hq: Session = { authed: true, privileges: [...codes(P.dashboard), ...codes(P.profileReview)] };
const agent: Session = { authed: true, privileges: [...codes(P.agentDashboard), ...codes(P.agentProposals)] };

describe('accessGuard', () => {
  it('sends a visitor without a session to the host login', () => {
    expect(run({ authed: false, privileges: [] }, childRoute('dashboard', P.dashboard))).toBe('/auth/login');
  });

  it('opens a screen whose privilege the user holds, whatever their role is called', () => {
    expect(run(hq, childRoute('profile-review', P.profileReview))).toBe(true);
    expect(run(agent, childRoute('proposals', P.agentProposals))).toBe(true);
  });

  it('opens a route without a permission key (a section parent, the user own settings) to anyone signed in', () => {
    expect(run(agent, childRoute('settings'))).toBe(true);
  });

  it('sends HQ staff without a screen privilege to their dashboard', () => {
    expect(run(hq, childRoute('payments', P.payments))).toBe('/matrimony/dashboard');
  });

  it('sends an agent away from an HQ screen to their own desk, under the host prefix', () => {
    expect(run(agent, childRoute('profile-review', P.profileReview))).toBe('/matrimony/agent');
  });

  it('ends the session when the user may open no landing at all', () => {
    expect(run({ authed: true, privileges: ['SOMETHING_ELSE'] }, childRoute('payments', P.payments))).toBe('/auth/login');
  });

  it('lets the server decide when no privileges are saved yet', () => {
    expect(run({ authed: true, privileges: null }, childRoute('payments', P.payments))).toBe(true);
  });
});
