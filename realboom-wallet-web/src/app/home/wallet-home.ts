import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouBriefingNote, RouChartSpec } from 'rou-shared-lib';
import { Subscription } from 'rxjs';
import { WalletScopeService } from '../admin/shared/wallet-scope.service';
import { WalletAdminService } from '../admin/shared/wallet-admin.service';
import { WalletAccessService } from '../core/services/wallet-access.service';
import { walletPath } from '../core/utils/wallet-host';
import { WALLET_HOME_OVERVIEW_PERMISSION, WALLET_HOME_RECONCILIATION_PERMISSION, WALLET_HOME_SECTIONS } from './wallet-home.constants';
import { WalletHomeKpi, liabilitySpec, overviewKpis, perAppSpec, walletBriefing } from './wallet-home.helpers';
import { HomeCard, HomeSection } from './wallet-home.models';

/**
 * The Wallet home: for someone who may open the wallet overview, a banner with the platform figures, headline cards and two
 * charts read from the overview the admin screens already use; then what the person can do, in plain words, as cards that open
 * the existing screens. A card shows only when the person may open the screen behind it, so nobody is offered something they
 * cannot use. Agents (who have no overview) see the task cards only: the portal has no other data source for a home.
 */
@Component({
  selector: 'app-wallet-home',
  standalone: false,
  templateUrl: './wallet-home.html',
  styleUrl: './wallet-home.scss',
})
export class WalletHome implements OnInit, OnDestroy {
  private readonly access = inject(WalletAccessService);
  private readonly admin = inject(WalletAdminService);
  private readonly scope = inject(WalletScopeService);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);
  private subscription: Subscription | null = null;

  /** What the overview draws; empty until it has loaded, or for someone who may not read it. */
  kpis: WalletHomeKpi[] = [];
  liabilityChart: RouChartSpec | null = null;
  perAppChart: RouChartSpec | null = null;
  briefing: { headline: string; emphasis: string; notes: RouBriefingNote[] } | null = null;
  /** True while the figures are those of every organization together; only the platform organization gets them, anyone else gets their own. */
  allOrganizations = false;
  /** Whether the combined view could be read, so the switch back and forth is offered. */
  canSwitchScope = false;

  ngOnInit(): void {
    if (!this.access.canOpen(WALLET_HOME_OVERVIEW_PERMISSION)) {
      return;
    }
    this.load(this.scope.resolved ? this.scope.allOrganizations : true);
  }

  /** Switches between every organization together and the session's own organization. */
  toggleScope(): void {
    this.load(!this.allOrganizations);
  }

  /** Reads the figures; the combined view is tried first and, when the caller may not have it, the own organization is shown instead. */
  private load(all: boolean): void {
    this.subscription?.unsubscribe();
    this.subscription = this.admin.overview(all).subscribe({
      next: (overview) => {
        this.allOrganizations = all;
        this.canSwitchScope = this.canSwitchScope || all;
        this.scope.set(all);
        const t = (key: string, params?: Record<string, unknown>): string => this.translate.instant(key, params);
        this.kpis = overviewKpis(overview, t);
        this.liabilityChart = liabilitySpec(overview, t);
        this.perAppChart = perAppSpec(overview.perApp ?? [], t);
        this.briefing = walletBriefing(overview, this.access.canOpen(WALLET_HOME_RECONCILIATION_PERMISSION), t);
        this.cdr.markForCheck();
      },
      // the task cards below do not depend on the overview, so a failed read just leaves the figures out
      error: () => {
        if (all) {
          this.load(false);
          return;
        }
        this.cdr.markForCheck();
      },
    });
  }

  ngOnDestroy(): void {
    this.subscription?.unsubscribe();
  }

  /** The sections with only the cards this person may open; empty sections are left out. */
  get sections(): HomeSection[] {
    return WALLET_HOME_SECTIONS
      .map((section) => ({ ...section, cards: section.cards.filter((card) => this.access.canOpen(card.permission)) }))
      .filter((section) => section.cards.length > 0);
  }

  /** The card's link, with the host prefix when the portal is mounted inside Rider_Web. */
  href(card: HomeCard): string {
    return card.external ? card.path : walletPath(card.path);
  }
}
