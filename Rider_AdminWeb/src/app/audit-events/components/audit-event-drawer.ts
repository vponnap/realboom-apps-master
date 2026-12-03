import { AfterViewInit, Component, ElementRef, EventEmitter, Input, OnChanges, OnDestroy, OnInit, Output, SimpleChanges, ViewChild, inject } from '@angular/core';
import { EMPTY, Subject, of } from 'rxjs';
import { catchError, map, switchMap, takeUntil, tap } from 'rxjs/operators';
import {
  AUDIT_COPY_FEEDBACK_MS,
  AUDIT_EVENT_TYPE_LABEL_KEYS,
  AUDIT_OUTCOME_BADGE,
  AUDIT_OUTCOME_LABEL_KEYS,
  AUDIT_PAYLOAD_EVENT_TYPES,
  AUDIT_TIMELINE_EVENT_TYPES,
} from '../audit-events.constants';
import { buildAuditDetailCards } from '../audit-events.detail';
import { auditLabelKey, auditPayloadView, auditSortByTime } from '../audit-events.format';
import { AuditBodyView, AuditDetailCard, AuditDetailRow, AuditEvent, AuditPayloadView } from '../audit-events.models';
import { AuditEventsService } from '../audit-events.service';

/**
 * State of the payload / related-events sections.
 * `hidden` = no privilege hint; `notCaptured` = the event type never stores a payload; `missing` = 404, nothing stored;
 * `forbidden` = 403 from the backend.
 */
export type DrawerSectionState = 'idle' | 'loading' | 'ready' | 'hidden' | 'error' | 'notCaptured' | 'missing' | 'forbidden';

/** Row of the related-events list. */
export interface RelatedRow {
  event: AuditEvent;
  current: boolean;
  origin: string;
  destination: string;
}

/**
 * In-page detail section of one audit event: detail cards grouped by event type, the related events of its
 * correlation id (a timeline for communication/payment chains) and -- only for users with the payload privilege --
 * the stored request/response headers and bodies of access events.
 */
@Component({
  selector: 'app-audit-event-drawer',
  standalone: false,
  templateUrl: './audit-event-drawer.html',
  styleUrl: './audit-event-drawer.scss',
})
export class AuditEventDrawer implements OnInit, OnChanges, AfterViewInit, OnDestroy {
  private readonly audit = inject(AuditEventsService);
  private readonly destroy$ = new Subject<void>();
  private readonly payloadRequest$ = new Subject<AuditEvent | null>();
  private readonly relatedRequest$ = new Subject<AuditEvent | null>();
  private readonly timers = new Set<ReturnType<typeof setTimeout>>();

  @ViewChild('heading') private heading?: ElementRef<HTMLElement>;

  @Input() event: AuditEvent | null = null;
  /** UI hint that the user holds AUDIT_EVENT_PAYLOAD_READ; the backend still decides. */
  @Input() canViewPayload = false;
  @Output() closed = new EventEmitter<void>();
  @Output() selectEvent = new EventEmitter<AuditEvent>();
  /** Asks the list to filter by this correlation id. */
  @Output() viewRelated = new EventEmitter<string>();

  readonly eventTypeKeys = AUDIT_EVENT_TYPE_LABEL_KEYS;
  readonly outcomeKeys = AUDIT_OUTCOME_LABEL_KEYS;
  readonly outcomeBadge = AUDIT_OUTCOME_BADGE;

  cards: AuditDetailCard[] = [];
  payload: AuditPayloadView | null = null;
  payloadState: DrawerSectionState = 'idle';
  related: RelatedRow[] = [];
  relatedState: DrawerSectionState = 'idle';
  isTimeline = false;

  ngOnInit(): void {
    this.payloadRequest$
      .pipe(
        tap(() => {
          this.payload = null;
        }),
        switchMap((event) => {
          if (!event || !this.canViewPayload) {
            this.payloadState = 'hidden';
            return EMPTY;
          }
          if (!AUDIT_PAYLOAD_EVENT_TYPES.includes(event.eventType)) {
            // Only gateway access events carry headers/bodies; asking for the others would only produce a 404.
            this.payloadState = 'notCaptured';
            return EMPTY;
          }
          this.payloadState = 'loading';
          return this.audit.getPayload(event.id).pipe(
            tap((p) => {
              this.payload = p ? auditPayloadView(p) : null;
              this.payloadState = p ? 'ready' : 'missing';
            }),
            catchError((err: unknown) => {
              const kind = this.audit.classifyPayloadError(err);
              this.payloadState = kind === 'forbidden' ? 'forbidden' : kind === 'notFound' ? 'missing' : 'error';
              return EMPTY;
            }),
          );
        }),
        takeUntil(this.destroy$),
      )
      .subscribe();

    this.relatedRequest$
      .pipe(
        tap(() => {
          this.related = [];
        }),
        switchMap((event) => {
          if (!event?.correlationId) {
            this.relatedState = 'idle';
            return EMPTY;
          }
          this.relatedState = 'loading';
          return this.audit.getByCorrelation(event.correlationId).pipe(
            map((events) => auditSortByTime(events, 'asc')),
            tap((events) => {
              this.isTimeline = AUDIT_TIMELINE_EVENT_TYPES.includes(event.eventType);
              this.related = events.map((e) => this.toRow(e, event));
              this.relatedState = 'ready';
            }),
            catchError((err: unknown) => {
              this.relatedState = this.audit.classifyError(err) === 'forbidden' ? 'hidden' : 'error';
              return of([]);
            }),
          );
        }),
        takeUntil(this.destroy$),
      )
      .subscribe();

    this.refresh();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['event'] && !changes['event'].firstChange) {
      this.refresh();
      this.focusHeading();
    }
  }

  ngAfterViewInit(): void {
    this.focusHeading();
  }

  ngOnDestroy(): void {
    this.timers.forEach((t) => clearTimeout(t));
    this.timers.clear();
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Re-fetches the related events (error retry). */
  retryRelated(): void {
    this.relatedRequest$.next(this.event);
  }

  retryPayload(): void {
    this.payloadRequest$.next(this.event);
  }

  showRelated(): void {
    if (this.event?.correlationId) this.viewRelated.emit(this.event.correlationId);
  }

  toggleBody(body: AuditBodyView): void {
    body.expanded = !body.expanded;
  }

  /** Copies the body text; the button reads "Copied" for a moment. Clipboard failures are ignored (not secure context). */
  copyBody(body: AuditBodyView): void {
    const clipboard = typeof navigator !== 'undefined' ? navigator.clipboard : undefined;
    if (!clipboard || !body.text) return;
    clipboard.writeText(body.text).then(
      () => {
        body.copied = true;
        const timer = setTimeout(() => {
          body.copied = false;
          this.timers.delete(timer);
        }, AUDIT_COPY_FEEDBACK_MS);
        this.timers.add(timer);
      },
      () => undefined,
    );
  }

  labelKey(map: Record<string, string>, code: string | null | undefined): string | null {
    return auditLabelKey(map, code);
  }

  trackRow(_: number, row: RelatedRow): number {
    return row.event.id;
  }

  trackCard(_: number, card: AuditDetailCard): string {
    return card.id;
  }

  trackDetail(_: number, row: AuditDetailRow): string {
    return row.labelKey ?? row.label;
  }

  private focusHeading(): void {
    setTimeout(() => this.heading?.nativeElement.focus());
  }

  private refresh(): void {
    this.cards = this.event ? buildAuditDetailCards(this.event) : [];
    this.payloadState = 'idle';
    this.relatedState = 'idle';
    this.payloadRequest$.next(this.event);
    this.relatedRequest$.next(this.event);
  }

  private toRow(e: AuditEvent, current: AuditEvent): RelatedRow {
    const d = e.details ?? {};
    const origin = d['originService'] || e.sourceService || '';
    const destination = d['provider'] || d['gateway'] || d['channel'] || e.path || e.screenKey || '';
    return { event: e, current: e.id === current.id, origin, destination };
  }
}
