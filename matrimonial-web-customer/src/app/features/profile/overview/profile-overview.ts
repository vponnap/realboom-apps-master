import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouAppDialogService, RouNotificationService, rouAmountCode, rouAmountValue, rouMoneyText } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import {
  OVERVIEW_SECTIONS,
  OVERVIEW_SECTION_ICONS,
  PROFILE_TABS,
  PROFILE_TAB_PARAM,
  ProfileTab,
  PHOTO_LIMITS,
  PROFILE_PATHS,
  REVIEW_STATUS_TONES,
  enumKey,
} from '../profile.constants';
import { ageOf, photoProblemKey } from '../profile.helpers';
import { ProfileDetail } from '../profile.models';
import { ProfileService } from '../profile.service';

/**
 * The member's own profile: photos (add, make primary, remove), where it stands (review, completion, verification)
 * and every detail they entered. Creating or changing the details happens on the edit screen.
 */
@Component({
  selector: 'app-profile-overview',
  templateUrl: './profile-overview.html',
  styleUrl: './profile-overview.scss',
  standalone: false,
})
export class ProfileOverview implements OnInit {
  private readonly service = inject(ProfileService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly route = inject(ActivatedRoute, { optional: true });

  readonly editPath = PROFILE_PATHS.edit;
  readonly sections = OVERVIEW_SECTIONS;
  readonly photoLimit = PHOTO_LIMITS.maxCount;
  readonly photoTypes = PHOTO_LIMITS.types.join(',');
  readonly tones = REVIEW_STATUS_TONES;
  readonly tabs = PROFILE_TABS;
  readonly sectionIcons = OVERVIEW_SECTION_ICONS;

  tab: ProfileTab = 'details';

  profile: ProfileDetail | null = null;
  loading = true;
  failed = false;
  /** True while a photo is being added, made primary or removed. */
  busy = false;

  ngOnInit(): void {
    // A link such as /profile?tab=photos (the "Add your photo" call to action) opens straight on that tab.
    this.select(this.route?.snapshot.queryParamMap.get(PROFILE_TAB_PARAM) ?? '');
    this.load();
  }

  /** How many of the two checks (email, photo) are verified. */
  get verifiedCount(): number {
    return (this.profile?.emailVerified ? 1 : 0) + (this.profile?.photoVerified ? 1 : 0);
  }

  /** Switches to a tab that lives on this page; the other tabs are links to the settings screens. */
  select(key: string): void {
    if (key === 'details' || key === 'photos') this.tab = key;
  }

  get age(): number | null {
    return ageOf(this.profile?.dateOfBirth, new Date());
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .mine()
      .pipe(finalize(() => this.done()))
      .subscribe({
        next: (profile) => (this.profile = profile),
        error: () => (this.failed = true),
      });
  }

  /** The text of one detail: a translated label for a coded value, the number with its unit, or a dash. */
  valueOf(key: string, enumName?: string): string {
    const value = (this.profile as unknown as Record<string, unknown> | null)?.[key];
    if (value === null || value === undefined || value === '') return '—';
    if (enumName) return this.translate.instant(enumKey(enumName, String(value)));
    if (key === 'heightCm') return this.translate.instant('customerApp.profile.heightValue', { cm: value });
    if (key === 'annualIncome') return rouMoneyText(rouAmountValue(value as RouAmountLike), rouAmountCode(value as RouAmountLike), 'en-IN');
    return String(value);
  }

  /** Photos chosen or dropped on the shared drop area; each is checked and uploaded on its own. */
  onPhotosPicked(files: File[]): void {
    void this.uploadAll(files);
  }

  makePrimary(photoId: string): void {
    this.run(this.service.makePrimary(photoId), 'customerApp.profile.photos.primaryDone');
  }

  remove(photoId: string): void {
    this.dialog
      .confirm({
        title: this.translate.instant('customerApp.profile.photos.removeTitle'),
        message: this.translate.instant('customerApp.profile.photos.removeMessage'),
        icon: 'bi-trash',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.profile.photos.remove'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (confirmed) this.run(this.service.deletePhoto(photoId), 'customerApp.profile.photos.removeDone');
      });
  }

  private async uploadAll(files: File[]): Promise<void> {
    let count = this.profile?.photoIds.length ?? 0;
    this.busy = true;
    for (const file of files) {
      const problem = photoProblemKey(file, count);
      if (problem) {
        this.toast.error(this.translate.instant(problem, { name: file.name }));
        continue;
      }
      try {
        await new Promise<void>((resolve, reject) => this.service.uploadPhoto(file).subscribe({ next: () => resolve(), error: reject }));
        count += 1;
      } catch {
        this.toast.error(this.translate.instant('customerApp.profile.photos.errors.upload', { name: file.name }));
      }
    }
    this.busy = false;
    this.toast.info(this.translate.instant('customerApp.profile.photos.uploadDone'));
    this.load();
  }

  private run(call: ReturnType<ProfileService['makePrimary']>, doneKey: string): void {
    this.busy = true;
    call.pipe(finalize(() => { this.busy = false; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.toast.success(this.translate.instant(doneKey));
        this.load();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.profile.photos.errors.action')),
    });
  }

  private done(): void {
    this.loading = false;
    this.cdr.markForCheck();
  }
}
