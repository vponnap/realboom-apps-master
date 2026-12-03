import { Injectable, inject } from '@angular/core';
import { RouApplicationsService } from 'rou-shared-lib';
import { EMPTY, Observable, catchError, expand, forkJoin, map, of, reduce } from 'rxjs';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ApplicationPickerData, SystemConfigListResponse, usedProductNamesOf } from './system-configuration-new.applications';
import { SYSTEM_CONFIG_USED_MAX_PAGES, SYSTEM_CONFIG_USED_PAGE_SIZE } from './system-configuration-new.constants';

/**
 * Feeds the application picker of the system configuration wizard: the applications the session organization uses
 * (UAM lookup, through rou-shared-lib) and, when creating, the applications that already have a configuration.
 */
@Injectable({ providedIn: 'root' })
export class SystemConfigApplicationsService {
  private readonly lookup = inject(RouApplicationsService);
  private readonly post = inject(PostService);

  /**
   * Loads the picker data. A failed lookup reaches the subscriber (the screen shows retry); a failed read of the existing
   * configurations only means none is hidden (the backend still refuses a duplicate).
   */
  load(includeUsed: boolean, forceRefresh = false): Observable<ApplicationPickerData> {
    const applications$ = forceRefresh ? this.lookup.refresh() : this.lookup.load();
    const used$: Observable<string[]> = includeUsed
      ? this.readUsedPage(0).pipe(
          // Keep reading while a page comes back full (the search API serves at most 50 rows per request).
          expand((res: SystemConfigListResponse, index: number) =>
            res?.success && (res.responseObject?.records?.length ?? 0) >= SYSTEM_CONFIG_USED_PAGE_SIZE && index + 1 < SYSTEM_CONFIG_USED_MAX_PAGES
              ? this.readUsedPage(index + 1)
              : EMPTY,
          ),
          reduce((names: string[], res: SystemConfigListResponse) => names.concat(usedProductNamesOf(res)), []),
          map((names: string[]) => Array.from(new Set(names))),
          catchError(() => of([])),
        )
      : of([]);
    return forkJoin({ applications: applications$, usedCodes: used$ });
  }

  private readUsedPage(page: number): Observable<SystemConfigListResponse> {
    return this.post.doPostGetAllWithSearch(APIPath.SYSTEM_CONFIGURATION_GETALL, page, SYSTEM_CONFIG_USED_PAGE_SIZE, {});
  }
}
