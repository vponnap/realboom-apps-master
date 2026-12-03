import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { UnwrappedError } from '../shared/models/api-envelopes.models';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { UserNamesService } from '../shared/services/user-names.service';
import { UserSummary } from '../shared/models/user-summary.models';
import { userLabel } from '../shared/utils/user-label.util';
import { statusTone } from '../shared/ui/ui.constants';
import {
  CR_APPLY_STATUSES,
  CR_COMMENT_MAX,
  CR_DECISION_TONES,
  CR_DIFF_LABEL_KEYS,
  CR_DIFF_TONES,
  CR_STATUS_LABEL_KEYS,
  CR_STATUS_TONES,
  CR_TIMELINE_TYPE_LABEL_KEYS,
  CR_VALUE_PREVIEW_MAX,
} from './change-requests.constants';
import {
  ChangeRequestDetailView,
  ChangeRequestTimeline,
  ChangeRequestView,
  ConfigSubject,
  DiffEntry,
  JsonLine,
} from './change-requests.models';
import { deepDiff } from './change-requests.deep-diff';
import { ChangeRequestsService } from './change-requests.service';
import { diffValueText, hasText, jsonLines, lineHighlight, parseConfigSubject } from './change-requests.util';

/** Detail of one change request: before/after, field diff, decision card (four-eyes), apply state, timeline. */
@Component({
  selector: 'app-change-request-detail',
  standalone: false,
  templateUrl: './change-request-detail.html',
  styleUrl: './change-request-detail.scss',
})
export class ChangeRequestDetail implements OnInit, OnDestroy {
  private readonly service = inject(ChangeRequestsService);
  private readonly route = inject(ActivatedRoute);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly userNames = inject(UserNamesService);
  private readonly destroy$ = new Subject<void>();

  /** Names of the people behind the user ids on screen; unresolved ids fall back to a short id. */
  private names = new Map<string, UserSummary>();

  private resolveNames(ids: Array<string | null | undefined>): void {
    this.userNames.resolve(ids).pipe(takeUntil(this.destroy$)).subscribe((found) => {
      this.names = new Map([...this.names, ...found]);
    });
  }

  /** "Display name (user name)" for a user id, else the short id. */
  who(id: string | null | undefined): string {
    return userLabel(id, this.names.get(id ?? ''));
  }

  readonly commentMax = CR_COMMENT_MAX;
  readonly diffKeys = CR_DIFF_LABEL_KEYS;
  readonly diffTones = CR_DIFF_TONES;
  readonly previewMax = CR_VALUE_PREVIEW_MAX;
  readonly comment = new FormControl<string>('', { nonNullable: true, validators: [Validators.maxLength(CR_COMMENT_MAX)] });

  id = '';
  loading = true;
  notFound = false;
  errorMessage = '';
  busy = false;
  decisionError = '';
  detail: ChangeRequestDetailView | null = null;
  timeline: ChangeRequestTimeline | null = null;
  timelineError = '';
  beforeLines: JsonLine[] = [];
  afterLines: JsonLine[] = [];
  configSubject: ConfigSubject | null = null;
  showOnlyChanged = true;
  expanded = new Set<string>();

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.id = params.get('id') ?? '';
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get request(): ChangeRequestView | null {
    return this.detail?.request ?? null;
  }

  get canDecide(): boolean {
    return !!this.request && this.service.mayDecide(this.request);
  }

  get makerBlocked(): boolean {
    return !!this.request && this.request.status === 'PENDING' && this.service.canReview() && !this.canDecide;
  }

  get canWithdraw(): boolean {
    return !!this.request && this.service.mayWithdraw(this.request);
  }

  get showApply(): boolean {
    return !!this.request && CR_APPLY_STATUSES.includes(this.request.status);
  }

  /** The backend's top-level difference: drives the highlighting of the before/after JSON panels. */
  get rawEntries(): DiffEntry[] {
    return this.detail?.diff?.entries ?? [];
  }

  private expandedFor: DiffEntry[] | null = null;
  private expandedEntries: DiffEntry[] = [];

  /** The exact leaves that changed (nested JSON opened up), for the Field changes table. Cached per loaded detail. */
  get entries(): DiffEntry[] {
    const raw = this.rawEntries;
    if (raw !== this.expandedFor) {
      this.expandedFor = raw;
      this.expandedEntries = deepDiff(raw);
    }
    return this.expandedEntries;
  }

  get rejectDisabled(): boolean {
    return this.busy || !hasText(this.comment.value) || this.comment.invalid;
  }

  load(): void {
    if (!this.id) return;
    this.loading = true;
    this.notFound = false;
    this.errorMessage = '';
    this.service
      .get(this.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (detail) => {
          this.detail = detail;
          this.beforeLines = jsonLines(detail.before);
          this.afterLines = jsonLines(detail.after);
          this.configSubject = parseConfigSubject(detail.request.subjectType, detail.request.subjectId);
          this.loading = false;
          this.resolveNames([detail.request.maker, detail.request.checker]);
          this.loadTimeline();
        },
        error: (err: unknown) => {
          this.loading = false;
          this.detail = null;
          if (this.errors.toError(err).status === 404) this.notFound = true;
          else this.errorMessage = this.errors.messageFor(err, 'adminChangeRequests.detail.loadError');
        },
      });
  }

  private loadTimeline(): void {
    this.timelineError = '';
    this.service
      .timeline(this.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (timeline) => {
          this.timeline = timeline;
          this.resolveNames((timeline?.entries ?? []).map((e) => e.actor));
        },
        error: (err: unknown) => {
          this.timeline = null;
          this.timelineError = this.errors.messageFor(err, 'adminChangeRequests.detail.timeline.loadError');
        },
      });
  }

  approve(): void {
    if (this.busy || this.comment.invalid) return;
    this.busy = true;
    this.decisionError = '';
    this.service
      .approve(this.id, this.comment.value)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => this.decided('adminChangeRequests.toast.approved'),
        error: (err: unknown) => this.decisionFailed(err),
      });
  }

  reject(): void {
    if (this.rejectDisabled) return;
    this.busy = true;
    this.decisionError = '';
    this.service
      .reject(this.id, this.comment.value)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => this.decided('adminChangeRequests.toast.rejected'),
        error: (err: unknown) => this.decisionFailed(err),
      });
  }

  /** Withdraw asks for an inline confirmation (no modal); focus returns to the trigger on cancel. */
  confirmingWithdraw = false;
  private withdrawOrigin: HTMLElement | null = null;

  withdraw(): void {
    this.withdrawOrigin = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.confirmingWithdraw = true;
    setTimeout(() => document.getElementById('crd-withdraw-bar')?.focus());
  }

  cancelWithdraw(): void {
    this.confirmingWithdraw = false;
    this.withdrawOrigin?.focus();
    this.withdrawOrigin = null;
  }

  confirmWithdraw(): void {
    this.confirmingWithdraw = false;
    this.busy = true;
    this.service
      .withdraw(this.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => this.decided('adminChangeRequests.toast.withdrawn'),
        error: (err: unknown) => this.decisionFailed(err),
      });
  }

  private decided(toastKey: string): void {
    this.busy = false;
    this.comment.reset('');
    this.notifier.success(this.translate.instant(toastKey));
    this.load();
  }

  /** 403 -> four-eyes / not-a-reviewer note; 409 -> no longer pending (reload); anything else as sent. */
  private decisionFailed(err: unknown): void {
    this.busy = false;
    const status = this.errors.toError(err).status;
    if (status === 403) {
      this.decisionError = this.translate.instant('adminChangeRequests.detail.decision.forbidden');
    } else if (status === 409) {
      this.notifier.warning(this.translate.instant('adminChangeRequests.toast.noLongerPending'));
      this.load();
    } else {
      this.decisionError = this.errors.messageFor(err as UnwrappedError);
    }
  }

  lineClass(line: JsonLine, side: 'before' | 'after'): string {
    const h = lineHighlight(line.path, this.rawEntries, side);
    return h ? `cr-line cr-line--${h}` : 'cr-line';
  }

  valueText(value: unknown): string {
    return diffValueText(value);
  }

  isLong(value: unknown): boolean {
    return diffValueText(value).length > CR_VALUE_PREVIEW_MAX;
  }

  toggle(path: string): void {
    if (this.expanded.has(path)) this.expanded.delete(path);
    else this.expanded.add(path);
  }

  statusTone(status: string) {
    return statusTone(CR_STATUS_TONES, status);
  }

  statusLabel(status: string): string {
    const key = CR_STATUS_LABEL_KEYS[status];
    return key ? this.translate.instant(key) : status;
  }

  timelineLabel(type: string): string {
    const key = CR_TIMELINE_TYPE_LABEL_KEYS[type];
    return key ? this.translate.instant(key) : type;
  }

  decisionTone(decision: string) {
    return statusTone(CR_DECISION_TONES, decision);
  }

  trackIndex(index: number): number {
    return index;
  }
}
