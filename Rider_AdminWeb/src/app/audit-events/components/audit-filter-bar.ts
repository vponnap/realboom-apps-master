import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import {
  AUDIT_CHANNEL_LABEL_KEYS,
  AUDIT_CHANNEL_OPTIONS,
  AUDIT_METHOD_OPTIONS,
  AUDIT_OUTCOME_LABEL_KEYS,
  AUDIT_OUTCOME_OPTIONS,
} from '../audit-events.constants';
import { auditLabelKey } from '../audit-events.format';
import { AuditFacets, AuditFilter } from '../audit-events.models';

/** Shared filter bar of the Audit & Communication Logs screen. Emits a complete {@link AuditFilter}. */
@Component({
  selector: 'app-audit-filter-bar',
  standalone: false,
  templateUrl: './audit-filter-bar.html',
  styleUrl: './audit-filter-bar.scss',
})
export class AuditFilterBar implements OnChanges {
  private readonly fb = inject(FormBuilder);

  /** Filter currently applied; the form is re-synced when it changes from outside (reset). */
  @Input({ required: true }) filter!: AuditFilter;
  @Input() facets: AuditFacets | null = null;
  @Input() disabled = false;
  @Output() apply = new EventEmitter<AuditFilter>();
  @Output() reset = new EventEmitter<void>();

  readonly methods = AUDIT_METHOD_OPTIONS;
  readonly channelLabelKeys = AUDIT_CHANNEL_LABEL_KEYS;
  readonly outcomeLabelKeys = AUDIT_OUTCOME_LABEL_KEYS;

  readonly form = this.fb.nonNullable.group({
    userId: '',
    role: '',
    feature: '',
    screenKey: '',
    outcome: '',
    channel: '',
    method: '',
    path: '',
    correlationId: '',
    from: '',
    to: '',
  });

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['filter'] && this.filter) {
      this.form.reset(this.filter, { emitEvent: false });
    }
  }

  get outcomes(): string[] {
    return this.merge(AUDIT_OUTCOME_OPTIONS, this.facets?.outcomes);
  }

  get channels(): string[] {
    return this.merge(AUDIT_CHANNEL_OPTIONS, this.facets?.channels);
  }

  get roles(): string[] {
    return this.facets?.roles ?? [];
  }

  get features(): string[] {
    return this.facets?.features ?? [];
  }

  get screenKeys(): string[] {
    return this.facets?.screenKeys ?? [];
  }

  /** Whether the from date is after the to date (the apply button is blocked meanwhile). */
  get rangeInvalid(): boolean {
    const { from, to } = this.form.getRawValue();
    return !!from && !!to && new Date(from).getTime() > new Date(to).getTime();
  }

  labelKey(map: Record<string, string>, code: string): string | null {
    return auditLabelKey(map, code);
  }

  submit(): void {
    if (this.rangeInvalid) return;
    this.apply.emit(this.form.getRawValue());
  }

  clear(): void {
    this.reset.emit();
  }

  private merge(defaults: readonly string[], facet: string[] | undefined): string[] {
    return Array.from(new Set([...defaults, ...(facet ?? [])]));
  }
}
