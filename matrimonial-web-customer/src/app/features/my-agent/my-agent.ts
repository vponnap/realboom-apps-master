import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';

import {
  COMPLAINT_CATEGORIES, COMPLAINT_MESSAGE_MAX, COMPLAINT_STATUS_TONES, MY_AGENT_ERROR_KEYS, RATING_COMMENT_MAX, RATING_SCORES,
} from './my-agent.constants';
import { MyComplaint } from './my-agent.models';
import { MyAgentService } from './my-agent.service';

/**
 * "My agent": rate the agent who manages the member (the server finds the agent), tell the franchise or HQ about a problem, and follow
 * what became of it. A complaint goes to the member's franchise first and to HQ when the franchise does not act in time.
 */
@Component({
  selector: 'app-my-agent',
  templateUrl: './my-agent.html',
  styleUrl: './my-agent.scss',
  standalone: false,
})
export class MyAgent implements OnInit {
  private readonly service = inject(MyAgentService);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly scores = RATING_SCORES;
  readonly categories = COMPLAINT_CATEGORIES;
  readonly tones = COMPLAINT_STATUS_TONES;
  readonly commentMax = RATING_COMMENT_MAX;
  readonly messageMax = COMPLAINT_MESSAGE_MAX;

  readonly ratingForm = this.fb.nonNullable.group({
    score: [0, [Validators.min(1), Validators.max(5)]],
    comment: ['', [Validators.maxLength(RATING_COMMENT_MAX)]],
  });
  readonly complaintForm = this.fb.nonNullable.group({
    category: ['', Validators.required],
    message: ['', [Validators.required, Validators.maxLength(COMPLAINT_MESSAGE_MAX)]],
  });

  complaints: MyComplaint[] = [];
  loading = true;
  failed = false;
  rating = false;
  complaining = false;

  ngOnInit(): void {
    this.loadComplaints();
  }

  chooseScore(score: number): void {
    this.ratingForm.controls.score.setValue(score);
  }

  submitRating(): void {
    if (this.ratingForm.invalid || this.rating) {
      this.ratingForm.markAllAsTouched();
      return;
    }
    const value = this.ratingForm.getRawValue();
    this.rating = true;
    this.service
      .rate({ score: value.score, comment: value.comment.trim() || null })
      .pipe(finalize(() => { this.rating = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.toast.success(this.translate.instant('customerApp.myAgent.rated'));
          this.ratingForm.reset({ score: 0, comment: '' });
        },
        error: (err: unknown) => this.toast.error(this.errorMessage(err)),
      });
  }

  submitComplaint(): void {
    if (this.complaintForm.invalid || this.complaining) {
      this.complaintForm.markAllAsTouched();
      return;
    }
    const value = this.complaintForm.getRawValue();
    this.complaining = true;
    this.service
      .complain({ category: value.category as MyComplaint['category'], message: value.message.trim() })
      .pipe(finalize(() => { this.complaining = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.toast.success(this.translate.instant('customerApp.myAgent.complained'));
          this.complaintForm.reset({ category: '', message: '' });
          this.loadComplaints();
        },
        error: (err: unknown) => this.toast.error(this.errorMessage(err)),
      });
  }

  loadComplaints(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .complaints()
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (complaints) => (this.complaints = complaints),
        error: () => (this.failed = true),
      });
  }

  trackComplaint(_: number, complaint: MyComplaint): string {
    return complaint.id;
  }

  /** The translated message for an API error code that has one here, or the generic one. */
  private errorMessage(err: unknown): string {
    const code = (err as { error?: { errorCode?: unknown } } | null)?.error?.errorCode;
    const key = typeof code === 'string' ? MY_AGENT_ERROR_KEYS[code] : undefined;
    return this.translate.instant(key ?? 'customerApp.myAgent.errors.failed');
  }
}
