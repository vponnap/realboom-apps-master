import { RouReferenceList } from 'rou-shared-lib';

/**
 * The values a "Browse by" group shows: the first `limit` names of a loaded list, without blanks or repeats.
 * A list that is still loading or failed to load gives nothing, so the group stays hidden instead of showing an error.
 */
export function browseValues(list: RouReferenceList | null | undefined, limit: number): string[] {
  if (!list || list.status !== 'loaded') return [];
  const seen = new Set<string>();
  const values: string[] = [];
  for (const raw of list.values) {
    const value = raw?.trim();
    if (!value || seen.has(value.toLowerCase())) continue;
    seen.add(value.toLowerCase());
    values.push(value);
    if (values.length >= limit) break;
  }
  return values;
}
