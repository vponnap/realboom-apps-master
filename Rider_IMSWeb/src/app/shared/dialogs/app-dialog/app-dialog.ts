import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

export interface AppDialogField {
  key: string;
  label: string;
  value?: string;
  type?: 'text' | 'number' | 'textarea';
  required?: boolean;
  placeholder?: string;
  helperText?: string;
  errorText?: string;
  min?: number;
  max?: number;
}

export interface AppDialogData {
  title: string;
  message?: string;
  icon?: string;
  variant?: 'primary' | 'danger' | 'warning';
  confirmText?: string;
  cancelText?: string;
  fields?: AppDialogField[];
  loading?: boolean;
  loadingText?: string;
}

@Component({
  selector: 'app-dialog',
  standalone: false,
  templateUrl: './app-dialog.html',
  styleUrls: ['./app-dialog.scss'],
})
export class AppDialog {
  values: Record<string, string> = {};

  constructor(
    private dialogRef: MatDialogRef<AppDialog>,
    @Inject(MAT_DIALOG_DATA) public data: AppDialogData,
  ) {
    (data.fields || []).forEach((field) => {
      this.values[field.key] = field.value ?? '';
    });
  }

  get hasFields(): boolean {
    return Boolean(this.data.fields?.length);
  }

  get canSubmit(): boolean {
    if (this.data.loading) return false;
    return (this.data.fields || []).every((field) => !this.getFieldError(field));
  }

  getFieldError(field: AppDialogField): string {
    const value = String(this.values[field.key] ?? '').trim();
    if (field.required && !value) {
      return field.errorText || `${field.label} is required`;
    }
    if (value && field.type === 'number') {
      const numericValue = Number(value);
      if (!Number.isFinite(numericValue)) return `${field.label} must be a valid number`;
      if (field.min !== undefined && numericValue < field.min) return `${field.label} must be at least ${field.min}`;
      if (field.max !== undefined && numericValue > field.max) return `${field.label} must be ${field.max} or less`;
    }
    return '';
  }

  cancel(): void {
    this.dialogRef.close(null);
  }

  submit(): void {
    if (!this.canSubmit) return;
    this.dialogRef.close(this.hasFields ? this.values : true);
  }
}
