import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, of, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { ApiService } from '../../core/services/api.service';
import { ConnectionsService } from '../connections/connections.service';
import { InterestsService } from '../interests/interests.service';
import { summaryOfMatch } from '../members/members.helpers';
import { MemberSummary } from '../members/members.models';
import { MembersService } from '../members/members.service';
import { MessagesService } from '../messages/messages.service';
import { StoriesService } from '../stories/stories.service';
import { SuccessStory } from '../stories/stories.models';
import { NO_PROFILE_STATUS, SUGGESTIONS_ON_HOME, STORIES_ON_HOME } from './home.constants';
import { HomeStats, MyProfile } from './home.models';
import { ACCOUNT_ME_PATH } from '../../core/constants/self-registration.constants';
import { AccountSelf } from '../../core/models/self-registration.models';

/** Reads what the home page shows: the member's own profile, a few counts, suggested members and recent stories. */
@Injectable({ providedIn: 'root' })
export class HomeService {
  private readonly api = inject(ApiService);
  private readonly interests = inject(InterestsService);
  private readonly connections = inject(ConnectionsService);
  private readonly messages = inject(MessagesService);
  private readonly members = inject(MembersService);
  private readonly stories = inject(StoriesService);

  /** The member's profile, or null when they have not created one yet. */
  myProfile(): Observable<MyProfile | null> {
    return this.api.get<MyProfile>('/profiles/me').pipe(
      catchError((err: unknown) =>
        err instanceof HttpErrorResponse && err.status === NO_PROFILE_STATUS ? of(null) : throwError(() => err),
      ),
    );
  }

  /** The account's activation state (`PENDING_ACTIVATION` until staff assign a plan), or null when it cannot be read. */
  accountStatus(): Observable<string | null> {
    return this.api.get<AccountSelf>(ACCOUNT_ME_PATH).pipe(
      map((account) => account.accountStatus ?? null),
      catchError(() => of(null)),
    );
  }

  /** The tile counts. Each one asks for a single row and reads the total, and a failure leaves only its own tile empty. */
  stats(): Observable<HomeStats> {
    const total = (page$: Observable<{ totalElements: number }>): Observable<number | null> =>
      page$.pipe(
        map((page) => page.totalElements),
        catchError(() => of(null)),
      );
    return forkJoin({
      pendingInterests: total(this.interests.list('received', 'PENDING', 0, 1)),
      viewers: total(this.connections.list('viewers', 0, 1)),
      favorites: total(this.connections.list('favorites', 0, 1)),
      conversations: total(this.messages.conversations()),
    });
  }

  /** The first few suggested members (empty when there are none or the request fails). */
  suggestions(): Observable<MemberSummary[]> {
    return this.members.suggestions().pipe(
      map((matches) => matches.slice(0, SUGGESTIONS_ON_HOME).map(summaryOfMatch)),
      catchError(() => of([] as MemberSummary[])),
    );
  }

  /** The newest approved success stories (empty when there are none or the request fails). */
  latestStories(): Observable<SuccessStory[]> {
    return this.stories.list('wall', 0).pipe(
      map((page) => page.content.slice(0, STORIES_ON_HOME)),
      catchError(() => of([] as SuccessStory[])),
    );
  }
}
