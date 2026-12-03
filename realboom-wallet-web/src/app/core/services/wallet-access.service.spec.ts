import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { environment } from '../../../environments/environment';
import { UAM_PATHS } from '../constants/auth.constants';
import { ADMIN_WALLET_PERMISSION_KEYS } from '../constants/wallet-access.constants';
import { PrivilegeService } from './privilege.service';
import { WalletAccessService } from './wallet-access.service';

const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;

describe('WalletAccessService', () => {
  let access: WalletAccessService;
  let privileges: PrivilegeService;
  let http: HttpTestingController;

  function signIn(role: string): void {
    localStorage.setItem('access_token', 'at');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role, mustChangePassword: false }));
  }

  function setUp(): void {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    access = TestBed.inject(WalletAccessService);
    privileges = TestBed.inject(PrivilegeService);
    http = TestBed.inject(HttpTestingController);
  }

  function grant(permissions: string[]): void {
    privileges.load().subscribe();
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions, privilegeIds: [] } });
  }

  function failPrivileges(): void {
    privileges.load().subscribe();
    http.expectOne(PRIVILEGES_URL).flush(null, { status: 503, statusText: 'Unavailable' });
  }

  beforeEach(() => localStorage.clear());
  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('derives the admin keys from the shared privilege map', () => {
    setUp();
    expect(ADMIN_WALLET_PERMISSION_KEYS).toContain('view_wallet_overview');
    expect(ADMIN_WALLET_PERMISSION_KEYS.every((k) => k.startsWith('view_wallet_'))).toBe(true);
  });

  it('lets an agent in and lands them on /agent', () => {
    signIn('CUSTOMER');
    setUp();
    grant([...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);
    expect(access.isAgent()).toBe(true);
    expect(access.isAdmin()).toBe(false);
    expect(access.isAllowed()).toBe(true);
    expect(access.landingPath()).toBe('/agent');
  });

  it('lands an administrator in the admin area, even when they are also an agent', () => {
    signIn('MANAGER');
    setUp();
    grant([...ROU_PERMISSION_PRIVILEGES['view_wallet_overview'], ...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);
    expect(access.isAdmin()).toBe(true);
    expect(access.landingPath()).toBe('/admin');
  });

  it('lands an administrator without the overview on the first admin screen they may open', () => {
    signIn('MANAGER');
    setUp();
    grant([...ROU_PERMISSION_PRIVILEGES['view_wallet_journals'], ...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);
    expect(access.landingPath()).toBe('/admin/journals');
  });

  it('lands an agent without the wallet overview on the first agent screen they may open', () => {
    signIn('AGENT');
    setUp();
    grant([...ROU_PERMISSION_PRIVILEGES['view_agent_customers']]);
    expect(access.isAgent()).toBe(true);
    expect(access.landingPath()).toBe('/agent/customers');
  });

  it('keeps out a user with no wallet privilege, whatever their role', () => {
    signIn('SUPER_ADMIN');
    setUp();
    grant(['BOOKING_LIST', 'UAM_USER_MANAGE']);
    expect(access.isAllowed()).toBe(false);
    expect(access.landingPath()).toBeNull();
  });

  it('says no while privileges are still loading', () => {
    signIn('AGENT');
    setUp();
    privileges.load().subscribe();
    expect(access.isAllowed()).toBe(false);
    expect(access.landingPath()).toBeNull();
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions: [], privilegeIds: [] } });
  });

  it('lets nobody in when privileges could not be loaded, whatever their role is called', () => {
    signIn('AGENT');
    setUp();
    failPrivileges();
    expect(privileges.status).toBe('failed');
    expect(access.isAllowed()).toBe(false);
    expect(access.landingPath()).toBeNull();

    TestBed.resetTestingModule();
    localStorage.clear();
    signIn('SUPER_ADMIN');
    setUp();
    failPrivileges();
    expect(access.isAllowed()).toBe(false);
  });

  it('is never allowed when signed out', () => {
    setUp();
    expect(access.isAllowed()).toBe(false);
    expect(access.landingPath()).toBeNull();
  });

  describe('with the Wallet home switched on', () => {
    beforeEach(() => (environment.walletHome = true));
    afterEach(() => (environment.walletHome = false));

    it('starts everyone who may use the portal on the home', () => {
      signIn('CUSTOMER');
      setUp();
      grant([...ROU_PERMISSION_PRIVILEGES['view_agent_wallet']]);

      expect(access.landingPath()).toBe('/home');
    });

    it('still sends someone with no wallet access nowhere', () => {
      signIn('CUSTOMER');
      setUp();
      grant([]);

      expect(access.landingPath()).toBeNull();
    });
  });
});
