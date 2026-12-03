import { rouToAmount } from 'rou-shared-lib';
import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '../../../environments/environment';
import { OpsProfile, Page, ReviewStatus } from '../models/models';

/** One record of Rider_SearchAPI's getall answer: identity plus the slots (text1.., number1.., date1..) that hold a value. */
type IndexDocument = Record<string, string | number | null | undefined>;

/**
 * Member profiles from the search index: POST {searchApiUrl}/elastic/matrimony_profile/getall, one page at a time.
 * Slots mirror MATRIMONY_PROFILE in Rider_SearchAPI's SearchModel: text1 fullName, text2 gender, text3 reviewStatus,
 * text4 city, text5 state, text6 country, text7 community, text8 religion, text9 education, text10 profession,
 * text11 diet, text12 familyType, text13 maritalStatus, text14 primaryPhotoId; date1 dateOfBirth, number1 heightCm,
 * amount1 annualIncome. Rows carry what the list shows; the detail dialog loads the whole profile by id.
 */
@Injectable({ providedIn: 'root' })
export class ProfileSearchService {
  constructor(private readonly http: HttpClient) {}

  profiles(status: ReviewStatus | undefined, page: number, size: number): Observable<Page<OpsProfile>> {
    const body = {
      requestType: 'LIST',
      searchQuery: status ? { group: { criteria1: 0, group: [{ field: 'text3', operator: 'EQ', value: status }] } } : undefined,
      pageNo: page,
      pageSize: size,
    };
    return this.http
      .post<{ success: boolean; errors?: string[]; object?: any }>(`${environment.searchApiUrl}/elastic/matrimony_profile/getall`, body)
      .pipe(map((res) => {
        if (!res.success) throw { error: { message: res.errors?.[0] ?? 'Search failed' } };
        const content: IndexDocument[] = res.object?.content ?? [];
        // Spring Data may send the figures flat or nested under `page`.
        const meta = res.object?.page ?? res.object ?? {};
        const totalElements: number = meta.totalElements ?? content.length;
        const totalPages: number = meta.totalPages ?? Math.max(1, Math.ceil(totalElements / size));
        return {
          content: content.map((doc) => this.toProfile(doc)),
          totalElements,
          totalPages,
          number: page,
          size,
          first: page === 0,
          last: page + 1 >= totalPages,
          numberOfElements: content.length,
          empty: content.length === 0,
        } as Page<OpsProfile>;
      }));
  }

  private toProfile(doc: IndexDocument): OpsProfile {
    const text = (slot: string): string | null => (doc[slot] === undefined || doc[slot] === null || doc[slot] === '' ? null : String(doc[slot]));
    const dob = doc['date1'];
    return {
      id: String(doc['modelKey']),
      fullName: text('text1') ?? '',
      gender: text('text2'),
      reviewStatus: text('text3'),
      city: text('text4'),
      state: text('text5'),
      country: text('text6'),
      community: text('text7'),
      religion: text('text8'),
      education: text('text9'),
      profession: text('text10'),
      diet: text('text11'),
      familyType: text('text12'),
      maritalStatus: text('text13'),
      // The index stores a date as epoch milliseconds; the list formats an ISO date.
      dateOfBirth: dob === undefined || dob === null ? '' : new Date(Number(dob)).toISOString().slice(0, 10),
      heightCm: doc['number1'] === undefined || doc['number1'] === null ? null : Number(doc['number1']),
      annualIncome: rouToAmount(doc['amount1'] as number | string | null | undefined, environment.defaultCurrency),
      photoIds: text('text14') ? [String(text('text14'))] : [],
    } as unknown as OpsProfile;
  }
}
