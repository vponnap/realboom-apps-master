import { ChangeDetectorRef, Component, Input, OnChanges, OnDestroy, inject } from '@angular/core';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { Subscription } from 'rxjs';
import { ProfileService } from '../profile.service';

/**
 * One profile photo. Photos are served only to a signed-in member, so the bytes are fetched with the token and shown
 * from a temporary object URL (released when the photo changes or the component goes away), not from an image link.
 */
@Component({
  selector: 'app-profile-photo',
  template: `
    <img *ngIf="url; else placeholder" class="profile-photo" [src]="url" [alt]="alt" />
    <ng-template #placeholder>
      <span class="profile-photo profile-photo--empty" [class.profile-photo--failed]="failed" aria-hidden="true">
        <i class="bi" [ngClass]="failed ? 'bi-image-alt' : 'bi-person-fill'"></i>
      </span>
    </ng-template>
  `,
  styles: [
    `
      :host { display: block; width: 100%; height: 100%; }
      .profile-photo { display: block; width: 100%; height: 100%; object-fit: cover; }
      .profile-photo--empty { display: grid; place-items: center; font-size: 2.5rem; color: var(--edu-muted); background: var(--theme-highlight-soft); }
    `,
  ],
  standalone: false,
})
export class ProfilePhoto implements OnChanges, OnDestroy {
  private readonly profiles = inject(ProfileService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly cdr = inject(ChangeDetectorRef);

  @Input() profileId: string | null = null;
  @Input() photoId: string | null = null;
  @Input() alt = '';

  url: SafeUrl | null = null;
  failed = false;

  private objectUrl: string | null = null;
  private request?: Subscription;

  ngOnChanges(): void {
    this.release();
    this.failed = false;
    if (!this.profileId || !this.photoId) return;
    this.request = this.profiles.photo(this.profileId, this.photoId).subscribe({
      next: (blob) => {
        this.objectUrl = URL.createObjectURL(blob);
        this.url = this.sanitizer.bypassSecurityTrustUrl(this.objectUrl);
        this.cdr.markForCheck();
      },
      error: () => {
        this.failed = true;
        this.cdr.markForCheck();
      },
    });
  }

  ngOnDestroy(): void {
    this.release();
  }

  private release(): void {
    this.request?.unsubscribe();
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = null;
    this.url = null;
  }
}
