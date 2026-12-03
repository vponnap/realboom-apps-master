import { Component, EventEmitter, forwardRef, inject, Input, Output } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { ReportsMetadata } from '../model';
import { PostService } from '../service/post.service';
import { APIPath } from '../api-enum';
import { ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, Validator } from '@angular/forms';
import { finalize } from 'rxjs';

@Component({
  selector: 'app-doc-upload',
  standalone: false,
  templateUrl: './doc-upload.component.html',
  styleUrl: './doc-upload.component.scss',
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => DocUploadComponent),
      multi: true,
    },
    {
      provide: NG_VALIDATORS,
      useExisting: forwardRef(() => DocUploadComponent),
      multi: true,
    },
  ],
})
export class DocUploadComponent implements ControlValueAccessor, Validator {
  /** Text of the upload box; empty shows the translated default ("Attach file"). */
  @Input() label: string = '';
  @Input() accept: any;
  @Input() hints = 'PDF, JPEG, PNG';
  @Input() disabled = false;
  @Input() isRequired = false;
  @Input() removable = true;
  /** Opt-in compact drop zone (about 112px: icon, label and one hint line). Off by default, so other screens are unchanged. */
  @Input() compact = false;
  @Input() docupload: any[] = [];
  @Input() maxSizeMB?: number;
  @Input() loading = false;
  @Output() uploaded = new EventEmitter<any>();
  @Output() removed = new EventEmitter<void>();
  @Output() rejected = new EventEmitter<string>();
  @Input() productName!: string;
  @Input()
  set data(value: ReportsMetadata) {
    if (value) {
      this.value = value;
      this.empty = false;
    } else {
      this.value = undefined as any;
      this.empty = true;
    }
  }
  value!: ReportsMetadata;
  readonly uploadPrivilege = REPORTS_PRIVILEGES.fileUploadCreate;
  private readonly translate = inject(TranslateService);
  onChange = (value: any) => { };
  onTouched = () => { };

  writeValue(value: any): void {
    this.value = value;
  }

  registerOnChange(fn: any): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: any): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled = isDisabled;
  }

  validate() {
    if (this.isRequired && !this.value) {
      return { required: true };
    }
    return null;
  }
  constructor(private postService: PostService) {
  }
  empty: boolean = true;

  /** The accepted types as shown in the drop area hint, e.g. '.pem' or '.png, image/jpeg'. */
  get acceptText(): string {
    const { extensions, mimeTypes } = this.normalizeAccept(this.accept);
    return [...extensions, ...mimeTypes].join(', ');
  }

  uploadFile(event: Event): void {
    if (this.disabled) return;
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    if (!this.sendFile(file)) this.resetInput(input);
  }

  /** A file dropped on (or chosen through) the shared drop area. */
  onFilesPicked(files: File[]): void {
    if (this.disabled || !files[0]) return;
    this.sendFile(files[0]);
  }

  /** Checks the file and posts it; false when it was rejected. */
  private sendFile(file: File): boolean {
    if (!this.isAcceptedFile(file)) {
      this.emitReject(this.translate.instant('reports.common.docUpload.invalidType', { accept: String(this.accept) }));
      return false;
    }
    if (this.maxSizeMB && file.size > this.maxSizeMB * 1024 * 1024) {
      this.emitReject(this.translate.instant('reports.common.docUpload.tooLarge', { max: this.maxSizeMB }));
      return false;
    }
    this.loading = true;
    const documentData = new FormData();
    documentData.append('productName', this.productName);
    documentData.append('fileName', file.name);
    documentData.append('file', file);
    this.postService
      .uploadFile(APIPath.FILE_UPLOAD, documentData)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (res) => this.handleSuccess(res),
        error: () => this.emitReject(this.translate.instant('reports.common.docUpload.uploadFailed'))
      });
    return true;
  }
  private handleSuccess(response: any) {
    if (!response?.responseObject) return;
    this.empty = false;
    this.value = response.responseObject;
    this.uploaded.emit(this.value);
  }

  private emitReject(message: string) {
    this.rejected.emit(message);
  }

  private resetInput(input: HTMLInputElement) {
    input.value = '';
  }


  /**
   * Called when the chip/pill is clicked
   * Attempts to download from url/blob/file.
   * If nothing usable is present, it emits fileDownloaded for the parent to handle.
   */
  downloadFile(): void {
    if (this.disabled || !this.value) { return; }
  }

  /**
   * Remove file and reset state
   */
  removeFile(): void {
    if (this.disabled || !this.removable) { return; }
    this.value = new ReportsMetadata();
    this.empty = true;
    this.removed.emit();
  }
  private isAcceptedFile(file: File): boolean {
    if (!this.accept) return true;

    const fileName = file.name.toLowerCase();
    const mimeType = file.type.toLowerCase();

    const { extensions, mimeTypes } = this.normalizeAccept(this.accept);

    // 1. Check extensions
    if (extensions.length) {
      if (extensions.some((ext: any) => fileName.endsWith(ext))) {
        return true;
      }
    }

    // 2. Check mime types
    if (mimeTypes.length) {
      if (mimeTypes.some((type: any) =>
        type.endsWith('/*')
          ? mimeType.startsWith(type.replace('/*', ''))
          : mimeType === type
      )) {
        return true;
      }
    }
    return false;
  }
  private normalizeAccept(accept: any): {
    extensions: string[];
    mimeTypes: string[];
  } {
    const extensions: string[] = [];
    const mimeTypes: string[] = [];
    if (typeof accept === 'string') {
      accept.split(',')
        .map(v => v.trim().toLowerCase())
        .forEach(v => {
          if (v.startsWith('.')) extensions.push(v);
          else mimeTypes.push(v);
        });
    }
    else if (Array.isArray(accept)) {
      accept.forEach(v => {
        if (typeof v === 'string') {
          if (v.startsWith('.')) extensions.push(v.toLowerCase());
          else mimeTypes.push(v.toLowerCase());
        }
      });
    }
    else if (typeof accept === 'object') {
      if (Array.isArray(accept.extensions)) {
        extensions.push(...accept.extensions.map((e: string) => e.toLowerCase()));
      }
      if (Array.isArray(accept.mimeTypes)) {
        mimeTypes.push(...accept.mimeTypes.map((m: string) => m.toLowerCase()));
      }
    }
    return { extensions, mimeTypes };
  }


}
