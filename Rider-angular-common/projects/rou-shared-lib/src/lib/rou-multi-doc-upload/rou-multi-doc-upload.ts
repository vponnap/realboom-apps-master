import {
  ChangeDetectorRef, Component, ElementRef, EventEmitter, forwardRef, Inject, Input, OnChanges, Optional, Output,
  SimpleChanges, ViewChild,
} from '@angular/core';
import { ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, ValidationErrors, Validator } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { firstValueFrom } from 'rxjs';
import { ROU_CONFIG, ROU_DMS_ACCEPT, ROU_DMS_MAX_SIZE_MB, RouSharedLibConfig } from '../rou-common.config';
import { RouCloseDialogData, RouDocument } from '../rou-common.models';
import { RouDocumentService } from '../rou-document.service';
import { RouClose } from '../rou-close/rou-close';
import { RouOpenFile } from '../rou-open-file/rou-open-file';
import { formatSize, saveBlob } from '../rou-file.util';
import { ROU_UPLOAD_DEFAULT_TEXTS, ROU_UPLOAD_TEXTS, RouUploadTexts } from '../rou-file-drop/rou-upload.texts';
import { ROU_CUSTOM_FILE_NAME_PATTERN, ROU_DMS_MIN_FILE_BYTES } from '../rou-file-drop/rou-upload.constants';
import { rouFileProblem } from '../rou-file-drop/rou-upload.helpers';

/**
 * Multi-document upload bound to Rider_DMS (tou-multi-doc-upload). Form control value is the
 * list of RouDocuments. DMS accepts one file per request, so each selected file is uploaded on
 * its own under the same category + ownerId; `autoLoad` lists everything already filed there.
 */
@Component({
  selector: 'rou-multi-doc-upload',
  standalone: false,
  templateUrl: './rou-multi-doc-upload.html',
  styleUrl: './rou-multi-doc-upload.scss',
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => RouMultiDocUpload), multi: true },
    { provide: NG_VALIDATORS, useExisting: forwardRef(() => RouMultiDocUpload), multi: true },
  ],
})
export class RouMultiDocUpload implements ControlValueAccessor, Validator, OnChanges {
  /** Title shown in the drop area, e.g. 'Vehicle photos'. */
  @Input() label = '';
  @Input() hints = 'PDF, JPEG, PNG';
  @Input() accept = ROU_DMS_ACCEPT;
  @Input() maxSizeMB = ROU_DMS_MAX_SIZE_MB;
  @Input() category = 'general';
  /** Document type code (Document types screen): when set, DMS applies that type's file rules to the upload. */
  @Input() documentType: string | null = null;
  /** Owning entity id; defaults to the signed-in user. */
  @Input() ownerId = '';
  /** Allow choosing several files in the picker at once. */
  @Input() multiple = true;
  /** Show the optional "File name" field that renames the next upload (tou's docmentName). */
  @Input() allowCustomName = true;
  @Input() maxFiles = 0;
  @Input() isRequired = false;
  @Input() removable = true;
  @Input() disabled = false;
  @Input() autoLoad = false;
  /** Also delete in DMS when a document is removed from the list. */
  @Input() deleteOnRemove = false;
  @Input() inputId = 'rouMultiDocUpload';
  /** Single-row drop area, for forms. */
  @Input() compact = false;

  @Input()
  set value(value: RouDocument[] | null | undefined) {
    this.setValue(value ?? [], false);
  }
  get value(): RouDocument[] {
    return this._value;
  }

  @Output() uploaded = new EventEmitter<RouDocument>();
  @Output() removed = new EventEmitter<RouDocument>();
  @Output() rejected = new EventEmitter<string>();

  @ViewChild('fileInput') fileInput?: ElementRef<HTMLInputElement>;

  customName = '';
  loading = false;
  errorMessage = '';
  readonly formatSize = formatSize;

  private _value: RouDocument[] = [];
  private onChange: (value: RouDocument[]) => void = () => {};
  private onTouched: () => void = () => {};

  constructor(
    private documents: RouDocumentService,
    @Inject(ROU_CONFIG) private config: RouSharedLibConfig,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    @Optional() @Inject(ROU_UPLOAD_TEXTS) texts: RouUploadTexts | null,
  ) {
    this.texts = texts ?? ROU_UPLOAD_DEFAULT_TEXTS;
  }

  readonly texts: RouUploadTexts;

  get customNameInvalid(): boolean {
    return !!this.customName && !ROU_CUSTOM_FILE_NAME_PATTERN.test(this.customName);
  }

  get atLimit(): boolean {
    return this.maxFiles > 0 && this._value.length >= this.maxFiles;
  }

  ngOnChanges(changes: SimpleChanges): void {
    if ((changes['autoLoad'] || changes['category'] || changes['ownerId']) && this.autoLoad) {
      this.loadExisting();
    }
  }

  writeValue(value: RouDocument[] | null): void {
    this.setValue(value ?? [], false);
    if (!value?.length && this.autoLoad) this.loadExisting();
  }
  registerOnChange(fn: (value: RouDocument[]) => void): void { this.onChange = fn; }
  registerOnTouched(fn: () => void): void { this.onTouched = fn; }
  setDisabledState(isDisabled: boolean): void { this.disabled = isDisabled; }
  validate(): ValidationErrors | null {
    return this.isRequired && !this._value.length ? { required: true } : null;
  }

  pickFile(): void {
    if (this.disabled || this.loading || this.atLimit || this.customNameInvalid) return;
    this.fileInput?.nativeElement.click();
  }

  async onFilesSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    await this.onFilesPicked(files);
  }

  /** Files chosen through the picker or dropped on the drop area; each is checked and uploaded on its own. */
  async onFilesPicked(files: File[]): Promise<void> {
    if (!files.length || this.disabled) return;
    this.errorMessage = '';

    const ownerId = this.ownerId || this.config.currentUserId() || '';
    if (!ownerId) {
      this.reject(this.texts.noOwnerMany());
      return;
    }

    this.loading = true;
    this.cdr.markForCheck();
    for (let i = 0; i < files.length; i++) {
      if (this.atLimit) {
        this.reject(this.texts.tooMany(this.maxFiles));
        break;
      }
      // A custom name applies to the first file only, with a numeric suffix for the rest.
      const file = this.renamed(files[i], i);
      const problem = this.validateFile(file);
      if (problem) {
        this.reject(problem);
        continue;
      }
      try {
        const checksum = await this.documents.sha256(file);
        const doc = await firstValueFrom(this.documents.upload(file, this.category, ownerId, checksum, this.documentType));
        this.setValue([...this._value, doc], true);
        this.uploaded.emit(doc);
      } catch (err: any) {
        this.reject(err?.error?.message ?? this.texts.uploadFailedNamed(file.name));
      }
    }
    this.customName = '';
    this.loading = false;
    this.cdr.markForCheck();
  }

  open(doc: RouDocument): void {
    this.documents.fetchFile(doc).subscribe({
      next: (blob) => {
        if (blob.type.startsWith('image/') || blob.type === 'application/pdf') {
          this.dialog.open(RouOpenFile, { data: { blob, fileName: doc.originalFileName }, maxWidth: '95vw', autoFocus: false });
        } else {
          saveBlob(blob, doc.originalFileName);
        }
      },
      error: () => this.reject(this.texts.openFailed()),
    });
  }

  async remove(doc: RouDocument): Promise<void> {
    if (this.disabled || !this.removable) return;
    if (this.deleteOnRemove) {
      const data: RouCloseDialogData = { confirm: true, message: this.texts.deleteNamedConfirm(doc.originalFileName) };
      const yes = await firstValueFrom(this.dialog.open(RouClose, { data, width: '420px', disableClose: true }).afterClosed());
      if (!yes) return;
      try {
        await firstValueFrom(this.documents.delete(doc.id));
      } catch (err: any) {
        this.reject(err?.error?.message ?? this.texts.deleteFailed());
        return;
      }
    }
    this.setValue(this._value.filter((d) => d.id !== doc.id), true);
    this.removed.emit(doc);
  }

  private loadExisting(): void {
    const ownerId = this.ownerId || this.config.currentUserId() || '';
    if (!ownerId || !this.category) return;
    this.documents.list(this.category, ownerId).subscribe({
      next: (docs) => {
        if (!this._value.length && docs.length) this.setValue(docs, true);
      },
      error: () => {},
    });
  }

  private renamed(file: File, index: number): File {
    if (!this.customName || this.customNameInvalid) return file;
    const dot = file.name.lastIndexOf('.');
    const ext = dot >= 0 ? file.name.substring(dot) : '';
    const name = index === 0 ? this.customName : `${this.customName}_${index + 1}`;
    return new File([file], name + ext, { type: file.type });
  }

  private validateFile(file: File): string | null {
    const rules = { accept: this.accept, hints: this.hints, maxSizeMB: 0, minBytes: 0 };
    if (rouFileProblem(file, rules, this.texts)) return this.texts.invalidTypeNamed(file.name, this.hints);
    if (file.size < ROU_DMS_MIN_FILE_BYTES) return this.texts.tooSmallNamed(file.name);
    if (this.maxSizeMB > 0 && file.size > this.maxSizeMB * 1024 * 1024) {
      return this.texts.tooLargeNamed(file.name, this.maxSizeMB);
    }
    const lower = file.name.toLowerCase();
    if (this._value.some((d) => d.originalFileName?.toLowerCase() === lower)) {
      return this.texts.alreadyAttached(file.name);
    }
    return null;
  }

  private setValue(value: RouDocument[], emit: boolean): void {
    this._value = value;
    if (emit) {
      this.onChange(value);
      this.onTouched();
    }
    this.cdr.markForCheck();
  }

  private reject(message: string): void {
    this.errorMessage = message;
    this.rejected.emit(message);
    this.cdr.markForCheck();
  }
}
