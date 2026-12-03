import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  ComponentRef,
  Inject,
  OnDestroy,
  ViewChild,
  ViewContainerRef,
  inject,
} from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import {
  ROU_IMAGE_CROP_DEFAULT_ASPECT_RATIO,
  ROU_IMAGE_CROP_DEFAULT_CONTENT_TYPE,
  ROU_IMAGE_CROP_DEFAULT_FILE_NAME,
  ROU_IMAGE_CROP_FORMAT,
  ROU_IMAGE_CROP_RESIZE_WIDTH,
} from './rou-image-crop-dialog.constants';
import { ROU_IMAGE_CROP_DIALOG_DEFAULT_TEXTS, ROU_IMAGE_CROP_DIALOG_TEXTS, RouImageCropDialogTexts } from './rou-image-crop-dialog.texts';
import { ROU_IMAGE_CROPPER_COMPONENT, RouImageCroppedEvent, RouImageCropperComponentLike } from './rou-image-cropper-component.token';

export interface RouImageCropDialogData {
  imageChangedEvent: Event;
  fileName: string;
  aspectRatio: number;
}

export interface RouImageCropDialogResult {
  finalImage: File;
  croppedImage: string;
}

/**
 * Crop dialog opened through MatDialog with RouImageCropDialogData; closes with
 * RouImageCropDialogResult or null. The cropper itself is the component class the app registers
 * under ROU_IMAGE_CROPPER_COMPONENT (ngx-image-cropper's ImageCropperComponent), created here
 * dynamically so the library has no dependency on that package.
 */
@Component({
  selector: 'rou-image-crop-dialog',
  standalone: false,
  templateUrl: './rou-image-crop-dialog.html',
  styleUrl: './rou-image-crop-dialog.scss',
})
export class RouImageCropDialog implements AfterViewInit, OnDestroy {
  readonly texts: RouImageCropDialogTexts =
    inject(ROU_IMAGE_CROP_DIALOG_TEXTS, { optional: true }) ?? ROU_IMAGE_CROP_DIALOG_DEFAULT_TEXTS;
  private readonly cropperType = inject(ROU_IMAGE_CROPPER_COMPONENT, { optional: true });

  @ViewChild('cropperHost', { read: ViewContainerRef, static: true }) private cropperHost!: ViewContainerRef;

  croppedImage = '';
  finalImage: File | null = null;

  private cropperRef: ComponentRef<RouImageCropperComponentLike> | null = null;
  private cropSubscription: { unsubscribe(): void } | null = null;

  constructor(
    public dialogRef: MatDialogRef<RouImageCropDialog>,
    @Inject(MAT_DIALOG_DATA) public data: RouImageCropDialogData,
    private cdr: ChangeDetectorRef,
  ) {}

  /** True when an app registered a cropper; otherwise the editor area stays empty. */
  get hasCropper(): boolean {
    return this.cropperType !== null;
  }

  ngAfterViewInit(): void {
    if (!this.cropperType) return;
    const ref = this.cropperHost.createComponent(this.cropperType);
    ref.setInput('imageChangedEvent', this.data.imageChangedEvent);
    ref.setInput('maintainAspectRatio', true);
    ref.setInput('aspectRatio', this.data.aspectRatio || ROU_IMAGE_CROP_DEFAULT_ASPECT_RATIO);
    ref.setInput('resizeToWidth', ROU_IMAGE_CROP_RESIZE_WIDTH);
    ref.setInput('format', ROU_IMAGE_CROP_FORMAT);
    this.cropSubscription = ref.instance.imageCropped.subscribe((event) => void this.imageCropped(event));
    ref.changeDetectorRef.detectChanges();
    this.cropperRef = ref;
  }

  ngOnDestroy(): void {
    this.cropSubscription?.unsubscribe();
    this.cropperRef?.destroy();
  }

  async imageCropped(event: RouImageCroppedEvent): Promise<void> {
    const blob = event.blob;
    if (!blob) return;
    try {
      const base64DataUrl = await this.blobToDataUrl(blob);
      const safeFileName = this.data?.fileName || ROU_IMAGE_CROP_DEFAULT_FILE_NAME;
      const contentType = blob.type || ROU_IMAGE_CROP_DEFAULT_CONTENT_TYPE;
      const file = new File([blob], safeFileName, { type: contentType });

      this.croppedImage = base64DataUrl;
      this.finalImage = file;
      // The cropper's (imageCropped) output fires outside a change-detection pass this component's
      // view participates in -- force a check so the preview and the "Use Image" button's disabled
      // state actually reflect the new value.
      this.cdr.detectChanges();
    } catch {
      this.finalImage = null;
      this.cdr.detectChanges();
    }
  }

  onSave(): void {
    if (!this.finalImage) {
      this.dialogRef.close(null);
      return;
    }
    const result: RouImageCropDialogResult = {
      finalImage: this.finalImage,
      croppedImage: this.croppedImage,
    };
    this.dialogRef.close(result);
  }

  onCancel(): void {
    this.dialogRef.close(null);
  }

  private blobToDataUrl(blob: Blob): Promise<string> {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result as string);
      reader.onerror = reject;
      reader.readAsDataURL(blob);
    });
  }
}
