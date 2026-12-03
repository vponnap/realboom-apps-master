import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { DriverReviewDecisionService } from '../driver-review-decision.service';
import { allowedDecisions, displayAnswer, formatBytes, humaniseField } from '../driver-review.helpers';
import {
  DRIVER_DECISIONS_NEEDING_NOTE, DRIVER_DOCUMENT_URL_LIFETIME_MS, DRIVER_REVIEW_ANSWER_PREVIEW,
} from '../drivers.constants';
import {
  DocumentInfo, Driver, DriverDetail, DriverReviewDecision, DriverReviewDialogResult, ReviewDocument, ReviewSubmission,
} from '../drivers.models';
import { DriversViewService } from '../drivers-view.service';

/** What the dialog is opened with: the row of the KYC Pending list (a driver account, an applicant, or both). */
export interface DriverReviewDialogData {
  driver: Driver;
}

type LoadState = 'loading' | 'ready' | 'error';

/**
 * Reviews one KYC-pending driver without leaving the list, like a workflow task: what the applicant entered and uploaded (or
 * the driver account's profile and documents), then a decision with a note. An open onboarding review is approved, rejected
 * or returned to the applicant through the onboarding service, which completes the workflow task; a driver account with no
 * open review is approved or rejected directly. Closes with 'decided' once a decision was saved.
 */
@Component({
  selector: 'app-driver-review-dialog',
  standalone: false,
  templateUrl: './driver-review-dialog.html',
  styleUrl: './driver-review-dialog.scss',
})
export class DriverReviewDialog implements OnInit {
  readonly data = inject<DriverReviewDialogData>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DriverReviewDialog, DriverReviewDialogResult>>(MatDialogRef);
  private readonly decisions = inject(DriverReviewDecisionService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly errors = inject(ApiErrorService);
  private readonly notify = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly view = inject(DriversViewService);

  readonly driver = this.data.driver;
  /** The submission an open review decides; empty for a driver account with no open review. */
  readonly submissionId = this.driver.review?.submissionId ?? '';
  readonly hasReview = !!this.submissionId;
  readonly driverId = this.driver.id ?? this.driver.driver_id ?? '';
  /** An applicant with no account yet has no driver page. */
  readonly canOpenPage = !this.driver.reviewOnly && !!this.driverId;
  readonly allowed: DriverReviewDecision[] = allowedDecisions(this.hasReview, (p) => this.access.can(p));
  readonly sizeOf = formatBytes;

  state: LoadState = 'loading';
  submission: ReviewSubmission | null = null;
  answers: Array<{ field: string; value: string }> = [];
  detail: DriverDetail | null = null;
  showAllAnswers = false;
  /** The answers on screen: the first few, or all of them once expanded (kept as a field so change detection sees one array). */
  visibleAnswers: Array<{ field: string; value: string }> = [];
  openingDocument: string | null = null;
  documentFailed = false;

  decision: DriverReviewDecision | '' = '';
  note = '';
  saving = false;
  /** The service's reason for the last refused decision, shown in the dialog. */
  saveError = '';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    if (this.hasReview) {
      this.decisions.submission(this.submissionId).subscribe({
        next: (submission) => {
          this.submission = submission;
          this.answers = Object.entries(submission.answers ?? {}).map(([key, value]) => ({ field: humaniseField(key), value: displayAnswer(value) }));
          this.refreshVisibleAnswers();
          this.ready();
        },
        error: () => this.failed(),
      });
    } else if (this.driverId) {
      this.decisions.driver(this.driverId).subscribe({
        next: (detail) => { this.detail = detail; this.ready(); },
        error: () => this.failed(),
      });
    } else {
      this.failed();
    }
  }

  toggleAllAnswers(): void {
    this.showAllAnswers = !this.showAllAnswers;
    this.refreshVisibleAnswers();
    this.cdr.markForCheck();
  }

  private refreshVisibleAnswers(): void {
    this.visibleAnswers = this.showAllAnswers ? this.answers : this.answers.slice(0, DRIVER_REVIEW_ANSWER_PREVIEW);
  }

  get hiddenAnswerCount(): number {
    return Math.max(0, this.answers.length - DRIVER_REVIEW_ANSWER_PREVIEW);
  }

  get reviewDocuments(): ReviewDocument[] {
    return this.submission?.documents ?? [];
  }

  get accountDocuments(): [string, DocumentInfo][] {
    return Object.entries(this.detail?.documents ?? {});
  }

  get accountDriver(): Driver {
    return this.detail?.driver ?? this.driver;
  }

  documentLink(doc: DocumentInfo): string {
    return doc?.url || doc?.preview_url || doc?.storage_url || '';
  }

  get noteRequired(): boolean {
    return !!this.decision && DRIVER_DECISIONS_NEEDING_NOTE.has(this.decision);
  }

  get canSubmit(): boolean {
    return !!this.decision && !this.saving && (!this.noteRequired || !!this.note.trim());
  }

  /**
   * Shows a stored document in a new tab. The tab is opened straight from the click (so the browser does not block it) and
   * pointed at the file once it has been fetched.
   */
  openDocument(doc: ReviewDocument): void {
    if (!this.submissionId || this.openingDocument) return;
    const tab = window.open('', '_blank');
    this.openingDocument = doc.fieldKey;
    this.documentFailed = false;
    this.decisions.document(this.submissionId, doc.fieldKey).subscribe({
      next: (blob) => {
        this.openingDocument = null;
        const url = URL.createObjectURL(blob);
        if (tab) tab.location.href = url; else window.open(url, '_blank');
        setTimeout(() => URL.revokeObjectURL(url), DRIVER_DOCUMENT_URL_LIFETIME_MS);
        this.cdr.markForCheck();
      },
      error: () => {
        this.openingDocument = null;
        this.documentFailed = true;
        tab?.close();
        this.cdr.markForCheck();
      },
    });
  }

  choose(decision: DriverReviewDecision): void {
    this.decision = decision;
    this.saveError = '';
  }

  submit(): void {
    const decision = this.decision;
    if (!decision || !this.canSubmit || !this.allowed.includes(decision)) return;
    const call: Observable<unknown> = this.hasReview
      ? this.decisions.decideReview(this.submissionId, decision, this.note)
      : this.decisions.decideDriver(this.driverId, decision === 'RETURNED' ? 'REJECTED' : decision, this.note);
    this.saving = true;
    this.saveError = '';
    call.pipe(finalize(() => { this.saving = false; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.notify.success(this.translate.instant(`adminDrivers.reviewDialog.toast.${decision}`));
        this.ref.close('decided');
      },
      // The service says why (for example the review was already decided by someone else); the note stays.
      error: (err: unknown) => { this.saveError = this.errors.messageFor(err, 'adminDrivers.reviewDialog.toast.failed'); },
    });
  }

  openPage(): void {
    if (this.canOpenPage && !this.saving) this.ref.close('openPage');
  }

  close(): void {
    if (!this.saving) this.ref.close();
  }

  private ready(): void {
    this.state = 'ready';
    this.cdr.markForCheck();
  }

  private failed(): void {
    this.state = 'error';
    this.cdr.markForCheck();
  }
}
