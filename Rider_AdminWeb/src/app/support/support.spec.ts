import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { Support, SupportTicket } from './support';

const ticket = (id: string, over: Partial<SupportTicket> = {}): SupportTicket =>
  partial<SupportTicket>({ id, ticket_id: `T-${id}`, raised_by_type: 'USER', raised_by_id: 'u1', issue_type: 'PAYMENT', description: `Problem ${id}`, priority: 'HIGH', status: 'OPEN', created_at: '2026-10-01T10:00:00Z', ride_id: 'r1', ...over });

describe('Support', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const appDialog = { prompt: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn(), warning: vi.fn() };
  const matDialog = { open: vi.fn() };
  let access: PrivilegeStub;

  beforeEach(async () => {
    vi.useFakeTimers();
    access = new PrivilegeStub(['ADMIN_SUPPORT_TICKET_CREATE', 'ADMIN_SUPPORT_TICKET_RESOLVE', 'ADMIN_SUPPORT_TICKET_ESCALATE', 'ADMIN_SUPPORT_TICKET_ASSIGN', 'ADMIN_SUPPORT_REFUND_INITIATE']);
    api.get.mockReset().mockImplementation((path: string) => {
      if (path.endsWith('sla-report')) return of({ total_open: 5, sla_breached: 1, average_resolution_time_hrs: 2.5, total_resolved_today: 3 });
      if (path === '/admin/support/tickets') return of({ content: [ticket('1'), ticket('2', { status: 'resolved', description: 'Lost item', ticketReference: 'REF-2' })], totalElements: 45 });
      return of({ content: [{ id: 'e1', fullName: 'Asha', email: 'a@x' }, { id: '', name: 'blank' }] });
    });
    api.post.mockReset().mockReturnValue(of({}));
    appDialog.prompt.mockReset().mockReturnValue(of('42'));
    matDialog.open.mockReset().mockReturnValue({ afterClosed: () => of('resolved') });
    Object.values(notify).forEach((f) => f.mockClear());
    await TestBed.configureTestingModule({
      declarations: [Support],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialog, useValue: matDialog },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.useRealTimers());

  function create(): Support {
    const fixture = TestBed.createComponent(Support);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads tickets and the sla report with page parameters', () => {
    const c = create();
    expect(api.get).toHaveBeenCalledWith('/admin/support/tickets', { page: 0, size: 20 });
    expect(c.tickets).toHaveLength(2);
    expect(c.total).toBe(45);
    expect(c.totalPages).toBe(3);
    expect(c.slaReport?.total_open).toBe(5);
    expect(c.statCards.map((s) => s.value)).toEqual([5, 1, 'adminSupport.stats.hoursValue', 3]);
    expect(c.isLoading).toBe(false);
  });

  it('falls back when the report fails, and when ticket data are missing', () => {
    api.get.mockImplementation((path: string) => (path.endsWith('sla-report') ? throwError(() => new Error('x')) : of({ tickets: [], total: 0 })));
    const c = create();
    expect(c.slaReport).toBeNull();
    expect(c.statCards.map((s) => s.value)).toEqual([0, 0, 'adminShared.fields.none', 0]);
  });

  it('shows the error toast when tickets fail to load', () => {
    api.get.mockImplementation((path: string) => (path.endsWith('sla-report') ? of(null) : throwError(() => ({ error: { detail: 'denied' } }))));
    const c = create();
    expect(c.hasError).toBe(true);
    expect(c.filteredTickets).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('denied');
    c.loadTickets();
    api.get.mockImplementation(() => throwError(() => ({})));
    c.loadTickets();
    expect(notify.error).toHaveBeenLastCalledWith('adminSupport.messages.loadFailed');
  });

  it('filters by status on the server and by text on the client', () => {
    const c = create();
    c.setStatusFilter('open');
    expect(api.get).toHaveBeenLastCalledWith('/admin/support/tickets', { page: 0, size: 20, status: 'OPEN' });
    c.searchQuery = 'lost';
    c.onSearchChange();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['2']);
    c.searchQuery = 't-2';
    c.applyFilter();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['2']);
    c.searchQuery = 't-1';
    c.applyFilter();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['1']);
  });

  it('pages and resizes', () => {
    const c = create();
    api.get.mockClear();
    c.onPageChange(1);
    c.onPageChange(0);
    expect(api.get).not.toHaveBeenCalled();
    c.onPageChange(2);
    expect(api.get).toHaveBeenCalledWith('/admin/support/tickets', { page: 1, size: 20 });
    c.onPageSizeChange(50);
    expect(c.page).toBe(1);
    expect(api.get).toHaveBeenLastCalledWith('/admin/support/tickets', { page: 0, size: 50 });
  });

  it('opens the ticket dialog and reloads after a resolve or escalate', () => {
    const c = create();
    api.get.mockClear();
    c.openTicketDetail(c.tickets[0]);
    expect(matDialog.open).toHaveBeenCalled();
    expect(api.get).toHaveBeenCalledWith('/admin/support/tickets', expect.anything());
    expect(c.activeTicket).toBeNull();
    matDialog.open.mockReturnValue({ afterClosed: () => of(undefined) });
    api.get.mockClear();
    c.openTicketDetail(c.tickets[0]);
    expect(api.get).not.toHaveBeenCalled();
  });

  it('resolves a ticket: validates, requires an amount for refunds, then posts', () => {
    const c = create();
    c.onResolve();
    expect(api.post).not.toHaveBeenCalled();
    c.openResolveModal(c.tickets[0]);
    expect(c.isResolveOpen).toBe(true);
    c.onResolve();
    expect(c.resolveForm.touched).toBe(true);
    expect(c.hasFormError(c.resolveForm, 'resolution_text', 'required')).toBe(true);
    expect(c.hasFormError(c.resolveForm, 'resolution_text')).toBe(true);
    c.resolveForm.patchValue({ resolution_text: 'fixed', action_taken: 'refund' });
    expect(c.actionTakenValue).toBe('refund');
    expect(c.resolveForm.controls['refund_amount'].hasError('required')).toBe(true);
    c.resolveForm.patchValue({ refund_amount: '25.5' });
    c.onResolve();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/1/resolve', { notes: 'fixed', actionTaken: 'refund', refundAmount: 25.5 });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.messages.resolveSuccess');
    expect(c.isResolveOpen).toBe(false);
  });

  it('clears refund validation when the action is not a refund and reports resolve failure', () => {
    const c = create();
    c.openResolveModal(c.tickets[0]);
    c.resolveForm.patchValue({ resolution_text: 'ok', action_taken: 'refund' });
    c.resolveForm.patchValue({ action_taken: 'none' });
    expect(c.resolveForm.controls['refund_amount'].valid).toBe(true);
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.onResolve();
    expect(notify.error).toHaveBeenCalledWith('bad');
    expect(c.isResolving).toBe(false);
    api.post.mockReturnValue(throwError(() => ({})));
    c.onResolve();
    expect(notify.error).toHaveBeenLastCalledWith('adminSupport.messages.resolveFailed');
    c.closeResolveModal();
    expect(c.activeTicket).toBeNull();
  });

  it('escalates with a note and reports failure', () => {
    const c = create();
    c.onEscalate();
    expect(api.post).not.toHaveBeenCalled();
    c.openEscalateModal(c.tickets[0]);
    c.onEscalate();
    expect(api.post).not.toHaveBeenCalled();
    c.escalateForm.patchValue({ escalation_note: 'urgent' });
    c.onEscalate();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/1/escalate', { escalation_note: 'urgent' });
    expect(c.isEscalateOpen).toBe(false);
    c.openEscalateModal(c.tickets[0]);
    c.escalateForm.patchValue({ escalation_note: 'urgent' });
    api.post.mockReturnValue(throwError(() => new Error('x')));
    c.onEscalate();
    expect(notify.error).toHaveBeenCalledWith('adminSupport.messages.escalateFailed');
    c.closeEscalateModal();
    expect(c.isEscalateOpen).toBe(false);
  });

  it('assigns a ticket after the prompt, skipping a cancelled prompt and reporting failure', () => {
    const c = create();
    appDialog.prompt.mockReturnValue(of('agent7'));
    c.assignTicket(c.tickets[0]);
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/1/assign', { agentId: 'agent7' });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.messages.assignSuccess');
    appDialog.prompt.mockReturnValue(of(null));
    api.post.mockClear();
    c.assignTicket(c.tickets[0]);
    expect(api.post).not.toHaveBeenCalled();
    appDialog.prompt.mockReturnValue(of('agent7'));
    api.post.mockReturnValue(throwError(() => ({})));
    c.assignTicket(c.tickets[0]);
    expect(notify.error).toHaveBeenCalledWith('adminSupport.messages.assignFailed');
  });

  it('initiates a refund for a ticket from the prompted amount', () => {
    const c = create();
    appDialog.prompt.mockReturnValue(of('42.5'));
    c.initiateRefund(c.tickets[0]);
    expect(api.post).toHaveBeenCalledWith('/admin/support/refunds/initiate', { ticketId: '1', rideId: 'r1', userId: 'u1', amount: { code: 'INR', value: 42.5 }, reason: 'Problem 1' });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.messages.refundSuccess');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'no funds' } })));
    c.initiateRefund(c.tickets[0]);
    expect(notify.error).toHaveBeenCalledWith('no funds');
    appDialog.prompt.mockReturnValue(of(''));
    api.post.mockClear();
    c.initiateRefund(c.tickets[0]);
    expect(api.post).not.toHaveBeenCalled();
  });

  it('creates a ticket after choosing a person from the list', () => {
    const c = create();
    c.openCreateModal();
    expect(c.isCreateOpen).toBe(true);
    expect(api.get).toHaveBeenCalledWith('/admin/users', { page: 0, size: 100 });
    expect(c.entityList.map((e) => e.id)).toEqual(['e1']);
    c.onCreate();
    expect(api.post).not.toHaveBeenCalled();
    c.onEntitySearchFocus();
    expect(c.showEntityDropdown).toBe(true);
    c.entitySearchQuery = 'asha';
    expect(c.filteredEntityList).toHaveLength(1);
    c.entitySearchQuery = 'zzz';
    expect(c.filteredEntityList).toHaveLength(0);
    c.selectEntity(c.entityList[0]);
    expect(c.createForm.value.raised_by_id).toBe('e1');
    expect(c.selectedEntityName).toBe('Asha');
    c.entitySearchQuery = 'changed';
    c.onEntitySearchInput();
    expect(c.createForm.value.raised_by_id).toBe('');
    c.selectEntity(c.entityList[0]);
    c.createForm.patchValue({ description: 'broken' });
    c.onCreate();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets', { raisedByType: 'USER', raisedById: 'e1', issueType: 'OTHER', priority: 'MEDIUM', description: 'broken' });
    expect(c.isCreateOpen).toBe(false);
    c.openCreateModal();
    c.createForm.patchValue({ raised_by_id: 'x', description: 'd' });
    api.post.mockReturnValue(throwError(() => new Error('x')));
    c.onCreate();
    expect(notify.error).toHaveBeenCalledWith('adminSupport.messages.createFailed');
    c.closeCreateModal();
    expect(c.showEntityDropdown).toBe(false);
  });

  it('switches the person source by role and handles lookup errors and manual ids', () => {
    const c = create();
    c.openCreateModal();
    api.get.mockClear();
    c.createForm.patchValue({ raised_by_type: 'VENDOR' });
    expect(api.get).toHaveBeenCalledWith('/admin/vendors', { page: 0, size: 100, status: 'APPROVED' });
    c.createForm.patchValue({ raised_by_type: 'DRIVER' });
    expect(api.get).toHaveBeenLastCalledWith('/admin/drivers', { page: 0, size: 100 });
    api.get.mockReturnValue(throwError(() => ({ error: { message: 'lookup down' } })));
    c.loadEntityList();
    expect(notify.error).toHaveBeenLastCalledWith('lookup down');
    expect(c.entityList).toEqual([]);
    c.createForm.patchValue({ raised_by_type: 'OTHER' });
    c.loadEntityList();
    c.entitySearchQuery = '  manual-id ';
    c.onEntitySearchKeydown({ key: 'Enter', preventDefault: vi.fn() } as unknown as KeyboardEvent);
    expect(c.createForm.value.raised_by_id).toBe('manual-id');
    expect(c.selectedEntityName).toBe('manual-id');
    c.entitySearchQuery = '';
    c.createForm.patchValue({ raised_by_id: '' });
    c.setManualEntityId();
    expect(c.createForm.value.raised_by_id).toBe('');
    c.onEntitySearchKeydown({ key: 'a', preventDefault: vi.fn() } as unknown as KeyboardEvent);
    c.onEntitySearchBlur();
    vi.advanceTimersByTime(300);
    expect(c.showEntityDropdown).toBe(false);
  });

  it('builds readable entity labels per role', () => {
    const c = create();
    api.get.mockReturnValue(of({ drivers: [{ driver_id: 'd1', firstName: 'A', lastName: 'B', phone: '9' }, { id: 'd2', phoneNumber: '8' }] }));
    c.createForm.patchValue({ raised_by_type: 'DRIVER' });
    expect(c.entityList.map((e) => e.label)).toEqual(['A B', '8']);
    expect(c.entityList.map((e) => e.sublabel)).toEqual(['9', '8']);
    api.get.mockReturnValue(of({ vendors: [{ vendor_id: 'v1', businessName: 'Biz', phone: '7' }, { id: 'v2', email: 'v@x', city: 'C' }] }));
    c.createForm.patchValue({ raised_by_type: 'VENDOR' });
    expect(c.entityList.map((e) => e.label)).toEqual(['Biz', 'v@x']);
    expect(c.entityList.map((e) => e.sublabel)).toEqual(['7', 'v@x']);
    api.get.mockReturnValue(of({ users: [{ userId: 'u1', email: 'u@x' }, { id: 'u2', phone: '6' }] }));
    c.createForm.patchValue({ raised_by_type: 'USER' });
    expect(c.entityList.map((e) => e.label)).toEqual(['u@x', '6']);
  });

  it('renders display helpers and table columns', () => {
    const c = create();
    const t = ticket('1');
    expect(c.displayTicketId(t)).toBe('T-1');
    expect(c.displayTicketId(ticket('3', { ticketReference: 'R', ticket_id: '' }))).toBe('R');
    expect(c.displayIssueType(partial<SupportTicket>({}))).toBe('-');
    expect(c.displayRaisedByType(partial<SupportTicket>({ raisedByType: 'DRIVER' }))).toBe('DRIVER');
    expect(c.displayCreatedAt(partial<SupportTicket>({ createdAt: 'c' }))).toBe('c');
    expect(c.displayStatus(t)).toBe('open');
    expect(c.displayPriority(t)).toBe('high');
    expect(c.statusLabel('weird')).toBe('weird');
    expect(c.priorityLabel('')).toBe('');
    expect(c.issueTypeLabel('payment')).toBeTruthy();
    expect(c.roleLabel(null)).toBe('');
    for (const col of c.columns) expect(typeof col.render?.(t)).toBe('string');
    expect(c.columns.find((x) => x.key === 'createdAt')?.render?.(partial<SupportTicket>({}))).toBe('');
  });

  it('filters the loaded page by requester type and category', () => {
    api.get.mockImplementation((path: string) => {
      if (path.endsWith('sla-report')) return of(null);
      return of({
        content: [
          ticket('c1', { requesterType: 'CUSTOMER', category: 'RIDE', description: undefined, subject: 'Driver was late' }),
          ticket('d1', { requesterType: 'DRIVER', category: 'PAYMENT' }),
          ticket('s1'),
        ],
        totalElements: 3,
      });
    });
    const c = create();
    expect(c.filteredTickets).toHaveLength(3);
    c.requesterTypeFilter = 'CUSTOMER';
    c.onClientFilterChange();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['c1']);
    c.requesterTypeFilter = 'STAFF';
    c.onClientFilterChange();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['s1']);
    c.requesterTypeFilter = '';
    c.categoryFilter = 'PAYMENT';
    c.onClientFilterChange();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['d1']);
    c.categoryFilter = '';
    c.searchQuery = 'late';
    c.onSearchChange();
    expect(c.filteredTickets.map((t) => t.id)).toEqual(['c1']);
    // the list request itself is unchanged: the AdminAPI filters by status only
    expect(api.get).toHaveBeenCalledWith('/admin/support/tickets', { page: 0, size: 20 });
  });

  it('renders requester type, category, last message and subject columns', () => {
    const c = create();
    const app = ticket('9', { requesterType: 'DRIVER', category: 'SAFETY', lastMessageAt: '2026-10-02T10:00:00Z', description: undefined, subject: 'Unsafe rider' });
    const render = (key: string, t: SupportTicket): string => c.columns.find((x) => x.key === key)?.render?.(t) ?? '';
    expect(render('requesterType', app)).toBe('adminSupport.requesterTypes.driver');
    expect(render('requesterType', ticket('s'))).toBe('adminSupport.requesterTypes.staff');
    expect(render('category', app)).toBe('adminSupport.categories.safety');
    expect(render('category', ticket('s'))).toBe('');
    expect(render('lastMessageAt', app)).not.toBe('');
    expect(render('lastMessageAt', ticket('s'))).toBe('');
    expect(render('description', app)).toBe('Unsafe rider');
    expect(c.categoryLabel('UNKNOWN')).toBe('UNKNOWN');
    expect(c.requesterTypeLabel(undefined)).toBe('');
  });

  it('allows resolve on open and in-progress tickets and escalate only before escalation', () => {
    const c = create();
    expect(c.canResolve(ticket('a', { status: 'IN_PROGRESS' }))).toBe(true);
    expect(c.canResolve(ticket('a', { status: 'RESOLVED' }))).toBe(false);
    expect(c.canEscalate(ticket('a', { status: 'OPEN' }))).toBe(true);
    expect(c.canEscalate(ticket('a', { status: 'ESCALATED' }))).toBe(false);
  });

  it('reloads the list when the detail dialog reports an update', () => {
    const c = create();
    matDialog.open.mockReturnValue({ afterClosed: () => of('updated') });
    const before = api.get.mock.calls.filter(([p]) => p === '/admin/support/tickets').length;
    c.openTicketDetail(ticket('1'));
    expect(api.get.mock.calls.filter(([p]) => p === '/admin/support/tickets').length).toBe(before + 1);
    matDialog.open.mockReturnValue({ afterClosed: () => of(undefined) });
    c.openTicketDetail(ticket('1'));
    expect(api.get.mock.calls.filter(([p]) => p === '/admin/support/tickets').length).toBe(before + 1);
  });

  it('shows create and row actions only for granted privileges', () => {
    const fixture = TestBed.createComponent(Support);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const count = (): number => root.querySelectorAll('button').length;
    const full = count();
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(count()).toBeLessThan(full);
    expect(root.textContent).not.toContain('adminSupport.create');
  });

  it('cleans up its subscription', () => {
    const c = create();
    c.ngOnDestroy();
    c.resolveForm.patchValue({ action_taken: 'refund' });
    expect(c.resolveForm.controls['refund_amount'].validator).toBeNull();
  });
});
