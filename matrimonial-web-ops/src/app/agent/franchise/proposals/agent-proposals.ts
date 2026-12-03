import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap, takeUntil, tap } from 'rxjs';

import { AgentReferral, ApiErrorEnvelope } from '../../../shared/models/models';
import { ToastService } from '../../../shared/services/toast-service';
import {
  FRANCHISE_MATRIMONY_KEYS, FRANCHISE_MATRIMONY_PRIVILEGES, LOOKUP_DEBOUNCE_MS, LOOKUP_MIN_CHARS, PROPOSALS_PAGE_SIZE, PROPOSAL_STAGE_ORDER,
} from '../franchise-matrimony.constants';
import { stageLabelKey } from '../franchise-matrimony.helpers';
import { CustomerLookup, Proposal, ProposalStage } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';

/**
 * The agent's proposals: who has been shown to whom and where each stands, filtered by stage, and the form that starts a new one
 * between two of the agent's customers (both must have consented to be shown).
 */
@Component({
  selector: 'app-agent-proposals',
  standalone: false,
  templateUrl: './agent-proposals.html',
})
export class AgentProposals implements OnInit, OnDestroy {
  private readonly service = inject(FranchiseMatrimonyService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroy$ = new Subject<void>();
  private readonly lookupText$ = new Subject<string>();

  readonly privileges = FRANCHISE_MATRIMONY_PRIVILEGES;
  readonly stages = PROPOSAL_STAGE_ORDER;
  readonly size = PROPOSALS_PAGE_SIZE;

  proposals: Proposal[] = [];
  customers: AgentReferral[] = [];
  stage: ProposalStage | '' = '';
  page = 0;
  totalElements = 0;
  loading = false;
  creating = false;
  profileAId = '';
  profileBId = '';
  lookupQuery = '';
  lookupResults: CustomerLookup[] = [];
  lookupLoading = false;
  /** The customer picked from the lookup as side B (shown so the agent sees who was chosen). */
  selectedB: CustomerLookup | null = null;

  /** Whether side B is found by searching every franchise; without the privilege the agent's own customers are offered. */
  get canLookup(): boolean {
    return this.access.can(this.privileges.lookupCustomers);
  }

  ngOnInit(): void {
    this.lookupText$
      .pipe(
        debounceTime(LOOKUP_DEBOUNCE_MS),
        distinctUntilChanged(),
        tap((text) => {
          this.lookupLoading = text.length >= LOOKUP_MIN_CHARS;
          if (!this.lookupLoading) {
            this.lookupResults = [];
          }
        }),
        switchMap((text) =>
          text.length < LOOKUP_MIN_CHARS
            ? of(null)
            : this.service.lookupCustomers(text).pipe(
                catchError(() => {
                  this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.lookupFailed));
                  return of(null);
                }),
              ),
        ),
        takeUntil(this.destroy$),
      )
      .subscribe((page) => {
        this.lookupLoading = false;
        this.lookupResults = page?.content ?? [];
      });
    this.load();
    this.service.customers().subscribe({
      next: (page) => (this.customers = page.content.filter((customer) => !!customer.profileId)),
      error: () => (this.customers = []),
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Called as the agent types in the lookup box. */
  onLookupInput(text: string): void {
    this.lookupQuery = text;
    this.lookupText$.next(text.trim());
  }

  pickLookup(customer: CustomerLookup): void {
    this.selectedB = customer;
    this.profileBId = customer.profileId;
  }

  clearLookupPick(): void {
    this.selectedB = null;
    this.profileBId = '';
  }

  /** Name, city and age of a looked-up customer on one line. */
  lookupLabel(customer: CustomerLookup): string {
    const parts = [customer.fullName ?? customer.profileId, customer.city, customer.age !== null ? String(customer.age) : null];
    return parts.filter((part) => !!part).join(', ');
  }

  load(page = 0): void {
    this.page = Math.max(page, 0);
    this.loading = true;
    this.service.proposals(this.page, this.size, this.stage).subscribe({
      next: (result) => {
        this.proposals = result.content;
        this.totalElements = result.totalElements;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.proposalsFailed));
      },
    });
  }

  get hasPrevious(): boolean {
    return this.page > 0;
  }

  get hasNext(): boolean {
    return (this.page + 1) * this.size < this.totalElements;
  }

  /** The stage in the user's language, or the code itself when there is no translation. */
  stageLabel(stage: string): string {
    const key = stageLabelKey(stage);
    return key ? this.translate.instant(key) : stage;
  }

  customerLabel(customer: AgentReferral): string {
    return customer.fullName ?? customer.email ?? customer.referredUserId;
  }

  sideLabel(side: { fullName: string | null; city: string | null; profileId: string }): string {
    return side.fullName ? (side.city ? `${side.fullName} (${side.city})` : side.fullName) : side.profileId;
  }

  create(): void {
    if (this.creating) {
      return;
    }
    if (!this.profileAId || !this.profileBId) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.chooseBothCustomers));
      return;
    }
    if (this.profileAId === this.profileBId) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.sameCustomer));
      return;
    }
    this.creating = true;
    this.service.createProposal({ profileAId: this.profileAId, profileBId: this.profileBId }).subscribe({
      next: (detail) => {
        this.creating = false;
        this.toast.success(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.proposalCreated));
        void this.router.navigate(['/agent/proposals', detail.proposal.id]);
      },
      error: (err: HttpErrorResponse) => {
        this.creating = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(FRANCHISE_MATRIMONY_KEYS.createFailed));
      },
    });
  }
}
