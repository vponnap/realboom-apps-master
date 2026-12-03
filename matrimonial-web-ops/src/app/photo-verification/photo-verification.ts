import { Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { Page, PhotoVerificationQueueItem } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { PHOTO_VERIFICATION_PRIVILEGES } from './photo-verification.constants';

@Component({
  selector: 'app-photo-verification',
  standalone: false,
  templateUrl: './photo-verification.html',
  styleUrl: './photo-verification.scss',
})
export class PhotoVerification implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = PHOTO_VERIFICATION_PRIVILEGES;

  items: PhotoVerificationQueueItem[] = [];
  loading = true;
  actingOnPhotoId: string | null = null;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.api.get<Page<PhotoVerificationQueueItem>>('/ops/photos/verification-queue', { size: 100 }).subscribe({
      next: (result) => {
        this.items = result.content;
        this.loading = false;
      },
      error: () => {
        this.items = [];
        this.loading = false;
      },
    });
  }

  verify(item: PhotoVerificationQueueItem): void {
    if (this.actingOnPhotoId || !this.access.can(PHOTO_VERIFICATION_PRIVILEGES.verify)) return;
    this.actingOnPhotoId = item.photoId;
    this.api.post<void>(`/ops/photos/${item.photoId}/verify`).subscribe({
      next: () => {
        this.actingOnPhotoId = null;
        this.items = this.items.filter((i) => i.photoId !== item.photoId);
        this.toast.success(this.translate.instant('matrimonyOps.photoVerification.toasts.verified', { name: item.profileFullName }));
      },
      error: () => {
        this.actingOnPhotoId = null;
        this.toast.error(this.translate.instant('matrimonyOps.photoVerification.toasts.verifyFailed'));
      },
    });
  }

  reject(item: PhotoVerificationQueueItem): void {
    if (this.actingOnPhotoId || !this.access.can(PHOTO_VERIFICATION_PRIVILEGES.reject)) return;

    this.appDialog
      .confirm({
        icon: 'bi-x-octagon',
        title: this.translate.instant('matrimonyOps.photoVerification.rejectDialog.title'),
        message: this.translate.instant('matrimonyOps.photoVerification.rejectDialog.message', { name: item.profileFullName }),
        confirmLabel: this.translate.instant('matrimonyOps.photoVerification.rejectDialog.confirm'),
        destructive: true,
        withNotes: true,
        notesLabel: this.translate.instant('matrimonyOps.photoVerification.rejectDialog.notes'),
        notesRequired: true,
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingOnPhotoId = item.photoId;
        this.api.post<void>(`/ops/photos/${item.photoId}/reject`, { notes }).subscribe({
          next: () => {
            this.actingOnPhotoId = null;
            this.items = this.items.filter((i) => i.photoId !== item.photoId);
            this.toast.success(this.translate.instant('matrimonyOps.photoVerification.toasts.rejected'));
          },
          error: () => {
            this.actingOnPhotoId = null;
            this.toast.error(this.translate.instant('matrimonyOps.photoVerification.toasts.rejectFailed'));
          },
        });
      });
  }
}
