import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { provideRouter, RouterModule } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ROU_CONFIG, RouDocumentService, RouSharedLibModule } from 'rou-shared-lib';
import { Observable, Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { NAV_AREAS } from '../layout/nav-areas.constants';
import { ApiService } from '../shared/services/api-service';
import { AuthService } from '../shared/services/auth-service';
import { BrandingService } from '../shared/services/branding-service';
import { MaterialModule } from '../shared/material-module';
import { NotificationService } from '../shared/services/notification-service';
import { Home } from './home';
import { HomeApplicationsService } from './home-applications.service';
import { APP_CODE_BY_SUITE_KEY, CORE_SUITE_APP_KEYS, PLATFORM_CAPABILITIES } from './home.constants';
import { HomeLoadStatus } from './home.models';

describe('Home (Applications hub)', () => {
  const user: { id?: string; name?: string; email?: string } = { id: 'u1', name: 'Asha Rao' };
  let allowed: (permission: string) => boolean;
  const auth = {
    get currentUser() { return user; },
    canAccess: (permission: string) => allowed(permission),
  };
  const notify = { success: vi.fn(), error: vi.fn() };
  const api = { post: vi.fn() };
  let fixture: ComponentFixture<Home>;
  const status = signal<HomeLoadStatus>('ready');
  const subscribedCodes = signal<string[]>([]);
  let granted: string[] = [];
  const subscriptions = { status, subscribedCodes, load: vi.fn(), grantedCodes: () => granted };

  function create(translations?: Record<string, string>): Home {
    TestBed.configureTestingModule({
      declarations: [Home],
      imports: [TranslateModule.forRoot(), RouSharedLibModule, MaterialModule, FormsModule, RouterModule],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        { provide: NotificationService, useValue: notify },
        { provide: ApiService, useValue: api },
        { provide: HomeApplicationsService, useValue: subscriptions },
        { provide: RouDocumentService, useValue: { list: () => of([]) } },
        { provide: ROU_CONFIG, useValue: { currentUserId: () => null } },
      ],
    });
    fixture = TestBed.createComponent(Home);
    if (translations) {
      const translate = TestBed.inject(TranslateService);
      translate.setTranslation('en', translations);
      translate.use('en');
    }
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const el = (): HTMLElement => fixture.nativeElement;
  const cards = (): HTMLElement[] => Array.from(el().querySelectorAll('.app-card'));
  const card = (key: string): HTMLElement => el().querySelector(`.app-card[data-app="${key}"]`) as HTMLElement;
  const testId = (id: string): string => (el().querySelector(`[data-testid="${id}"]`)?.textContent ?? '').replace(/\s+/g, ' ').trim();
  /** The component changes its own state in these tests, so mark the view dirty before checking it (as the app's other specs do). */
  const refresh = (): void => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };
  const checkButton = (): HTMLButtonElement => el().querySelector('.hub-check__btn') as HTMLButtonElement;

  beforeEach(() => {
    vi.clearAllMocks();
    user.id = 'u1';
    user.name = 'Asha Rao';
    user.email = undefined;
    allowed = () => true;
    api.post.mockReturnValue(of({}));
    status.set('ready');
    subscribedCodes.set(Object.values(APP_CODE_BY_SUITE_KEY));
    granted = Object.values(APP_CODE_BY_SUITE_KEY);
    subscriptions.load.mockReturnValue(of(undefined));
  });

  it('greets the user with the deployment name from the branding', () => {
    const component = create({ 'home.title': 'Welcome to {{appName}}, {{name}}' });
    const branding = TestBed.inject(BrandingService).branding;

    expect(component.userName).toBe('Asha Rao');
    expect(el().textContent).toContain(`Welcome to ${branding.appName}, Asha Rao`);
  });

  it('falls back from name to the email prefix to a default name', () => {
    const component = create();
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { 'home.defaultName': 'friend' });
    translate.use('en');

    user.name = '';
    user.email = 'ravi.k@example.com';
    expect(component.userName).toBe('ravi.k');
    user.email = undefined;
    expect(component.userName).toBe('friend');
  });

  it('shows a card for every application of the suite', () => {
    create();

    expect(cards().map((c) => c.getAttribute('data-app'))).toEqual(NAV_AREAS.map((area) => area.key).filter((key) => key !== 'train'));
  });

  describe('which applications the organization and the user may see', () => {
    it('loads the organization subscriptions when it opens', () => {
      create();

      expect(subscriptions.load).toHaveBeenCalledWith(false);
    });

    it('hides applications the organization is not subscribed to, also from the stats and the filter chips', () => {
      subscribedCodes.set([APP_CODE_BY_SUITE_KEY['wallet']]);
      const component = create();

      const keys = cards().map((c) => c.getAttribute('data-app'));
      expect(keys).toContain('wallet');
      expect(keys).not.toContain('matrimony');
      expect(keys).not.toContain('food');
      expect(component.stats.apps).toBe(keys.length);
      expect(testId('stat-available')).toContain(`/ ${keys.length}`);
      component.setFilter('locked');
      refresh();
      expect(cards().map((c) => c.getAttribute('data-app'))).not.toContain('matrimony');
    });

    it('shows platform tooling areas whatever the subscriptions', () => {
      subscribedCodes.set([]);
      create();

      expect(cards().map((c) => c.getAttribute('data-app'))).toEqual(NAV_AREAS.map((a) => a.key).filter((k) => CORE_SUITE_APP_KEYS.includes(k)));
    });

    it('hides a subscribed application the user can neither open nor is granted, and shows it locked when granted', () => {
      allowed = (permission) => !permission.startsWith('view_matrimony');
      granted = [];
      create();
      expect(card('matrimony')).toBeNull();

      granted = [APP_CODE_BY_SUITE_KEY['matrimony']];
      refresh();
      expect(card('matrimony').classList.contains('app-card--locked')).toBe(true);
    });

    it('shows a loading placeholder and no cards while the subscriptions load', () => {
      status.set('loading');
      create();

      expect(el().querySelector('[data-testid="apps-loading"]')).not.toBeNull();
      expect(cards().filter((c) => c.hasAttribute('data-app'))).toHaveLength(0);
      expect(testId('stat-available')).toContain('0');
    });

    it('fails closed with a message and a retry when the subscriptions cannot be read', () => {
      status.set('failed');
      create();

      expect(el().querySelector('[data-testid="apps-error"]')).not.toBeNull();
      expect(cards()).toHaveLength(0);

      (el().querySelector('[data-testid="apps-error"] button') as HTMLButtonElement).click();
      expect(subscriptions.load).toHaveBeenLastCalledWith(true);
    });
  });

  it('opens an application at its landing screen and previews its screens as links', () => {
    create();

    const matrimony = card('matrimony');
    expect(matrimony.querySelector('.app-card__open')?.getAttribute('href')).toBe('/matrimony/dashboard');
    expect(matrimony.querySelectorAll('.app-card__chips a')).toHaveLength(3);
    expect(matrimony.classList.contains('app-card--locked')).toBe(false);
  });

  it('shows an application the user may not use as not enabled, with no way in', () => {
    allowed = (permission) => !permission.startsWith('view_matrimony');
    create();

    const matrimony = card('matrimony');
    expect(matrimony.classList.contains('app-card--locked')).toBe(true);
    expect(matrimony.querySelector('.app-card__open')).toBeNull();
    expect(matrimony.querySelectorAll('.app-card__chips a')).toHaveLength(0);
    expect(matrimony.querySelector('.app-card__help')).not.toBeNull();
  });

  it('counts the applications and screens in the hero strip', () => {
    allowed = () => false;
    const component = create();

    const stats = component.stats;
    expect(testId('stat-available')).toContain(`${stats.available}`);
    expect(testId('stat-available')).toContain(`${stats.apps}`);
    expect(testId('stat-locked')).toBe(`${stats.locked}`);
    expect(testId('stat-screens')).toBe(`${stats.screens}`);
    expect(stats.locked).toBeGreaterThan(0);
  });

  it('narrows the grid with the filter chips', () => {
    allowed = (permission) => permission === 'view_reports_dashboard';
    const component = create();

    component.setFilter('available');
    refresh();
    const availableKeys = cards().map((c) => c.getAttribute('data-app'));
    expect(availableKeys).toContain('reports');
    expect(availableKeys).not.toContain('matrimony');

    component.setFilter('locked');
    refresh();
    const lockedKeys = cards().map((c) => c.getAttribute('data-app'));
    expect(lockedKeys).toContain('matrimony');
    expect(lockedKeys).not.toContain('reports');
  });

  it('searches applications by the name of their screens, and offers a reset when nothing matches', () => {
    const component = create({ 'nav.items.walletTeamMovement': 'Team movement', 'nav.areas.wallet': 'Wallet', 'home.apps.none': 'Nothing found' });

    component.query = 'team movement';
    refresh();
    expect(cards().map((c) => c.getAttribute('data-app'))).toContain('wallet');

    component.query = 'no such application anywhere';
    refresh();
    expect(cards()).toHaveLength(0);
    expect(el().querySelector('.hub-empty')?.textContent).toContain('Nothing found');

    (el().querySelector('.hub-empty__reset') as HTMLButtonElement).click();
    refresh();
    expect(component.query).toBe('');
    expect(cards()).toHaveLength(NAV_AREAS.length - 1);
  });

  it('never shows Train, even when every application is subscribed', () => {
    create();

    expect(card('train')).toBeNull();
  });

  it('shows every platform capability, as a link only when the user may open its screen', () => {
    allowed = (permission) => permission === 'view_roles';
    create();

    const tiles = Array.from(el().querySelectorAll('.cap'));
    expect(tiles).toHaveLength(PLATFORM_CAPABILITIES.length);
    expect(el().querySelector('[data-capability="access"] .cap__go')?.getAttribute('href')).toBe('/access-management/roles');
    expect(el().querySelector('[data-capability="audit"] .cap__go')).toBeNull();
  });

  it('sends a test notification to the signed-in user over in-app and push', () => {
    const component = create();

    checkButton().click();

    expect(api.post).toHaveBeenCalledTimes(1);
    const [path, body] = api.post.mock.calls[0];
    expect(path).toBe('/v1/nms/notify');
    expect(body.requestObject).toMatchObject({ event: 'TEST_NOTIFICATION', userIds: ['u1'], channels: ['IN_APP', 'FCM_PUSH'] });
    expect(notify.success).toHaveBeenCalledWith('home.messages.testSent');
    expect(component.sendingTestNotification).toBe(false);
  });

  it('disables the send button and changes its label while the request is outstanding', () => {
    const pending = new Subject<unknown>();
    api.post.mockReturnValue(pending as Observable<unknown>);
    const component = create();

    checkButton().click();
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();

    expect(component.sendingTestNotification).toBe(true);
    expect(checkButton().disabled).toBe(true);
    expect(checkButton().textContent).toContain('home.placeholder.sending');

    pending.next({});
    pending.complete();
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(checkButton().disabled).toBe(false);
  });

  it('shows the server detail when the test notification fails, or a default message', () => {
    const component = create();

    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'NMS is down' } })));
    component.sendTestNotification();
    expect(notify.error).toHaveBeenLastCalledWith('NMS is down');
    expect(component.sendingTestNotification).toBe(false);

    api.post.mockReturnValue(throwError(() => new Error('x')));
    component.sendTestNotification();
    expect(notify.error).toHaveBeenLastCalledWith('home.messages.testFailed');
  });

  it('refuses to send a test notification when the session has no user id', () => {
    user.id = undefined;
    const component = create();

    component.sendTestNotification();

    expect(api.post).not.toHaveBeenCalled();
    expect(notify.error).toHaveBeenCalledWith('home.messages.noUserId');
    expect(component.sendingTestNotification).toBe(false);
  });
});
