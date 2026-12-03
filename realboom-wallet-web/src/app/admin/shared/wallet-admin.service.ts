import { CashHandover, TeamMovementView } from '../../agent/agent-wallet.models';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PageView } from '../../shared/models/api-envelopes.models';
import { dayEnd, dayStart } from './wallet-amount.util';
import { WalletHttpService } from './wallet-http.service';
import { WALLET_API } from './wallet.constants';
import {
  AccountFilter,
  AccountStatusRequest,
  AccountView,
  AdjustmentRequest,
  AdminUserWallet,
  AppSummaryRow,
  CreditLimitRequest,
  DateRange,
  EntryFilter,
  EntryView,
  FloatTopupRequest,
  GrantRequest,
  JournalDetail,
  JournalFilter,
  JournalView,
  ReconciliationRun,
  ReverseRequest,
  SettlementCell,
  ApprovalSubmitted,
  CashSettlementRequest,
  DepartmentHead,
  WalletAlert,
  WalletTreasury,
  WalletTreasuryAllocationRequest,
  WalletDispute,
  WalletDisputeRequest,
  WalletDisputeResolutionRequest,
  WalletPeriodClose,
  WalletPeriodCloseRequest,
  WalletAlertList,
  WalletAlertSettings,
  WalletAlertSettingsRequest,
  WalletApp,
  WalletOverview,
} from './wallet.models';

/**
 * Admin / ops calls of Rider_WalletService (`/api/v1/wallet/admin/**`, privileges WALLET_ADMIN_*). Pages are
 * one-based on this side. Methods that move value take the `Idempotency-Key` the caller keeps per submission
 * (IdempotencyKeyHolder), so a retried submission reuses it.
 */
@Injectable({ providedIn: 'root' })
export class WalletAdminService {
  private readonly api = inject(WalletHttpService);

  /** The overview of the session's organization; `allOrganizations` asks for every organization together (the platform organization only). */
  overview(allOrganizations = false): Observable<WalletOverview> {
    return this.api.get<WalletOverview>(WALLET_API.overview, allOrganizations ? { scope: 'ALL' } : undefined);
  }

  accounts(page: number, size: number, filter: AccountFilter): Observable<PageView<AccountView>> {
    return this.api.getPage<AccountView>(WALLET_API.accounts, page, size, {
      ownerType: filter.ownerType,
      ownerId: filter.ownerId?.trim(),
      type: filter.type,
      status: filter.status,
      appCode: filter.appCode,
    });
  }

  accountEntries(accountId: string, page: number, size: number, filter: EntryFilter): Observable<PageView<EntryView>> {
    return this.api.getPage<EntryView>(WALLET_API.accountEntries(accountId), page, size, {
      app: filter.app,
      direction: filter.direction,
      from: dayStart(filter.from),
      to: dayEnd(filter.to),
    });
  }

  /** Where a manager's credits went down their team (read-only), optionally for one app and a date range. */
  teamMovement(userId: string, filter: { app: string; from: string; to: string }): Observable<TeamMovementView> {
    return this.api.get<TeamMovementView>(WALLET_API.teamMovement(userId.trim()), {
      app: filter.app,
      from: dayStart(filter.from),
      to: dayEnd(filter.to),
    });
  }

  userWallet(userId: string): Observable<AdminUserWallet> {
    return this.api.get<AdminUserWallet>(WALLET_API.userWallet(userId.trim()));
  }

  journals(page: number, size: number, filter: JournalFilter): Observable<PageView<JournalView>> {
    return this.api.getPage<JournalView>(WALLET_API.journals, page, size, {
      type: filter.type,
      app: filter.app,
      user: filter.user.trim(),
      agent: filter.agent.trim(),
      status: filter.status,
      from: dayStart(filter.from),
      to: dayEnd(filter.to),
    });
  }

  journal(journalId: string): Observable<JournalDetail> {
    return this.api.get<JournalDetail>(WALLET_API.journal(journalId));
  }

  /** The organization's issuing budgets and recent movements. */
  treasury(): Observable<WalletTreasury> {
    return this.api.get<WalletTreasury>(WALLET_API.treasury);
  }

  allocateTreasury(body: WalletTreasuryAllocationRequest, idempotencyKey: string): Observable<WalletTreasury> {
    return this.api.post<WalletTreasury, WalletTreasuryAllocationRequest>(WALLET_API.treasuryAllocations, body, idempotencyKey);
  }

  /** The organization's disputes, newest first; {@code status} OPEN or blank for all. */
  disputes(status: string): Observable<WalletDispute[]> {
    return this.api.get<WalletDispute[]>(WALLET_API.disputes, status ? { status } : undefined);
  }

  raiseDispute(body: WalletDisputeRequest, idempotencyKey: string): Observable<WalletDispute> {
    return this.api.post<WalletDispute, WalletDisputeRequest>(WALLET_API.disputes, body, idempotencyKey);
  }

  resolveDispute(id: string, body: WalletDisputeResolutionRequest): Observable<WalletDispute> {
    return this.api.post<WalletDispute, WalletDisputeResolutionRequest>(WALLET_API.disputeResolution(id), body);
  }

  /** Closed periods of the organization, newest first. */
  periodCloses(): Observable<WalletPeriodClose[]> {
    return this.api.get<WalletPeriodClose[]>(WALLET_API.periodCloses);
  }

  closePeriod(body: WalletPeriodCloseRequest): Observable<WalletPeriodClose> {
    return this.api.post<WalletPeriodClose, WalletPeriodCloseRequest>(WALLET_API.periodCloses, body);
  }

  /** The organization's alerts; {@code status} OPEN or blank for all. */
  alerts(status: string): Observable<WalletAlertList> {
    return this.api.get<WalletAlertList>(WALLET_API.alerts, status ? { status } : undefined);
  }

  acknowledgeAlert(id: string): Observable<WalletAlert> {
    return this.api.put<WalletAlert, Record<string, never>>(WALLET_API.alertAcknowledgement(id), {});
  }

  alertSettings(): Observable<WalletAlertSettings> {
    return this.api.get<WalletAlertSettings>(WALLET_API.alertSettings);
  }

  saveAlertSettings(body: WalletAlertSettingsRequest): Observable<WalletAlertSettings> {
    return this.api.put<WalletAlertSettings, WalletAlertSettingsRequest>(WALLET_API.alertSettings, body);
  }

  /** The organization's departments that have a head with a user account. */
  departmentHeads(): Observable<DepartmentHead[]> {
    return this.api.get<DepartmentHead[]>(WALLET_API.departmentHeads);
  }

  requestGrantApproval(body: GrantRequest): Observable<ApprovalSubmitted> {
    return this.api.post<ApprovalSubmitted, GrantRequest>(WALLET_API.approvalGrant, body);
  }

  requestFloatApproval(agentUserId: string, body: FloatTopupRequest): Observable<ApprovalSubmitted> {
    return this.api.post<ApprovalSubmitted, FloatTopupRequest>(WALLET_API.approvalFloatTopup(agentUserId), body);
  }

  requestAdjustmentApproval(body: AdjustmentRequest): Observable<ApprovalSubmitted> {
    return this.api.post<ApprovalSubmitted, AdjustmentRequest>(WALLET_API.approvalAdjustment, body);
  }

  /** The organization's cash handover requests in a status (waiting ones by default). */
  cashHandovers(status = 'PENDING'): Observable<CashHandover[]> {
    return this.api.get<CashHandover[]>(`${WALLET_API.cashHandovers}?status=${encodeURIComponent(status)}`);
  }

  confirmHandover(id: string, body: { appCode: string; note?: string }): Observable<CashHandover> {
    return this.api.post<CashHandover, { appCode: string; note?: string }>(WALLET_API.cashHandoverConfirm(id), body);
  }

  rejectHandover(id: string, reason: string): Observable<CashHandover> {
    return this.api.post<CashHandover, { reason: string }>(WALLET_API.cashHandoverReject(id), { reason });
  }

  /** Confirms that cash a staff member collected has reached the organization. */
  settleCash(body: CashSettlementRequest, idempotencyKey: string): Observable<JournalView> {
    return this.api.post<JournalView, CashSettlementRequest>(WALLET_API.cashSettlements, body, idempotencyKey);
  }

  grant(body: GrantRequest, idempotencyKey: string): Observable<JournalView> {
    return this.api.post<JournalView, GrantRequest>(WALLET_API.grants, body, idempotencyKey);
  }

  floatTopup(agentUserId: string, body: FloatTopupRequest, idempotencyKey: string): Observable<JournalView> {
    return this.api.post<JournalView, FloatTopupRequest>(WALLET_API.floatTopups(agentUserId), body, idempotencyKey);
  }

  /** Not value-moving: no idempotency key. */
  setCreditLimit(agentUserId: string, body: CreditLimitRequest): Observable<AccountView> {
    return this.api.put<AccountView, CreditLimitRequest>(WALLET_API.creditLimit(agentUserId), body);
  }

  adjust(body: AdjustmentRequest, idempotencyKey: string): Observable<JournalView> {
    return this.api.post<JournalView, AdjustmentRequest>(WALLET_API.adjustments, body, idempotencyKey);
  }

  reverse(journalId: string, body: ReverseRequest, idempotencyKey: string): Observable<JournalView> {
    return this.api.post<JournalView, ReverseRequest>(WALLET_API.journalReverse(journalId), body, idempotencyKey);
  }

  setAccountStatus(accountId: string, body: AccountStatusRequest): Observable<AccountView> {
    return this.api.put<AccountView, AccountStatusRequest>(WALLET_API.accountStatus(accountId), body);
  }

  apps(): Observable<WalletApp[]> {
    return this.api.get<WalletApp[]>(WALLET_API.apps);
  }

  appSummary(range: DateRange): Observable<AppSummaryRow[]> {
    return this.api.get<AppSummaryRow[]>(WALLET_API.reportAppSummary, { from: dayStart(range.from), to: dayEnd(range.to) });
  }

  settlement(range: DateRange): Observable<SettlementCell[]> {
    return this.api.get<SettlementCell[]>(WALLET_API.reportSettlement, { from: dayStart(range.from), to: dayEnd(range.to) });
  }

  reconciliationRuns(page: number, size: number): Observable<PageView<ReconciliationRun>> {
    return this.api.getPage<ReconciliationRun>(WALLET_API.reconciliationRuns, page, size);
  }
}
