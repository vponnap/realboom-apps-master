import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { USER_LOOKUP_CHUNK, USER_LOOKUP_PATH } from '../constants/user-names.constants';
import { UserSummary } from '../models/user-summary.models';

/**
 * Turns user ids (as stored on change requests, tasks and timelines) into people, using the UAM batch lookup.
 * Results are cached for the session; ids the lookup cannot resolve (or a lookup that fails, e.g. no permission)
 * simply stay unresolved so the screen can fall back to the short id.
 */
@Injectable({ providedIn: 'root' })
export class UserNamesService {
  private readonly http = inject(HttpClient);
  private readonly cache = new Map<string, UserSummary | null>();

  /** Resolves the given ids; the map holds only the ids that were found. */
  resolve(ids: ReadonlyArray<string | null | undefined>): Observable<Map<string, UserSummary>> {
    const wanted = Array.from(new Set(ids.filter((id): id is string => !!id)));
    const missing = wanted.filter((id) => !this.cache.has(id));
    const chunks: string[][] = [];
    for (let i = 0; i < missing.length; i += USER_LOOKUP_CHUNK) chunks.push(missing.slice(i, i + USER_LOOKUP_CHUNK));
    const lookups = chunks.map((chunk) => this.lookup(chunk));
    return (lookups.length ? forkJoin(lookups) : of([])).pipe(
      map(() => {
        const found = new Map<string, UserSummary>();
        for (const id of wanted) {
          const user = this.cache.get(id);
          if (user) found.set(id, user);
        }
        return found;
      }),
    );
  }

  private lookup(chunk: string[]): Observable<void> {
    const params = new HttpParams().set('ids', chunk.join(','));
    return this.http
      .get<{ responseObject?: UserSummary[] | null }>(`${environment.apiUrl}${USER_LOOKUP_PATH}`, { params })
      .pipe(
        map((res) => {
          for (const id of chunk) this.cache.set(id, null);
          for (const user of res?.responseObject ?? []) this.cache.set(user.id, user);
        }),
        // A failed lookup is not cached, so a later attempt can succeed.
        catchError(() => of(undefined)),
      );
  }
}
