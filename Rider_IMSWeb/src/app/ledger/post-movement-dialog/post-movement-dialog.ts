import { ChangeDetectorRef, Component } from '@angular/core';
import { MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import {
  BucketStatus, BUCKET_STATUSES, OwnershipType, OWNERSHIP_TYPES, SystemBucket, SYSTEM_BUCKETS,
} from '../../shared/models/enums';
import { MovementEndpointRequest, PostMovementsOutput, PostMovementsRequest } from '../../shared/models/models';

type EndpointKind = 'SYSTEM' | 'LOCATION';

export interface EndpointForm {
  type: EndpointKind;
  system: SystemBucket | '';
  legalEntityId: string;
  siteId: string;
  locationId: string;
  itemId: string;
  lot: string;
  serial: string;
  ownership: OwnershipType | '';
  status: BucketStatus | '';
}

export interface MovementLineForm {
  source: EndpointForm;
  dest: EndpointForm;
  quantity: number | null;
  unitCost: number | null;
  currency: string;
}

@Component({
  selector: 'app-post-movement-dialog',
  templateUrl: './post-movement-dialog.html',
  styleUrls: ['./post-movement-dialog.scss'],
  standalone: false,
})
export class PostMovementDialog {
  effectiveDate = this.today();
  reasonCode = '';
  documentRef = '';
  lines: MovementLineForm[] = [this.createEmptyLine()];
  loading = false;

  readonly systemBuckets = SYSTEM_BUCKETS;
  readonly ownershipTypes = OWNERSHIP_TYPES;
  readonly bucketStatuses = BUCKET_STATUSES;

  constructor(
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    public dialogRef: MatDialogRef<PostMovementDialog>,
  ) {}

  addLine(): void {
    this.lines = [...this.lines, this.createEmptyLine()];
  }

  removeLine(index: number): void {
    if (this.lines.length <= 1) return;
    this.lines = this.lines.filter((_, i) => i !== index);
  }

  cancel(): void {
    this.dialogRef.close(null);
  }

  submit(): void {
    if (this.loading) return;
    const validationError = this.validate();
    if (validationError) {
      this.notify.error(validationError);
      return;
    }

    this.loading = true;
    const body: PostMovementsRequest = {
      effectiveDate: this.effectiveDate,
      reasonCode: this.reasonCode.trim(),
      documentRef: this.documentRef.trim() || null,
      lines: this.lines.map((line) => ({
        source: this.toEndpointRequest(line.source),
        dest: this.toEndpointRequest(line.dest),
        quantity: Number(line.quantity),
        unitCost: line.unitCost !== null && line.unitCost !== undefined && String(line.unitCost) !== '' ? Number(line.unitCost) : null,
        currency: line.currency.trim() || null,
      })),
    };

    this.api.post<PostMovementsOutput>('/v1/movements', body, {
      headers: { 'Idempotency-Key': this.api.newIdempotencyKey() },
    }).subscribe({
      next: (result) => {
        this.loading = false;
        this.dialogRef.close(result);
      },
      error: (err) => {
        this.notify.error(this.getErrorMessage(err, 'Failed to post movement'));
        this.loading = false;
        this.cdr.detectChanges();
      },
    });
  }

  private toEndpointRequest(e: EndpointForm): MovementEndpointRequest {
    if (e.type === 'SYSTEM') {
      return { system: (e.system || null) as SystemBucket | null };
    }
    return {
      system: null,
      legalEntityId: e.legalEntityId.trim() || null,
      siteId: e.siteId.trim() || null,
      locationId: e.locationId.trim() || null,
      itemId: e.itemId.trim() || null,
      lot: e.lot.trim() || null,
      serial: e.serial.trim() || null,
      ownership: (e.ownership || null) as OwnershipType | null,
      status: (e.status || null) as BucketStatus | null,
    };
  }

  private validate(): string | null {
    if (!this.effectiveDate) return 'Effective date is required';
    if (!this.reasonCode.trim()) return 'Reason code is required';
    if (this.lines.length === 0) return 'At least one movement line is required';

    for (let i = 0; i < this.lines.length; i++) {
      const line = this.lines[i];
      const n = i + 1;
      if (!(line.quantity !== null && line.quantity !== undefined && Number(line.quantity) > 0)) {
        return `Line ${n}: quantity must be greater than 0`;
      }
      const sourceError = this.validateEndpoint(line.source, `Line ${n} source`);
      if (sourceError) return sourceError;
      const destError = this.validateEndpoint(line.dest, `Line ${n} dest`);
      if (destError) return destError;
    }
    return null;
  }

  private validateEndpoint(e: EndpointForm, label: string): string | null {
    if (e.type === 'SYSTEM') {
      if (!e.system) return `${label}: select a system bucket`;
      return null;
    }
    if (!e.itemId.trim()) return `${label}: item id is required for a location bucket`;
    return null;
  }

  private createEmptyEndpoint(): EndpointForm {
    return {
      type: 'LOCATION',
      system: '',
      legalEntityId: '',
      siteId: '',
      locationId: '',
      itemId: '',
      lot: '',
      serial: '',
      ownership: '',
      status: '',
    };
  }

  private createEmptyLine(): MovementLineForm {
    return {
      source: this.createEmptyEndpoint(),
      dest: this.createEmptyEndpoint(),
      quantity: null,
      unitCost: null,
      currency: '',
    };
  }

  private today(): string {
    return new Date().toISOString().slice(0, 10);
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
