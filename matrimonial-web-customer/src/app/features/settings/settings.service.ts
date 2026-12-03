import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { ApiService } from '../../core/services/api.service';
import { AccountSelf, NotificationPreferences, PartnerPreferenceData } from './settings.models';

/** The member's account: verification, notification choices, partner preferences and the account-level actions. */
@Injectable({ providedIn: 'root' })
export class SettingsService {
  private readonly api = inject(ApiService);

  account(): Observable<AccountSelf> {
    return this.api.get<AccountSelf>('/account/me');
  }

  sendPhoneCode(phoneNumber: string): Observable<void> {
    return this.api.post<void>('/account/phone/send-otp', { phoneNumber });
  }

  verifyPhone(code: string): Observable<void> {
    return this.api.post<void>('/account/phone/verify', { code });
  }

  notificationPreferences(): Observable<NotificationPreferences> {
    return this.api.get<NotificationPreferences>('/account/notification-preferences');
  }

  saveNotificationPreferences(preferences: NotificationPreferences): Observable<NotificationPreferences> {
    return this.api.put<NotificationPreferences>('/account/notification-preferences', preferences);
  }

  /** Signs the member out of every device (all refresh tokens are revoked). */
  logoutEverywhere(): Observable<void> {
    return this.api.post<void>('/account/logout-all');
  }

  /** Hides the profile and stops activity; the member can sign in again to reactivate. */
  deactivate(): Observable<void> {
    return this.api.post<void>('/account/deactivate');
  }

  /** Deletes the account and its data. Not undoable. */
  deleteAccount(): Observable<void> {
    return this.api.delete<void>('/account');
  }

  /** Stored partner preferences, or null when none were saved yet. */
  partnerPreferences(): Observable<PartnerPreferenceData | null> {
    return this.api.get<PartnerPreferenceData>('/profiles/me/preference').pipe(
      catchError((err: unknown) => (err instanceof HttpErrorResponse && err.status === 404 ? of(null) : throwError(() => err))),
    );
  }

  savePartnerPreferences(data: PartnerPreferenceData): Observable<PartnerPreferenceData> {
    return this.api.put<PartnerPreferenceData>('/profiles/me/preference', data);
  }
}
