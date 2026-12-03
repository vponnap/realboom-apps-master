import { ChangeDetectorRef, Component, Inject, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';

import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { Subscription } from 'rxjs';
import { finalize } from 'rxjs/operators';
import {
  ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_FALLBACK_CURRENCY, RouCommonTableColumn, RouStatCardItem, RouTimezoneService, rouAmountOrNull, rouReadSetting,
} from 'rou-shared-lib';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { TranslateService } from '@ngx-translate/core';
import { NotificationService } from '../shared/services/notification-service';
import {
  SUPPORT_CATEGORY_FILTERS,
  SUPPORT_CATEGORY_LABEL_KEYS,
  SUPPORT_CREATED_AT_FORMAT,
  SUPPORT_ISSUE_TYPE_LABEL_KEYS,
  SUPPORT_PAGE_SIZE_OPTIONS,
  SUPPORT_PRIORITY_LABEL_KEYS,
  SUPPORT_REQUESTER_FILTERS,
  SUPPORT_REQUESTER_TYPE_LABEL_KEYS,
  SUPPORT_ROLE_LABEL_KEYS,
  SUPPORT_STAT_TILES,
  SUPPORT_STATUS_FILTERS,
  SUPPORT_STATUS_LABEL_KEYS,
  SUPPORT_TABLE_COLUMNS,
  SupportStatId,
} from './support.constants';
import { TicketDetailDialog } from './ticket-detail-dialog/ticket-detail-dialog';
import { SupportApiMessage, canEscalateTicket, isTicketActive, requesterTypeCode } from './support-ticket.helpers';

export interface SupportTicket {
  id: string;
  ticketReference?: string;
  ticket_id: string;
  raisedByType?: string;
  raised_by_type: string;
  raisedById?: string;
  raised_by_id: string;
  issueType?: string;
  issue_type: string;
  description?: string;
  priority: string;
  status: string;
  ride_id?: string;
  sla_breached?: boolean;
  resolution_text?: string;
  action_taken?: string;
  refund_initiated?: boolean;
  refund_id?: string;
  created_at?: string;
  createdAt?: string;
  /** App tickets: CUSTOMER or DRIVER (from the requester's token); absent on tickets staff opened. */
  requesterType?: string | null;
  requesterId?: string | null;
  subject?: string | null;
  /** App tickets: RIDE, PAYMENT, ACCOUNT, SAFETY or OTHER. */
  category?: string | null;
  relatedRideId?: string | null;
  /** Time of the latest message the requester can see. */
  lastMessageAt?: string | null;
  /** The requester wrote something support has not answered yet. */
  unreadForStaff?: boolean;
  assignedTo?: string | null;
  slaBreach?: boolean;
  resolutionNotes?: string | null;
  messages?: SupportApiMessage[] | null;
}

export interface TicketsResponse {
  tickets?: SupportTicket[];
  total?: number;
  content?: SupportTicket[];
  totalElements?: number;
}

export interface SlaReport {
  total_open: number;
  sla_breached: number;
  average_resolution_time_hrs: number;
  total_resolved_today: number;
}

@Component({
  selector: 'app-support',
  templateUrl: './support.html',
  styleUrl: './support.scss',
  standalone: false,
})
export class Support implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  /** The app currency: a refund amount typed here is in it (the ticket names none). */
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });
  tickets: SupportTicket[] = [];
  filteredTickets: SupportTicket[] = [];
  slaReport: SlaReport | null = null;
  isLoading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  statusFilter = '';
  /** Client-side filters on the loaded page ('' = all); the AdminAPI list filters by status only. */
  requesterTypeFilter = '';
  categoryFilter = '';
  searchQuery = '';
  page = 1;
  limit = 20;
  total = 0;
  readonly pageSizeOptions = SUPPORT_PAGE_SIZE_OPTIONS;
  readonly statusFilters = SUPPORT_STATUS_FILTERS;
  readonly requesterFilters = SUPPORT_REQUESTER_FILTERS;
  readonly categoryFilters = SUPPORT_CATEGORY_FILTERS;
  columns: RouCommonTableColumn<SupportTicket>[] = [];

  get totalPages(): number { return Math.max(1, Math.ceil(this.total / this.limit)); }

  /** Footer page change (1-based). */
  onPageChange(page: number): void {
    if (page < 1 || page === this.page) return;
    this.page = page;
    this.loadTickets();
  }

  onPageSizeChange(size: number): void {
    this.limit = size;
    this.page = 1;
    this.loadTickets();
  }

  /** Headline tiles; the SLA report fills them, the list total is the fallback for open tickets. */
  get statCards(): RouStatCardItem[] {
    const none = this.translate.instant('adminShared.fields.none');
    const hours = this.slaReport?.average_resolution_time_hrs;
    const values: Record<SupportStatId, string | number> = {
      openTickets: this.slaReport?.total_open ?? this.total,
      slaBreached: this.slaReport?.sla_breached ?? 0,
      avgResolution: hours != null ? this.translate.instant('adminSupport.stats.hoursValue', { hours }) : none,
      resolvedToday: this.slaReport?.total_resolved_today ?? 0,
    };
    return SUPPORT_STAT_TILES.map((tile) => ({
      label: this.translate.instant(tile.labelKey),
      value: values[tile.id],
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  isResolveOpen = false;
  isEscalateOpen = false;
  isCreateOpen = false;

  resolveForm!: FormGroup;
  escalateForm!: FormGroup;
  createForm!: FormGroup;

  isResolving = false;
  isEscalating = false;
  isCreating = false;

  activeTicket: SupportTicket | null = null;

  // Entity search for create modal
  entityList: { id: string; label: string; sublabel: string }[] = [];
  entityListLoading = false;
  entitySearchQuery = '';
  selectedEntityName = '';
  showEntityDropdown = false;
  private actionTakenSub?: Subscription;

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private fb: FormBuilder,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Inject(LOCALE_ID) private locale: string,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.resolveForm = this.fb.group({
      resolution_text: ['', Validators.required],
      action_taken: ['none', Validators.required],
      refund_amount: [''],
    });

    this.escalateForm = this.fb.group({
      escalation_note: ['', Validators.required],
    });

    this.createForm = this.fb.group({
      raised_by_type: ['USER', Validators.required],
      raised_by_id: ['', Validators.required],
      issue_type: ['OTHER', Validators.required],
      priority: ['MEDIUM', Validators.required],
      description: ['', Validators.required],
    });

    this.createForm.get('raised_by_type')!.valueChanges.subscribe(() => {
      this.entityList = [];
      this.entitySearchQuery = '';
      this.selectedEntityName = '';
      this.showEntityDropdown = false;
      this.createForm.patchValue({ raised_by_id: '' });
      this.loadEntityList();
    });

    this.actionTakenSub = this.resolveForm.get('action_taken')!.valueChanges.subscribe((action) => {
      const refundControl = this.resolveForm.get('refund_amount');
      if (!refundControl) return;
      if (action === 'refund') {
        refundControl.setValidators([Validators.required, Validators.min(1)]);
      } else {
        refundControl.clearValidators();
        refundControl.setValue('');
      }
      refundControl.updateValueAndValidity();
    });

    this.loadTickets();
    this.loadSlaReport();
  }

  ngOnDestroy(): void {
    this.actionTakenSub?.unsubscribe();
  }

  loadTickets(): void {
    this.isLoading = true;
    this.hasError = false;
    const params: Record<string, any> = { page: this.page - 1, size: this.limit };
    if (this.statusFilter) params['status'] = this.statusFilter.toUpperCase();

    this.api.get<TicketsResponse>('/admin/support/tickets', params)
      .pipe(finalize(() => this.finishLoading('isLoading')))
      .subscribe({
      next: (res) => {
        this.tickets = res.content || res.tickets || [];
        this.total = res.totalElements || res.total || 0;
        this.lastUpdated = new Date();
        this.applyFilter();
      },
      error: (err) => {
        this.tickets = [];
        this.filteredTickets = [];
        this.hasError = true;
        this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.loadFailed'));
      },
    });
  }

  loadSlaReport(): void {
    this.api.get<SlaReport>('/admin/support/tickets/sla-report').subscribe({
      next: (res) => {
        this.slaReport = res;
        this.cdr.detectChanges();
      },
      error: () => {
        this.slaReport = null;
        this.cdr.detectChanges();
      },
    });
  }

  applyFilter(): void {
    const q = this.searchQuery.toLowerCase();
    this.filteredTickets = this.tickets.filter((t) => {
      const matchesSearch =
        !q ||
        (t.ticket_id || t.ticketReference || '').toLowerCase().includes(q) ||
        (t.description && t.description.toLowerCase().includes(q)) ||
        (t.subject && t.subject.toLowerCase().includes(q));
      const matchesRequester = !this.requesterTypeFilter || requesterTypeCode(t) === this.requesterTypeFilter;
      const matchesCategory = !this.categoryFilter || (t.category ?? '').toUpperCase() === this.categoryFilter;
      return !!matchesSearch && matchesRequester && matchesCategory;
    });
  }

  onStatusFilterChange(): void {
    this.page = 1;
    this.loadTickets();
  }

  setStatusFilter(status: string): void {
    this.statusFilter = status;
    this.onStatusFilterChange();
  }

  onSearchChange(): void {
    this.applyFilter();
  }

  /** Requester type or category select changed: filters the loaded page. */
  onClientFilterChange(): void {
    this.applyFilter();
  }

  canResolve(ticket: SupportTicket): boolean {
    return isTicketActive(ticket);
  }

  canEscalate(ticket: SupportTicket): boolean {
    return canEscalateTicket(ticket);
  }

  openTicketDetail(ticket: SupportTicket): void {
    this.activeTicket = ticket;
    this.dialog.open(TicketDetailDialog, {
      data: { ticket },
      width: '700px',
      maxWidth: '95vw',
      maxHeight: '90vh',
      panelClass: 'ticket-detail-dialog-panel',
    }).afterClosed().subscribe((result) => {
      this.activeTicket = null;
      if (result === 'resolved' || result === 'escalated' || result === 'updated') {
        this.loadTickets();
      }
    });
  }

  openResolveModal(ticket: SupportTicket): void {
    this.activeTicket = ticket;
    this.resolveForm.reset({ action_taken: 'none', resolution_text: '', refund_amount: '' });
    this.isResolveOpen = true;
  }

  closeResolveModal(): void {
    this.isResolveOpen = false;
    this.activeTicket = null;
  }

  openEscalateModal(ticket: SupportTicket): void {
    this.activeTicket = ticket;
    this.escalateForm.reset({ escalation_note: '' });
    this.isEscalateOpen = true;
  }

  closeEscalateModal(): void {
    this.isEscalateOpen = false;
    this.activeTicket = null;
  }

  openCreateModal(): void {
    this.createForm.reset({
      raised_by_type: 'USER',
      raised_by_id: '',
      issue_type: 'OTHER',
      priority: 'MEDIUM',
      description: '',
    });
    this.entityList = [];
    this.entitySearchQuery = '';
    this.selectedEntityName = '';
    this.showEntityDropdown = false;
    this.isCreateOpen = true;
    this.loadEntityList();
  }

  closeCreateModal(): void {
    this.isCreateOpen = false;
    this.showEntityDropdown = false;
  }

  loadEntityList(): void {
    const role = this.createForm.get('raised_by_type')?.value;
    if (!role) return;

    type EndpointConfig = { path: string; params: Record<string, any> };
    const endpointMap: Record<string, EndpointConfig> = {
      USER:   { path: '/admin/users',   params: { page: 0, size: 100 } },
      DRIVER: { path: '/admin/drivers', params: { page: 0, size: 100 } },
      VENDOR: { path: '/admin/vendors', params: { page: 0, size: 100, status: 'APPROVED' } },
    };
    // Note: all three endpoints support ?search=  — used for live filtering above size=100

    const config = endpointMap[role];
    if (!config) return;

    this.entityListLoading = true;
    this.cdr.detectChanges();

    this.api.get<any>(config.path, config.params).subscribe({
      next: (res) => {
        const raw: any[] = res.content || res.users || res.drivers || res.vendors || res.data || [];
        this.entityList = raw
          .map((item) => ({
            id: item.id || item.driver_id || item.vendor_id || item.userId || '',
            label: this.getEntityLabel(item, role),
            sublabel: this.getEntitySublabel(item, role),
          }))
          .filter((e) => !!e.id);
        this.entityListLoading = false;
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.entityList = [];
        this.entityListLoading = false;
        const msg = err?.error?.detail || err?.error?.message || this.translate.instant('adminSupport.messages.loadEntityFailed', { role: this.roleLabel(role).toLowerCase() });
        this.notify.error(msg);
        this.cdr.detectChanges();
      },
    });
  }

  private getEntityLabel(item: any, role: string): string {
    if (role === 'VENDOR') {
      return item.businessName || item.business_name || item.owner_name ||
             item.name || item.email || item.vendor_id || item.id;
    }
    if (role === 'DRIVER') {
      return item.fullName || item.name ||
             [item.firstName, item.lastName].filter(Boolean).join(' ').trim() ||
             item.phoneNumber || item.phone_number || item.phone ||
             item.email || item.driver_id || item.id;
    }
    // USER (regular customers)
    return item.fullName || item.name ||
           [item.firstName, item.lastName].filter(Boolean).join(' ').trim() ||
           item.email || item.phoneNumber || item.phone || item.id;
  }

  private getEntitySublabel(item: any, role: string): string {
    if (role === 'VENDOR') {
      return item.phone || item.phoneNumber || item.email || item.city || '';
    }
    if (role === 'DRIVER') {
      return item.phoneNumber || item.phone_number || item.phone || item.email || '';
    }
    return item.email || item.phoneNumber || item.phone || '';
  }

  get filteredEntityList(): { id: string; label: string; sublabel: string }[] {
    const q = this.entitySearchQuery.trim().toLowerCase();
    if (!q) return this.entityList;
    return this.entityList.filter(
      (e) => e.label.toLowerCase().includes(q) || e.id.toLowerCase().includes(q),
    );
  }

  selectEntity(entity: { id: string; label: string; sublabel: string }): void {
    this.createForm.patchValue({ raised_by_id: entity.id });
    this.entitySearchQuery = entity.label;
    this.selectedEntityName = entity.label;
    this.showEntityDropdown = false;
    this.cdr.detectChanges();
  }

  onEntitySearchFocus(): void {
    this.showEntityDropdown = true;
  }

  onEntitySearchBlur(): void {
    setTimeout(() => {
      this.showEntityDropdown = false;
      this.cdr.detectChanges();
    }, 180);
  }

  onEntitySearchInput(): void {
    if (this.selectedEntityName && this.entitySearchQuery !== this.selectedEntityName) {
      this.createForm.patchValue({ raised_by_id: '' });
      this.selectedEntityName = '';
    }
    this.showEntityDropdown = true;
  }

  setManualEntityId(): void {
    const val = this.entitySearchQuery.trim();
    if (!val) return;
    this.createForm.patchValue({ raised_by_id: val });
    this.selectedEntityName = val;
    this.showEntityDropdown = false;
    this.cdr.detectChanges();
  }

  onEntitySearchKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && this.entityList.length === 0 && this.entitySearchQuery.trim()) {
      event.preventDefault();
      this.setManualEntityId();
    }
  }

  onResolve(): void {
    if (this.resolveForm.invalid || !this.activeTicket) {
      this.resolveForm.markAllAsTouched();
      return;
    }
    const value = this.resolveForm.value;
    const payload: any = {
      notes: value.resolution_text,
      actionTaken: value.action_taken,
      refundAmount: value.refund_amount ? parseFloat(value.refund_amount) : 0,
    };
    this.isResolving = true;
    this.api.post(`/admin/support/tickets/${this.activeTicket.id}/resolve`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('adminSupport.messages.resolveSuccess'));
        this.isResolving = false;
        this.closeResolveModal();
        this.cdr.detectChanges();
        this.loadTickets();
      },
      error: (err) => {
        this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.resolveFailed'));
        this.isResolving = false;
        this.cdr.detectChanges();
      },
    });
  }

  onEscalate(): void {
    if (this.escalateForm.invalid || !this.activeTicket) {
      this.escalateForm.markAllAsTouched();
      return;
    }
    const payload = { escalation_note: this.escalateForm.value.escalation_note };
    this.isEscalating = true;
    this.api.post(`/admin/support/tickets/${this.activeTicket.id}/escalate`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('adminSupport.messages.escalateSuccess'));
        this.isEscalating = false;
        this.closeEscalateModal();
        this.cdr.detectChanges();
        this.loadTickets();
      },
      error: () => {
        this.notify.error(this.translate.instant('adminSupport.messages.escalateFailed'));
        this.isEscalating = false;
        this.cdr.detectChanges();
      },
    });
  }

  assignTicket(ticket: SupportTicket): void {
    this.appDialog.prompt({
      title: this.translate.instant('adminSupport.prompts.assign.title'),
      message: this.translate.instant('adminSupport.prompts.assign.message', { id: this.displayTicketId(ticket) }),
      icon: 'bi-person-check',
      confirmText: this.translate.instant('adminSupport.prompts.assign.confirm'),
      field: {
        key: 'agentId',
        label: this.translate.instant('adminSupport.prompts.assign.fieldLabel'),
        required: true,
        placeholder: this.translate.instant('adminSupport.prompts.assign.placeholder'),
        helperText: this.translate.instant('adminSupport.prompts.assign.helper'),
      },
    }).subscribe((agentId) => {
      if (!agentId) return;
      this.api.post(`/admin/support/tickets/${ticket.id}/assign`, { agentId }).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('adminSupport.messages.assignSuccess'));
          this.loadTickets();
        },
        error: (err) => this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.assignFailed')),
      });
    });
  }

  initiateRefund(ticket: SupportTicket): void {
    this.appDialog.prompt({
      title: this.translate.instant('adminSupport.prompts.refund.title'),
      message: this.translate.instant('adminSupport.prompts.refund.message', { id: this.displayTicketId(ticket) }),
      icon: 'bi-currency-rupee',
      variant: 'warning',
      confirmText: this.translate.instant('adminSupport.prompts.refund.confirm'),
      field: {
        key: 'amount',
        label: this.translate.instant('adminSupport.prompts.refund.fieldLabel'),
        type: 'number',
        required: true,
        placeholder: '0.00',
        min: 1,
        helperText: this.translate.instant('adminSupport.prompts.refund.helper'),
      },
    }).subscribe((amount) => {
      if (!amount) return;
      this.api.post('/admin/support/refunds/initiate', {
        ticketId: ticket.id,
        rideId: ticket.ride_id || ticket.relatedRideId || undefined,
        userId: ticket.raisedById || ticket.raised_by_id,
        amount: rouAmountOrNull(parseFloat(amount), rouReadSetting(this.appCurrencySetting, ROU_AMOUNT_FALLBACK_CURRENCY)),
        reason: ticket.description || ticket.issueType || ticket.issue_type,
      }).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('adminSupport.messages.refundSuccess'));
          this.loadTickets();
        },
        error: (err) => this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.refundFailed')),
      });
    });
  }

  onCreate(): void {
    if (this.createForm.invalid) {
      this.createForm.markAllAsTouched();
      return;
    }
    const value = this.createForm.value;
    const payload = {
      raisedByType: value.raised_by_type,
      raisedById: value.raised_by_id,
      issueType: value.issue_type,
      priority: value.priority,
      description: value.description,
    };
    this.isCreating = true;
    this.api.post('/admin/support/tickets', payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('adminSupport.messages.createSuccess'));
        this.isCreating = false;
        this.closeCreateModal();
        this.cdr.detectChanges();
        this.loadTickets();
      },
      error: () => {
        this.notify.error(this.translate.instant('adminSupport.messages.createFailed'));
        this.isCreating = false;
        this.cdr.detectChanges();
      },
    });
  }

  private buildColumns(): RouCommonTableColumn<SupportTicket>[] {
    const renderers: Record<string, (ticket: SupportTicket) => string> = {
      ticketId: (t) => this.displayTicketId(t),
      issueType: (t) => this.issueTypeLabel(this.displayIssueType(t)),
      description: (t) => t.description || t.subject || '',
      priority: (t) => this.priorityLabel(this.displayPriority(t)),
      status: (t) => this.statusLabel(this.displayStatus(t)),
      raisedBy: (t) => this.roleLabel(this.displayRaisedByType(t)),
      requesterType: (t) => this.requesterTypeLabel(requesterTypeCode(t)),
      category: (t) => (t.category ? this.categoryLabel(t.category) : ''),
      createdAt: (t) => this.formatTime(this.displayCreatedAt(t)),
      lastMessageAt: (t) => this.formatTime(t.lastMessageAt ?? undefined),
    };
    return SUPPORT_TABLE_COLUMNS.map((col) => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private formatTime(iso: string | undefined): string {
    return iso ? this.rouTimezone.formatDateTime(iso, SUPPORT_CREATED_AT_FORMAT, this.locale) : '';
  }

  get actionTakenValue(): string {
    return this.resolveForm.get('action_taken')?.value || 'none';
  }

  hasFormError(form: FormGroup, field: string, error?: string): boolean {
    const ctrl = form.get(field);
    if (!ctrl || !ctrl.touched) return false;
    return error ? ctrl.hasError(error) : ctrl.invalid;
  }

  displayTicketId(ticket: SupportTicket): string {
    return ticket.ticketReference || ticket.ticket_id || ticket.id;
  }

  displayIssueType(ticket: SupportTicket): string {
    return ticket.issueType || ticket.issue_type || '-';
  }

  displayRaisedByType(ticket: SupportTicket): string {
    return ticket.raisedByType || ticket.raised_by_type || '-';
  }

  displayCreatedAt(ticket: SupportTicket): string | undefined {
    return ticket.createdAt || ticket.created_at;
  }

  statusLabel(status: string): string {
    return this.enumLabel(SUPPORT_STATUS_LABEL_KEYS, status);
  }

  priorityLabel(priority: string): string {
    return this.enumLabel(SUPPORT_PRIORITY_LABEL_KEYS, priority);
  }

  issueTypeLabel(issueType: string): string {
    return this.enumLabel(SUPPORT_ISSUE_TYPE_LABEL_KEYS, issueType);
  }

  roleLabel(role: string | null | undefined): string {
    return this.enumLabel(SUPPORT_ROLE_LABEL_KEYS, role);
  }

  requesterTypeLabel(type: string | null | undefined): string {
    return this.enumLabel(SUPPORT_REQUESTER_TYPE_LABEL_KEYS, type);
  }

  categoryLabel(category: string | null | undefined): string {
    return this.enumLabel(SUPPORT_CATEGORY_LABEL_KEYS, category);
  }

  /** Translates a known enum code to its display label; unknown values are shown as-is. */
  private enumLabel(map: Record<string, string>, value: string | null | undefined): string {
    const key = value ? map[value.toLowerCase()] : undefined;
    return key ? this.translate.instant(key) : (value ?? '');
  }

  displayStatus(ticket: SupportTicket): string {
    return (ticket.status || '').toLowerCase();
  }

  displayPriority(ticket: SupportTicket): string {
    return (ticket.priority || '').toLowerCase();
  }

  private finishLoading(flag: 'isLoading'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }
}
