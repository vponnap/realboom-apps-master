import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { SupportTicket } from '../support';
import { TicketDetailDialog } from './ticket-detail-dialog';

const base = partial<SupportTicket>({ id: 't1', ticket_id: 'T-1', status: 'open' });

describe('TicketDetailDialog', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn(), warning: vi.fn() };
  const dialogRef = { close: vi.fn() };
  const appDialog = { prompt: vi.fn() };
  let access: PrivilegeStub;

  beforeEach(async () => {
    access = new PrivilegeStub(['ADMIN_SUPPORT_TICKET_RESOLVE', 'ADMIN_SUPPORT_TICKET_ESCALATE', 'ADMIN_SUPPORT_TICKET_MESSAGE_CREATE', 'ADMIN_SUPPORT_TICKET_ASSIGN']);
    api.get.mockReset().mockReturnValue(of({ ticket: partial<SupportTicket>({ id: 't1', status: 'in_progress' }), messages: [{ id: 'm1', sender_type: 'agent', message_text: 'hello', created_at: '2026-10-01T10:00:00Z' }] }));
    appDialog.prompt.mockReset().mockReturnValue(of('agent-7'));
    api.post.mockReset().mockReturnValue(of({}));
    Object.values(notify).forEach((f) => f.mockClear());
    dialogRef.close.mockClear();
    await TestBed.configureTestingModule({
      declarations: [TicketDetailDialog],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: AppDialogService, useValue: appDialog },
        { provide: MAT_DIALOG_DATA, useValue: { ticket: base } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  function create(): TicketDetailDialog {
    const fixture = TestBed.createComponent(TicketDetailDialog);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads messages and replaces the ticket with the fresh one', () => {
    const c = create();
    expect(api.get).toHaveBeenCalledWith('/admin/support/tickets/t1');
    expect(c.messages).toHaveLength(1);
    expect(c.ticket.status).toBe('in_progress');
    expect(c.isLoadingMessages).toBe(false);
  });

  it('keeps the original ticket and stops loading when the load fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.ticket).toBe(base);
    expect(c.isLoadingMessages).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminSupport.dialog.loadFailed');
  });

  it('shows the AdminAPI thread oldest first with requester and support sides and internal notes', () => {
    api.get.mockReturnValue(of({
      ticket: partial<SupportTicket>({ id: 't1', status: 'OPEN', requesterType: 'CUSTOMER', category: 'RIDE', relatedRideId: 'ride-9', subject: 'Late' }),
      messages: [
        { id: 'm3', sender: 'SUPPORT', senderType: 'ADMIN', senderName: 'Asha', messageText: 'note', internal: true, sentAt: '2026-10-01T10:05:00Z' },
        { id: 'm1', sender: 'REQUESTER', senderType: 'CUSTOMER', messageText: 'help', sentAt: '2026-10-01T10:00:00Z' },
        { id: 'm2', senderType: 'ADMIN', messageText: 'on it', sentAt: '2026-10-01T10:02:00Z' },
      ],
    }));
    const fixture = TestBed.createComponent(TicketDetailDialog);
    fixture.detectChanges();
    const c = fixture.componentInstance;
    expect(c.messages.map((m) => m.id)).toEqual(['m1', 'm2', 'm3']);
    expect(c.messages.map((m) => m.side)).toEqual(['REQUESTER', 'SUPPORT', 'SUPPORT']);
    expect(c.isRightAlign(c.messages[0])).toBe(false);
    expect(c.isRightAlign(c.messages[1])).toBe(true);
    expect(c.getMessageClass(c.messages[0])).toBe('msg-user');
    expect(c.getMessageClass(c.messages[1])).toBe('msg-agent');
    expect(c.getMessageClass(c.messages[2])).toBe('msg-internal');
    expect(c.senderDisplay(c.messages[2])).toBe('Asha');
    expect(c.senderDisplay(c.messages[1])).toBe('adminSupport.senders.agent');
    expect(c.rideId).toBe('ride-9');
    expect(c.requesterType).toBe('CUSTOMER');
    const root = fixture.nativeElement as HTMLElement;
    const bubbles = root.querySelectorAll('.message-bubble');
    expect(bubbles).toHaveLength(3);
    expect(bubbles[2].textContent).toContain('adminSupport.dialog.internalTag');
    expect(root.querySelectorAll('.message-row.message-right')).toHaveLength(2);
    expect(root.textContent).toContain('Late');
  });

  it('sends an internal note with the internal flag and resets the toggle', () => {
    const c = create();
    c.newMessage = 'staff only';
    c.internalNote = true;
    c.sendMessage();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/t1/messages', { messageText: 'staff only', internal: true });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.dialog.noteSaved');
    expect(c.internalNote).toBe(false);
  });

  it('refuses a message over the length limit and shows the server error detail on failure', () => {
    const c = create();
    c.newMessage = 'x'.repeat(2001);
    c.sendMessage();
    expect(api.post).not.toHaveBeenCalled();
    expect(notify.warning).toHaveBeenCalledWith('adminSupport.dialog.messageTooLong');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'closed' } })));
    c.newMessage = 'ok';
    c.sendMessage();
    expect(notify.error).toHaveBeenCalledWith('closed');
  });

  it('assigns through the prompt, reloads and tells the list on close', () => {
    const c = create();
    c.assign();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/t1/assign', { agentId: 'agent-7' });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.messages.assignSuccess');
    expect(api.get).toHaveBeenCalledTimes(2);
    c.close();
    expect(dialogRef.close).toHaveBeenCalledWith('updated');
  });

  it('does nothing when the assign prompt is cancelled and reports assign failures', () => {
    const c = create();
    appDialog.prompt.mockReturnValue(of(null));
    c.assign();
    expect(api.post).not.toHaveBeenCalled();
    appDialog.prompt.mockReturnValue(of('a'));
    api.post.mockReturnValue(throwError(() => ({})));
    c.assign();
    expect(notify.error).toHaveBeenCalledWith('adminSupport.messages.assignFailed');
    expect(c.isAssigning).toBe(false);
  });

  it('hides the reply box and status actions on a finished ticket', () => {
    api.get.mockReturnValue(of({ ticket: partial<SupportTicket>({ id: 't1', status: 'RESOLVED', resolutionNotes: 'refunded' }), messages: [] }));
    const fixture = TestBed.createComponent(TicketDetailDialog);
    fixture.detectChanges();
    const c = fixture.componentInstance;
    expect(c.canReply).toBe(false);
    expect(c.canResolve).toBe(false);
    expect(c.canEscalate).toBe(false);
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('textarea#supportReplyInput')).toBeNull();
    expect(root.textContent).toContain('adminSupport.dialog.threadClosed');
    expect(root.textContent).toContain('refunded');
  });

  it('sends a trimmed message then reloads, ignoring blanks and reporting failure', () => {
    const c = create();
    c.newMessage = '   ';
    c.sendMessage();
    expect(api.post).not.toHaveBeenCalled();
    c.newMessage = ' hi ';
    c.sendMessage();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/t1/messages', { messageText: 'hi', internal: false });
    expect(notify.success).toHaveBeenCalledWith('adminSupport.dialog.messageSent');
    expect(c.newMessage).toBe('');
    expect(notify.success).toHaveBeenCalled();
    expect(api.get).toHaveBeenCalledTimes(2);
    api.post.mockReturnValue(throwError(() => new Error('x')));
    c.newMessage = 'again';
    c.sendMessage();
    expect(notify.error).toHaveBeenCalledWith('adminSupport.dialog.sendFailed');
    expect(c.isSending).toBe(false);
  });

  it('sends on Enter but not Shift+Enter', () => {
    const c = create();
    c.newMessage = 'go';
    const shift = { key: 'Enter', shiftKey: true, preventDefault: vi.fn() } as unknown as KeyboardEvent;
    c.onSendKeydown(shift);
    expect(api.post).not.toHaveBeenCalled();
    const enter = { key: 'Enter', shiftKey: false, preventDefault: vi.fn() } as unknown as KeyboardEvent;
    c.onSendKeydown(enter);
    expect(enter.preventDefault).toHaveBeenCalled();
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it('resolve needs a note, and an amount for refunds, then closes with "resolved"', () => {
    const c = create();
    c.openResolvePanel();
    expect(c.isResolveOpen).toBe(true);
    c.onResolve();
    expect(notify.warning).toHaveBeenCalledWith('adminSupport.dialog.resolveNoteRequired');
    c.resolveData.resolution_text = 'done';
    c.resolveData.action_taken = 'refund';
    c.onResolve();
    expect(notify.warning).toHaveBeenCalledWith('adminSupport.dialog.refundAmountRequired');
    c.resolveData.refund_amount = '10';
    c.onResolve();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/t1/resolve', { notes: 'done', actionTaken: 'refund', refundAmount: 10 });
    expect(dialogRef.close).toHaveBeenCalledWith('resolved');
    c.closeResolvePanel();
    expect(c.isResolveOpen).toBe(false);
  });

  it('reports resolve failures with the server detail or a fallback', () => {
    const c = create();
    c.resolveData = { resolution_text: 'done', action_taken: 'none', refund_amount: '' };
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'locked' } })));
    c.onResolve();
    expect(notify.error).toHaveBeenCalledWith('locked');
    api.post.mockReturnValue(throwError(() => ({})));
    c.onResolve();
    expect(notify.error).toHaveBeenLastCalledWith('adminSupport.messages.resolveFailed');
    expect(c.isResolving).toBe(false);
  });

  it('escalate needs a reason, then closes with "escalated"; failures are reported', () => {
    const c = create();
    c.openEscalatePanel();
    expect(c.isEscalateOpen).toBe(true);
    c.onEscalate();
    expect(notify.warning).toHaveBeenCalledWith('adminSupport.dialog.escalateReasonRequired');
    c.escalateNote = 'manager';
    c.onEscalate();
    expect(api.post).toHaveBeenCalledWith('/admin/support/tickets/t1/escalate', { escalation_note: 'manager' });
    expect(dialogRef.close).toHaveBeenCalledWith('escalated');
    api.post.mockReturnValue(throwError(() => new Error('x')));
    c.onEscalate();
    expect(notify.error).toHaveBeenCalledWith('adminSupport.messages.escalateFailed');
    c.closeEscalatePanel();
    expect(c.isEscalateOpen).toBe(false);
    c.close();
    expect(dialogRef.close).toHaveBeenLastCalledWith();
  });

  it('maps message and status styling', () => {
    const c = create();
    expect(c.messages[0].side).toBe('SUPPORT');
    expect(c.senderDisplay(c.messages[0])).toBe('adminSupport.senders.agent');
    expect(c.senderDisplay({ ...c.messages[0], senderType: 'mystery' })).toBe('adminSupport.senders.support');
    expect(c.getStatusBadgeClass('open')).toBe('badge-open');
    expect(c.getStatusBadgeClass('CLOSED')).toBe('badge-resolved');
    expect(c.categoryLabel('ride')).toBe('adminSupport.categories.ride');
    expect(c.requesterTypeLabel('driver')).toBe('adminSupport.requesterTypes.driver');
    expect(c.displayTicketId).toBe('t1');
    expect(c.resolutionText).toBeNull();
    expect(c.getStatusBadgeClass('mystery')).toBe('badge-secondary');
    expect(c.statusLabel('mystery')).toBe('mystery');
    expect(c.issueTypeLabel('payment')).toBeTruthy();
    expect(c.roleLabel('user')).toBeTruthy();
    expect(c.senderLabel('agent')).toBeTruthy();
    expect(c.actionTakenLabel(undefined)).toBe('');
  });

  it('shows resolve, escalate and message actions only for granted privileges', () => {
    api.get.mockReturnValue(of({ ticket: partial<SupportTicket>({ id: 't1', status: 'open' }), messages: [] }));
    const fixture = TestBed.createComponent(TicketDetailDialog);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const count = (): number => root.querySelectorAll('button').length;
    const full = count();
    expect(full).toBeGreaterThan(0);
    expect(root.querySelector('textarea#supportReplyInput')).not.toBeNull();
    access.grant(['ADMIN_SUPPORT_TICKET_RESOLVE']);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    const resolveOnly = count();
    expect(resolveOnly).toBeLessThan(full);
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(count()).toBeLessThan(resolveOnly);
    expect(root.querySelector('textarea#supportReplyInput')).toBeNull();
  });
});
