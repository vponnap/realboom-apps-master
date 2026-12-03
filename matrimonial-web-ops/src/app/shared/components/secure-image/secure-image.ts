import { HttpClient } from '@angular/common/http';
import { Component, Input, OnChanges, OnDestroy } from '@angular/core';

import { environment } from '../../../../environments/environment';

/**
 * `GET /api/profiles/{profileId}/photos/{photoId}` returns raw image bytes
 * and requires the same Bearer header as any REST call — a plain `<img
 * src="...">` can't send that header, so this fetches the bytes via
 * HttpClient (which the auth interceptor attaches the token to) and binds
 * an object URL instead.
 */
@Component({
  selector: 'app-secure-image',
  standalone: false,
  template: `
    @if (objectUrl) {
      <img [src]="objectUrl" [alt]="alt || ('matrimonyOps.shared.secureImage.alt' | translate)" />
    } @else if (loading) {
      <div class="secure-image-placeholder" role="status" [attr.aria-label]="'matrimonyOps.shared.secureImage.loading' | translate">
        <span class="spinner-border spinner-border-sm"></span>
      </div>
    } @else {
      <div class="secure-image-placeholder" role="img" [attr.aria-label]="'matrimonyOps.shared.secureImage.unavailable' | translate">
        <i class="bi bi-image"></i>
      </div>
    }
  `,
  styles: [
    `
      :host {
        display: block;
      }
      img {
        width: 100%;
        height: 100%;
        object-fit: cover;
        display: block;
      }
      .secure-image-placeholder {
        width: 100%;
        height: 100%;
        display: flex;
        align-items: center;
        justify-content: center;
        background: var(--gray-100);
        color: var(--text-muted);
        font-size: 20px;
      }
    `,
  ],
})
export class SecureImage implements OnChanges, OnDestroy {
  @Input() profileId?: string;
  @Input() photoId?: string;
  /** Overrides the default profileId+photoId path — e.g. an ops-only endpoint with no profile context. */
  @Input() path?: string;
  /** Already-translated alt text; the translated "Profile photo" when empty. */
  @Input() alt = '';

  objectUrl: string | null = null;
  loading = false;

  constructor(private readonly http: HttpClient) {}

  ngOnChanges(): void {
    this.revoke();
    const resolvedPath = this.path ?? (this.profileId && this.photoId ? `/profiles/${this.profileId}/photos/${this.photoId}` : null);
    if (!resolvedPath) return;
    this.loading = true;
    this.http
      .get(`${environment.apiUrl}${resolvedPath}`, {
        responseType: 'blob',
      })
      .subscribe({
        next: (blob) => {
          this.objectUrl = URL.createObjectURL(blob);
          this.loading = false;
        },
        error: () => {
          this.loading = false;
        },
      });
  }

  ngOnDestroy(): void {
    this.revoke();
  }

  private revoke(): void {
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl);
      this.objectUrl = null;
    }
  }
}
