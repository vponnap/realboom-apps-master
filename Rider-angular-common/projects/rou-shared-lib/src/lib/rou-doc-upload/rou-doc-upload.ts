import {
  ChangeDetectorRef, Component, ElementRef, EventEmitter, forwardRef, Inject, Input, OnChanges,
  OnDestroy, Optional, Output, SimpleChanges, ViewChild,
} from '@angular/core';
import { ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, ValidationErrors, Validator } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { Observable, finalize, firstValueFrom } from 'rxjs';
import { ROU_CONFIG, ROU_DMS_ACCEPT, ROU_DMS_MAX_SIZE_MB, ROU_IMAGE_CROPPER, RouSharedLibConfig } from '../rou-common.config';
import { RouCloseDialogData, RouDocument, RouImageCropper } from '../rou-common.models';
import { RouDocumentService } from '../rou-document.service';
import { RouClose } from '../rou-close/rou-close';
import { RouOpenFile } from '../rou-open-file/rou-open-file';
import { formatSize, saveBlob } from '../rou-file.util';
import { ROU_UPLOAD_DEFAULT_TEXTS, ROU_UPLOAD_TEXTS, RouUploadTexts } from '../rou-file-drop/rou-upload.texts';
import { ROU_DMS_MIN_FILE_BYTES, ROU_PREVIEW_IMAGE_TYPES } from '../rou-file-drop/rou-upload.constants';
import { rouFileProblem } from '../rou-file-drop/rou-upload.helpers';

export type RouDocPreview = 'none' | 'circle' | 'square';

/**
 * Single-document upload bound to Rider_DMS (tou-doc-upload). Form control value is the DMS
 * RouDocument (null when empty). Documents are filed under `category` + `ownerId`; with
 * `autoLoad` the latest document already filed under that pair is shown, which is how entity
 * screens (driver/vehicle/vendor documents) read back what was uploaded before.
 */
@Component({
  selector: 'rou-doc-upload',
  standalone: false,
  templateUrl: './rou-doc-upload.html',
  styleUrl: './rou-doc-upload.scss',
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => RouDocUpload), multi: true },
    { provide: NG_VALIDATORS, useExisting: forwardRef(() => RouDocUpload), multi: true },
  ],
})
export class RouDocUpload implements ControlValueAccessor, Validator, OnChanges, OnDestroy {
  /** Title shown in the drop area, e.g. 'Driving licence'. */
  @Input() label = '';
  @Input() hints = 'PDF, JPEG, PNG';
  @Input() accept = ROU_DMS_ACCEPT;
  @Input() maxSizeMB = ROU_DMS_MAX_SIZE_MB;
  /** DMS category, e.g. 'driver-license', 'vehicle-rc', 'profile-photo'. */
  @Input() category = 'general';
  /** Document type code (Document types screen): when set, DMS applies that type's file rules to the upload. */
  @Input() documentType: string | null = null;
  /** Owning entity id. Defaults to the signed-in user; DMS only lets OPS/admin roles file
   *  documents under someone else's id. */
  @Input() ownerId = '';
  @Input() preview: RouDocPreview = 'none';
  @Input() isRequired = false;
  @Input() removable = true;
  @Input() disabled = false;
  /** Show the edit menu on circle/square previews (tou's isEdit). */
  @Input() isEdit = true;
  /** Load the latest document already filed under category+ownerId when no value is set. */
  @Input() autoLoad = false;
  /** Also delete the document in DMS on remove / replace. Use when DMS is the only record
   *  of the document (autoLoad screens); otherwise the owning form decides what to keep. */
  @Input() deleteOnRemove = false;
  /** Ask before replacing an existing document (tou's override confirmation). */
  @Input() confirmReplace = true;
  @Input() enableCrop = false;
  @Input() cropAspectRatio = 1;
  @Input() inputId = 'rouDocUpload';
  /** Single-row drop area, for forms and per-field uploads. */
  @Input() compact = false;

  @Input()
  set value(value: RouDocument | null | undefined) {
    this.setValue(value ?? null, false);
  }
  get value(): RouDocument | null {
    return this._value;
  }

  /** Fired after a successful upload (tou's (apiCall) callback). */
  @Output() uploaded = new EventEmitter<RouDocument>();
  @Output() removed = new EventEmitter<RouDocument | null>();
  @Output() rejected = new EventEmitter<string>();

  @ViewChild('fileInput') fileInput?: ElementRef<HTMLInputElement>;

  loading = false;
  errorMessage = '';
  previewUrl: string | null = null;

  private _value: RouDocument | null = null;
  private previewFor: string | null = null;
  private onChange: (value: RouDocument | null) => void = () => {};
  private onTouched: () => void = () => {};

  constructor(
    private documents: RouDocumentService,
    @Inject(ROU_CONFIG) private config: RouSharedLibConfig,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    @Optional() @Inject(ROU_IMAGE_CROPPER) private cropper: RouImageCropper | null,
    @Optional() @Inject(ROU_UPLOAD_TEXTS) texts: RouUploadTexts | null,
  ) {
    this.texts = texts ?? ROU_UPLOAD_DEFAULT_TEXTS;
  }

  readonly texts: RouUploadTexts;

  get empty(): boolean {
    return !this._value;
  }

  get isImagePreview(): boolean {
    return this.preview !== 'none';
  }

  ngOnChanges(changes: SimpleChanges): void {
    if ((changes['autoLoad'] || changes['category'] || changes['ownerId']) && this.autoLoad && this.empty) {
      this.loadExisting();
    }
  }

  ngOnDestroy(): void {
    this.revokePreview();
  }

  // ── ControlValueAccessor / Validator ─────────────────────────────────────
  writeValue(value: RouDocument | null): void {
    this.setValue(value ?? null, false);
    if (!value && this.autoLoad) this.loadExisting();
  }
  registerOnChange(fn: (value: RouDocument | null) => void): void { this.onChange = fn; }
  registerOnTouched(fn: () => void): void { this.onTouched = fn; }
  setDisabledState(isDisabled: boolean): void { this.disabled = isDisabled; }
  validate(): ValidationErrors | null {
    return this.isRequired && this.empty ? { required: true } : null;
  }

  // ── Actions ──────────────────────────────────────────────────────────────
  pickFile(): void {
    if (!this.disabled && !this.loading) this.fileInput?.nativeElement.click();
  }

  async onFileSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    try {
      if (file) await this.handleFile(file, event);
    } finally {
      input.value = '';
    }
  }

  /** Files dropped on (or chosen through) the drop area of the empty state. */
  async onFilesPicked(files: File[]): Promise<void> {
    if (files[0]) await this.handleFile(files[0], new Event('drop'));
  }

  private async handleFile(picked: File, event: Event): Promise<void> {
    if (this.disabled) return;
    let file = picked;
    this.errorMessage = '';
    const problem = this.validateFile(file);
    if (problem) {
      this.reject(problem);
      return;
    }
    if (!this.empty && this.confirmReplace && !(await this.confirm(this.texts.replaceConfirm()))) {
      return;
    }
    if (this.enableCrop && this.cropper && file.type.startsWith('image/')) {
      const cropped = await this.cropper(event, file, this.cropAspectRatio);
      if (!cropped) return;
      file = cropped;
    }
    await this.uploadFile(file);
  }

  open(): void {
    const doc = this._value;
    if (!doc) return;
    this.documents.fetchFile(doc).subscribe({
      next: (blob) => {
        if (blob.type.startsWith('image/') || blob.type === 'application/pdf') {
          this.dialog.open(RouOpenFile, {
            data: { blob, fileName: doc.originalFileName },
            maxWidth: '95vw',
            autoFocus: false,
          });
        } else {
          saveBlob(blob, doc.originalFileName);
        }
      },
      error: () => this.reject(this.texts.openFailed()),
    });
  }

  async remove(): Promise<void> {
    const doc = this._value;
    if (!doc || this.disabled || !this.removable) return;
    if (this.deleteOnRemove) {
      if (!(await this.confirm(this.texts.deleteConfirm()))) return;
      try {
        await firstValueFrom(this.documents.delete(doc.id));
      } catch (err: any) {
        this.reject(err?.error?.message ?? this.texts.deleteFailed());
        return;
      }
    }
    this.setValue(null, true);
    this.removed.emit(doc);
  }

  // ── Internals ────────────────────────────────────────────────────────────
  private async uploadFile(file: File): Promise<void> {
    const ownerId = this.ownerId || this.config.currentUserId() || '';
    if (!ownerId) {
      this.reject(this.texts.noOwner());
      return;
    }
    const previous = this._value;
    this.loading = true;
    this.cdr.markForCheck();
    try {
      const checksum = await this.documents.sha256(file);
      const doc = await firstValueFrom(
        this.documents.upload(file, this.category, ownerId, checksum, this.documentType).pipe(finalize(() => (this.loading = false))),
      );
      this.setValue(doc, true);
      this.uploaded.emit(doc);
      if (previous && this.deleteOnRemove) {
        this.documents.delete(previous.id).subscribe({ error: () => {} });
      }
    } catch (err: any) {
      this.loading = false;
      this.reject(err?.error?.message ?? err?.error?.detail ?? this.texts.uploadFailed());
    }
    this.cdr.markForCheck();
  }

  private loadExisting(): void {
    const ownerId = this.ownerId || this.config.currentUserId() || '';
    if (!ownerId || !this.category) return;
    this.documents.list(this.category, ownerId).subscribe({
      next: (docs) => {
        if (this.empty && docs.length) this.setValue(docs[0], true);
      },
      error: () => {},
    });
  }

  private setValue(value: RouDocument | null, emit: boolean): void {
    this._value = value;
    this.refreshPreview();
    if (emit) {
      this.onChange(value);
      this.onTouched();
    }
    this.cdr.markForCheck();
  }

  private refreshPreview(): void {
    const doc = this._value;
    if (!this.isImagePreview || !doc || !doc.contentType?.startsWith('image/')) {
      this.revokePreview();
      return;
    }
    if (this.previewFor === doc.id) return;
    this.revokePreview();
    this.previewFor = doc.id;
    this.documents.fetchFile(doc).subscribe({
      next: (blob) => {
        if (this.previewFor !== doc.id) return; // value changed while loading
        this.previewUrl = URL.createObjectURL(blob);
        this.cdr.markForCheck();
      },
      error: () => {},
    });
  }

  private revokePreview(): void {
    if (this.previewUrl) URL.revokeObjectURL(this.previewUrl);
    this.previewUrl = null;
    this.previewFor = null;
  }

  private validateFile(file: File): string | null {
    if (this.isImagePreview && !ROU_PREVIEW_IMAGE_TYPES.includes(file.type)) {
      return this.texts.invalidImage();
    }
    const rules = { accept: this.accept, hints: this.hints, maxSizeMB: this.maxSizeMB, minBytes: ROU_DMS_MIN_FILE_BYTES };
    return rouFileProblem(file, rules, this.texts);
  }

  private confirm(message: string): Promise<boolean> {
    const data: RouCloseDialogData = { confirm: true, message };
    const ref = this.dialog.open<RouClose, RouCloseDialogData, boolean>(RouClose, { data, width: '420px', disableClose: true });
    return firstValueFrom(ref.afterClosed() as Observable<boolean | undefined>).then((yes) => !!yes);
  }

  private reject(message: string): void {
    this.errorMessage = message;
    this.rejected.emit(message);
    this.cdr.markForCheck();
  }

  readonly formatSize = formatSize;
}
