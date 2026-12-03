import { formatDate } from '@angular/common';
import { ChangeDetectorRef, Component, DestroyRef, LOCALE_ID, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { combineLatest, timer } from 'rxjs';
import { switchMap } from 'rxjs/operators';
import { MembersService } from '../members/members.service';
import { ProfileService } from '../profile/profile.service';
import { CONVERSATION_PARAM, MESSAGES_POLL_MS, WITH_PROFILE_PARAM } from './messages.constants';
import { calendarDaysAgo } from './messages.helpers';
import { ChatPartner, Conversation } from './messages.models';
import { MessagesService } from './messages.service';

/**
 * The inbox: the member's conversations on one side and the open thread on the other (one at a time on a phone).
 * A thread is opened with `?c=<conversation id>`, or with `?with=<profile id>` to write a first message to a matched
 * member who has no conversation yet.
 */
@Component({
  selector: 'app-messages',
  templateUrl: './messages.html',
  styleUrl: './messages.scss',
  standalone: false,
})
export class Messages implements OnInit {
  private readonly service = inject(MessagesService);
  private readonly profiles = inject(ProfileService);
  private readonly members = inject(MembersService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);

  conversations: Conversation[] = [];
  /** What the member typed in the list's search box (filters by name, on this device only). */
  query = '';
  /** Own profile id; null until known (and when the member has no profile, who then cannot message). */
  ownProfileId: string | null = null;
  loading = true;
  failed = false;
  noProfile = false;

  /** The open thread's conversation id, or null for a first message. */
  activeId: string | null = null;
  partner: ChatPartner | null = null;

  ngOnInit(): void {
    this.profiles.mine().subscribe({
      next: (profile) => {
        this.ownProfileId = profile?.id ?? null;
        this.noProfile = profile === null;
        this.cdr.markForCheck();
      },
      error: () => (this.failed = true),
    });

    timer(0, MESSAGES_POLL_MS)
      .pipe(
        switchMap(() => this.service.conversations()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (page) => {
          this.conversations = page.content;
          this.loading = false;
          this.failed = false;
          this.syncPartner();
          this.cdr.markForCheck();
        },
        error: () => {
          this.loading = false;
          this.failed = true;
          this.cdr.markForCheck();
        },
      });

    combineLatest([this.route.queryParamMap])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(([params]) => {
        this.activeId = params.get(CONVERSATION_PARAM);
        const withProfile = params.get(WITH_PROFILE_PARAM);
        this.partner = null;
        if (withProfile && !this.activeId) this.startWith(withProfile);
        else this.syncPartner();
      });
  }

  open(conversation: Conversation): void {
    void this.router.navigate([], { queryParams: { [CONVERSATION_PARAM]: conversation.id, [WITH_PROFILE_PARAM]: null }, queryParamsHandling: 'merge' });
  }

  close(): void {
    void this.router.navigate([], { queryParams: { [CONVERSATION_PARAM]: null, [WITH_PROFILE_PARAM]: null }, queryParamsHandling: 'merge' });
  }

  /** After a send: a first message created the conversation, so open it by id. */
  onSent(conversationId: string): void {
    if (this.activeId !== conversationId) {
      void this.router.navigate([], { queryParams: { [CONVERSATION_PARAM]: conversationId, [WITH_PROFILE_PARAM]: null }, queryParamsHandling: 'merge', replaceUrl: true });
    }
    this.service.conversations().subscribe((page) => {
      this.conversations = page.content;
      this.cdr.markForCheck();
    });
  }

  trackConversation(_: number, conversation: Conversation): string {
    return conversation.id;
  }

  /** The list narrowed by the search box (name contains the typed text, ignoring case). */
  get filtered(): Conversation[] {
    const q = this.query.trim().toLowerCase();
    return q ? this.conversations.filter((c) => c.otherProfileFullName.toLowerCase().includes(q)) : this.conversations;
  }

  onSearch(event: Event): void {
    this.query = (event.target as HTMLInputElement).value;
  }

  /** The time shown beside a conversation: the clock time today, "Yesterday", otherwise the date. */
  listTime(iso: string): string {
    const days = calendarDaysAgo(iso);
    if (days <= 0) return formatDate(iso, 'shortTime', this.locale);
    if (days === 1) return this.translate.instant('customerApp.messages.yesterday');
    return formatDate(iso, 'shortDate', this.locale);
  }

  /** Who the open conversation is with, taken from the list (kept in step with it, so "online" stays current). */
  private syncPartner(): void {
    if (!this.activeId) return;
    const conversation = this.conversations.find((c) => c.id === this.activeId);
    if (!conversation) return;
    if (this.partner?.profileId !== conversation.otherProfileId || this.partner?.online !== conversation.otherProfileOnline) {
      this.partner = {
        profileId: conversation.otherProfileId,
        fullName: conversation.otherProfileFullName,
        photoId: conversation.otherProfilePhotoId ?? null,
        online: conversation.otherProfileOnline,
      };
    }
  }

  /** A first message: look the member up for their name and picture. */
  private startWith(profileId: string): void {
    const existing = this.conversations.find((c) => c.otherProfileId === profileId);
    if (existing) {
      this.activeId = existing.id;
      this.syncPartner();
      return;
    }
    this.members.member(profileId).subscribe({
      next: (member) => {
        this.partner = { profileId: member.id, fullName: member.fullName, photoId: member.photoIds[0] ?? null };
        this.cdr.markForCheck();
      },
      error: () => (this.failed = true),
    });
  }
}
