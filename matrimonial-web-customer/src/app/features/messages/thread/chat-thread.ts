import { formatDate } from '@angular/common';
import { AfterViewChecked, ChangeDetectorRef, Component, DestroyRef, ElementRef, EventEmitter, HostListener, Input, LOCALE_ID, OnChanges, Output, SimpleChanges, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { Subscription, timer } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { ATTACHMENT_MAX_BYTES, MESSAGE_MAX_LENGTH, MESSAGES_POLL_MS, QUICK_REACTIONS, REACTION_BURST_MS, REACTION_BURST_PARTICLES } from '../messages.constants';
import { calendarDaysAgo, formatSize, mergeMessages, myReaction, reactionChips, reactionEffect, startsGroup, startsNewDay, unreadFromOther, withReaction } from '../messages.helpers';
import { ChatPartner, Message, ReactionChip } from '../messages.models';
import { insertAtCaret, isEmojiOnly } from '../emoji/emoji.helpers';
import { MessagesService } from '../messages.service';

/**
 * One conversation: the messages (oldest first, new ones picked up every few seconds), a box to write in, an
 * attachment button, and "delete for everyone" on the member's own messages. With no conversation id yet (a first
 * message to a member) the thread starts empty and the first send creates the conversation.
 */
@Component({
  selector: 'app-chat-thread',
  templateUrl: './chat-thread.html',
  styleUrl: './chat-thread.scss',
  standalone: false,
})
export class ChatThread implements OnChanges, AfterViewChecked {
  private readonly service = inject(MessagesService);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly locale = inject(LOCALE_ID);

  /** Who the thread is with. */
  @Input({ required: true }) partner!: ChatPartner;
  /** The conversation, or null before the first message. */
  @Input() conversationId: string | null = null;
  /** The signed-in member's own profile id (tells their messages from the other member's). */
  @Input({ required: true }) ownProfileId!: string;
  /** Raised after a send, with the conversation id, so the list can refresh and select it. */
  @Output() readonly sent = new EventEmitter<string>();
  @Output() readonly closed = new EventEmitter<void>();

  @ViewChild('scroller') private scroller?: ElementRef<HTMLElement>;
  @ViewChild('box') private box?: ElementRef<HTMLTextAreaElement>;
  @ViewChild('emojiWrap') private emojiWrap?: ElementRef<HTMLElement>;

  readonly maxLength = MESSAGE_MAX_LENGTH;
  readonly size = formatSize;
  readonly form = this.fb.nonNullable.group({ text: ['', [Validators.maxLength(MESSAGE_MAX_LENGTH)]] });

  messages: Message[] = [];
  loading = false;
  failed = false;
  hasEarlier = false;
  sending = false;
  /** An attachment chosen but not yet sent. */
  attachment: File | null = null;
  /** The emoji panel is open. */
  emojiOpen = false;
  readonly quickReactions = QUICK_REACTIONS;
  /** The message whose reaction bar is open (its quick reactions, and the "+" for the whole panel), or null. */
  reactingTo: string | null = null;
  /** The whole emoji panel is open in the reaction bar. */
  reactionPanelOpen = false;
  /** The reaction just chosen: it plays its animation over that message for a moment. */
  burst: { messageId: string; emoji: string; effect: string } | null = null;
  readonly burstParticles = REACTION_BURST_PARTICLES;
  private burstTimer?: ReturnType<typeof setTimeout>;
  private readonly stopBurstOnDestroy = this.destroyRef.onDestroy(() => clearTimeout(this.burstTimer));
  /** True when the member has scrolled well above the newest message: shows the "jump to latest" button. */
  showJump = false;

  private page = 0;
  private polling?: Subscription;
  private stickToBottom = true;

  ngOnChanges(changes: SimpleChanges): void {
    // The list refreshes the partner object (e.g. the "online" flag) every few seconds: only a different person,
    // or a different conversation, restarts the thread.
    const partner = changes['partner'];
    const otherPerson = !!partner && partner.previousValue?.profileId !== partner.currentValue?.profileId;
    if (changes['conversationId'] || otherPerson) {
      this.reset();
    }
  }

  ngAfterViewChecked(): void {
    if (this.stickToBottom && this.scroller) {
      const el = this.scroller.nativeElement;
      el.scrollTop = el.scrollHeight;
    }
  }

  /** Opens or closes the emoji panel. */
  toggleEmoji(): void {
    this.emojiOpen = !this.emojiOpen;
  }

  /** Escape closes the emoji panel and the reaction bar. */
  @HostListener('document:keydown.escape')
  closeEmoji(): void {
    this.emojiOpen = false;
    this.closeReactions();
  }

  /** A click anywhere outside the emoji button and panel closes the panel. */
  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    if (this.emojiOpen && !this.emojiWrap?.nativeElement.contains(event.target as Node)) {
      this.emojiOpen = false;
    }
    if (this.reactingTo && !(event.target as HTMLElement | null)?.closest?.('.bubble__react')) {
      this.closeReactions();
    }
  }

  /** Opens or closes a message's reaction bar. */
  toggleReactions(message: Message): void {
    this.reactingTo = this.reactingTo === message.id ? null : message.id;
    this.reactionPanelOpen = false;
  }

  closeReactions(): void {
    this.reactingTo = null;
    this.reactionPanelOpen = false;
  }

  /** What is drawn under a message: its reactions, the member's own first. */
  chips(message: Message): ReactionChip[] {
    return reactionChips(message, this.ownProfileId);
  }

  /** The member reacts with this emoji, or takes the same reaction back when they already used it. Shown at once, undone if refused. */
  react(message: Message, emoji: string): void {
    const before = message;
    const same = myReaction(message, this.ownProfileId) === emoji;
    this.closeReactions();
    if (!same) this.startBurst(message.id, emoji);
    this.messages = mergeMessages(this.messages, [withReaction(message, this.ownProfileId, same ? null : emoji)]);
    const request = same ? this.service.removeReaction(message.id) : this.service.react(message.id, emoji);
    request.subscribe({
      next: (fresh) => {
        this.messages = mergeMessages(this.messages, [fresh]);
        this.cdr.markForCheck();
      },
      error: () => {
        this.messages = mergeMessages(this.messages, [before]);
        this.toast.error(this.translate.instant('customerApp.messages.errors.react'));
        this.cdr.markForCheck();
      },
    });
  }

  /** Plays the chosen emoji's animation over its message, then removes it again. A new choice restarts it. */
  private startBurst(messageId: string, emoji: string): void {
    clearTimeout(this.burstTimer);
    this.burst = null;
    this.cdr.detectChanges();
    this.burst = { messageId, emoji, effect: reactionEffect(emoji) };
    this.burstTimer = setTimeout(() => {
      this.burst = null;
      this.cdr.markForCheck();
    }, REACTION_BURST_MS);
  }

  /** True for the chip that was just chosen (it bounces in). */
  isFresh(message: Message, chip: ReactionChip): boolean {
    return this.burst?.messageId === message.id && this.burst.emoji === chip.emoji && chip.mine;
  }

  trackChip(_: number, chip: ReactionChip): string {
    return chip.emoji;
  }

  /** Puts the chosen emoji into the box at the caret (replacing a selection), unless it would not fit; the panel stays open. */
  insertEmoji(emoji: string): void {
    const el = this.box?.nativeElement;
    const text = this.form.controls.text.value;
    const inserted = insertAtCaret(text, el?.selectionStart ?? text.length, el?.selectionEnd ?? text.length, emoji, MESSAGE_MAX_LENGTH);
    if (!inserted) return;
    this.form.controls.text.setValue(inserted.text);
    this.form.controls.text.markAsDirty();
    if (el) {
      setTimeout(() => {
        el.focus();
        el.setSelectionRange(inserted.caret, inserted.caret);
        el.style.height = 'auto';
        el.style.height = `${Math.min(el.scrollHeight, 128)}px`;
      });
    }
  }

  /** A message that is only a few emoji is drawn large, like a sticker. */
  isEmojiMessage(message: Message): boolean {
    return !message.deleted && !message.attachmentFileRef && isEmojiOnly(message.content);
  }

  isMine(message: Message): boolean {
    return message.senderProfileId === this.ownProfileId;
  }

  onScroll(): void {
    const el = this.scroller?.nativeElement;
    if (!el) return;
    const fromBottom = el.scrollHeight - el.scrollTop - el.clientHeight;
    this.stickToBottom = fromBottom < 80;
    this.showJump = fromBottom > 320;
  }

  jumpToLatest(): void {
    this.stickToBottom = true;
    this.showJump = false;
    const el = this.scroller?.nativeElement;
    if (el) el.scrollTo({ top: el.scrollHeight, behavior: 'smooth' });
  }

  /** A day separator ("Today", "Yesterday", a date) goes above the first message of each day. */
  startsDay(index: number): boolean {
    return startsNewDay(this.messages, index);
  }

  /** The first message of a run from one sender gets the bubble tail and a little extra space above. */
  startsRun(index: number): boolean {
    return startsGroup(this.messages, index);
  }

  dayLabel(message: Message): string {
    const days = calendarDaysAgo(message.sentAt);
    if (days <= 0) return this.translate.instant('customerApp.messages.today');
    if (days === 1) return this.translate.instant('customerApp.messages.yesterday');
    return formatDate(message.sentAt, 'mediumDate', this.locale);
  }

  /** Enter sends; Shift+Enter adds a new line; Enter while an input method is composing (Indic, CJK) is left alone. */
  onEnter(event: Event): void {
    const key = event as KeyboardEvent;
    if (key.shiftKey || key.isComposing) return;
    key.preventDefault();
    this.send();
  }

  /** Grows the box with what is typed, up to a limit (it then scrolls). */
  autosize(event: Event): void {
    const el = event.target as HTMLTextAreaElement;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 128)}px`;
  }

  loadEarlier(): void {
    if (!this.conversationId) return;
    this.stickToBottom = false;
    this.page += 1;
    this.service.messages(this.conversationId, this.page).subscribe({
      next: (result) => {
        this.messages = mergeMessages(this.messages, result.content);
        this.hasEarlier = !result.last;
        this.cdr.markForCheck();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.messages.errors.load')),
    });
  }

  attach(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    input.value = '';
    if (file && file.size > ATTACHMENT_MAX_BYTES) {
      this.toast.error(this.translate.instant('customerApp.messages.errors.attachmentSize', { name: file.name }));
      return;
    }
    this.attachment = file;
  }

  clearAttachment(): void {
    this.attachment = null;
  }

  canSend(): boolean {
    return !this.sending && (this.form.controls.text.value.trim() !== '' || this.attachment !== null) && this.form.valid;
  }

  send(): void {
    if (!this.canSend()) return;
    const content = this.form.controls.text.value.trim();
    const file = this.attachment;
    this.sending = true;
    const upload$ = file ? this.service.uploadAttachment(file) : null;
    const start = (ref?: { fileRef: string; fileName: string }) =>
      this.service.send({
        receiverProfileId: this.partner.profileId,
        content: content || undefined,
        attachmentFileRef: ref?.fileRef,
        attachmentFileName: ref?.fileName,
      });
    (upload$ ? upload$.pipe(switchMap((ref) => start(ref))) : start())
      .pipe(finalize(() => { this.sending = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (message) => {
          this.form.reset({ text: '' });
          if (this.box) this.box.nativeElement.style.height = '';
          this.attachment = null;
          this.stickToBottom = true;
          this.showJump = false;
          this.messages = mergeMessages(this.messages, [message]);
          this.sent.emit(message.conversationId);
        },
        error: () => this.toast.error(this.translate.instant('customerApp.messages.errors.send')),
      });
  }

  remove(message: Message): void {
    this.dialog
      .confirm({
        title: this.translate.instant('customerApp.messages.deleteTitle'),
        message: this.translate.instant('customerApp.messages.deleteMessage'),
        icon: 'bi-trash',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.messages.delete'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.service.remove(message.id).subscribe({
          next: (updated) => {
            this.messages = mergeMessages(this.messages, [updated]);
            this.cdr.markForCheck();
          },
          error: () => this.toast.error(this.translate.instant('customerApp.messages.errors.delete')),
        });
      });
  }

  download(message: Message): void {
    if (!message.attachmentFileRef) return;
    this.service.attachment(message.attachmentFileRef).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = message.attachmentFileName ?? 'attachment';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.toast.error(this.translate.instant('customerApp.messages.errors.download')),
    });
  }

  trackMessage(_: number, message: Message): string {
    return message.id;
  }

  private reset(): void {
    this.polling?.unsubscribe();
    this.messages = [];
    this.page = 0;
    this.hasEarlier = false;
    this.failed = false;
    this.attachment = null;
    this.stickToBottom = true;
    this.form.reset({ text: '' });
    if (!this.conversationId) return;
    this.loading = true;
    const id = this.conversationId;
    this.polling = timer(0, MESSAGES_POLL_MS)
      .pipe(
        switchMap(() => this.service.messages(id, 0)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (result) => {
          const first = this.messages.length === 0;
          this.messages = mergeMessages(this.messages, result.content);
          if (first) this.hasEarlier = !result.last;
          this.loading = false;
          this.failed = false;
          if (unreadFromOther(this.messages, this.ownProfileId).length > 0) {
            this.service.markRead(id).subscribe({ error: () => undefined });
          }
          this.cdr.markForCheck();
        },
        error: () => {
          this.loading = false;
          this.failed = true;
          this.cdr.markForCheck();
        },
      });
  }
}
