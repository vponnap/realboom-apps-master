import { Component, EventEmitter, Input, Output, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { EngagementPolicyService } from '../../../core/services/engagement-policy.service';
import { engagementErrorKey } from '../../../core/utils/engagement.utils';
import { ConnectionsService } from '../../connections/connections.service';
import { InterestsService } from '../../interests/interests.service';
import { MemberSummary } from '../members.models';

/**
 * One member in a list: photo, name and age, place and community, how well they match when that is known, and one-tap actions:
 * send an interest, save to favourites, and (suggestions only) "not interested".
 */
@Component({
  selector: 'app-member-card',
  templateUrl: './member-card.html',
  styleUrl: './member-card.scss',
  standalone: false,
})
export class MemberCard {
  @Input({ required: true }) member!: MemberSummary;
  /** Shows the "not interested" button (suggestions only). */
  @Input() dismissible = false;
  @Input() busy = false;
  @Output() readonly dismissed = new EventEmitter<MemberSummary>();

  private readonly interests = inject(InterestsService);
  private readonly connections = inject(ConnectionsService);
  private readonly toast = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  readonly engagement = inject(EngagementPolicyService);

  /** Label key of the interest button: "Ask my agent" in agent-led mode. */
  get interestLabelKey(): string {
    if (this.interestSent) return this.engagement.agentLed() ? 'customerApp.agent.sentShort' : 'customerApp.members.interest.sentShort';
    return this.engagement.agentLed() ? 'customerApp.agent.ask' : 'customerApp.members.interest.send';
  }

  /** True once an interest was sent from this card. */
  interestSent = false;
  /** True once the member was saved from this card (toggles back when it is pressed again). */
  saved = false;
  sending = false;
  saving = false;

  /** Sends an interest to this member (once); the server decides whether it was already accepted or can be sent. */
  sendInterest(): void {
    if (this.sending || this.interestSent) return;
    this.sending = true;
    this.interests.send(this.member.profileId).subscribe({
      next: () => {
        this.sending = false;
        this.interestSent = true;
        this.toast.success(this.translate.instant(this.engagement.agentLed() ? 'customerApp.agent.sent' : 'customerApp.members.interest.sent'));
      },
      error: (error: unknown) => {
        this.sending = false;
        this.toast.error(this.translate.instant(engagementErrorKey(error) ?? 'customerApp.interests.errors.action'));
      },
    });
  }

  /** Saves this member to the favourites, or takes them out again. */
  toggleSaved(): void {
    if (this.saving) return;
    this.saving = true;
    const call = this.saved ? this.connections.unfavorite(this.member.profileId) : this.connections.favorite(this.member.profileId);
    call.subscribe({
      next: () => {
        this.saving = false;
        this.saved = !this.saved;
        this.toast.success(this.translate.instant(this.saved ? 'customerApp.members.favorited' : 'customerApp.members.unfavorited'));
      },
      error: () => {
        this.saving = false;
        this.toast.error(this.translate.instant('customerApp.interests.errors.action'));
      },
    });
  }
}
