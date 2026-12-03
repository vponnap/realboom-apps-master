import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { EnvironmentInjector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, GuardResult, MaybeAsync, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { Observable, firstValueFrom, isObservable, of } from 'rxjs';
import { environment } from '../../../environments/environment';
import { UAM_PATHS } from '../constants/auth.constants';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { permissionGuard } from './permission.guard';

const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;
const LOGOUT_URL = `${environment.uamApiUrl}${UAM_PATHS.logout}`;

describe('permissionGuard', () => {
  let http: HttpTestingController;
  let router: Router;

  function setUp(signedIn: boolean): void {
    localStorage.clear();
    if (signedIn) {
      localStorage.setItem('access_token', 'at');
      localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'AGENT', mustChangePassword: false }));
    }
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  }

  function run(permission?: string): Observable<GuardResult> {
    const route = { data: permission ? { permission } : {} } as unknown as ActivatedRouteSnapshot;
    const result: MaybeAsync<GuardResult> = runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
      permissionGuard(route, {} as RouterStateSnapshot),
    );
    return isObservable(result) ? result : of(result as GuardResult);
  }

  function url(result: GuardResult): string {
    return result instanceof UrlTree ? router.serializeUrl(result) : String(result);
  }

  function grant(permissions: string[]): void {
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions, privilegeIds: [] } });
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('sends a signed-out user to the login page', async () => {
    setUp(false);
    expect(url(await firstValueFrom(run('view_agent_wallet')))).toBe('/login');
  });

  it('waits for the privileges, then lets a holder in', async () => {
    setUp(true);
    const pending = firstValueFrom(run('view_agent_wallet'));
    grant([...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);
    expect(await pending).toBe(true);
  });

  it('sends a user denied this screen to their own landing area', async () => {
    setUp(true);
    const pending = firstValueFrom(run('view_wallet_journals'));
    grant([...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);
    expect(url(await pending)).toBe('/agent');
  });

  it('discards the session of a user with no wallet access locally, without UAM logout', async () => {
    setUp(true);
    const pending = firstValueFrom(run('view_wallet_journals'));
    grant(['BOOKING_LIST']);
    expect(url(await pending)).toBe('/login?reason=access_denied');
    http.expectNone(LOGOUT_URL);
    expect(localStorage.getItem('access_token')).toBeNull();
  });

  it('lets a route without a permission through for a signed-in user', async () => {
    setUp(true);
    const pending = firstValueFrom(run());
    grant([]);
    expect(await pending).toBe(true);
  });
});
