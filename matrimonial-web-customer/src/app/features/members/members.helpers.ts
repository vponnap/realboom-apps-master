import { AbstractControl, ValidationErrors } from '@angular/forms';
import { QueryParams } from '../../core/services/api.service';
import { MatchResult, MemberSummary, SearchFilters, SearchResult } from './members.models';

/** "City, State" with whatever of the two is known; empty when neither is. */
export function placeOf(city: string | null | undefined, state: string | null | undefined): string {
  return [city, state].filter((part): part is string => !!part && part.trim() !== '').join(', ');
}

/** The card of a search result. */
export function summaryOfSearch(result: SearchResult): MemberSummary {
  return {
    profileId: result.profileId,
    fullName: result.fullName,
    age: result.age,
    place: placeOf(result.city, result.state),
    community: result.community ?? null,
    photoId: result.primaryPhotoId ?? null,
  };
}

/** The card of a suggested profile. */
export function summaryOfMatch(match: MatchResult): MemberSummary {
  return {
    profileId: match.profileId,
    fullName: match.fullName,
    age: match.age,
    place: placeOf(match.city, match.state),
    community: match.community ?? null,
    photoId: match.primaryPhotoId ?? null,
    matchPercent: Number.isFinite(match.score) ? Math.min(100, Math.max(0, Math.round(match.score))) : null,
  };
}

/** The search's query parameters: only what was filled in, trimmed (the server always searches the opposite gender). */
export function toSearchParams(filters: SearchFilters, page: number, size: number): QueryParams {
  const text = (value: string): string | undefined => value.trim() || undefined;
  return {
    name: text(filters.name),
    minAge: filters.minAge ?? undefined,
    maxAge: filters.maxAge ?? undefined,
    city: text(filters.city),
    state: text(filters.state),
    country: text(filters.country),
    community: text(filters.community),
    religion: text(filters.religion),
    education: text(filters.education),
    profession: text(filters.profession),
    diet: text(filters.diet),
    familyType: text(filters.familyType),
    page,
    size,
  };
}

/** True when the form has at least one value (so "Reset" has something to clear). */
export function hasFilters(filters: SearchFilters): boolean {
  return Object.values(filters).some((value) => (typeof value === 'string' ? value.trim() !== '' : value !== null));
}

/** A group validator: the minimum age may not be above the maximum age (an empty side is no limit). */
export function ageOrderValidator(group: AbstractControl): ValidationErrors | null {
  const min = group.get('minAge')?.value;
  const max = group.get('maxAge')?.value;
  return typeof min === 'number' && typeof max === 'number' && min > max ? { ageOrder: true } : null;
}
