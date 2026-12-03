import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouChartSpec } from 'rou-shared-lib';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../core/services/auth.service';
import { MemberSummary } from '../members/members.models';
import { SuccessStory } from '../stories/stories.models';
import { HIGHLIGHTS, QUICK_ACTIONS, REVIEW_STATUS_TONES, reviewStatusKey } from './home.constants';
import { ADD_PHOTO_PATH, ADD_PHOTO_QUERY, PENDING_ACTIVATION_STATUS } from '../../core/constants/self-registration.constants';
import { NextStep, activitySpec, buildKpis, checklistSpec, nextSteps, ringDash } from './home.helpers';
import { HomeStats, Kpi, MyProfile } from './home.models';
import { HomeService } from './home.service';

/**
 * The member's landing page, laid out like a dashboard: a greeting banner with the profile's completion ring and
 * review state, a strip of counts (pending interests, profile views, favourites, chats), a checklist of what to do
 * next, shortcuts, a few suggested members, what the application offers, recent success stories and a membership
 * prompt. The counts, suggestions and stories load on their own, so a slow one never blocks the page.
 */
@Component({
  selector: 'app-home',
  templateUrl: './home.html',
  styleUrl: './home.scss',
  standalone: false,
})
export class Home implements OnInit {
  private readonly service = inject(HomeService);
  private readonly auth = inject(AuthService);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);

  profile: MyProfile | null = null;
  loading = true;
  failed = false;
  /** True while the account waits for staff to assign a plan: the member may browse and edit but not spend. */
  pendingActivation = false;
  readonly photoPath = ADD_PHOTO_PATH;
  readonly photoQuery = ADD_PHOTO_QUERY;

  stats: HomeStats | null = null;
  suggested: MemberSummary[] = [];
  stories: SuccessStory[] = [];
  /** True until the counts, suggestions and stories have answered (each falls back to empty on its own). */
  extrasLoading = true;

  /** The two charts, rebuilt when their data arrives (not per change detection) so they redraw only on new data. */
  checklistChart: RouChartSpec | null = null;
  activityChart: RouChartSpec | null = null;

  readonly quickActions = QUICK_ACTIONS;
  readonly highlights = HIGHLIGHTS;

  /** The checklist for the loaded profile, and how many of its steps are done. */
  get steps(): NextStep[] {
    return this.profile ? nextSteps(this.profile) : [];
  }

  get stepsDone(): number {
    return this.steps.filter((s) => s.done).length;
  }

  get kpis(): Kpi[] {
    return buildKpis(this.stats);
  }

  ring(percent: number): string {
    return ringDash(percent);
  }

  get displayName(): string {
    return this.profile?.fullName || this.auth.currentUser?.name || this.translate.instant('customerApp.home.defaultName');
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .myProfile()
      .pipe(
        finalize(() => {
          this.loading = false;
          this.cdr.markForCheck();
        }),
      )
      .subscribe({
        next: (profile) => {
          this.profile = profile;
          this.rebuildCharts();
        },
        error: () => (this.failed = true),
      });
    this.loadExtras();
    this.service.accountStatus().subscribe((status) => {
      this.pendingActivation = status === PENDING_ACTIVATION_STATUS;
      this.cdr.markForCheck();
    });
  }

  private loadExtras(): void {
    this.extrasLoading = true;
    forkJoin({ stats: this.service.stats(), suggested: this.service.suggestions(), stories: this.service.latestStories() })
      .pipe(
        finalize(() => {
          this.extrasLoading = false;
          this.cdr.markForCheck();
        }),
      )
      .subscribe(({ stats, suggested, stories }) => {
        this.stats = stats;
        this.rebuildCharts();
        this.suggested = suggested;
        this.stories = stories;
      });
  }

  private rebuildCharts(): void {
    const t = (key: string): string => this.translate.instant(key);
    this.checklistChart = checklistSpec(this.steps, t);
    this.activityChart = this.stats ? activitySpec(this.kpis, t) : null;
  }

  statusKey(profile: MyProfile): string | undefined {
    return reviewStatusKey(profile.reviewStatus);
  }

  statusTone(profile: MyProfile): string {
    return REVIEW_STATUS_TONES[profile.reviewStatus] ?? 'warning';
  }

  trackKpi(_: number, kpi: Kpi): string {
    return kpi.key;
  }

  trackMember(_: number, member: MemberSummary): string {
    return member.profileId;
  }
}
