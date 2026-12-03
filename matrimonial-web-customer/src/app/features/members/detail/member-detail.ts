import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouAppDialogService, RouNotificationService, rouAmountCode, rouAmountValue, rouMoneyText } from 'rou-shared-lib';
import { Observable, forkJoin, of } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { AGENT_REQUEST_STATUS_TONES } from '../../../core/constants/engagement.constants';
import { AgentRequest } from '../../../core/models/engagement.models';
import { EngagementPolicyService } from '../../../core/services/engagement-policy.service';
import { agentStatusKey, engagementErrorKey } from '../../../core/utils/engagement.utils';
import { AgentRequestsService } from '../../interests/agent-requests.service';
import { ConnectionsService } from '../../connections/connections.service';
import { INTEREST_STATUS_TONES, interestStatusKey } from '../../interests/interests.constants';
import { Interest } from '../../interests/interests.models';
import { InterestsService } from '../../interests/interests.service';
import { enumKey } from '../../profile/profile.constants';
import { ALWAYS_VISIBLE_FIELDS, DETAIL_FIELDS, REPORT_NOTES_MAX, REPORT_REASONS, ReportReason } from '../members.constants';
import { placeOf } from '../members.helpers';
import { OtherProfile } from '../members.models';
import { MembersService } from '../members.service';

/** Another member's page: their photos and details (as far as their privacy allows) and what can be done about an interest. */
@Component({
  selector: 'app-member-detail',
  templateUrl: './member-detail.html',
  styleUrl: './member-detail.scss',
  standalone: false,
})
export class MemberDetail implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly connections = inject(ConnectionsService);
  private readonly members = inject(MembersService);
  private readonly interests = inject(InterestsService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly agentRequests = inject(AgentRequestsService);
  readonly engagement = inject(EngagementPolicyService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);

  readonly fields = DETAIL_FIELDS;
  readonly tones = INTEREST_STATUS_TONES;
  readonly statusKey = interestStatusKey;
  readonly agentStatusKey = agentStatusKey;
  readonly agentTones = AGENT_REQUEST_STATUS_TONES;

  member: OtherProfile | null = null;
  interest: Interest | null = null;
  /** The member's request to their agent about this profile (agent-led mode only). */
  agentRequest: AgentRequest | null = null;
  /** Index of the photo shown large. */
  selectedPhoto = 0;
  loading = true;
  failed = false;
  acting = false;
  /** True when the member has saved this profile to their favourites. */
  favorited = false;

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => this.load(params.get('id') ?? ''));
  }

  /** "City, State, Country" with whatever is known. */
  get place(): string {
    return this.member ? [placeOf(this.member.city, this.member.state), this.member.country].filter((p) => !!p).join(', ') : '';
  }

  /** True when the other member sent the interest (so this member may accept or decline it). */
  get receivedFromThem(): boolean {
    return !!this.member && !!this.interest && this.interest.senderProfileId === this.member.id;
  }

  /** Details to list: everything the member made visible, hiding the rows they keep private. */
  visibleFields(): { key: string; labelKey: string; value: string }[] {
    const member = this.member;
    if (!member) return [];
    return this.fields
      .filter((f) => member.fullProfileVisible || ALWAYS_VISIBLE_FIELDS.includes(f.key))
      .map((f) => ({ key: f.key, labelKey: f.labelKey, value: this.valueOf(f.key, f.enumName) }))
      .filter((f) => f.value !== '');
  }

  load(profileId: string): void {
    this.loading = true;
    this.failed = false;
    this.selectedPhoto = 0;
    this.engagement
      .load()
      .pipe(
        switchMap((policy) =>
          forkJoin({
            member: this.members.member(profileId),
            interest: this.interests.with(profileId),
            favorited: this.connections.isFavorite(profileId),
            agentRequest: policy.mode === 'AGENT_LED' ? this.agentRequests.with(profileId) : of(null),
          }),
        ),
      )
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: ({ member, interest, favorited, agentRequest }) => {
          this.agentRequest = agentRequest;
          this.member = member;
          this.interest = interest;
          this.favorited = favorited;
        },
        error: () => (this.failed = true),
      });
  }

  sendInterest(): void {
    if (!this.member) return;
    this.act(this.interests.send(this.member.id), this.engagement.agentLed() ? 'customerApp.agent.sent' : 'customerApp.members.interest.sent');
  }

  accept(): void {
    if (this.interest) this.act(this.interests.accept(this.interest.id), 'customerApp.interests.toasts.accepted');
  }

  decline(): void {
    if (this.interest) this.act(this.interests.decline(this.interest.id), 'customerApp.interests.toasts.declined');
  }

  withdraw(): void {
    const interest = this.interest;
    if (!interest) return;
    this.dialog
      .confirm({
        title: this.translate.instant('customerApp.interests.withdrawTitle'),
        message: this.translate.instant('customerApp.interests.withdrawMessage', { name: interest.receiverFullName }),
        icon: 'bi-x-circle',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.interests.actions.withdraw'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (confirmed) this.act(this.interests.withdraw(interest.id), 'customerApp.interests.toasts.withdrawn');
      });
  }

  toggleFavorite(): void {
    const member = this.member;
    if (!member) return;
    const call = this.favorited ? this.connections.unfavorite(member.id) : this.connections.favorite(member.id);
    this.acting = true;
    call.pipe(finalize(() => { this.acting = false; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.favorited = !this.favorited;
        this.toast.success(this.translate.instant(this.favorited ? 'customerApp.members.favorited' : 'customerApp.members.unfavorited'));
      },
      error: () => this.toast.error(this.translate.instant('customerApp.interests.errors.action')),
    });
  }

  /** Asks why, then reports this member to the moderators. */
  report(): void {
    const member = this.member;
    if (!member) return;
    this.dialog
      .form({
        title: this.translate.instant('customerApp.members.report.title', { name: member.fullName }),
        message: this.translate.instant('customerApp.members.report.message'),
        icon: 'bi-flag',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.members.report.send'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
        fields: [
          {
            key: 'reason',
            label: this.translate.instant('customerApp.members.report.reason'),
            type: 'select',
            required: true,
            options: REPORT_REASONS.map((value) => ({ value, label: this.translate.instant(`customerApp.members.report.reasons.${value}`) })),
            placeholderOption: this.translate.instant('customerApp.profile.choose'),
          },
          { key: 'notes', label: this.translate.instant('customerApp.members.report.notes'), type: 'textarea', helperText: this.translate.instant('customerApp.members.report.notesHint', { max: REPORT_NOTES_MAX }) },
        ],
      })
      .subscribe((values) => {
        if (!values || !values['reason']) return;
        this.acting = true;
        this.members
          .report(member.id, values['reason'] as ReportReason, (values['notes'] ?? '').trim().slice(0, REPORT_NOTES_MAX))
          .pipe(finalize(() => { this.acting = false; this.cdr.markForCheck(); }))
          .subscribe({
            next: () => this.toast.success(this.translate.instant('customerApp.members.report.sent')),
            error: () => this.toast.error(this.translate.instant('customerApp.members.report.failed')),
          });
      });
  }

  /** Blocks this member (after asking): the two stop seeing each other, and the member goes back to search. */
  block(): void {
    const member = this.member;
    if (!member) return;
    this.dialog
      .confirm({
        title: this.translate.instant('customerApp.members.blockTitle'),
        message: this.translate.instant('customerApp.members.blockMessage', { name: member.fullName }),
        icon: 'bi-slash-circle',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.members.block'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.acting = true;
        this.connections.block(member.id).pipe(finalize(() => { this.acting = false; this.cdr.markForCheck(); })).subscribe({
          next: () => {
            this.toast.success(this.translate.instant('customerApp.members.blocked'));
            void this.router.navigateByUrl('/search');
          },
          error: () => this.toast.error(this.translate.instant('customerApp.interests.errors.action')),
        });
      });
  }

  private valueOf(key: string, enumName?: string): string {
    const value = (this.member as unknown as Record<string, unknown> | null)?.[key];
    if (value === null || value === undefined || value === '') return '';
    if (enumName) return this.translate.instant(enumKey(enumName, String(value)));
    if (key === 'heightCm') return this.translate.instant('customerApp.profile.heightValue', { cm: value });
    if (key === 'annualIncome') return rouMoneyText(rouAmountValue(value as RouAmountLike), rouAmountCode(value as RouAmountLike), 'en-IN');
    return String(value);
  }

  private act(call: Observable<unknown>, doneKey: string): void {
    this.acting = true;
    call.pipe(finalize(() => { this.acting = false; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.toast.success(this.translate.instant(doneKey));
        if (this.member) this.load(this.member.id);
      },
      error: (error: unknown) => this.toast.error(this.translate.instant(engagementErrorKey(error) ?? 'customerApp.interests.errors.action')),
    });
  }
}
