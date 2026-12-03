import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { Observable, Subject, of } from 'rxjs';
import { catchError, map, switchMap, takeUntil, tap } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { ApiService } from '../../shared/services/api-service';
import { RIDE_DETAIL_ID_PARAM, RIDE_NOT_FOUND_STATUS } from '../rides.constants';
import { Ride } from '../rides.models';
import { RidesViewService } from '../rides-view.service';

/** What one load of the ride produced: the ride, or the reason it could not be read. */
type RideLoad = { ride: Ride } | { error: unknown };

/** One ride on its own page (a child route of the rides screen): route, people, fare and the timeline. */
@Component({
  selector: 'app-ride-detail',
  standalone: false,
  templateUrl: './ride-detail.html',
  styleUrl: './ride-detail.scss',
})
export class RideDetailPage implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly errors = inject(ApiErrorService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<string>();

  /** Status, money and date formatting shared with the rides list. */
  readonly view = inject(RidesViewService);

  rideId = '';
  ride: Ride | null = null;
  loading = true;
  notFound = false;
  errorMessage = '';
  lastUpdated: Date | null = null;

  ngOnInit(): void {
    // Every load replaces the one before it, so a quick id change or Refresh never shows an older answer. A failed
    // read is turned into a value inside the request, which keeps this stream alive for the next Refresh.
    this.reload$
      .pipe(
        tap(() => {
          this.loading = true;
          this.errorMessage = '';
          this.notFound = false;
        }),
        switchMap((id) => this.read(id)),
        takeUntil(this.destroy$),
      )
      .subscribe((result) => {
        this.loading = false;
        if ('ride' in result) {
          this.ride = result.ride;
          this.lastUpdated = new Date();
        } else {
          this.notFound = result.error instanceof HttpErrorResponse && result.error.status === RIDE_NOT_FOUND_STATUS;
          this.errorMessage = this.notFound ? '' : this.errors.messageFor(result.error, 'rides.detail.loadFailed');
        }
      });

    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.rideId = params.get(RIDE_DETAIL_ID_PARAM) ?? '';
      this.ride = null;
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    if (this.rideId) this.reload$.next(this.rideId);
  }

  private read(id: string): Observable<RideLoad> {
    return this.api.get<Ride>(`/admin/rides/${id}`).pipe(
      map((ride): RideLoad => ({ ride })),
      catchError((error: unknown) => of<RideLoad>({ error })),
    );
  }
}
