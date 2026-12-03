import { InjectionToken, Type } from '@angular/core';

/** The slice of ngx-image-cropper's `ImageCroppedEvent` RouImageCropDialog reads. */
export interface RouImageCroppedEvent {
  blob?: Blob | null;
}

/**
 * The shape RouImageCropDialog expects of the cropper component it renders: an `imageCropped`
 * output (ngx-image-cropper's `ImageCropperComponent` satisfies it). The inputs set on it are
 * `imageChangedEvent`, `maintainAspectRatio`, `aspectRatio`, `resizeToWidth` and `format`.
 */
export interface RouImageCropperComponentLike {
  imageCropped: { subscribe(next: (event: RouImageCroppedEvent) => void): { unsubscribe(): void } };
}

/**
 * The cropper component class RouImageCropDialog creates in its editor area. The library does not
 * depend on ngx-image-cropper; an app that bundles it provides
 * `{ provide: ROU_IMAGE_CROPPER_COMPONENT, useValue: ImageCropperComponent }`. Without it the
 * dialog renders no editor and "Use image" stays disabled.
 */
export const ROU_IMAGE_CROPPER_COMPONENT = new InjectionToken<Type<RouImageCropperComponentLike>>('ROU_IMAGE_CROPPER_COMPONENT');
