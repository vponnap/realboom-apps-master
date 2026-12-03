import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, of, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { ApiService } from '../../core/services/api.service';
import { CONFIG_OPTIONS_PAGE_SIZE, NO_PROFILE_STATUS } from './profile.constants';
import { toGeoOptions } from './profile.helpers';
import { ConfigCategory, ConfigOptionPage, GeoOptions, PhotoUploadResult, ProfileDetail, ProfileInput } from './profile.models';

/** The member's own profile and photos, and the managed dropdown values the form suggests. */
@Injectable({ providedIn: 'root' })
export class ProfileService {
  private readonly api = inject(ApiService);

  /** The member's profile, or null when they have not created one yet. */
  mine(): Observable<ProfileDetail | null> {
    return this.api.get<ProfileDetail>('/profiles/me').pipe(
      catchError((err: unknown) =>
        err instanceof HttpErrorResponse && err.status === NO_PROFILE_STATUS ? of(null) : throwError(() => err),
      ),
    );
  }

  create(input: ProfileInput): Observable<ProfileDetail> {
    return this.api.post<ProfileDetail>('/profiles', input);
  }

  update(input: ProfileInput): Observable<ProfileDetail> {
    return this.api.put<ProfileDetail>('/profiles/me', input);
  }

  uploadPhoto(file: File): Observable<string> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.api.post<PhotoUploadResult>('/profiles/me/photos', form).pipe(map((result) => result.photoId));
  }

  makePrimary(photoId: string): Observable<void> {
    return this.api.put<void>(`/profiles/me/photos/${encodeURIComponent(photoId)}/primary`);
  }

  deletePhoto(photoId: string): Observable<void> {
    return this.api.delete<void>(`/profiles/me/photos/${encodeURIComponent(photoId)}`);
  }

  /** The photo's bytes; the API decides per viewer whether it is blurred, so it is never cached for long. */
  photo(profileId: string, photoId: string): Observable<Blob> {
    return this.api.getBlob(`/profiles/${encodeURIComponent(profileId)}/photos/${encodeURIComponent(photoId)}`);
  }

  /** The active states and cities with their parents (a failure just means no suggestions). */
  geoOptions(): Observable<GeoOptions> {
    const read = (category: ConfigCategory) =>
      this.api.get<ConfigOptionPage>('/config/options', { category, page: 0, size: CONFIG_OPTIONS_PAGE_SIZE }).pipe(
        map((page) => toGeoOptions(page.content.filter((o) => o.active))),
        catchError(() => of([])),
      );
    return forkJoin({ states: read('STATE'), cities: read('CITY') });
  }

  /** Every active value of a managed dropdown (a failure just means no suggestions). */
  options(category: ConfigCategory): Observable<string[]> {
    return this.api
      .get<ConfigOptionPage>('/config/options', { category, page: 0, size: CONFIG_OPTIONS_PAGE_SIZE })
      .pipe(
        map((page) => page.content.filter((o) => o.active).map((o) => o.value)),
        catchError(() => of([])),
      );
  }
}
