import { AfterViewChecked, ChangeDetectorRef, Component, ElementRef, Inject, OnInit, ViewChild } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { SupportTicket } from '../support';
import {
  SUPPORT_ACTION_TAKEN_LABEL_KEYS,
  SUPPORT_CATEGORY_LABEL_KEYS,
  SUPPORT_ISSUE_TYPE_LABEL_KEYS,
  SUPPORT_MESSAGE_MAX_LENGTH,
  SUPPORT_MESSAGE_TIME_FORMAT,
  SUPPORT_REQUESTER_TYPE_LABEL_KEYS,
  SUPPORT_ROLE_LABEL_KEYS,
  SUPPORT_SENDER_LABEL_KEYS,
  SUPPORT_STATUS_LABEL_KEYS,
} from '../support.constants';
import {
  SupportApiMessage,
  SupportThreadMessage,
  canEscalateTicket,
  isTicketActive,
  normalizedStatus,
  requesterTypeCode,
  toThreadMessages,
} from '../support-ticket.helpers';

/** `GET /admin/support/tickets/{id}`: the ticket and its whole thread (internal notes included, staff only). */
export interface TicketDetailResponse {
  ticket: SupportTicket;
  messages: SupportApiMessage[];
}

/** What the dialog tells the list when it closes. */
export type TicketDetailResult = 'resolved' | 'escalated' | 'updated';

@Component({
  selector: 'app-ticket-detail-dialog',
  templateUrl: './ticket-detail-dialog.html',
  styleUrl: './ticket-detail-dialog.scss',
  standalone: false,
})
export class TicketDetailDialog implements OnInit, AfterViewChecked {
  @ViewChild('threadEnd') private threadEnd?: ElementRef<HTMLElement>;

  ticket: SupportTicket;
  messages: SupportThreadMessage[] = [];
  isLoadingMessages = false;
  newMessage = '';
  /** Send the next message as a staff-only note (never shown to the requester, no notification). */
  internalNote = false;
  isSending = false;
  isAssigning = false;
  readonly messageMaxLength = SUPPORT_MESSAGE_MAX_LENGTH;
  readonly messageTimeFormat = SUPPORT_MESSAGE_TIME_FORMAT;

  isResolveOpen = false;
  isEscalateOpen = false;

  resolveData = { resolution_text: '', action_taken: 'none', refund_amount: '' };
  escalateNote = '';
  isResolving = false;
  isEscalating = false;

  /** Something changed (reply, assignment) so the list should reload when the dialog closes. */
  private changed = false;
  private scrollPending = false;

  constructor(
    @Inject(MAT_DIALOG_DATA) public data: { ticket: SupportTicket },
    private dialogRef: MatDialogRef<TicketDetailDialog>,
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {
    this.ticket = data.ticket;
  }

  ngOnInit(): void {
    this.loadMessages();
  }

  /** Keeps the newest message in view after the thread changes. */
  ngAfterViewChecked(): void {
    if (!this.scrollPending) return;
    this.scrollPending = false;
    this.threadEnd?.nativeElement.scrollIntoView?.({ block: 'end' });
  }

  loadMessages(): void {
    this.isLoadingMessages = true;
    this.api.get<TicketDetailResponse>(`/admin/support/tickets/${this.ticket.id}`).subscribe({
      next: (res) => {
        this.ticket = res?.ticket || this.ticket;
        this.messages = toThreadMessages(res?.messages ?? this.ticket.messages);
        this.isLoadingMessages = false;
        this.scrollPending = true;
        this.cdr.detectChanges();
      },
      error: () => {
        this.isLoadingMessages = false;
        this.notify.error(this.translate.instant('adminSupport.dialog.loadFailed'));
        this.cdr.detectChanges();
      },
    });
  }

  get canReply(): boolean {
    return isTicketActive(this.ticket);
  }

  get canResolve(): boolean {
    return isTicketActive(this.ticket);
  }

  get canEscalate(): boolean {
    return canEscalateTicket(this.ticket);
  }

  sendMessage(): void {
    const text = this.newMessage.trim();
    if (!text || this.isSending) return;
    if (text.length > SUPPORT_MESSAGE_MAX_LENGTH) {
      this.notify.warning(this.translate.instant('adminSupport.dialog.messageTooLong', { max: SUPPORT_MESSAGE_MAX_LENGTH }));
      return;
    }
    const internal = this.internalNote;
    this.isSending = true;
    this.api.post(`/admin/support/tickets/${this.ticket.id}/messages`, { messageText: text, internal }).subscribe({
      next: () => {
        this.newMessage = '';
        this.internalNote = false;
        this.isSending = false;
        this.changed = true;
        this.notify.success(this.translate.instant(internal ? 'adminSupport.dialog.noteSaved' : 'adminSupport.dialog.messageSent'));
        this.cdr.detectChanges();
        this.loadMessages();
      },
      error: (err) => {
        this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.dialog.sendFailed'));
        this.isSending = false;
        this.cdr.detectChanges();
      },
    });
  }

  /** Enter sends, Shift+Enter adds a new line. */
  onSendKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendMessage();
    }
  }

  assign(): void {
    this.appDialog.prompt({
      title: this.translate.instant('adminSupport.prompts.assign.title'),
      message: this.translate.instant('adminSupport.prompts.assign.message', { id: this.displayTicketId }),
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
      this.isAssigning = true;
      this.api.post<SupportTicket>(`/admin/support/tickets/${this.ticket.id}/assign`, { agentId }).subscribe({
        next: () => {
          this.isAssigning = false;
          this.changed = true;
          this.notify.success(this.translate.instant('adminSupport.messages.assignSuccess'));
          this.loadMessages();
        },
        error: (err) => {
          this.isAssigning = false;
          this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.assignFailed'));
          this.cdr.detectChanges();
        },
      });
    });
  }

  openResolvePanel(): void {
    this.resolveData = { resolution_text: '', action_taken: 'none', refund_amount: '' };
    this.isResolveOpen = true;
  }

  closeResolvePanel(): void {
    this.isResolveOpen = false;
  }

  openEscalatePanel(): void {
    this.escalateNote = '';
    this.isEscalateOpen = true;
  }

  closeEscalatePanel(): void {
    this.isEscalateOpen = false;
  }

  onResolve(): void {
    if (!this.resolveData.resolution_text.trim()) {
      this.notify.warning(this.translate.instant('adminSupport.dialog.resolveNoteRequired'));
      return;
    }
    if (this.resolveData.action_taken === 'refund' && !this.resolveData.refund_amount) {
      this.notify.warning(this.translate.instant('adminSupport.dialog.refundAmountRequired'));
      return;
    }
    const payload = {
      notes: this.resolveData.resolution_text,
      actionTaken: this.resolveData.action_taken,
      refundAmount: this.resolveData.refund_amount ? parseFloat(this.resolveData.refund_amount) : 0,
    };
    this.isResolving = true;
    this.api.post(`/admin/support/tickets/${this.ticket.id}/resolve`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('adminSupport.messages.resolveSuccess'));
        this.isResolving = false;
        this.cdr.detectChanges();
        this.dialogRef.close('resolved');
      },
      error: (err) => {
        this.notify.error(err?.error?.detail || this.translate.instant('adminSupport.messages.resolveFailed'));
        this.isResolving = false;
        this.cdr.detectChanges();
      },
    });
  }

  onEscalate(): void {
    if (!this.escalateNote.trim()) {
      this.notify.warning(this.translate.instant('adminSupport.dialog.escalateReasonRequired'));
      return;
    }
    this.isEscalating = true;
    this.api.post(`/admin/support/tickets/${this.ticket.id}/escalate`, { escalation_note: this.escalateNote }).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('adminSupport.messages.escalateSuccess'));
        this.isEscalating = false;
        this.cdr.detectChanges();
        this.dialogRef.close('escalated');
      },
      error: () => {
        this.notify.error(this.translate.instant('adminSupport.messages.escalateFailed'));
        this.isEscalating = false;
        this.cdr.detectChanges();
      },
    });
  }

  close(): void {
    if (this.changed) {
      this.dialogRef.close('updated');
    } else {
      this.dialogRef.close();
    }
  }

  get displayTicketId(): string {
    return this.ticket.ticketReference || this.ticket.ticket_id || this.ticket.id;
  }

  get status(): string {
    return normalizedStatus(this.ticket);
  }

  get requesterType(): string {
    return requesterTypeCode(this.ticket);
  }

  get rideId(): string | null {
    return this.ticket.relatedRideId || this.ticket.ride_id || null;
  }

  get resolutionText(): string | null {
    return this.ticket.resolutionNotes || this.ticket.resolution_text || null;
  }

  /** Bubble style: requester on the left, support on the right, internal notes highlighted. */
  getMessageClass(message: SupportThreadMessage): string {
    if (message.internal) return 'msg-internal';
    return message.side === 'SUPPORT' ? 'msg-agent' : 'msg-user';
  }

  isRightAlign(message: SupportThreadMessage): boolean {
    return message.side === 'SUPPORT';
  }

  /** The sender's name when the API gives one, else a translated label for the side or sender type. */
  senderDisplay(message: SupportThreadMessage): string {
    if (message.senderName) return message.senderName;
    if (message.senderType && SUPPORT_SENDER_LABEL_KEYS[message.senderType]) return this.senderLabel(message.senderType);
    return this.senderLabel(message.side);
  }

  statusLabel(status: string | null | undefined): string {
    return this.enumLabel(SUPPORT_STATUS_LABEL_KEYS, status);
  }

  issueTypeLabel(issueType: string | null | undefined): string {
    return this.enumLabel(SUPPORT_ISSUE_TYPE_LABEL_KEYS, issueType);
  }

  categoryLabel(category: string | null | undefined): string {
    return this.enumLabel(SUPPORT_CATEGORY_LABEL_KEYS, category);
  }

  requesterTypeLabel(type: string | null | undefined): string {
    return this.enumLabel(SUPPORT_REQUESTER_TYPE_LABEL_KEYS, type);
  }

  roleLabel(role: string | null | undefined): string {
    return this.enumLabel(SUPPORT_ROLE_LABEL_KEYS, role);
  }

  senderLabel(senderType: string | null | undefined): string {
    return this.enumLabel(SUPPORT_SENDER_LABEL_KEYS, senderType);
  }

  actionTakenLabel(action: string | undefined): string {
    return this.enumLabel(SUPPORT_ACTION_TAKEN_LABEL_KEYS, action);
  }

  /** Translates a known enum code to its display label; unknown values are shown as-is. */
  private enumLabel(map: Record<string, string>, value: string | null | undefined): string {
    const key = value ? map[value.toLowerCase()] : undefined;
    return key ? this.translate.instant(key) : (value ?? '');
  }

  getStatusBadgeClass(status: string): string {
    const map: Record<string, string> = {
      open: 'badge-open',
      in_progress: 'badge-in-progress',
      pending_user: 'badge-in-progress',
      escalated: 'badge-escalated',
      resolved: 'badge-resolved',
      closed: 'badge-resolved',
    };
    return map[(status || '').toLowerCase()] || 'badge-secondary';
  }
}
