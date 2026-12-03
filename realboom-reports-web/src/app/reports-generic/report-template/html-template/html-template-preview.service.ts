import { Injectable, OnDestroy, computed, inject, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { saveBlob } from 'rou-shared-lib';
import { Subscription } from 'rxjs';
import { HtmlPreviewRequest, HtmlPreviewResponse, ReportsApiEnvelope } from '../../../shared/html-template.model';
import { PostService } from '../../../shared/service/post.service';
import {
  HTML_PDF_CONTENT_TYPE,
  HTML_PREVIEW_DEBOUNCE_MS,
  HTML_PREVIEW_DEFAULT_FILE_NAME,
  HTML_PREVIEW_OPEN_TARGET,
} from './html-template.constants';
import {
  base64ToBlob,
  collectIssues,
  HtmlTemplateErrorView,
  HtmlTemplateIssues,
  isBlank,
  parseHtmlTemplateError,
  unsuccessfulAnswerError,
} from './html-template.helpers';

/** idle: nothing asked yet; pending: waiting for the typing pause; loading: request in flight; ready / error: last outcome. */
export type HtmlPreviewStatus = 'idle' | 'pending' | 'loading' | 'ready' | 'error';

/**
 * Renders HTML template previews for one screen (provide it in the component). It debounces automatic previews, keeps at
 * most one request in flight (a newer preview aborts the older one), turns the base64 PDF into an object URL for the
 * frame and revokes every URL it replaces and on destroy. The findings of the latest outcome (preview answer, or a 400
 * HTML_TEMPLATE_INVALID from preview or save) are exposed as `issues`.
 */
@Injectable()
export class HtmlTemplatePreviewService implements OnDestroy {
  private readonly post = inject(PostService);
  private readonly sanitizer = inject(DomSanitizer);

  readonly status = signal<HtmlPreviewStatus>('idle');
  readonly result = signal<HtmlPreviewResponse | null>(null);
  readonly error = signal<HtmlTemplateErrorView | null>(null);
  /** Object URL of the current PDF (open / download), or null. */
  readonly objectUrl = signal<string | null>(null);
  /** The same URL, trusted for an iframe `src` (it is a blob of our own server's PDF). */
  readonly frameUrl = computed<SafeResourceUrl | null>(() => {
    const url = this.objectUrl();
    return url ? this.sanitizer.bypassSecurityTrustResourceUrl(url) : null;
  });
  readonly issues = computed<HtmlTemplateIssues>(() => collectIssues(this.result(), this.error()));
  /** True while a preview waits for the pause or runs: offers Cancel. */
  readonly busy = computed(() => this.status() === 'pending' || this.status() === 'loading');

  private blob: Blob | null = null;
  private timer: ReturnType<typeof setTimeout> | null = null;
  private inFlight: Subscription | null = null;
  /** The error came from a save: it is dropped as soon as the author edits again. */
  private errorFromSave = false;

  /** Previews after `delayMs` of quiet; each call restarts the wait. A blank body cancels instead. */
  schedule(request: HtmlPreviewRequest, delayMs: number = HTML_PREVIEW_DEBOUNCE_MS): void {
    this.clearTimer();
    if (isBlank(request.htmlBody)) {
      this.cancel();
      return;
    }
    this.status.set('pending');
    this.timer = setTimeout(() => {
      this.timer = null;
      this.run(request);
    }, delayMs);
  }

  /** Previews now (aborting a pending wait and any request still in flight). A blank body does nothing. */
  run(request: HtmlPreviewRequest): void {
    this.clearTimer();
    if (isBlank(request.htmlBody)) {
      return;
    }
    this.abortInFlight();
    this.status.set('loading');
    this.inFlight = this.post.htmlTemplatePreview(request).subscribe({
      next: (answer) => this.onAnswer(answer),
      error: (err: unknown) => this.onFailure(parseHtmlTemplateError(err), false),
    });
  }

  /** Stops a pending or running preview; the last outcome stays on screen. */
  cancel(): void {
    const wasBusy = this.busy();
    this.clearTimer();
    this.abortInFlight();
    if (wasBusy) {
      this.status.set(this.error() ? 'error' : this.result() ? 'ready' : 'idle');
    }
  }

  /** The author changed something: an error that came from a save no longer describes the template. */
  noteEdit(): void {
    if (this.errorFromSave) {
      this.errorFromSave = false;
      this.error.set(null);
      if (this.status() === 'error') {
        this.status.set(this.result() ? 'ready' : 'idle');
      }
    }
  }

  /** Shows the findings of a refused save (field errors, removed constructs) like a preview error. */
  applySaveError(view: HtmlTemplateErrorView): void {
    this.onFailure(view, true);
  }

  /** Opens the current PDF in a new browser tab. */
  openInNewTab(): void {
    const url = this.objectUrl();
    if (url) {
      window.open(url, HTML_PREVIEW_OPEN_TARGET);
    }
  }

  /** Saves the current PDF under the server's file name. */
  download(): void {
    if (this.blob) {
      saveBlob(this.blob, this.result()?.fileName || HTML_PREVIEW_DEFAULT_FILE_NAME);
    }
  }

  ngOnDestroy(): void {
    this.clearTimer();
    this.abortInFlight();
    this.replaceUrl(null);
  }

  private onAnswer(answer: ReportsApiEnvelope<HtmlPreviewResponse> | null): void {
    this.inFlight = null;
    const preview = answer?.responseObject;
    if (!answer?.success || !preview?.pdfBase64) {
      this.onFailure(unsuccessfulAnswerError(answer?.message), false);
      return;
    }
    this.blob = base64ToBlob(preview.pdfBase64, preview.contentType || HTML_PDF_CONTENT_TYPE);
    this.replaceUrl(URL.createObjectURL(this.blob));
    this.errorFromSave = false;
    this.error.set(null);
    this.result.set(preview);
    this.status.set('ready');
  }

  private onFailure(view: HtmlTemplateErrorView, fromSave: boolean): void {
    this.inFlight = null;
    this.errorFromSave = fromSave;
    this.error.set(view);
    this.status.set('error');
  }

  private replaceUrl(url: string | null): void {
    const previous = this.objectUrl();
    if (previous) {
      URL.revokeObjectURL(previous);
    }
    if (!url) {
      this.blob = null;
    }
    this.objectUrl.set(url);
  }

  private abortInFlight(): void {
    this.inFlight?.unsubscribe();
    this.inFlight = null;
  }

  private clearTimer(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }
}
