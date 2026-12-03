import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { Interest, InterestDirection, InterestStatus } from './interests.models';

/** The member's interests: the lists, and sending, accepting, declining and withdrawing one. */
@Injectable({ providedIn: 'root' })
export class InterestsService {
  private readonly api = inject(ApiService);

  list(direction: InterestDirection, status: InterestStatus | '', page: number, size: number): Observable<Paged<Interest>> {
    return this.api.get<Paged<Interest>>(`/interests/${direction}`, { status, page, size });
  }

  /** May come back already ACCEPTED when the other person had sent one first. */
  send(receiverProfileId: string): Observable<Interest> {
    return this.api.post<Interest>('/interests', { receiverProfileId });
  }

  accept(interestId: string): Observable<Interest> {
    return this.api.post<Interest>(`/interests/${encodeURIComponent(interestId)}/accept`);
  }

  decline(interestId: string): Observable<Interest> {
    return this.api.post<Interest>(`/interests/${encodeURIComponent(interestId)}/decline`);
  }

  /** Only the sender of a still-pending interest may withdraw it. */
  withdraw(interestId: string): Observable<void> {
    return this.api.delete<void>(`/interests/${encodeURIComponent(interestId)}`);
  }

  /** The interest between the member and another profile, or null when there is none (the API answers 204). */
  with(profileId: string): Observable<Interest | null> {
    return this.api.get<Interest | null>(`/interests/with/${encodeURIComponent(profileId)}`).pipe(map((body) => body ?? null));
  }
}
