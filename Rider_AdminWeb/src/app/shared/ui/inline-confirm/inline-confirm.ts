import { AfterViewInit, Component, ElementRef, EventEmitter, Input, Output, ViewChild } from '@angular/core';

/**
 * Inline confirmation bar (replaces confirm / confirm-with-reason modals): render it next to the action with
 * `*ngIf`, pass already-translated texts, and handle `confirmed` (emits the trimmed reason, '' without a reason
 * field) and `cancelled`. It is announced to assistive tech (aria-live) and moves focus to its first control.
 */
@Component({
  selector: 'app-inline-confirm',
  standalone: false,
  templateUrl: './inline-confirm.html',
  styleUrl: './inline-confirm.scss',
})
export class InlineConfirm implements AfterViewInit {
  @Input() title = '';
  @Input() message = '';
  @Input() variant: 'warning' | 'danger' = 'warning';
  @Input() confirmLabel = '';
  /** Defaults to adminShared.buttons.cancel. */
  @Input() cancelLabel = '';
  @Input() busy = false;
  /** Shows the reason textarea. */
  @Input() withReason = false;
  @Input() reasonRequired = true;
  @Input() reasonLabel = '';
  @Input() maxLength = 500;
  /** Extra disable condition from the parent (e.g. nothing selected). */
  @Input() confirmDisabled = false;
  @Output() confirmed = new EventEmitter<string>();
  @Output() cancelled = new EventEmitter<void>();

  @ViewChild('firstControl') private firstControl?: ElementRef<HTMLElement>;

  reason = '';
  touched = false;

  private static seq = 0;
  readonly uid = `ic-${++InlineConfirm.seq}`;

  get reasonInvalid(): boolean {
    return this.withReason && this.reasonRequired && !this.reason.trim();
  }

  ngAfterViewInit(): void {
    setTimeout(() => this.firstControl?.nativeElement.focus());
  }

  submit(): void {
    if (this.busy || this.confirmDisabled) return;
    if (this.reasonInvalid) {
      this.touched = true;
      return;
    }
    this.confirmed.emit(this.withReason ? this.reason.trim().slice(0, this.maxLength) : '');
  }

  cancel(): void {
    if (!this.busy) this.cancelled.emit();
  }
}
