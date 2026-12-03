import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { WalletAdminService } from '../admin/shared/wallet-admin.service';
import { WalletOverview as OverviewData } from '../admin/shared/wallet.models';
import { WalletAccessService } from '../core/services/wallet-access.service';
import { enterHostMode } from '../core/utils/wallet-host';
import { WalletHome } from './wallet-home';
import { WALLET_HOME_SECTIONS } from './wallet-home.constants';

const OVERVIEW = {
  customerOutstanding: { code: 'INR', value: 1000.00 }, customerHeld: { code: 'INR', value: 0.00 }, agentFloatOutstanding: { code: 'INR', value: 500.00 }, agentEarningsOwed: { code: 'INR', value: 250.00 }, totalLiability: { code: 'INR', value: 1750.00 },
  customerCount: 12, agentCount: 3, perApp: [{ appCode: 'MATRI', issued: { code: 'INR', value: 900.00 }, purchased: { code: 'INR', value: 0 }, consumed: { code: 'INR', value: 300.00 }, refunded: { code: 'INR', value: 0 }, commission: { code: 'INR', value: 0 }, expired: { code: 'INR', value: 0 } }],
  lastReconciliation: { mismatchCount: 2 },
} as unknown as OverviewData;

describe('WalletHome', () => {
  let open: Set<string> | 'all';
  const overview = vi.fn();

  function create(): WalletHome {
    TestBed.configureTestingModule({
      declarations: [WalletHome],
      imports: [TranslateModule.forRoot()],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: WalletAccessService, useValue: { canOpen: (k: string) => open === 'all' || open.has(k) } },
        { provide: WalletAdminService, useValue: { overview } },
      ],
    });
    return TestBed.createComponent(WalletHome).componentInstance;
  }

  beforeEach(() => overview.mockReset().mockReturnValue(of(OVERVIEW)));
  afterEach(() => {
    enterHostMode('', '/login', null as unknown as string);
    TestBed.resetTestingModule();
  });

  it('shows every card to someone who may open every screen', () => {
    open = 'all';
    const home = create();
    expect(home.sections).toHaveLength(WALLET_HOME_SECTIONS.length);
  });

  it('shows only the cards the person may open and drops empty sections', () => {
    open = new Set(['view_agent_wallet']);
    const sections = create().sections;
    expect(sections.length).toBeGreaterThan(0);
    const cards = sections.flatMap((s) => s.cards);
    expect(cards.length).toBeGreaterThan(0);
    expect(cards.every((c) => c.permission === 'view_agent_wallet')).toBe(true);
    expect(sections.every((s) => s.cards.length > 0)).toBe(true);
    expect(sections.length).toBeLessThan(WALLET_HOME_SECTIONS.length);
  });

  it('shows nothing when nothing may be opened', () => {
    open = new Set();
    expect(create().sections).toEqual([]);
  });

  it('prefixes in-portal links with the host path and leaves external links alone', () => {
    open = 'all';
    const home = create();
    enterHostMode('/wallet', '/auth/login', '/today');
    const card = { path: '/agent/load', external: false } as never;
    expect(home.href(card)).toBe('/wallet/agent/load');
    expect(home.href({ path: '/somewhere', external: true } as never)).toBe('/somewhere');
  });

  it('reads no overview for someone who may not open it (an agent)', () => {
    open = new Set(['view_agent_wallet']);
    const home = create();
    home.ngOnInit();
    expect(overview).not.toHaveBeenCalled();
    expect(home.briefing).toBeNull();
    expect(home.kpis).toEqual([]);
  });

  it('draws the banner, headline cards and both charts from the overview', () => {
    open = new Set(['view_wallet_overview', 'view_wallet_reconciliation']);
    const home = create();
    home.ngOnInit();
    expect(overview).toHaveBeenCalledTimes(1);
    expect(home.kpis).toHaveLength(6);
    expect(home.kpis[0].value).toContain('1.8k');
    expect(home.kpis[4].value).toBe('12');
    expect(home.liabilityChart).toMatchObject({ type: 'donut', series: [1000, 500, 250] });
    expect(home.perAppChart).toMatchObject({ type: 'bar', labels: ['MATRI'] });
    expect(home.briefing?.notes.map((n) => n.link)).toEqual([undefined, undefined, '/admin/reconciliation']);
    home.ngOnDestroy();
  });

  it('leaves the reconciliation note unlinked without the reconciliation permission', () => {
    open = new Set(['view_wallet_overview']);
    const home = create();
    home.ngOnInit();
    expect(home.briefing?.notes[2].link).toBeUndefined();
  });

  it('keeps the task cards and shows no figures when the overview cannot be read', () => {
    open = 'all';
    overview.mockReturnValue(throwError(() => new Error('down')));
    const home = create();
    home.ngOnInit();
    expect(home.briefing).toBeNull();
    expect(home.sections.length).toBeGreaterThan(0);
  });
});
