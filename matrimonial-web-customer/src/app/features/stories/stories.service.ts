import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin } from 'rxjs';
import { map } from 'rxjs/operators';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { counterpartOf } from '../interests/interests.constants';
import { InterestsService } from '../interests/interests.service';
import { PARTNER_LOOKUP_SIZE, STORIES_PAGE_SIZE } from './stories.constants';
import { StoryPartner, StoryTab, SuccessStory, SuccessStoryInput } from './stories.models';

/** Success stories: the public wall, the member's own, submitting one, and who it can be about. */
@Injectable({ providedIn: 'root' })
export class StoriesService {
  private readonly api = inject(ApiService);
  private readonly interests = inject(InterestsService);

  list(tab: StoryTab, page: number): Observable<Paged<SuccessStory>> {
    const path = tab === 'wall' ? '/success-stories' : '/success-stories/mine';
    return this.api.get<Paged<SuccessStory>>(path, { page, size: STORIES_PAGE_SIZE });
  }

  submit(input: SuccessStoryInput): Observable<SuccessStory> {
    return this.api.post<SuccessStory>('/success-stories', input);
  }

  /** Members the member has an accepted interest with (either direction), once each. */
  partners(): Observable<StoryPartner[]> {
    return forkJoin([
      this.interests.list('received', 'ACCEPTED', 0, PARTNER_LOOKUP_SIZE),
      this.interests.list('sent', 'ACCEPTED', 0, PARTNER_LOOKUP_SIZE),
    ]).pipe(
      map(([received, sent]) => {
        const byId = new Map<string, StoryPartner>();
        for (const interest of received.content) {
          const other = counterpartOf(interest, 'received');
          byId.set(other.profileId, { profileId: other.profileId, fullName: other.fullName });
        }
        for (const interest of sent.content) {
          const other = counterpartOf(interest, 'sent');
          byId.set(other.profileId, { profileId: other.profileId, fullName: other.fullName });
        }
        return [...byId.values()].sort((a, b) => a.fullName.localeCompare(b.fullName));
      }),
    );
  }
}
