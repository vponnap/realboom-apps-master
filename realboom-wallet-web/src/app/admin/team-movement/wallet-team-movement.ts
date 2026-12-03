import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Subject } from 'rxjs';
import { finalize, takeUntil } from 'rxjs/operators';
import { TeamMovementView } from '../../agent/agent-wallet.models';
import { DepartmentHead } from '../shared/wallet.models';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_USER_ID_MAX } from '../shared/wallet.constants';

/** Query parameter that opens the screen for one manager (the user wallet screen links here). */
export const TEAM_MOVEMENT_USER_PARAM = 'user';

/**
 * Where one manager's credits went down their team, for an admin: pick the manager by user id (or arrive from their
 * wallet), optionally narrow by app and dates. Read-only.
 */
@Component({
  selector: 'app-wallet-team-movement',
  standalone: false,
  templateUrl: './wallet-team-movement.html',
  styleUrl: './wallet-team-movement.scss',
})
export class WalletTeamMovement implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();

  readonly userIdMax = WALLET_USER_ID_MAX;
  readonly form = this.fb.nonNullable.group({
    userId: ['', [Validators.required, Validators.maxLength(WALLET_USER_ID_MAX)]],
    app: [''],
    from: [''],
    to: [''],
  });

  /** The organization's department heads, offered so the manager can be picked instead of pasting an id. */
  heads: DepartmentHead[] = [];
  view: TeamMovementView | null = null;
  loading = false;
  errorMessage: string | null = null;

  ngOnInit(): void {
    this.service.departmentHeads().pipe(takeUntil(this.destroy$)).subscribe({ next: (heads) => (this.heads = heads ?? []), error: () => (this.heads = []) });
    const user = this.route.snapshot.queryParamMap.get(TEAM_MOVEMENT_USER_PARAM);
    if (user) {
      this.form.controls.userId.setValue(user);
      this.load();
    }
  }

  /** Fills in the manager from the picked head and shows their team at once. */
  pickHead(userId: string): void {
    if (!userId) return;
    this.form.controls.userId.setValue(userId);
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    this.loading = true;
    this.errorMessage = null;
    const { userId, app, from, to } = this.form.getRawValue();
    this.service
      .teamMovement(userId, { app: app.trim(), from, to })
      .pipe(
        finalize(() => (this.loading = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (view) => (this.view = view),
        error: (err: unknown) => {
          this.view = null;
          this.errorMessage = this.errors.messageFor(err, 'teamMovement.loadError');
        },
      });
  }
}
