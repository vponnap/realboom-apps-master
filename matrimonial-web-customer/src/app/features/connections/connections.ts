import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { ProfileService } from '../profile/profile.service';
import { CONNECTION_KIND_DATA_KEY, connectionKey } from './connections.constants';
import { ConnectionItem, ConnectionKind } from './connections.models';
import { ConnectionsService } from './connections.service';

/**
 * One screen for four lists of people: favourites (remove), who viewed the member's profile, blocked members (unblock)
 * and referrals (with the member's own referral code). Which list is on is named by the route's `kind`.
 */
@Component({
  selector: 'app-connections',
  templateUrl: './connections.html',
  styleUrl: './connections.scss',
  standalone: false,
})
export class Connections implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(ConnectionsService);
  private readonly profiles = inject(ProfileService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);

  kind: ConnectionKind = 'favorites';
  items: ConnectionItem[] = [];
  page = 0;
  hasMore = false;
  total = 0;
  loading = true;
  failed = false;
  /** Profile being acted on, so only its button is disabled. */
  actingId: string | null = null;
  /** The member's own referral code (referrals list only). */
  referralCode: string | null = null;

  ngOnInit(): void {
    this.route.data.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((data) => {
      this.kind = data[CONNECTION_KIND_DATA_KEY] as ConnectionKind;
      this.page = 0;
      this.items = [];
      this.load();
      if (this.kind === 'referrals') this.loadReferralCode();
    });
  }

  key(leaf: string): string {
    return connectionKey(this.kind, leaf);
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .list(this.kind, this.page)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.items = result.content;
          this.hasMore = !result.last;
          this.total = result.totalElements;
        },
        error: () => (this.failed = true),
      });
  }

  goTo(page: number): void {
    this.page = Math.max(0, page);
    this.load();
  }

  /** Removes a favourite, or unblocks a member (after asking). */
  act(item: ConnectionItem): void {
    if (this.kind === 'favorites') {
      this.run(item, this.service.unfavorite(item.profileId), 'customerApp.connections.favorites.removed');
    } else if (this.kind === 'blocked') {
      this.dialog
        .confirm({
          title: this.translate.instant('customerApp.connections.blocked.unblockTitle'),
          message: this.translate.instant('customerApp.connections.blocked.unblockMessage', { name: item.fullName }),
          icon: 'bi-person-check',
          variant: 'warning',
          confirmText: this.translate.instant('customerApp.connections.blocked.unblock'),
          cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
        })
        .subscribe((confirmed) => {
          if (confirmed) this.run(item, this.service.unblock(item.profileId), 'customerApp.connections.blocked.unblocked');
        });
    }
  }

  copyCode(): void {
    if (!this.referralCode) return;
    void navigator.clipboard?.writeText(this.referralCode).then(
      () => this.toast.success(this.translate.instant('customerApp.connections.referrals.copied')),
      () => undefined,
    );
  }

  trackItem(_: number, item: ConnectionItem): string {
    return item.profileId;
  }

  private run(item: ConnectionItem, call: Observable<unknown>, doneKey: string): void {
    this.actingId = item.profileId;
    call.pipe(finalize(() => { this.actingId = null; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.toast.success(this.translate.instant(doneKey));
        this.load();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.connections.errors.action')),
    });
  }

  private loadReferralCode(): void {
    this.profiles.mine().subscribe({
      next: (profile) => {
        this.referralCode = profile?.referralCode ?? null;
        this.cdr.markForCheck();
      },
      error: () => undefined,
    });
  }
}
